/*
 * The reader's own highlights (colours on passages the reader saved), injected at document start
 * into the ッツ Ebook Reader (ttu) WebView. They are drawn with the CSS Custom Highlight API like
 * the word marks, so ttu's DOM is never changed, and they follow the text through any change of
 * font, size, theme, orientation or custom CSS because they are stored as character positions,
 * counted the way ttu counts them (get-character-count.ts, get-paragraph-nodes.ts; EpubPositions
 * does the same in Kotlin): not inside <rt>, hidden or aria-hidden elements, only Japanese
 * letters, digits and Latin letters, a gaiji picture as one.
 *
 * The book HTML is one `<div id="ttu-<idref>">` per spine document. Paginated mode shows one
 * document at a time (ttu puts its id on `.book-content-container`), continuous mode all of them.
 * The app sends where each begins in the book (`highlights`: sections, total, items), so a
 * position in the book is a document's start plus the count inside it.
 *
 * Page to app: `highlights.request` when a book page is up (the app answers with `highlights`).
 * App to page: `highlights` { sections: [[id, start]...], items: [{ id, start, end, color, note }] }
 * (`note`: true when the reader wrote one; the passage's last character is then marked more strongly:
 * the WebView paints no line in ::highlight()).
 * For the other scripts, `window.honmaniHighlights`: `measure(range)` (the position and text of a
 * selection), `idAt(node, offset)` (the highlight under a point), `count(text)` and
 * `rangeAt(start, end)` (the Range over those book positions if their section is in the page,
 * else which way the page must turn to reach it: `{ range }`, `{ direction: 1 | -1 }` or `{}`).
 *
 * Drawing priority is -2: above the word marks (-4, -5), below the passage being read aloud (-1), the lookup mark
 * and search hits (0). Under the translucent colours lies the page's own (-3): a word mark showing through turned
 * yellow into brown. Under e-ink mode (reader-style.js)
 * the four colours are four solid greys.
 */
