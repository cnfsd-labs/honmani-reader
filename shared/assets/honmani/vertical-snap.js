/*
 * Page-snapping vertical scroll for horizontal continuous mode, injected at document start into
 * the ッツ Ebook Reader (ttu) WebView.
 *
 * Active only when localStorage has viewMode === "continuous", writingMode === "horizontal-tb"
 * and honmaniVerticalSnap === "1". Never activates for vertical-rl or paginated mode.
 *
 * Intercepts vertical wheel gestures and vertical touch swipes on `.book-content`'s scroller to
 * step cleanly by nearly a viewport height (`Math.max(120, clientHeight - 48)`), leaving taps,
 * text selection, word marks, highlights and position restoration untouched. Respects e-ink mode
 * (`honmaniEInk === "1"`) and `prefers-reduced-motion: reduce`.
 */
(() => {
  'use strict';

  if (window.__honmaniVerticalSnap) return;
  window.__honmaniVerticalSnap = true;

  const BOOK_ROOT_SELECTOR = '.book-content';
  const EDITABLE_SELECTOR = 'input, textarea, select, [contenteditable=""], [contenteditable="true"], [contenteditable="plaintext-only"]';
  const OVERLAP_PX = 48;
  const MIN_STEP_PX = 120;
  const WHEEL_THRESHOLD = 4;
  const WHEEL_COOLDOWN_MS = 220;
  const EINK_COOLDOWN_MS = 80;
  const SWIPE_LOCK_PX = 12;
  const SWIPE_TRIGGER_PX = 36;
  const VERTICAL_RATIO = 1.2;

  let lastWheelSnap = -Infinity;
  let touch = null;

  function readSetting(key) {
    try {
      return window.localStorage.getItem(key);
    } catch (error) {
      return null;
    }
  }

  function isActive() {
    if (readSetting('viewMode') !== 'continuous') return false;
    if (readSetting('writingMode') !== 'horizontal-tb') return false;
    if (readSetting('honmaniVerticalSnap') !== '1') return false;
    const root = document.querySelector(BOOK_ROOT_SELECTOR);
    if (!root) return false;
    return !getComputedStyle(root).writingMode.startsWith('vertical');
  }

  function isEditable(target) {
    if (!(target instanceof Element)) return false;
    return target.isContentEditable || target.closest(EDITABLE_SELECTOR) !== null;
  }

  function hasSelection() {
    const selection = window.getSelection();
    return Boolean(selection && !selection.isCollapsed);
  }

  function instantScroll() {
    if (readSetting('honmaniEInk') === '1') return true;
    return Boolean(window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches);
  }

  function scrollerOf(element) {
    for (let current = element; current; current = current.parentElement) {
      const style = getComputedStyle(current);
      if (/auto|scroll/.test(style.overflowY) && current.scrollHeight > current.clientHeight) {
        return current;
      }
    }
    return document.scrollingElement || document.documentElement;
  }

  function snap(scroller, direction) {
    if (!scroller) return;
    const height = scroller.clientHeight || innerHeight;
    const step = Math.max(MIN_STEP_PX, height - OVERLAP_PX);
    scroller.scrollBy({
      top: direction * step,
      behavior: instantScroll() ? 'instant' : 'smooth',
    });
  }

  window.addEventListener(
    'wheel',
    (event) => {
      if (!isActive()) return;
      if (event.ctrlKey || event.metaKey || event.altKey) return;
      if (isEditable(event.target) || hasSelection()) return;
      if (!(event.target instanceof Element) || !event.target.closest(BOOK_ROOT_SELECTOR)) return;
      if (Math.abs(event.deltaY) < WHEEL_THRESHOLD || Math.abs(event.deltaX) > Math.abs(event.deltaY)) return;

      const root = document.querySelector(BOOK_ROOT_SELECTOR);
      const scroller = root && scrollerOf(root);
      if (!scroller) return;

      event.preventDefault();
      const now = event.timeStamp;
      const cooldown = readSetting('honmaniEInk') === '1' ? EINK_COOLDOWN_MS : WHEEL_COOLDOWN_MS;
      if (now - lastWheelSnap < cooldown) return;
      lastWheelSnap = now;
      snap(scroller, event.deltaY > 0 ? 1 : -1);
    },
    { capture: true, passive: false },
  );

  window.addEventListener(
    'touchstart',
    (event) => {
      touch = null;
      if (!isActive() || event.touches.length !== 1) return;
      if (isEditable(event.target) || hasSelection()) return;
      const target = event.target;
      if (!(target instanceof Element) || !target.closest(BOOK_ROOT_SELECTOR)) return;
      const root = document.querySelector(BOOK_ROOT_SELECTOR);
      const scroller = root && scrollerOf(root);
      if (!scroller) return;
      const point = event.touches[0];
      touch = { x: point.clientX, y: point.clientY, scroller };
    },
    { capture: true, passive: true },
  );

  window.addEventListener(
    'touchmove',
    (event) => {
      if (!touch) return;
      if (event.defaultPrevented || event.touches.length !== 1 || !isActive() || hasSelection()) {
        touch = null;
        return;
      }
      const point = event.touches[0];
      const dx = point.clientX - touch.x;
      const dy = point.clientY - touch.y;
      if (Math.abs(dy) >= SWIPE_LOCK_PX && Math.abs(dy) > Math.abs(dx) * VERTICAL_RATIO) {
        if (event.cancelable) event.preventDefault();
      }
    },
    { capture: true, passive: false },
  );

  window.addEventListener(
    'touchend',
    (event) => {
      const current = touch;
      touch = null;
      if (!current || event.defaultPrevented || !isActive() || hasSelection()) return;
      const point = event.changedTouches[0];
      if (!point) return;
      const dx = point.clientX - current.x;
      const dy = point.clientY - current.y;
      if (Math.abs(dy) >= SWIPE_TRIGGER_PX && Math.abs(dy) > Math.abs(dx) * VERTICAL_RATIO) {
        snap(current.scroller, dy < 0 ? 1 : -1);
      }
    },
    { capture: true, passive: true },
  );

  window.addEventListener(
    'touchcancel',
    () => {
      touch = null;
    },
    { capture: true, passive: true },
  );
})();
