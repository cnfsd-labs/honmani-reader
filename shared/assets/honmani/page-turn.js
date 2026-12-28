/*
 * A soft page turn for paginated books, injected at document start into the ッツ Ebook Reader (ttu)
 * WebView. ttu shows the next page at once; with localStorage "honmaniPageTurn" = "1" (off by
 * default, read when the page loads) the new page glides in from the side it lies on: from the
 * left in vertical text, whose pages run right to left, and from the right in horizontal text;
 * going back, from the other side.
 *
 * ttu turns a page by scrolling `.book-content` by one screen, or, on the last page of a horizontal
 * chapter, by moving `.book-content-container`. The scroll event comes before the new page is
 * painted, so it never shows still. A jump back to a chapter's start from more than a page away is
 * the next chapter. Moves in the first moment of a book (its place is being found) are left alone.
 *
 * The animation uses the `translate` property, which adds to ttu's own `transform`, and only the
 * compositor's properties, so the text is not laid out again. Nothing moves in e-ink mode or when
 * the system asks for less motion.
 */
(() => {
  'use strict';

  if (window.__honmaniPageTurn) return;
  window.__honmaniPageTurn = true;

  const DURATION = 220;
  /** How far the new page glides, as a share of the screen's width. */
  const DISTANCE = 0.14;
  /** A book that has just come up is still finding its place. */
  const SETTLE = 800;

  const on = (key) => {
    try {
      return window.localStorage.getItem(key) === '1';
    } catch {
      return false;
    }
  };
  if (!on('honmaniPageTurn') || on('honmaniEInk')) return;

  const still = window.matchMedia ? window.matchMedia('(prefers-reduced-motion: reduce)') : null;
  /** The scroller last seen, since when, and where it stood. */
  let scroller = null;
  let since = 0;
  let last = 0;
  let running = null;

  window.addEventListener(
    'scroll',
    (event) => {
      const element = event.target;
      if (!(element instanceof Element) || !element.classList.contains('book-content')) return;
      const page = element.querySelector('.book-content-container');
      if (!page) return;
      const vertical = element.classList.contains('book-content--writing-vertical-rl');
      const place = vertical ? element.scrollTop : element.scrollLeft;
      const now = performance.now();
      const screen = vertical ? element.clientHeight : element.clientWidth;
      const first = element !== scroller;
      const moved = first ? place : place - last;
      last = place;
      if (first) {
        scroller = element;
        since = now;
        // A book opened at a chapter's start has not scrolled until its first turn; further than a page is its place.
        if (moved > screen * 1.5) return;
      } else if (now - since < SETTLE) {
        return;
      }
      if (still && still.matches) return;
      // Less than a page is ttu putting its columns in place, not a turn.
      if (screen <= 0 || Math.abs(moved) < screen * 0.5) return;
      const nextChapter = place === 0 && -moved > screen * 1.5;
      const forward = moved > 0 || nextChapter;
      const from = (vertical ? -1 : 1) * (forward ? 1 : -1) * window.innerWidth * DISTANCE;
      if (running) running.cancel();
      running = page.animate(
        [
          { translate: `${from}px 0`, opacity: 0.25 },
          { translate: '0 0', opacity: 1 },
        ],
        { duration: DURATION, easing: 'cubic-bezier(0.2, 0, 0, 1)' },
      );
      running.id = 'honmani-page-turn';
    },
    { capture: true, passive: true },
  );
})();
