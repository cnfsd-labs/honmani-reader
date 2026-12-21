/*
 * Desktop keyboard and mouse-wheel navigation for the ッツ Ebook Reader (ttu) WebView, injected
 * at document start.
 *
 * On book pages (`/b`), ignores editable controls (`input`, `textarea`, `select`, contentEditable):
 * - Escape: posts `{ type: "reader.escape" }` when no dialog/modal is open and nothing handled it.
 * - Ctrl+F / Meta+F: prevents the browser's find bar and posts `{ type: "reader.search" }`.
 * - Paginated mode: Space / PageDown turn forward (`ArrowDown`), Shift+Space / PageUp turn
 *   backward (`ArrowUp`), and mouse wheel turns one page per cooldown window (~180 ms).
 *   ArrowLeft / ArrowRight are left to ttu, which already maps them for vertical-rl and
 *   horizontal-tb without double-turning.
 * - Continuous mode: wheel and arrows stay natural (`vertical-snap.js` handles horizontal snap
 *   when enabled).
 */
(() => {
  'use strict';

  if (window.__honmaniDesktopInput) return;
  window.__honmaniDesktopInput = true;

  const BOOK_ROOT_SELECTOR = '.book-content';
  const EDITABLE_SELECTOR = 'input, textarea, select, [contenteditable=""], [contenteditable="true"], [contenteditable="plaintext-only"]';
  const MODAL_SELECTOR = '[role="dialog"], dialog[open]';
  const WHEEL_THRESHOLD = 4;
  const WHEEL_COOLDOWN_MS = 180;

  let lastWheelTurn = -Infinity;

  function isBookPage() {
    return location.pathname.startsWith('/b');
  }

  function isPaginated() {
    try {
      return (window.localStorage.getItem('viewMode') || 'paginated') === 'paginated';
    } catch (error) {
      return true;
    }
  }

  function isEditable(target) {
    if (!(target instanceof Element)) return false;
    return target.isContentEditable || target.closest(EDITABLE_SELECTOR) !== null;
  }

  function post(message) {
    if (window.honmani) window.honmani.postMessage(JSON.stringify(message));
  }

  function turnPage(forward) {
    const code = forward ? 'ArrowDown' : 'ArrowUp';
    window.dispatchEvent(new KeyboardEvent('keydown', { code, key: code, bubbles: true }));
  }

  window.addEventListener('keydown', (event) => {
    if (!isBookPage() || isEditable(event.target)) return;

    const key = event.key;
    const isFind = (event.ctrlKey || event.metaKey) && !event.altKey && !event.shiftKey && key.toLowerCase() === 'f';
    if (isFind) {
      event.preventDefault();
      post({ type: 'reader.search' });
      return;
    }

    if (event.ctrlKey || event.metaKey || event.altKey) return;

    if (key === 'Escape') {
      if (event.shiftKey || event.defaultPrevented || document.querySelector(MODAL_SELECTOR)) return;
      post({ type: 'reader.escape' });
      return;
    }

    if (!isPaginated()) return;

    if (event.code === 'Space' || key === ' ') {
      event.preventDefault();
      turnPage(!event.shiftKey);
      return;
    }

    if (event.shiftKey) return;

    if (event.code === 'PageDown' || key === 'PageDown') {
      event.preventDefault();
      turnPage(true);
    } else if (event.code === 'PageUp' || key === 'PageUp') {
      event.preventDefault();
      turnPage(false);
    }
  });

  window.addEventListener(
    'wheel',
    (event) => {
      if (!isBookPage() || !isPaginated()) return;
      if (event.ctrlKey || event.metaKey || event.altKey) return;
      if (isEditable(event.target) || document.querySelector(MODAL_SELECTOR)) return;
      if (Math.abs(event.deltaY) < WHEEL_THRESHOLD && Math.abs(event.deltaX) < WHEEL_THRESHOLD) return;

      event.preventDefault();
      const now = event.timeStamp;
      if (now - lastWheelTurn < WHEEL_COOLDOWN_MS) return;
      lastWheelTurn = now;

      const root = document.querySelector(BOOK_ROOT_SELECTOR);
      const vertical = Boolean(root && getComputedStyle(root).writingMode.startsWith('vertical'));
      const forward =
        Math.abs(event.deltaY) >= Math.abs(event.deltaX)
          ? event.deltaY > 0
          : vertical
            ? event.deltaX < 0
            : event.deltaX > 0;
      turnPage(forward);
    },
    { capture: true, passive: false },
  );
})();