(() => {
  'use strict';

  if (window.__honmaniHighlights) return;
  window.__honmaniHighlights = true;
  if (!(window.CSS && CSS.highlights && window.Highlight)) return;

  const COLORS = 4;
  /** What ttu names the sections of an EPUB and of a plain text. */
  const SECTION_SELECTOR = '[id^="ttu-"], [id^="section-"]';
  const NAMES = Array.from({ length: COLORS }, (_, i) => `honmani-hl-${i}`);
  /** Yellow, green, blue, pink. */
  const RGB = ['255, 213, 0', '60, 200, 100', '70, 150, 255', '255, 90, 160'];
  const PRIORITY = -2;
  /** The page's colour under the highlights, over the word marks. */
  const BASE_NAME = 'honmani-hl-base';
  /** The last character of a passage with a note. */
  const NOTE_NAME = 'honmani-hl-note';
  const BOOK_ROOT_SELECTOR = '.book-content';
  const TEXT_MAX = 200;
  const REBUILD_DELAY_MS = 200;
  /** The closing punctuation right after a highlight's last character, which its mark takes along. */
  const CLOSING = /^[。．！？!?…‥」』）］】〕〉》”’]*/u;
  /** The opening quotes and brackets right before a highlight's first character: they belong to it as the closing ones do. */
  const OPENING = /[「『（［【〔〈《“‘]*$/u;
  /** ttu's counted characters (get-character-count.ts), the same flags. */
  const COUNTED = /[0-9A-Z○◯々-〇〻ぁ-ゖゝ-ゞァ-ヺー０-９Ａ-Ｚｦ-ﾝ\p{Radical}\p{Unified_Ideograph}]/iu;
  const { isGaiji } = window.honmaniText;

  const highlights = NAMES.map(() => {
    const highlight = new Highlight();
    highlight.priority = PRIORITY;
    return highlight;
  });

  const base = new Highlight();
  base.priority = PRIORITY - 1;

  const noted = new Highlight();
  noted.priority = PRIORITY;

  /** id -> start, from the app; null until it answers. */
  let bookId = null;
  let sections = null;
  let sectionStarts = [];
  let items = [];
  let root = null;
  let mutations = null;
  let rebuildTimer = 0;
  let styleElement = null;
  let requested = false;
  /** Section root element -> its text index (see indexOf). */
  const indexes = new Map();
  /** The pieces drawn: { id, ranges } (see baseRanges). */
  let drawn = [];

  function count(text) {
    let n = 0;
    for (const char of text) if (COUNTED.test(char)) n++;
    return n;
  }

  function hidden(element) {
    return element.nodeName === 'RT' || element.hasAttribute('hidden') || element.hasAttribute('aria-hidden');
  }

  /**
   * The units ttu counts in a section, in order: { node, from (counted before), size, gaiji }.
   * Text nodes without a counted character are left out.
   */
  function indexOf(section) {
    let index = indexes.get(section);
    if (index) return index;
    const entries = [];
    let total = 0;
    const walker = document.createTreeWalker(section, NodeFilter.SHOW_ELEMENT | NodeFilter.SHOW_TEXT, {
      acceptNode: (node) => {
        if (node.nodeType === Node.TEXT_NODE) return NodeFilter.FILTER_ACCEPT;
        if (hidden(node)) return NodeFilter.FILTER_REJECT;
        return isGaiji(node) ? NodeFilter.FILTER_ACCEPT : NodeFilter.FILTER_SKIP;
      },
    });
    for (let node = walker.nextNode(); node; node = walker.nextNode()) {
      const gaiji = node.nodeType !== Node.TEXT_NODE;
      const size = gaiji ? 1 : count(node.data);
      if (size === 0) continue;
      entries.push({ node, from: total, size, gaiji });
      total += size;
    }
    index = { entries, total };
    indexes.set(section, index);
    return index;
  }

  /** The section root elements in the book now, with where each begins in the book. */
  function sectionRoots() {
    if (!root || !sections) return [];
    const found = [];
    const candidates = root.matches(SECTION_SELECTOR) ? [root] : [];
    for (const element of [...candidates, ...root.querySelectorAll(SECTION_SELECTOR)]) {
      if (sections.has(element.id)) found.push({ element, start: sections.get(element.id) });
    }
    return found;
  }

  /** The section root around `node` and where it begins in the book, or null. */
  function sectionOf(node) {
    if (!sections) return null;
    for (let element = node.nodeType === Node.ELEMENT_NODE ? node : node.parentElement; element; element = element.parentElement) {
      if (element.id && sections.has(element.id)) return { element, start: sections.get(element.id) };
    }
    return null;
  }

  /** Where in `text` (a code unit offset) the counted character number `k` begins. */
  function offsetOfCounted(text, k) {
    let seen = 0;
    let i = 0;
    for (const char of text) {
      if (COUNTED.test(char)) {
        if (seen === k) return i;
        seen++;
      }
      i += char.length;
    }
    return text.length;
  }

  /** The entry holding the counted character number `k` (relative to the section), or null. */
  function entryAt(index, k) {
    const { entries } = index;
    let low = 0;
    let high = entries.length - 1;
    while (low <= high) {
      const middle = (low + high) >> 1;
      const entry = entries[middle];
      if (k < entry.from) high = middle - 1;
      else if (k >= entry.from + entry.size) low = middle + 1;
      else return entry;
    }
    return null;
  }

  /** A Range over the counted characters [from, to) of the section (relative), or null. */
  function rangeOf(index, from, to) {
    const first = entryAt(index, from);
    const last = entryAt(index, to - 1);
    if (!first || !last) return null;
    const range = document.createRange();
    if (first.gaiji) range.setStartBefore(first.node);
    else {
      const text = first.node.data;
      const at = offsetOfCounted(text, from - first.from);
      range.setStart(first.node, at - text.slice(0, at).match(OPENING)[0].length);
    }
    if (last.gaiji) range.setEndAfter(last.node);
    else {
      const text = last.node.data;
      const at = offsetOfCounted(text, to - 1 - last.from);
      const end = at + (text.codePointAt(at) > 0xffff ? 2 : 1);
      // ttu doesn't count punctuation: a sentence's mark would stop short of its 。 or 」.
      range.setEnd(last.node, end + text.slice(end).match(CLOSING)[0].length);
    }
    return range;
  }

  /**
   * The parts of `range` that are base text: one Range per run of text without a reading (<rt>, <rp>)
   * inside, so a highlight never colours furigana. The range itself if it holds none.
   */
  function baseRanges(range) {
    const root = range.commonAncestorContainer;
    if (root.nodeType === Node.TEXT_NODE || !root.querySelector('rt, rp')) return [range];
    const isReading = (node) => node.nodeName === 'RT' || node.nodeName === 'RP';
    const isBase = (node) => node.nodeType === Node.TEXT_NODE && !node.parentElement.closest('rt, rp');
    const walker = document.createTreeWalker(root, NodeFilter.SHOW_ELEMENT | NodeFilter.SHOW_TEXT, {
      acceptNode: (node) => {
        if (node.nodeType === Node.TEXT_NODE) return isBase(node) ? NodeFilter.FILTER_ACCEPT : NodeFilter.FILTER_REJECT;
        return isReading(node) || isGaiji(node) ? NodeFilter.FILTER_ACCEPT : NodeFilter.FILTER_SKIP;
      },
    });
    const ranges = [];
    let run = [];
    const close = () => {
      if (run.length > 0) {
        const piece = document.createRange();
        const first = run[0];
        const last = run[run.length - 1];
        if (first.nodeType === Node.TEXT_NODE) piece.setStart(first, first === range.startContainer ? range.startOffset : 0);
        else piece.setStartBefore(first);
        if (last.nodeType === Node.TEXT_NODE) piece.setEnd(last, last === range.endContainer ? range.endOffset : last.data.length);
        else piece.setEndAfter(last);
        ranges.push(piece);
      }
      run = [];
    };
    let node = null;
    if (range.startContainer.nodeType === Node.TEXT_NODE) {
      walker.currentNode = range.startContainer;
      node = isBase(range.startContainer) ? range.startContainer : walker.nextNode();
    } else {
      node = walker.nextNode();
    }
    for (; node; node = walker.nextNode()) {
      if (!range.intersectsNode(node)) {
        if (range.comparePoint(node, 0) > 0) break;
        continue;
      }
      if (isReading(node)) close();
      else if (node.nodeType !== Node.TEXT_NODE || (node === range.endContainer ? range.endOffset : node.data.length) > (node === range.startContainer ? range.startOffset : 0)) run.push(node);
    }
    close();
    return ranges.length > 0 ? ranges : [range];
  }

  /** The page's background as [red, green, blue], or null. */
  function pageColor() {
    for (const element of [document.body, document.documentElement]) {
      if (!element) continue;
      const parts = getComputedStyle(element).backgroundColor.replace(/^rgba?\(|\)$/g, '').split(',').map(Number);
      if (parts.length < 3 || parts.slice(0, 3).some((part) => !Number.isFinite(part))) continue;
      if (parts.length > 3 && parts[3] === 0) continue;
      return parts.slice(0, 3);
    }
    return null;
  }

  /** The colours' tints: more on a dark page, where faint ones vanish at low brightness (AMOLED). */
  function writeStyle() {
    let style = styleElement;
    if (!style || !style.isConnected) {
      const parent = document.head || document.documentElement;
      if (!parent) return;
      style = document.createElement('style');
      style.id = 'honmani-highlights-style';
      styleElement = style;
      parent.appendChild(style);
    }
    const page = pageColor();
    const dark = page !== null && 0.299 * page[0] + 0.587 * page[1] + 0.114 * page[2] < 128;
    const alpha = dark ? 0.36 : 0.28;
    const under = page === null ? '' : `::highlight(${BASE_NAME}) { background-color: rgb(${page.join(', ')}); }\n`;
    const css = under + NAMES.map((name, i) => `::highlight(${name}) { background-color: rgba(${RGB[i]}, ${alpha}); }`).join('\n')
      + `\n::highlight(${NOTE_NAME}) { background-color: ${dark ? 'rgba(255, 255, 255, 0.24)' : 'rgba(0, 0, 0, 0.18)'}; }`;
    if (style.textContent !== css) style.textContent = css;
  }

  /**
   * The Range over the book positions [start, end) when the section that holds `start` is in the
   * page ({ range }); else { direction } (1: the section is after those in the page, -1: before);
   * {} when the book's sections are unknown or the text is not there.
   */
  function rangeAt(start, end) {
    const roots = sectionRoots();
    if (roots.length === 0 || !Number.isFinite(start) || !Number.isFinite(end) || end <= start) return {};
    let missed = false;
    for (const { element, start: from } of roots) {
      const next = sectionStarts.find((other) => other > from);
      if (start < from || (next !== undefined && start >= next)) continue;
      const index = indexOf(element);
      const last = Math.min(end - from, index.total);
      // A section without counted text (a cover) can share its start with the next one: look on.
      if (start - from >= index.total || last <= start - from) {
        missed = true;
        continue;
      }
      const range = rangeOf(index, start - from, last);
      return range ? { range } : {};
    }
    if (missed) return {};
    return { direction: start >= Math.max(...roots.map((r) => r.start)) ? 1 : -1 };
  }

  /** Draws the items that lie in the sections now in the page. */
  function rebuild() {
    for (const highlight of [...highlights, base, noted]) highlight.clear();
    drawn = [];
    if (!root || !sections || items.length === 0) return;
    const roots = sectionRoots();
    for (const { element, start } of roots) {
      const next = sectionStarts.find((other) => other > start);
      const end = next === undefined ? Infinity : next;
      let index = null;
      for (const item of items) {
        if (item.end <= start || item.start >= end) continue;
        index = index || indexOf(element);
        const from = Math.max(item.start, start) - start;
        const to = Math.min(item.end, end) - start;
        if (to <= from) continue;
        const range = rangeOf(index, from, Math.min(to, index.total));
        if (!range) continue;
        const ranges = baseRanges(range);
        const highlight = highlights[Math.min(COLORS - 1, Math.max(0, item.color))];
        for (const piece of ranges) {
          highlight.add(piece);
          base.add(piece);
        }
        if (item.note && item.end <= end) {
          const last = rangeOf(index, to - 1, to);
          if (last) for (const piece of baseRanges(last)) noted.add(piece);
        }
        drawn.push({ id: item.id, ranges });
      }
    }
  }

  function apply(message) {
    if (!Array.isArray(message.sections) || !Array.isArray(message.items)) return;
    sections = new Map(message.sections.filter((s) => Array.isArray(s) && typeof s[0] === 'string' && Number.isFinite(s[1])));
    sectionStarts = [...sections.values()].sort((a, b) => a - b);
    items = message.items.filter(
      (item) => item && Number.isFinite(item.start) && Number.isFinite(item.end) && item.end > item.start,
    );
    writeStyle();
    indexes.clear();
    rebuild();
  }

  /** The counted characters of the book before the point (node, offset), or null outside a section. */
  function before(node, offset) {
    const section = sectionOf(node);
    if (!section) return null;
    const index = indexOf(section.element);
    const { entries } = index;
    if (node.nodeType === Node.TEXT_NODE) {
      // Every lookup measures where it starts: no search through a chapter's thousands of entries.
      if (!index.byNode) index.byNode = new Map(entries.map((entry) => [entry.node, entry]));
      const entry = index.byNode.get(node);
      if (entry) return section.start + entry.from + count(node.data.slice(0, offset));
    }
    // The first unit at or after the point.
    const point = document.createRange();
    point.setStart(node, offset);
    point.collapse(true);
    let low = 0;
    let high = entries.length;
    while (low < high) {
      const middle = (low + high) >> 1;
      if (point.comparePoint(entries[middle].node, 0) >= 0) high = middle;
      else low = middle + 1;
    }
    return section.start + (low < entries.length ? entries[low].from : index.total);
  }

  /** Whether the walk in textOf takes text node `node`: no element between it and `top` is left out. */
  function readable(node, top) {
    for (let element = node.parentElement; element && element !== top; element = element.parentElement) {
      if (hidden(element) || element.nodeName === 'RP') return false;
    }
    return true;
  }

  /** The text of the units inside the range, without furigana, for the list. */
  function textOf(range) {
    const section = sectionOf(range.commonAncestorContainer);
    let text = '';
    const take = (node, from, to) => {
      text += node.nodeType === Node.TEXT_NODE ? node.data.slice(from, to) : '￼';
    };
    const roots = section ? [section.element] : [range.commonAncestorContainer];
    const walker = document.createTreeWalker(roots[0], NodeFilter.SHOW_ELEMENT | NodeFilter.SHOW_TEXT, {
      acceptNode: (node) => {
        if (node.nodeType === Node.TEXT_NODE) return NodeFilter.FILTER_ACCEPT;
        // ttu counts <rp> (indexOf keeps it), but its brackets are no part of the words.
        if (hidden(node) || node.nodeName === 'RP') return NodeFilter.FILTER_REJECT;
        return isGaiji(node) ? NodeFilter.FILTER_ACCEPT : NodeFilter.FILTER_SKIP;
      },
    });
    // From the range's first text node when the walk would take it, rather than from the start of
    // the section: every lookup measures its place. Nothing before that node is in the range.
    let node = walker.nextNode();
    const first = range.startContainer;
    if (first.nodeType === Node.TEXT_NODE && first !== roots[0] && roots[0].contains(first) && readable(first, roots[0])) {
      walker.currentNode = first;
      node = first;
    }
    for (; node && text.length < TEXT_MAX; node = walker.nextNode()) {
      if (!range.intersectsNode(node)) {
        if (range.comparePoint(node, 0) > 0) break;
        continue;
      }
      const from = node === range.startContainer ? range.startOffset : 0;
      const to = node === range.endContainer ? range.endOffset : Infinity;
      take(node, from, to);
    }
    return text.replace(/\s+/g, ' ').trim().slice(0, TEXT_MAX);
  }

  /**
   * The position of a selection: { start, end, text } in the book's characters, or null when it
   * is outside the book or holds no counted character.
   */
  function measure(range) {
    if (!sections || !range) return null;
    const start = before(range.startContainer, range.startOffset);
    const end = before(range.endContainer, range.endOffset);
    if (start === null || end === null || end <= start) return null;
    return { start, end, text: textOf(range) };
  }

  /** The id of the highlight that covers the point, or null (the last drawn wins where they overlap). */
  function idAt(node, offset) {
    for (let i = drawn.length - 1; i >= 0; i--) {
      const { id, ranges } = drawn[i];
      try {
        if (ranges.some((range) => range.isPointInRange(node, offset))) return id;
      } catch (error) {
        // The point is in another document or a removed node.
      }
    }
    return null;
  }

  function isBookPage() {
    return window.honmaniText.bookId() !== null;
  }

  function scheduleRebuild() {
    clearTimeout(rebuildTimer);
    rebuildTimer = setTimeout(() => {
      indexes.clear();
      rebuild();
    }, REBUILD_DELAY_MS);
  }

  function start() {
    const id = window.honmaniText.bookId();
    const content = document.querySelector(BOOK_ROOT_SELECTOR);
    if (id === null || !content) {
      if (id === null && (root || sections)) stop(true);
      return;
    }
    if (content === root && id === bookId) return;
    stop(id !== bookId);
    bookId = id;
    root = content;
    for (let i = 0; i < COLORS; i++) CSS.highlights.set(NAMES[i], highlights[i]);
    CSS.highlights.set(BASE_NAME, base);
    CSS.highlights.set(NOTE_NAME, noted);
    writeStyle();
    mutations = new MutationObserver(scheduleRebuild);
    mutations.observe(root, { childList: true, subtree: true });
    request();
    if (sections) rebuild();
  }

  function stop(clearBook = false) {
    if (mutations) mutations.disconnect();
    mutations = null;
    root = null;
    clearTimeout(rebuildTimer);
    indexes.clear();
    for (const highlight of [...highlights, base, noted]) highlight.clear();
    drawn = [];
    requested = false;
    if (clearBook) {
      bookId = null;
      sections = null;
      sectionStarts = [];
      items = [];
    }
  }

  function request() {
    const app = window.honmani;
    if (requested || !app || typeof app.postMessage !== 'function') return;
    requested = true;
    app.postMessage(JSON.stringify({ type: 'highlights.request', bookId: window.honmaniText.bookId() }));
  }

  function onAppMessage(event) {
    let message;
    try {
      message = JSON.parse(event.data);
    } catch (error) {
      return;
    }
    // A reply for another book (the app may still be answering the one opened before) is not ours.
    if (message && message.type === 'highlights' && message.bookId === window.honmaniText.bookId()) apply(message);
  }

  function listen() {
    const app = window.honmani;
    if (app && !app.__honmaniHighlights && app.addEventListener) {
      app.__honmaniHighlights = true;
      app.addEventListener('message', onAppMessage);
    }
  }

  window.honmaniHighlights = { measure, idAt, count, rangeAt, ready: () => sections !== null };

  listen();
  const check = () => {
    listen();
    start();
  };
  const pageObserver = new MutationObserver(() => {
    if (!root || !root.isConnected || !isBookPage() || window.honmaniText.bookId() !== bookId) check();
  });
  const watchPage = () => {
    pageObserver.observe(document.documentElement, { childList: true, subtree: true });
    // A theme change rewrites the page's colours without changing its elements.
    new MutationObserver(writeStyle).observe(document.documentElement, { attributes: true, attributeFilter: ['class', 'style'] });
    if (document.body) new MutationObserver(writeStyle).observe(document.body, { attributes: true, attributeFilter: ['class', 'style'] });
    check();
  };
  if (document.documentElement) watchPage();
  else document.addEventListener('DOMContentLoaded', watchPage, { once: true });
  window.addEventListener('popstate', () => setTimeout(check, 0));
})();
