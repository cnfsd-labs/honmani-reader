/*
 * Word marks, injected at document start into the ッツ Ebook Reader (ttu) WebView: on the book
 * page, words the reader is learning (looked up, not known yet) and, if chosen, words probably
 * new to them get a tint, fainter once a word is nearly known: the marks fade as words are
 * learned. localStorage "honmaniWordMarks" (Honmani's reader settings) is "off",
 * "learning" (the default) or "new" (learning and new words).
 *
 * localStorage "honmaniHideKnownFurigana" = "1" (off by default) hides the furigana over words the
 * reader knows: the app then also answers with those words (kind 2) and the reading above each is
 * made transparent through a highlight over its <rt> text (`color: transparent`), so the page's
 * layout and the DOM stay as they are. The marks run for it even with the tint turned off.
 *
 * localStorage "honmaniTintOneUnknown" = "1" (off by default) also tints the sentences with exactly
 * one word the reader does not know yet (kind 3: the app cuts the sentences as the tap bridge
 * does and sends each as one mark), with a green background through a highlight. Like the other
 * marks it changes neither the DOM nor the layout; the furigana over the sentence is tinted too.
 *
 * localStorage "honmaniMarkDue" = "0" turns off the due mark (on by default): words whose review
 * card is due today (kind 4, only when asked for; the app sends it instead of the Learning mark)
 * get their own tint: amber, or blue when the accent is near amber. Android's WebView draws no
 * text decorations in highlights, so a tint it is.
 *
 * The app splits the text into words (the splitter that grades books) and knows the reader's
 * words, so the page asks it about the paragraphs near the screen, a few at a time:
 *
 *   { type: 'marks.request', requestId, mode, knownFurigana, unknownSentences, dueMarks, blocks: [{ id, text }] }
 *     text: the paragraph without furigana (<rt>, <rp>), a <br> as "\n", as the tap bridge
 *     reads it; a long paragraph comes in pieces of up to 4,000 characters, each a block of its
 *     own (id: the piece's, unique on the page)
 *
 * and the app answers on the same object:
 *
 *   { type: 'marks', requestId, color: '#rrggbb', blocks: [{ id, marks: [[start, length, kind]] }] }
 *     kind 0: learning, 1: new, 2: known, 3: a sentence with one unknown word, 4: a word due for review (these three only
 *     when asked for) and 5: learning and nearly known; start and length in UTF-16 units of the block's text; color:
 *     the app's accent, for the learning words' tint
 *   { type: 'marks.reset' }   the reader's words changed: paragraphs are asked about again
 *
 * Marks use the CSS Custom Highlight API (Chromium 105+), so ttu's DOM, its character counts
 * and layout are never touched; older WebViews show no marks. The lookup mark (tap-bridge.js)
 * is drawn above them.
 *
 * In page mode the book scrolls inside its own box, which clips what lies beyond the page: the
 * paragraphs are watched within that box, so the pages before and after the one on screen are
 * asked about ahead of time and their marks are there when the page turns. Marks that arrive
 * for the page on screen (when a book opens, a word newly looked up) fade in rather than pop up;
 * when the app asks for fresh marks (after a lookup) those already shown stay as they are.
 */
