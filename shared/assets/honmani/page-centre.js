/*
 * Centres the lines of a vertical paginated page, injected at document start into the ッツ Ebook Reader (ttu) WebView.
 *
 * ttu fills a page from the right, so what is left over (up to a line's width) all stands on the left, and it moves
 * every paragraph with furigana by 10 px, so pages differ in how many lines they hold. Here that gap is gone and the
 * rest is shared between both sides. The furigana of the first line keeps its room: the book's box reaches a little
 * into the free margin around it.
 *
 * A paragraph's first or last line may stand alone on a page, as Japanese books set it; the browser would leave a gap.
 *
 * Only the box's width changes, before ttu measures the page; ttu counts pages by their height. Places are kept by
 * character, so nothing moves in books read before.
 */
(() => {
  'use strict';

  if (window.__honmaniCentrePage) return;

  const STYLE_ID = 'honmani-page-centre';
  const ROOT = '.book-content--writing-vertical-rl';
  /** Into the 16 px around ttu's page. */
  const REACH = 10;

  let watched = null;

  function paginated() {
    try {
      return (window.localStorage.getItem('viewMode') || 'paginated') === 'paginated';
    } catch (error) {
      return true;
    }
  }

  function setRule(css) {
    let style = document.getElementById(STYLE_ID);
    if (!style) {
      if (!css) return;
      style = document.createElement('style');
      style.id = STYLE_ID;
      document.documentElement.appendChild(style);
    }
    if (style.textContent !== css) style.textContent = css;
  }

  function centre() {
    const root = document.querySelector(ROOT);
    const width = root ? parseFloat(root.style.maxWidth) : NaN;
    if (!root || !paginated() || !(width > 0)) return setRule('');
    const pitch = parseFloat(getComputedStyle(root).lineHeight);
    const margin = parseFloat(root.dataset.honmaniMargin ?? root.style.paddingLeft) || 0;
    const room = width - 2 * margin;
    if (!(pitch > 0) || room < pitch) return setRule('');
    const text = Math.floor((room + 0.5) / pitch) * pitch;
    const right = REACH + (width - text) / 2;
    // The left keeps only its margin, and lends what the box reaches out: the first line of a page is wider with
    // furigana, and the last one must still fit. Never half a line: another one would slip in.
    const left = margin + Math.max(0, REACH - Math.max(0, pitch / 2 - 1));
    setRule(`${ROOT} {
      --book-content-image-max-width: ${text}px !important;
      width: ${width + 2 * REACH}px !important; max-width: none !important; box-sizing: border-box !important;
      margin-left: -${REACH}px !important; margin-right: -${REACH}px !important;
      padding-left: ${left}px !important; padding-right: ${right}px !important;
    }
    ${ROOT} .book-content-container { orphans: 1; widows: 1; }
    ${ROOT}${ROOT} .book-content-container > *:not(.ttu-book-html-wrapper) > *:has(ruby):has(rt),
    ${ROOT}${ROOT} .book-content-container > div.ttu-book-html-wrapper > div.ttu-book-body-wrapper > * > *:has(ruby):has(rt) {
      padding-right: 0 !important;
    }`);
  }

  const styles = new MutationObserver(centre);

  // In the same moment the page is added or resized, so ttu never measures it before.
  function look() {
    const root = document.querySelector('.book-content');
    if (root === watched) return;
    watched = root;
    styles.disconnect();
    if (root) styles.observe(root, { attributes: true, attributeFilter: ['style', 'class'] });
    centre();
  }

  window.__honmaniCentrePage = centre;
  new MutationObserver(look).observe(document, { childList: true, subtree: true });
})();
