/*
 * Helpers the other Honmani scripts share, injected at document start into the ッツ Ebook Reader
 * (ttu) WebView. It only defines `window.honmaniText`, and does nothing else.
 *
 * Load order: this script must come first in DOCUMENT_START_SCRIPTS (ReaderWebView.kt) and in
 * every Playwright setup that injects the other scripts (web-tests registers it in a
 * beforeEach); the others read the object when they start.
 *
 * Only code that is identical in every script that used it lives here. Where copies differ they
 * stay in their scripts: keep-position.js and viewport-log.js skip only rt and rp (not script
 * and style); book-shown.js and book-end.js let a text node without a parent through; word-marks.js
 * caches isBlock per element, while the tap bridge must see a style change at once.
 */
(() => {
  'use strict';

  if (window.honmaniText) return;

  /** Book text that is not read: furigana and anything that is not text. */
  const SKIPPED_SELECTOR = 'rt, rp, script, style';

  /** Whether `node` (a text node) is in furigana, a script or a style, or has no parent. */
  function isSkipped(node) {
    const parent = node.parentElement;
    return !parent || parent.closest(SKIPPED_SELECTOR) !== null;
  }

  /**
   * Whether `element` is an inline picture of a character the font lacks (ttu's gaiji: an <img>
   * with a class containing "gaiji"). The scripts read it as one U+FFFC in the book's text, so no
   * word runs across it.
   */
  function isGaiji(element) {
    return (
      element.tagName === 'IMG' &&
      Array.from(element.classList).some((name) => name.includes('gaiji')) &&
      element.closest(SKIPPED_SELECTOR) === null
    );
  }

  /**
   * A text node's text as the browser shows it: a line break, tab or carriage return in the book's
   * source is a space (the same length, so offsets stay valid), unless the text keeps its
   * whitespace (white-space: pre, pre-wrap, pre-line, break-spaces).
   */
  function textData(node) {
    const data = node.data;
    if (!/[\t\n\r]/.test(data)) return data;
    const parent = node.parentElement;
    if (parent && getComputedStyle(parent).whiteSpace.startsWith('pre')) return data;
    return data.replace(/[\t\n\r]/g, ' ');
  }

  /** Whether the element starts a new line: anything that is not inline, ruby or display: contents. */
  function isBlock(element) {
    const display = getComputedStyle(element).display;
    return !display.startsWith('inline') && !display.startsWith('ruby') && display !== 'contents';
  }

  /**
   * The nearest block around `node`, or `root`. `test` decides what a block is; word-marks.js
   * passes a cached isBlock.
   */
  function blockAncestor(node, root, test = isBlock) {
    for (let element = node.parentElement; element && element !== root; element = element.parentElement) {
      if (test(element)) return element;
    }
    return root;
  }

  /** ttu's book id from the address (/b?id=7), or null outside a book. */
  function bookId() {
    if (!location.pathname.startsWith('/b')) return null;
    const id = Number(new URLSearchParams(location.search).get('id'));
    return Number.isInteger(id) && id > 0 ? id : null;
  }

  /** ttu keeps the progress as a number or a string such as "12.3%". */
  function toFraction(progress) {
    const value = typeof progress === 'string' ? parseFloat(progress) / (progress.includes('%') ? 100 : 1) : progress;
    return typeof value === 'number' && isFinite(value) ? Math.min(1, Math.max(0, value)) : null;
  }

  /** Whether a client rect is at least partly in the viewport and has a size. */
  function onScreen(rect) {
    return rect.width > 0 && rect.height > 0 && rect.right > 0 && rect.left < innerWidth &&
      rect.bottom > 0 && rect.top < innerHeight;
  }

  /** Whether a client rect has a width and is at least partly in the viewport (height may be 0). */
  function rectVisible(rect) {
    return rect.width > 0 && rect.right > 0 && rect.left < innerWidth && rect.bottom > 0 && rect.top < innerHeight;
  }

  function textWalker(root, skipped) {
    return document.createTreeWalker(root, NodeFilter.SHOW_TEXT, {
      acceptNode: (node) =>
        node.parentElement && node.parentElement.closest(skipped) ? NodeFilter.FILTER_REJECT : NodeFilter.FILTER_ACCEPT,
    });
  }

  function charVisible(range, node, offset) {
    range.setStart(node, offset);
    range.setEnd(node, offset + 1);
    return Array.from(range.getClientRects()).some(rectVisible);
  }

  /** The reference: walks every text node from the start of `root` until one has a character on screen. */
  function firstCharWalk(root, skipped) {
    const walker = textWalker(root, skipped);
    const range = document.createRange();
    for (let node = walker.nextNode(); node; node = walker.nextNode()) {
      range.selectNodeContents(node);
      if (!Array.from(range.getClientRects()).some(rectVisible)) continue;
      for (let offset = 0; offset < node.data.length; offset++) {
        if (!node.data[offset].trim()) continue;
        if (charVisible(range, node, offset)) return { node, offset };
      }
    }
    return null;
  }

  /** How far the fast path looks around before it gives up and lets the full walk decide. */
  const FAST_STEPS = 200;

  /**
   * The same answer as firstCharWalk for a book laid out in one flow (continuous mode: text
   * nodes follow each other down the page, or from right to left in vertical text), without
   * walking from the start of the book: the browser names the text at the screen's start edge,
   * and from there the walk steps back over the text nodes still on screen. Returns undefined
   * when it cannot tell; the caller then walks.
   */
  function firstCharNearStart(root, skipped) {
    if (typeof document.caretRangeFromPoint !== 'function') return undefined;
    const vertical = getComputedStyle(root).writingMode.startsWith('vertical');
    // ttu lays a strip of its own over the first pixels of the page (it opens the reader bar), so
    // the probe goes deeper until it meets the book; the walk back below makes up the distance.
    let hit = null;
    for (const distance of [1, 12, 32, 64, 128]) {
      const found = vertical
        ? document.caretRangeFromPoint(innerWidth - distance, innerHeight / 2)
        : document.caretRangeFromPoint(innerWidth / 2, distance);
      if (found && root.contains(found.startContainer)) {
        hit = found;
        break;
      }
    }
    if (!hit) return undefined;
    const beforeStart = (rect) => (vertical ? rect.left >= innerWidth : rect.bottom <= 0);
    return walkFromHit(root, skipped, hit, beforeStart);
  }

  /** Which side of the screen a rect lies wholly beyond ('left', 'right', 'top', 'bottom'), or null. */
  function sideOf(rect) {
    if (rect.right <= 0) return 'left';
    if (rect.left >= innerWidth) return 'right';
    if (rect.bottom <= 0) return 'top';
    if (rect.top >= innerHeight) return 'bottom';
    return null;
  }

  /**
   * The same answer as firstCharWalk in either reading mode, also paginated (where ttu shows one
   * page of the chapter's columns), without walking from the start of the chapter: the text before
   * the screen lies on one side of it (the pages before this one, or the text scrolled past),
   * which the first text with a box shows. The browser names text in the middle of the screen,
   * and from there the walk steps back over the text nodes still on screen until one lies wholly
   * on that side. Returns undefined when it cannot tell; the caller then walks.
   */
  function firstCharInPage(root, skipped) {
    if (typeof document.caretRangeFromPoint !== 'function') return undefined;
    const walker = textWalker(root, skipped);
    const range = document.createRange();
    let first = null;
    let steps = 0;
    for (let node = walker.nextNode(); node && !first; node = walker.nextNode()) {
      if (++steps > FAST_STEPS) return undefined;
      range.selectNodeContents(node);
      const rects = Array.from(range.getClientRects()).filter((rect) => rect.width > 0);
      if (rects.length > 0) first = rects;
    }
    // The book's first text on screen (its first page): the walk from the start is as short.
    if (!first || first.some(rectVisible)) return undefined;
    const side = sideOf(first[0]);
    if (side === null || first.some((rect) => sideOf(rect) !== side)) return undefined;

    let hit = null;
    for (const [x, y] of [[0.5, 0.5], [0.5, 0.25], [0.5, 0.75], [0.25, 0.5], [0.75, 0.5]]) {
      const found = document.caretRangeFromPoint(innerWidth * x, innerHeight * y);
      if (found && root.contains(found.startContainer)) {
        hit = found;
        break;
      }
    }
    if (!hit) return undefined;
    return walkFromHit(root, skipped, hit, (rect) => sideOf(rect) === side);
  }

  /**
   * From the text the browser named at a point on screen (`hit`, a caret range), the first
   * character on screen: forward to a node with something on screen, back over the nodes on
   * screen until one lies wholly before the screen (`beforeStart`, for each of its boxes), then
   * forward to its first character on screen, as the full walk does. Undefined when it cannot tell.
   */
  function walkFromHit(root, skipped, hit, beforeStart) {
    const walker = textWalker(root, skipped);
    const range = document.createRange();
    /** 'on' (a character is on screen), 'before' (all of it lies before the start edge) or 'other'. */
    const where = (node) => {
      range.selectNodeContents(node);
      const rects = Array.from(range.getClientRects()).filter((rect) => rect.width > 0);
      if (rects.some(rectVisible)) return 'on';
      return rects.length > 0 && rects.every(beforeStart) ? 'before' : 'other';
    };

    // The text node the browser named, or the first one after the position it named.
    let node = hit.startContainer;
    if (node.nodeType === Node.TEXT_NODE && !(node.parentElement && node.parentElement.closest(skipped))) {
      walker.currentNode = node;
    } else {
      walker.currentNode = node.childNodes[hit.startOffset] || node;
      node = walker.nextNode();
    }
    // Forward to a node with something on screen.
    let steps = 0;
    while (node && where(node) !== 'on') {
      if (++steps > FAST_STEPS) return undefined;
      node = walker.nextNode();
    }
    if (!node) return undefined;

    // Back over the nodes on screen to the earliest one. A node that lies wholly before the start
    // edge ends the search; nodes with no box (blank text between blocks) are stepped over.
    let earliest = node;
    steps = 0;
    walker.currentNode = node;
    for (let previous = walker.previousNode(); previous; previous = walker.previousNode()) {
      const place = where(previous);
      if (place === 'before') break;
      if (place === 'on') {
        earliest = previous;
        steps = 0;
      } else if (++steps > FAST_STEPS) {
        return undefined;
      }
    }

    // Forward from there, as the full walk does.
    walker.currentNode = earliest;
    steps = 0;
    for (let current = earliest; current; current = walker.nextNode()) {
      if (++steps > FAST_STEPS) return undefined;
      if (where(current) !== 'on') continue;
      for (let offset = 0; offset < current.data.length; offset++) {
        if (!current.data[offset].trim()) continue;
        if (charVisible(range, current, offset)) return { node: current, offset };
      }
    }
    return undefined;
  }

  /**
   * The first character of text on screen in `root` ({ node, offset }; blank characters and text
   * inside `skipped` are not counted), or null. With `fast` (continuous mode only; paginated
   * columns are not one flow) the walk starts at the screen's start edge, else in the middle of
   * the screen (firstCharInPage); either way not at the start of the book or chapter, unless
   * that cannot tell.
   */
  function firstCharOnScreen(root, skipped, fast = false) {
    const found = fast ? firstCharNearStart(root, skipped) : firstCharInPage(root, skipped);
    if (found) return found;
    return firstCharWalk(root, skipped);
  }

  /** `Sentences.DEFAULT_ENDS` in the app is the same; `window.honmaniSentenceEnds` is the reader's choice. */
  const DEFAULT_SENTENCE_ENDS = '。！？!?…';
  const CLOSING_QUOTES = '」』）〉》】"\'';

  function isSentenceEnd(character) {
    return character === '\n' || (window.honmaniSentenceEnds || DEFAULT_SENTENCE_ENDS).includes(character);
  }

  /** Where the sentence holding `position` starts and ends in `text`, closing quotes included. */
  function sentenceBounds(text, position) {
    let start = position;
    while (start > 0 && !isSentenceEnd(text[start - 1])) start--;
    // The previous sentence's closing quotes belong to it (as in sentenceSpans), not to this one.
    if (start > 0) while (start < position && CLOSING_QUOTES.includes(text[start])) start++;
    let end = position;
    while (end < text.length && !isSentenceEnd(text[end])) end++;
    while (end < text.length && isSentenceEnd(text[end])) end++;
    while (end < text.length && CLOSING_QUOTES.includes(text[end])) end++;
    return { start, end };
  }

  /** All of `text` as consecutive sentences, [{ start, end }], cut where `sentenceBounds` ends each. */
  function sentenceSpans(text) {
    const spans = [];
    for (let start = 0; start < text.length; ) {
      const { end } = sentenceBounds(text, start);
      spans.push({ start, end });
      start = end;
    }
    return spans;
  }

  window.honmaniText = {
    SKIPPED_SELECTOR, isSkipped, isGaiji, textData, isBlock, blockAncestor, bookId, toFraction, onScreen, firstCharOnScreen,
    DEFAULT_SENTENCE_ENDS, CLOSING_QUOTES, isSentenceEnd, sentenceBounds, sentenceSpans,
    // Exposed so tests can compare the fast path with the walk.
    firstCharWalk, firstCharNearStart, firstCharInPage,
  };
})();
