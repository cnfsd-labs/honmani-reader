/*
 * Two things about the book page, injected at document start into the ッツ Ebook Reader (ttu) WebView.
 *
 * Trying a look: while the app's sheet with colours, font, size and margins lies over the page,
 *   honmaniPageLook.show({ background, text, font, fontSize, lineHeight, margin })
 * shows them on the page at once. ttu reads its settings only when the page loads, which the app has it do when the
 * sheet closes; until then this is a style on top, and the place read at is kept in sight. Nothing is saved from it.
 *
 * Page numbers: "3 / 12 · " before ttu's percentage, the page in the chapter (ttu lays out one of the book's files at
 * a time) and how many it has; paginated books only. localStorage "honmaniChapterPage" = "0" turns it off.
 */
(() => {
  'use strict';

  if (window.honmaniPageLook) return;

  const ROOT = '.book-content';
  const LOOK_ID = 'honmani-page-look';
  const PAGES_ID = 'honmani-chapter-page';
  /** Between ttu's pages. */
  const GAP = 40;
  const { firstCharOnScreen, bookId } = window.honmaniText;

  function read(key) {
    try {
      return window.localStorage.getItem(key);
    } catch (error) {
      return null; // No storage: the defaults.
    }
  }

  const paginated = () => (read('viewMode') || 'paginated') === 'paginated';

  function setStyle(id, css) {
    let style = document.getElementById(id);
    if (!style) {
      if (!css) return;
      style = document.createElement('style');
      style.id = id;
      document.documentElement.appendChild(style);
    }
    if (style.textContent !== css) style.textContent = css;
  }

  // Trying a look

  /** The first character on the page when the sheet opened. */
  let place = null;

  const COLOR = /^#[0-9a-f]{6}$/i;
  const number = (value, least, most) => (typeof value === 'number' && value >= least && value <= most ? value : null);

  /** The @font-face of a font added since the page loaded: ttu declares its fonts only then. */
  function fontFace(name) {
    try {
      const font = JSON.parse(read('userfonts') || '[]').find((entry) => entry && entry.name === name);
      if (!font || typeof font.path !== 'string' || !/^\/honmani-fonts\/[A-Za-z0-9-]+\.\w+$/.test(font.path)) return '';
      return `@font-face { font-family: ${JSON.stringify(name)}; src: url("${font.path}"); }`;
    } catch (error) {
      return ''; // An unreadable list: the font shows after the reload.
    }
  }

  function rectOf({ node, offset }) {
    if (!node.isConnected || offset >= node.data.length) return null;
    const range = document.createRange();
    range.setStart(node, offset);
    range.setEnd(node, offset + 1);
    // Some fonts give kanji no height in vertical text: such a character still has its place.
    return Array.from(range.getClientRects()).find((rect) => rect.width > 0 || rect.height > 0) || null;
  }

  /** Scrolls to the page the noted character is on now. */
  function keepPlace(root) {
    const rect = place && rectOf(place);
    if (!rect) return;
    const box = root.getBoundingClientRect();
    const vertical = getComputedStyle(root).writingMode.startsWith('vertical');
    if (!paginated()) {
      if (vertical) window.scrollBy({ left: rect.right - innerWidth, behavior: 'instant' });
      else window.scrollBy({ top: rect.top, behavior: 'instant' });
      return;
    }
    const page = (vertical ? root.clientHeight : parseFloat(getComputedStyle(root).width)) + GAP;
    const away = Math.floor(((vertical ? rect.top - box.top : rect.left - box.left) + 1) / page);
    if (away !== 0) root.scrollBy({ [vertical ? 'top' : 'left']: away * page, behavior: 'instant' });
  }

  function show(look) {
    const root = document.querySelector(ROOT);
    if (!look || !root || window.__honmaniParked) return;
    if (!place || !place.node.isConnected) place = firstCharOnScreen(root, 'rt, rp', !paginated());
    const vertical = getComputedStyle(root).writingMode.startsWith('vertical');
    const size = number(look.fontSize, 8, 100);
    const line = number(look.lineHeight, 1, 5);
    const margin = number(look.margin, 0, 200);
    const font = typeof look.font === 'string' && !/[;{}<>]/.test(look.font) ? look.font : null;
    const sides = vertical ? ['left', 'right'] : ['top', 'bottom'];
    if (margin !== null) root.dataset.honmaniMargin = String(margin);
    setStyle(LOOK_ID, `
      ${font ? fontFace(font) : ''}
      ${COLOR.test(look.background) ? `body, body [style*="background-color"]:not(${ROOT} *) { background-color: ${look.background} !important; }` : ''}
      ${ROOT}${ROOT} {
        ${COLOR.test(look.text) ? `color: ${look.text} !important;` : ''}
        ${size ? `font-size: ${size}px !important;` : ''}
        ${line ? `line-height: ${line} !important;` : ''}
        ${font ? `--font-family-serif: ${font} !important;` : ''}
        ${margin === null || (vertical && paginated()) ? '' : sides.map((side) => `padding-${side}: ${margin}px !important;`).join(' ')}
      }`);
    if (window.__honmaniCentrePage) window.__honmaniCentrePage();
    // Tells book-frame.js, which watches <body>, of the new background.
    document.body.classList.toggle('honmani-look');
    keepPlace(root);
    count();
  }

  // Page numbers

  function pages() {
    const root = document.querySelector(ROOT);
    if (!root || bookId() === null || !paginated() || read('honmaniChapterPage') === '0') return '';
    const vertical = root.classList.contains('book-content--writing-vertical-rl');
    const page = (vertical ? root.clientHeight : root.clientWidth) + GAP;
    const all = Math.max(1, Math.round(((vertical ? root.scrollHeight : root.scrollWidth) + GAP) / page));
    const container = root.querySelector('.book-content-container');
    // The last page of a horizontal chapter is moved in, not scrolled to.
    const moved = container && container.style.transform && container.style.transform !== 'none';
    const at = moved ? all : Math.min(all, Math.round((vertical ? root.scrollTop : root.scrollLeft) / page) + 1);
    // A title page of its own: "1 / 1" would look like a book of one page.
    return all === 1 ? '' : `${at} / ${all}`;
  }

  let waiting = false;
  function count() {
    if (waiting) return;
    waiting = true;
    requestAnimationFrame(() => {
      waiting = false;
      if (window.__honmaniParked) return;
      const text = pages();
      setStyle(PAGES_ID, text ? `#ttu-page-footer [title="Click to copy Progress"] > span:last-child::before { content: "${text} · "; }` : '');
    });
  }

  document.addEventListener('ttsu:page.change', count);
  window.addEventListener('scroll', count, { capture: true, passive: true });
  window.addEventListener('resize', count);
  // A chapter's pages are laid out some time after its text is there.
  const sizes = window.ResizeObserver ? new ResizeObserver(count) : null;
  let watched = null;
  new MutationObserver(() => {
    const container = document.querySelector(`${ROOT} .book-content-container`);
    if (container === watched) return;
    if (watched && sizes) sizes.unobserve(watched);
    watched = container;
    if (container && sizes) sizes.observe(container);
    count();
  }).observe(document, { childList: true, subtree: true });

  window.honmaniPageLook = Object.freeze({ show });
})();