(() => {
  'use strict';

  if (window.__honmaniWordMarks) return;
  window.__honmaniWordMarks = true;

  const MODE_KEY = 'honmaniWordMarks';
  const KNOWN_FURIGANA_KEY = 'honmaniHideKnownFurigana';
  const SENTENCE_KEY = 'honmaniTintOneUnknown';
  const DUE_KEY = 'honmaniMarkDue';
  const KNOWN = 2;
  const SENTENCE = 3;
  const DUE = 4;
  const FAMILIAR = 5;
  const BOOK_ROOT_SELECTOR = '.book-content';
  const { isSkipped, isGaiji, textData } = window.honmaniText;
  const NAMES = ['honmani-learning', 'honmani-new', 'honmani-known-furigana', 'honmani-one-unknown', 'honmani-due', 'honmani-familiar'];
  /** New marks, while they fade in; then they move to NAMES (the known words' furigana does not fade). */
  const FRESH_NAMES = ['honmani-learning-fresh', 'honmani-new-fresh', 'honmani-known-furigana-fresh', 'honmani-one-unknown-fresh', 'honmani-due-fresh', 'honmani-familiar-fresh'];
  /** Paragraphs this far from the page (in pages) are asked about before they show. */
  const AHEAD = '100%';
  const FADE_MS = 250;
  /** Minimum interval between fade style rewrites (~30 fps) to avoid full-book restyles at 90 Hz. */
  const FADE_STEP_MS = 32;
  const MAX_BATCH_TEXT = 6_000;
  /** Longer paragraphs go in pieces (piecesOf), which end after one of PIECE_ENDS where they can. */
  const MAX_BLOCK_TEXT = 4_000;
  const PIECE_ENDS = '。．！？!?\n';
  const BATCH_DELAY_MS = 80;

  if (!(window.CSS && CSS.highlights && window.Highlight)) return;

  function mode() {
    try {
      const value = window.localStorage.getItem(MODE_KEY);
      return value === 'off' || value === 'new' ? value : 'learning';
    } catch (error) {
      return 'learning';
    }
  }

  function hideKnownFurigana() {
    try {
      return window.localStorage.getItem(KNOWN_FURIGANA_KEY) === '1';
    } catch (error) {
      return false;
    }
  }

  function tintSentences() {
    try {
      return window.localStorage.getItem(SENTENCE_KEY) === '1';
    } catch (error) {
      return false;
    }
  }

  /** On unless "0": the due mark is on by default. */
  function markDue() {
    try {
      return window.localStorage.getItem(DUE_KEY) !== '0';
    } catch (error) {
      return true;
    }
  }

  /** Whether the app has anything to mark: the tint, the known words' furigana, the sentences or the due words. */
  function wanted() {
    return mode() !== 'off' || hideKnownFurigana() || tintSentences() || markDue();
  }

  function isBookPage() {
    return location.pathname.startsWith('/b');
  }

  /** A block's text nodes with where each starts in its text, by block. */
  const blocks = new Map();
  /** Block elements by id, and ids by element. */
  const elements = new Map();
  const ids = new WeakMap();
  let nextId = 1;
  let nextRequest = 1;
  /** Ids of later pieces of long blocks, by block and start (a first piece has the block's). */
  const pieceIds = new Map();
  let root = null;
  let observer = null;
  /** Ids of the paragraphs near the screen (within AHEAD), as the observer last reported them. */
  const near = new Set();
  let mutations = null;
  /** Blocks to ask about, and the pieces of the one being sent. */
  let queue = new Set();
  let pieces = [];
  let timer = 0;
  /** Bumped by a reset: answers to older requests are dropped. */
  let generation = 0;
  const pending = new Map();
  /** The marks shown in each block: by "start:length:kind", their kind and ranges. */
  const shown = new Map();
  const highlights = NAMES.map(() => new Highlight());
  const fresh = FRESH_NAMES.map(() => new Highlight());
  // Below the lookup mark.
  for (const highlight of [...highlights, ...fresh]) highlight.priority = -4;
  // A sentence's tint lies under the tints of its words.
  highlights[SENTENCE].priority = -5;
  fresh[SENTENCE].priority = -5;
  let rgb = null;
  /** The fade of the fresh marks: when it started, and its animation frame. */
  let fadeStart = 0;
  let fadeFrame = 0;

  function setColor(color) {
    const hex = /^#([0-9a-fA-F]{6})$/.exec(color || '');
    const value = hex ? parseInt(hex[1], 16) : 0xffc400;
    rgb = `${(value >> 16) & 255}, ${(value >> 8) & 255}, ${value & 255}`;
    writeStyle(fadeFrame ? (performance.now() - fadeStart) / FADE_MS : 1);
  }

  // The style element this script created, by reference: a book may carry the same id.
  let styleElement = null;

  /** Whether the page was dark when last measured (darkPage). */
  let dark = false;

  /**
   * The marks' tints; `fade` (0 to 1): how far the fresh marks have faded in. The frames of a
   * fade pass `measure` false: the page's darkness is not looked up again at each of them.
   */
  function writeStyle(fade, measure = true) {
    if (rgb === null) return;
    let style = styleElement;
    if (!style || !style.isConnected) {
      // Only with the first answer: at document start there is no document element yet.
      const parent = document.head || document.documentElement;
      if (!parent) return;
      style = document.createElement('style');
      style.id = 'honmani-marks-style';
      styleElement = style;
      parent.appendChild(style);
    }
    const alpha = Math.min(1, Math.max(0, fade));
    // Faint tints vanish on a dark page at low screen brightness (AMOLED), so dark pages get a little more; much more hid the page under boxes.
    if (measure) dark = darkPage();
    const learning = dark ? 0.28 : 0.26;
    const familiar = dark ? 0.15 : 0.13;
    const fresh = dark ? 0.28 : 0.2;
    const tints = (names, share) =>
      `::highlight(${names[0]}) { background-color: rgba(${rgb}, ${(learning * share).toFixed(3)}); }\n` +
      `::highlight(${names[1]}) { background-color: rgba(128, 128, 128, ${(fresh * share).toFixed(3)}); }\n` +
      `::highlight(${names[FAMILIAR]}) { background-color: rgba(${rgb}, ${(familiar * share).toFixed(3)}); }\n`;
    // Green, as no word tint is (the accent varies, the new words are grey); dark pages get more
    // for the same reason as above.
    const sentence = dark ? 0.3 : 0.16;
    const sentences = (name, share) =>
      `::highlight(${name}) { background-color: rgba(46, 160, 110, ${(sentence * share).toFixed(3)}); }\n`;
    // Amber, or blue when the accent's hue is near amber (the default yellow accent is).
    const dueRgb = nearAmber(rgb) ? '60, 140, 230' : '230, 140, 40';
    const due = (name, share) =>
      `::highlight(${name}) { background-color: rgba(${dueRgb}, ${(learning * share).toFixed(3)}); }\n`;
    const css =
      tints(NAMES, 1) +
      tints(FRESH_NAMES, alpha) +
      sentences(NAMES[SENTENCE], 1) +
      sentences(FRESH_NAMES[SENTENCE], alpha) +
      `::highlight(${NAMES[KNOWN]}) { color: transparent; }\n` +
      due(NAMES[DUE], 1) +
      due(FRESH_NAMES[DUE], alpha);
    // Every answer sets the colour again: the same style written again would still make the
    // browser restyle the whole book.
    if (style.textContent !== css) style.textContent = css;
  }

  /** Whether the colour "r, g, b" is a colour (not a grey) whose hue lies within 45° of amber's (31°). */
  function nearAmber(color) {
    const [r, g, b] = color.split(',').map((part) => Number(part) / 255);
    const max = Math.max(r, g, b);
    const min = Math.min(r, g, b);
    if (max - min < 0.15) return false;
    const d = max - min;
    const hue = max === r ? 60 * (((g - b) / d + 6) % 6) : max === g ? 60 * ((b - r) / d + 2) : 60 * ((r - g) / d + 4);
    const apart = Math.abs(hue - 31);
    return Math.min(apart, 360 - apart) < 45;
  }

  /** Whether the page behind the text is dark (ttu's dark themes set it on <body>). */
  function darkPage() {
    for (const element of [document.body, document.documentElement]) {
      if (!element) continue;
      const parts = getComputedStyle(element).backgroundColor.replace(/^rgba?\(|\)$/g, '').split(',').map(Number);
      if (parts.length < 3 || parts.slice(0, 3).some((part) => !Number.isFinite(part))) continue;
      if (parts.length > 3 && parts[3] === 0) continue;
      return 0.299 * parts[0] + 0.587 * parts[1] + 0.114 * parts[2] < 128;
    }
    return false;
  }

  /** The system asks for less motion, or e-ink mode is on (`reader-style.js`): marks appear at once. */
  function reducedMotion() {
    try {
      if (window.localStorage.getItem('honmaniEInk') === '1') return true;
    } catch (error) {
      // No storage: only the system setting counts.
    }
    return !!window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches;
  }

  /** Moves the fresh marks to the others, at full tint. */
  function settle() {
    if (fadeFrame) cancelAnimationFrame(fadeFrame);
    fadeFrame = 0;
    for (let i = 0; i < fresh.length; i++) {
      for (const range of fresh[i]) highlights[i].add(range);
      fresh[i].clear();
    }
    writeStyle(1);
  }

  /** Fades the fresh marks in; marks added while it runs join the fade. */
  function fadeIn() {
    if (fadeFrame) return;
    if (reducedMotion()) {
      settle();
      return;
    }
    fadeStart = performance.now();
    let lastWrite = fadeStart;
    writeStyle(0);
    const step = (now) => {
      const fade = (now - fadeStart) / FADE_MS;
      if (fade >= 1) {
        settle();
        return;
      }
      if (now - lastWrite >= FADE_STEP_MS) {
        lastWrite = now;
        writeStyle(fade, false);
      }
      fadeFrame = requestAnimationFrame(step);
    };
    fadeFrame = requestAnimationFrame(step);
  }

  const blockCache = new WeakMap();
  function isBlock(element) {
    let block = blockCache.get(element);
    if (block === undefined) {
      block = window.honmaniText.isBlock(element);
      blockCache.set(element, block);
    }
    return block;
  }

  function blockAncestor(node) {
    return window.honmaniText.blockAncestor(node, root, isBlock);
  }

  function clips(element) {
    const style = getComputedStyle(element);
    return style.overflowX !== 'visible' || style.overflowY !== 'visible';
  }

  /** The element IntersectionObserver should watch against: `.book-content` if it clips, else its nearest scroll container. */
  function observerRoot(content) {
    if (clips(content)) return content;
    for (let current = content.parentElement; current && current !== document.body && current !== document.documentElement; current = current.parentElement) {
      const style = getComputedStyle(current);
      if (/auto|scroll/.test(style.overflowX) || /auto|scroll/.test(style.overflowY)) return current;
    }
    return null;
  }

  /**
   * Lets go of the paragraphs ttu took out of the book (in page mode it holds one chapter at a
   * time, in the same box), so that a reset doesn't observe every chapter read so far again.
   */
  function forgetDetached() {
    for (const [id, element] of elements) {
      if (element.isConnected && root.contains(element)) continue;
      observer.unobserve(element);
      elements.delete(id);
      ids.delete(element);
      near.delete(id);
      blocks.delete(id);
      queue.delete(id);
      pieces = pieces.filter((piece) => piece.block !== id);
      pieceIds.delete(id);
      for (const mark of (shown.get(id) || new Map()).values()) {
        for (const range of mark.ranges) {
          highlights[mark.kind].delete(range);
          fresh[mark.kind].delete(range);
        }
      }
      shown.delete(id);
    }
  }

  /**
   * A block's text as the tap bridge reads it (blockText in tap-bridge.js): its text nodes,
   * spaces included, a <br> as a line break and a gaiji picture as U+FFFC, so no word runs across
   * one.
   */
  function dataOf(node) {
    if (node.nodeType === Node.TEXT_NODE) return textData(node);
    return node.tagName === 'BR' ? '\n' : '\uFFFC';
  }

  /** Groups the book's text into paragraphs and watches which come near the screen. */
  function scan() {
    forgetDetached();
    const walker = document.createTreeWalker(root, NodeFilter.SHOW_TEXT | NodeFilter.SHOW_ELEMENT, {
      acceptNode: (node) => {
        if (node.nodeType === Node.ELEMENT_NODE) {
          if (isGaiji(node)) return NodeFilter.FILTER_ACCEPT;
          return node.tagName === 'BR' && !isSkipped(node) ? NodeFilter.FILTER_ACCEPT : NodeFilter.FILTER_SKIP;
        }
        return isSkipped(node) ? NodeFilter.FILTER_REJECT : NodeFilter.FILTER_ACCEPT;
      },
    });
    const found = new Map();
    const withText = new Set();
    for (let node = walker.nextNode(); node; node = walker.nextNode()) {
      const block = blockAncestor(node);
      if (!found.has(block)) found.set(block, []);
      found.get(block).push(node);
      if (node.nodeType === Node.TEXT_NODE && node.data.trim()) withText.add(block);
    }
    for (const [element, nodes] of found) {
      // Only spaces between other blocks: nothing to ask about.
      if (!withText.has(element)) continue;
      let id = ids.get(element);
      if (id === undefined) {
        id = nextId++;
        ids.set(element, id);
        elements.set(id, element);
        observer.observe(element);
      }
      const before = blocks.get(id);
      blocks.set(id, nodes);
      // The paragraph's nodes were replaced: its marks point at the old ones, so ask again.
      if (before && shown.has(id) && (before.length !== nodes.length || before.some((node, i) => node !== nodes[i]))) ask(id);
    }
  }

  /** When the marks were last reset (page clock), until the first answer after it; 0 otherwise. */
  let resetAt = 0;

  function textOf(id) {
    return (blocks.get(id) || []).map(dataOf).join('');
  }

  /**
   * Block `id`'s text in pieces of at most MAX_BLOCK_TEXT, as { block, start, text }: a chapter
   * can be one long paragraph (or a <div> with <br>s). A piece ends after a sentence where it
   * can, so no word is cut in two.
   */
  function piecesOf(id) {
    const text = textOf(id);
    const pieces = [];
    for (let start = 0; start < text.length; ) {
      let end = Math.min(text.length, start + MAX_BLOCK_TEXT);
      if (end < text.length) {
        let cut = -1;
        for (let i = end - 1; i > start + MAX_BLOCK_TEXT / 2 && cut < 0; i--) {
          if (PIECE_ENDS.includes(text[i])) cut = i + 1;
        }
        if (cut > 0) end = cut;
        // No surrogate pair cut in two.
        else if (/[\ud800-\udbff]/.test(text[end - 1])) end--;
      }
      pieces.push({ block: id, start, text: text.slice(start, end) });
      start = end;
    }
    return pieces;
  }

  /** The same on every request, so answers and diagnostics read alike. */
  function pieceId(piece) {
    if (piece.start === 0) return piece.block;
    if (!pieceIds.has(piece.block)) pieceIds.set(piece.block, new Map());
    const own = pieceIds.get(piece.block);
    if (!own.has(piece.start)) own.set(piece.start, nextId++);
    return own.get(piece.start);
  }

  function send() {
    timer = 0;
    if (window.__honmaniParked) return;
    const app = window.honmani;
    if (!app || (queue.size === 0 && pieces.length === 0)) return;
    if (!wanted()) {
      queue.clear();
      pieces = [];
      return;
    }
    let size = 0;
    const batch = [];
    const parts = new Map();
    for (;;) {
      if (pieces.length === 0) {
        const next = queue.values().next();
        if (next.done) break;
        queue.delete(next.value);
        pieces = piecesOf(next.value);
        continue;
      }
      const piece = pieces[0];
      if (batch.length > 0 && size + piece.text.length > MAX_BATCH_TEXT) break;
      pieces.shift();
      if (!piece.text.trim()) continue;
      const id = pieceId(piece);
      batch.push({ id, text: piece.text });
      parts.set(id, piece);
      size += piece.text.length;
    }
    if (batch.length > 0) {
      const requestId = nextRequest++;
      pending.set(requestId, { generation, parts });
      app.postMessage(
        JSON.stringify({ type: 'marks.request', requestId, mode: mode(), knownFurigana: hideKnownFurigana(), unknownSentences: tintSentences(), dueMarks: markDue(), blocks: batch }),
      );
    }
    if (queue.size > 0 || pieces.length > 0) timer = setTimeout(send, BATCH_DELAY_MS);
  }

  function ask(id) {
    queue.add(id);
    if (!timer && !window.__honmaniParked) timer = setTimeout(send, BATCH_DELAY_MS);
  }

  /**
   * Where each of a block's nodes starts in its text, plus the text's length at the end; kept per
   * node list (a scan makes a new one), so a mark finds its first node by binary search: a
   * chapter in one block (converted Aozora text) has thousands of nodes and marks.
   */
  const startsOf = new WeakMap();

  function nodeStarts(nodes) {
    let starts = startsOf.get(nodes);
    if (!starts) {
      starts = [0];
      for (const node of nodes) starts.push(starts[starts.length - 1] + dataOf(node).length);
      startsOf.set(nodes, starts);
    }
    return starts;
  }

  /** Ranges for text[start, start + length) of block `id`, one per text node (furigana between stays unmarked). */
  function rangesOf(id, start, length) {
    const ranges = [];
    const nodes = blocks.get(id) || [];
    const starts = nodeStarts(nodes);
    // The last node starting at or before `start`.
    let low = 0;
    let high = nodes.length - 1;
    let first = 0;
    while (low <= high) {
      const middle = (low + high) >> 1;
      if (starts[middle] <= start) {
        first = middle;
        low = middle + 1;
      } else {
        high = middle - 1;
      }
    }
    for (let i = first; i < nodes.length && starts[i] < start + length; i++) {
      const node = nodes[i];
      const offset = starts[i];
      const from = Math.max(start, offset);
      const to = Math.min(start + length, starts[i + 1]);
      if (from < to && node.nodeType === Node.TEXT_NODE && node.isConnected) {
        const range = document.createRange();
        range.setStart(node, from - offset);
        range.setEnd(node, to - offset);
        ranges.push(range);
      }
    }
    return ranges;
  }

  /**
   * For a known word's `ranges` (its base text), the ranges of the furigana (<rt> text) over it:
   * one for each reading whose whole base lies inside the word, so a reading is never half hidden
   * (the ruby 日本語 holds one reading, however the words in it are split).
   */
  function furiganaRanges(ranges) {
    const covered = new Set();
    for (const range of ranges) {
      const node = range.startContainer;
      if (range.startOffset === 0 && range.endOffset === node.data.length) covered.add(node);
    }
    const rubies = new Set();
    for (const node of covered) {
      const ruby = node.parentElement && node.parentElement.closest('ruby');
      if (ruby) rubies.add(ruby);
    }
    const found = [];
    for (const ruby of rubies) {
      // The base text each <rt> reads: the text before it since the previous <rt>.
      const walker = document.createTreeWalker(ruby, NodeFilter.SHOW_TEXT);
      const bases = new Map();
      for (let node = walker.nextNode(); node; node = walker.nextNode()) {
        if (node.parentElement.closest('rt, rp')) continue;
        let rt = null;
        for (const candidate of ruby.querySelectorAll('rt')) {
          if (node.compareDocumentPosition(candidate) & Node.DOCUMENT_POSITION_FOLLOWING) {
            rt = candidate;
            break;
          }
        }
        if (!rt) continue;
        if (!bases.has(rt)) bases.set(rt, []);
        bases.get(rt).push(node);
      }
      for (const [rt, nodes] of bases) {
        if (!nodes.every((node) => covered.has(node))) continue;
        const range = document.createRange();
        range.selectNodeContents(rt);
        found.push(range);
      }
    }
    return found;
  }

  function apply(message) {
    const request = pending.get(message.requestId);
    pending.delete(message.requestId);
    if (!request || request.generation !== generation || !Array.isArray(message.blocks)) return;
    setColor(message.color);
    for (const answer of message.blocks) {
      const piece = answer ? request.parts.get(answer.id) : undefined;
      if (!piece) continue;
      const id = piece.block;
      const end = piece.start + piece.text.length;
      // The paragraph changed since it was sent: ask again.
      if (piece.text !== textOf(id).slice(piece.start, end)) {
        if (blocks.has(id)) ask(id);
        continue;
      }
      const before = shown.get(id) || new Map();
      const now = new Map();
      // Only marks on screen fade in; nobody sees the others arrive (the pages before and after
      // the one on screen, paragraphs above or below it), and each frame of a fade restyles the
      // page.
      const arriving = blockOnScreen(id) ? fresh : highlights;
      // The marks of the paragraph's other pieces stay as they are.
      const within = (mark) => mark.start >= piece.start && mark.start < end;
      for (const [key, mark] of before) {
        if (!within(mark)) now.set(key, mark);
      }
      for (const mark of Array.isArray(answer.marks) ? answer.marks : []) {
        const [at, length, kind] = mark;
        if (!Number.isInteger(at) || !Number.isInteger(length) || !highlights[kind]) continue;
        if (kind === DUE && !markDue()) continue;
        const start = piece.start + at;
        const key = `${start}:${length}:${kind}`;
        const kept = before.get(key);
        // A range whose text node was replaced has collapsed into the paragraph, which is still there.
        if (kept && kept.ranges.every((range) => range.startContainer.isConnected && !range.collapsed)) {
          now.set(key, kept);
          continue;
        }
        let ranges = rangesOf(id, start, length);
        if (kind === SENTENCE) {
          // The furigana over the sentence is tinted with it, or the tint would have holes.
          ranges = ranges.concat(furiganaRanges(ranges));
          for (const range of ranges) arriving[kind].add(range);
        } else if (kind === KNOWN) {
          // The furigana goes at once: a reading that fades out would show for a moment.
          ranges = furiganaRanges(ranges);
          for (const range of ranges) highlights[kind].add(range);
        } else {
          for (const range of ranges) arriving[kind].add(range);
        }
        now.set(key, { kind, start, ranges });
      }
      for (const [key, mark] of before) {
        if (now.get(key) === mark || !within(mark)) continue;
        // Marked at a lookup, and this answer was asked for before the app counted it: kept
        // until the answers after the lookup's reset.
        if (mark.lookedUp === request.generation) {
          now.set(key, mark);
          continue;
        }
        for (const range of mark.ranges) {
          highlights[mark.kind].delete(range);
          fresh[mark.kind].delete(range);
        }
      }
      shown.set(id, now);
    }
    if (fresh.some((highlight) => highlight.size > 0)) fadeIn();
    if (resetAt) {
      // For "Share diagnostics": lookups reset the marks, which may slow the next tap.
      console.info(`honmani marks: first answer ${Math.round(performance.now() - resetAt)} ms after a reset`);
      resetAt = 0;
    }
  }

  /** Whether any of paragraph `id`'s box is on screen. */
  function blockOnScreen(id) {
    const element = elements.get(id);
    return !!element && window.honmaniText.onScreen(element.getBoundingClientRect());
  }

  /** Clears every mark (another book, marks turned off). */
  function clear() {
    reset();
    if (fadeFrame) cancelAnimationFrame(fadeFrame);
    fadeFrame = 0;
    for (const highlight of [...highlights, ...fresh]) highlight.clear();
    shown.clear();
  }

  /**
   * Asks again about the paragraphs near the screen; the marks shown stay until the answers
   * replace them, so a mark that doesn't change doesn't flash.
   */
  function reset() {
    generation++;
    resetAt = performance.now();
    pending.clear();
    queue.clear();
    pieces = [];
    if (!observer) return;
    // The observer keeps telling which paragraphs are near the screen: those are asked about
    // again. (Observing every paragraph again made the browser report each one, the whole book
    // in continuous mode, at every lookup.)
    for (const id of near) ask(id);
  }

  function stop() {
    if (observer) observer.disconnect();
    if (mutations) mutations.disconnect();
    observer = null;
    mutations = null;
    root = null;
    blocks.clear();
    elements.clear();
    near.clear();
    pieceIds.clear();
    clear();
  }

  function start() {
    const content = document.querySelector(BOOK_ROOT_SELECTOR);
    if (!isBookPage() || !content || !wanted()) {
      if (!isBookPage() && root) stop();
      return;
    }
    if (content === root) return;
    stop();
    root = content;
    for (let i = 0; i < NAMES.length; i++) {
      CSS.highlights.set(NAMES[i], highlights[i]);
      CSS.highlights.set(FRESH_NAMES[i], fresh[i]);
    }
    observer = new IntersectionObserver(
      (entries) => {
        for (const entry of entries) {
          const id = ids.get(entry.target);
          if (id === undefined) continue;
          if (entry.isIntersecting) {
            near.add(id);
            ask(id);
          } else {
            near.delete(id);
          }
        }
      },
      // In page mode the book box clips the rest of the chapter; in continuous mode an ancestor
      // box may be the scroll container. Watching against that box keeps the ahead margin effective.
      { root: observerRoot(content), rootMargin: AHEAD },
    );
    scan();
    // ttu fills the book in after the page shows (and again after some settings).
    let rescan = 0;
    mutations = new MutationObserver(() => {
      clearTimeout(rescan);
      rescan = setTimeout(() => {
        if (root && root.isConnected) scan();
        else start();
      }, 200);
    });
    mutations.observe(root, { childList: true, subtree: true, characterData: true });
  }

  /**
   * A word the reader just looked up (tap-bridge.js marks it): it is being learned, so it gets
   * its mark now rather than when the app's fresh marks arrive, which confirm or correct it.
   */
  function onLookedUp(event) {
    const detail = event.detail || {};
    const ranges = Array.isArray(detail.ranges) ? detail.ranges : [];
    if (!root || mode() === 'off' || ranges.length === 0) return;
    const first = ranges[0];
    const id = ids.get(blockAncestor(first.startContainer));
    const nodes = id === undefined ? null : blocks.get(id);
    if (!nodes) return;
    let start = -1;
    let offset = 0;
    for (const node of nodes) {
      if (node === first.startContainer) {
        start = offset + first.startOffset;
        break;
      }
      offset += dataOf(node).length;
    }
    if (start < 0) return;
    const length = ranges.reduce((sum, range) => sum + range.endOffset - range.startOffset, 0);
    if (rgb === null) setColor(detail.color);
    const marks = shown.get(id) || new Map();
    // A Known word stays Known when looked up again.
    if (marks.has(`${start}:${length}:${KNOWN}`)) return;
    // The full Learning tint takes the place of a new or nearly known word's.
    for (const kind of [1, FAMILIAR]) {
      const old = marks.get(`${start}:${length}:${kind}`);
      if (!old) continue;
      for (const range of old.ranges) {
        highlights[kind].delete(range);
        fresh[kind].delete(range);
      }
      marks.delete(`${start}:${length}:${kind}`);
    }
    const key = `${start}:${length}:0`;
    if (!marks.has(key)) {
      const own = rangesOf(id, start, length);
      for (const range of own) highlights[0].add(range);
      marks.set(key, { kind: 0, start, ranges: own, lookedUp: generation });
    } else {
      marks.get(key).lookedUp = generation;
    }
    shown.set(id, marks);
  }

  function onAppMessage(event) {
    let message;
    try {
      message = JSON.parse(event.data);
    } catch (error) {
      return;
    }
    if (!message || typeof message !== 'object') return;
    if (message.type === 'marks') apply(message);
    else if (message.type === 'marks.reset') reset();
  }

  function listen() {
    const app = window.honmani;
    if (app && !app.__honmaniMarks && app.addEventListener) {
      app.__honmaniMarks = true;
      app.addEventListener('message', onAppMessage);
    }
  }

  listen();
  window.addEventListener('honmani-looked-up', onLookedUp);
  window.addEventListener('honmani:park', (event) => {
    const parked = Boolean(event.detail && event.detail.parked);
    if (parked) {
      settle();
      clearTimeout(timer);
      timer = 0;
    } else if ((queue.size > 0 || pieces.length > 0) && !timer) {
      timer = setTimeout(send, BATCH_DELAY_MS);
    }
  });
  const check = () => {
    listen();
    start();
  };
  // The book content appears some time after the route changes; ttu is a single-page app.
  const pageObserver = new MutationObserver(() => {
    if (!root || !root.isConnected || !isBookPage()) check();
  });
  const watchPage = () => {
    pageObserver.observe(document.documentElement, { childList: true, subtree: true });
    check();
  };
  if (document.documentElement) watchPage();
  else document.addEventListener('DOMContentLoaded', watchPage, { once: true });
  window.addEventListener('popstate', () => setTimeout(check, 0));

})();
