/*
 * Honmani keeps the reading position when the reader is resized (e.g. the phone is rotated),
 * injected at document start into the ッツ Ebook Reader WebView.
 *
 * ttu restores its position after a resize by paragraph, so with paragraphs longer than a screen
 * the text the user was reading can end up pages away. This script remembers the first character
 * on screen whenever the user has moved on, and once ttu has finished its own restore after a
 * resize, brings that character back: in paginated mode by turning pages with ttu's keyboard
 * shortcuts (which keeps ttu's bookmark and statistics consistent), in continuous mode by
 * scrolling it to the start of the screen.
 *
 * While a passage is followed (read aloud, audiobook; sentence-follow.js) the passage decides where
 * the page is, not the place the reader was at before: a resize brings the passage back instead,
 * and these page turns count as our own scrolling, so they never look like the reader's. When the
 * following ends, the start of the last passage becomes the place to keep.
 *
 * While a word is looked up, that word is the place to keep: the desktop's lookup panel makes the
 * page narrower, and the word would move to the next page. Closing the lookup goes back to where
 * the page was, unless the reader has moved on meanwhile.
 */
(() => {
  'use strict';

  if (window.__honmaniKeepPosition) return;
  window.__honmaniKeepPosition = true;

  const BOOK_ROOT_SELECTOR = '.book-content';
  const SKIPPED_SELECTOR = 'rt, rp';
  /** ttu's own event, dispatched on document when the reading position changes. */
  const PAGE_CHANGE = 'ttsu:page.change';
  /** Quiet time after the last resize event; by then ttu has laid out the book again. */
  const SETTLE_MS = 700;
  /** Quick restore right after ttu finishes its own resize scroll (pageChange), avoiding a visible jump. */
  const QUICK_RESTORE_MS = 40;
  const REMEMBER_MS = 300;
  const MAX_TURNS = 50;

  /** The first character on screen when the user last moved on: { node, offset }. */
  let anchor = null;
  /** The word being looked up (the anchor meanwhile), and the anchor to go back to after it. */
  let lookedUp = null;
  let beforeLookup = null;
  let resizing = false;
  let restoring = false;
  let rememberTimer = 0;
  let settleTimer = 0;
  let quickTimer = 0;
  /** Counts restores and resizes: a restore still turning pages stops on the next resize (another rotation). */
  let restoreToken = 0;

  function isPaginated() {
    try {
      return (localStorage.getItem('viewMode') || 'paginated') === 'paginated';
    } catch (error) {
      return true;
    }
  }

  function onScreen(rect) {
    return rect.width > 0 && rect.right > 0 && rect.left < innerWidth && rect.bottom > 0 && rect.top < innerHeight;
  }

  function rangeOnScreen(range) {
    return Array.from(range.getClientRects()).some(onScreen);
  }

  function charOnScreen(position) {
    if (!position.node.isConnected || position.offset >= position.node.data.length) return false;
    const range = document.createRange();
    range.setStart(position.node, position.offset);
    range.setEnd(position.node, position.offset + 1);
    return rangeOnScreen(range);
  }

  /**
   * The first character of book text on screen (furigana skipped), or null. In continuous mode
   * the search starts at the screen's start edge, not at the book's first character.
   */
  function firstCharOnScreen() {
    const root = document.querySelector(BOOK_ROOT_SELECTOR);
    if (!root) return null;
    return window.honmaniText.firstCharOnScreen(root, SKIPPED_SELECTOR, !isPaginated());
  }

  /** Negative if `a` comes before `b` in the book, 0 if equal, positive after. */
  function compare(a, b) {
    const range = document.createRange();
    range.setStart(b.node, b.offset);
    return range.comparePoint(a.node, a.offset);
  }

  const nextFrame = () => new Promise((resolve) => requestAnimationFrame(() => resolve()));

  /** Called when the user may have moved on: turned a page, scrolled, tapped. */
  function rememberLater() {
    clearTimeout(rememberTimer);
    if (window.__honmaniParked) return;
    rememberTimer = setTimeout(() => {
      if (resizing || restoring || window.__honmaniParked) return;
      // Keep the anchor while it is on screen, so that a tap or a restore never moves it back.
      if (anchor && charOnScreen(anchor)) return;
      anchor = firstCharOnScreen();
    }, REMEMBER_MS);
  }

  /** The element that scrolls the book in continuous mode, preferring the reading axis. */
  function scrollerOf(element, vertical) {
    let fallback = null;
    for (let current = element; current; current = current.parentElement) {
      const style = getComputedStyle(current);
      const scrollsY = /auto|scroll/.test(style.overflowY) && current.scrollHeight > current.clientHeight;
      const scrollsX = /auto|scroll/.test(style.overflowX) && current.scrollWidth > current.clientWidth;
      if (vertical ? scrollsX : scrollsY) return current;
      if (!fallback && (scrollsX || scrollsY)) fallback = current;
    }
    return fallback || document.scrollingElement || document.documentElement;
  }

  /** Continuous mode: scrolls so that the anchor starts the screen (top, or right in vertical text). */
  function scrollToAnchor() {
    if (!anchor || !anchor.node.isConnected || anchor.offset >= anchor.node.data.length) return;
    const root = document.querySelector(BOOK_ROOT_SELECTOR);
    if (!root) return;
    const range = document.createRange();
    range.setStart(anchor.node, anchor.offset);
    range.setEnd(anchor.node, anchor.offset + 1);
    const rect = Array.from(range.getClientRects()).find((r) => r.width > 0 && r.height > 0);
    if (!rect) return;
    const vertical = getComputedStyle(root).writingMode.startsWith('vertical');
    const scroller = scrollerOf(root, vertical);
    if (!scroller) return;
    const docScroller = document.scrollingElement || document.documentElement;
    if (vertical) {
      const viewRight = scroller === docScroller ? innerWidth : scroller.getBoundingClientRect().right;
      scroller.scrollBy({ left: rect.right - viewRight, behavior: 'instant' });
    } else {
      const viewTop = scroller === docScroller ? 0 : scroller.getBoundingClientRect().top;
      scroller.scrollBy({ top: rect.top - viewTop, behavior: 'instant' });
    }
  }

  async function restore() {
    const follow = window.honmaniFollow;
    if (follow && follow.following()) {
      await follow.keepMarkOnScreen();
      anchor = firstCharOnScreen();
      return;
    }
    if (follow) await follow.auto(bringAnchorBack);
    else await bringAnchorBack();
  }

  async function bringAnchorBack() {
    const token = ++restoreToken;
    if (!anchor || !anchor.node.isConnected || charOnScreen(anchor)) return;
    restoring = true;
    try {
      if (!isPaginated()) {
        scrollToAnchor();
        await nextFrame();
        return;
      }
      let lastDirection = 0;
      let reversals = 0;
      for (let turn = 0; turn < MAX_TURNS && !charOnScreen(anchor); turn++) {
        if (token !== restoreToken) return;
        const first = firstCharOnScreen();
        if (!first) return;
        const direction = compare(first, anchor) < 0 ? 1 : -1;
        if (lastDirection && direction !== lastDirection && ++reversals > 1) return;
        lastDirection = direction;

        // ttu's paginated reader turns pages on ArrowDown / ArrowUp in both writing modes.
        const code = direction > 0 ? 'ArrowDown' : 'ArrowUp';
        window.dispatchEvent(new KeyboardEvent('keydown', { code, key: code, bubbles: true }));
        await nextFrame();
        await nextFrame();

        const now = firstCharOnScreen();
        if (!now || (now.node === first.node && now.offset === first.offset)) return;
      }
    } finally {
      if (token === restoreToken) restoring = false;
    }
  }

  /** First connected text character covered by `range`, or null. */
  function firstTextPoint(range) {
    if (!range) return null;
    const node = range.startContainer;
    if (node && node.nodeType === 3 && node.isConnected && range.startOffset < node.data.length) {
      return { node, offset: range.startOffset };
    }
    const container = range.commonAncestorContainer;
    const root = container && container.nodeType === 1 ? container : container && container.parentElement;
    if (!root || !root.isConnected) return null;
    const walker = document.createTreeWalker(root, NodeFilter.SHOW_TEXT, {
      acceptNode: (n) => (n.parentElement && n.parentElement.closest(SKIPPED_SELECTOR) ? NodeFilter.FILTER_REJECT : NodeFilter.FILTER_ACCEPT),
    });
    for (let current = walker.nextNode(); current; current = walker.nextNode()) {
      if (current.data.length > 0 && range.intersectsNode(current)) {
        const offset = current === node ? Math.min(range.startOffset, current.data.length - 1) : 0;
        return { node: current, offset };
      }
    }
    return null;
  }

  /**
   * Scrolled text wraps anew when the page is resized while the scroll position stays: thousands of characters off in a
   * long chapter, until ttu is done. The observer runs after each new layout and before it is painted, so the place is
   * back before the wrong one is ever seen (and read aloud, whose bar resized the page, starts where the reader is).
   */
  let wrapping = null;
  const keepWhileWrapping = () => {
    if (resizing && !isPaginated()) restore();
  };
  function watchWrapping() {
    const root = document.querySelector(BOOK_ROOT_SELECTOR);
    if (!root || !window.ResizeObserver) return;
    if (!wrapping) wrapping = new ResizeObserver(keepWhileWrapping);
    wrapping.disconnect();
    wrapping.observe(root);
  }

  function onResize() {
    if (window.__honmaniParked || !document.querySelector(BOOK_ROOT_SELECTOR)) return;
    // Capture the visible page only when we have no valid anchor yet (e.g. opened a book without turning a page).
    // Never overwrite a connected anchor here: by the time resize fires the browser has already reflowed.
    if (!resizing && !restoring && (!anchor || !anchor.node.isConnected)) {
      const current = firstCharOnScreen();
      if (current) anchor = current;
    }
    resizing = true;
    // A restore still turning pages for the last layout stops: the next one starts once this settles.
    restoreToken++;
    restoring = false;
    clearTimeout(rememberTimer);
    clearTimeout(settleTimer);
    clearTimeout(quickTimer);
    settleTimer = setTimeout(() => {
      resizing = false;
      restore();
    }, SETTLE_MS);
    if (!isPaginated()) watchWrapping();
  }

  function scheduleQuickRestore() {
    clearTimeout(quickTimer);
    quickTimer = setTimeout(() => {
      if (!resizing) return;
      restore();
    }, QUICK_RESTORE_MS);
  }

  // Read aloud or the audiobook stopped while the view went with it: the passage last followed is
  // the reader's place. The first character of the page is not: Stop takes the bar away, the book
  // gets taller, and the page holding that character can end before the passage.
  document.addEventListener('honmani:follow.end', (event) => {
    clearTimeout(rememberTimer);
    const point = firstTextPoint(event.detail);
    if (point) {
      anchor = point;
      // If the bar resize already started before readAloud.stop arrived, restore against this anchor now.
      if (resizing) scheduleQuickRestore();
      else if (anchor && !charOnScreen(anchor)) restore();
    } else if (!resizing && !restoring) {
      const current = firstCharOnScreen();
      if (current) anchor = current;
    }
  });
  document.addEventListener('honmani:lookup', (event) => {
    const follow = window.honmaniFollow;
    if (!event.detail || (follow && follow.following())) return;
    // Another word in the same panel: the way back stays the same.
    if (!lookedUp || anchor !== lookedUp) beforeLookup = anchor && charOnScreen(anchor) ? anchor : firstCharOnScreen();
    lookedUp = event.detail;
    anchor = lookedUp;
  });
  document.addEventListener('honmani:lookup.end', () => {
    if (lookedUp && anchor === lookedUp && beforeLookup && beforeLookup.node.isConnected) {
      anchor = beforeLookup;
      if (resizing) scheduleQuickRestore();
    }
    lookedUp = null;
    beforeLookup = null;
  });
  document.addEventListener(PAGE_CHANGE, () => {
    // ttu dispatches page.change right after its synchronous resize scroll: bring the anchor back
    // right away instead of sitting on ttu's jumped position for SETTLE_MS.
    if (resizing) {
      keepWhileWrapping();
      scheduleQuickRestore();
    } else rememberLater();
  });
  for (const type of ['click', 'keyup', 'touchend', 'wheel', 'scroll']) {
    window.addEventListener(type, rememberLater, { capture: true, passive: true });
  }
  window.addEventListener('resize', onResize);
  if (window.visualViewport) window.visualViewport.addEventListener('resize', onResize);
  window.addEventListener('honmani:park', (event) => {
    const parked = Boolean(event.detail && event.detail.parked);
    if (parked) {
      clearTimeout(rememberTimer);
      clearTimeout(settleTimer);
      clearTimeout(quickTimer);
      restoreToken++;
      restoring = false;
      resizing = false;
      lookedUp = null;
      beforeLookup = null;
    } else {
      const current = firstCharOnScreen();
      if (current) anchor = current;
    }
  });
})();
