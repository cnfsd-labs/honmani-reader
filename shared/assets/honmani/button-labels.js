/*
 * Names ttu's invisible reader buttons for TalkBack, which otherwise reads them as just
 * "button": the strip along the top that shows the reader menu and, in some modes, the narrow
 * page-turn strips at the left and right edges. ttu draws them again whenever the page changes,
 * so the names are set again after each change of the page. Also the top bar's icon on the right on
 * a phone (a plain div that opens a small menu with Jump, Images, Settings), which has no name at all.
 * ttu's contents buttons get the app's word for them ("Contents"), and its list of chapters gets a
 * heading, a mark on the open chapter and rows as high as a finger.
 */
(() => {
  'use strict';

  const LABELS = [
    ['button.fixed.inset-x-0.top-0', 'Show the reader menu'],
    ['button.fixed.left-0.w-5', 'Page to the left'],
    ['button.fixed.right-0.w-5', 'Page to the right'],
    // ttu's own titles say "Table of Contents"; the rest of the app says "Contents".
    ['[title="Open Table of Contents"]', 'Contents'],
    ['[title="Close Table of Contents"]', 'Close contents'],
  ];

  /** ttu's header menu on narrow screens: the icon inside the popover that only shows below the sm breakpoint. */
  const MENU_ICON = 'div.sm\\:hidden [data-popover] .cursor-pointer.select-none:not([aria-label])';

  const CLOSE_CONTENTS = '[title="Close Table of Contents"]';
  const HERE = 'data-honmani-here';
  const CONTENTS_CSS = `
    [data-honmani-contents-head]::before { content: 'Contents'; display: block; font-size: 1.35em; }
    [data-honmani-contents-head] { font-size: 0.9em; }
    [data-honmani-contents-list] > div { margin: 0 -0.5rem; padding: 0.7rem 0.5rem; border-radius: 0.5rem; align-items: center; }
    [data-honmani-contents-list] > div > :first-child { flex: 1; }
    [data-honmani-contents-list] > div > :last-child { opacity: 0.5; font-size: 0.85em; }
    [${HERE}] { background: rgba(128, 128, 128, 0.22); font-weight: 700; }`;

  /** ttu dims the chapters read, but not the open one: the first row that is not dimmed is where the reader is. */
  function dressContents() {
    const close = document.querySelector(CLOSE_CONTENTS);
    const head = close && close.parentElement;
    const list = head && head.nextElementSibling;
    if (!list || !head.firstElementChild) return;
    if (!document.getElementById('honmani-contents-style')) {
      const style = document.createElement('style');
      style.id = 'honmani-contents-style';
      style.textContent = CONTENTS_CSS;
      (document.head || document.documentElement).appendChild(style);
    }
    head.firstElementChild.setAttribute('data-honmani-contents-head', '');
    list.setAttribute('data-honmani-contents-list', '');
    const rows = Array.from(list.children);
    const here = rows.find((row) => row.firstElementChild && !row.firstElementChild.classList.contains('opacity-30'));
    for (const row of rows) {
      if (row === here) row.setAttribute(HERE, '');
      else row.removeAttribute(HERE);
    }
  }

  function label() {
    dressContents();
    for (const icon of document.querySelectorAll(MENU_ICON)) {
      icon.setAttribute('role', 'button');
      icon.setAttribute('aria-label', 'More: reader menu, jump, settings');
    }
    for (const [selector, name] of LABELS) {
      for (const button of document.querySelectorAll(`${selector}:not([aria-label])`)) {
        button.setAttribute('aria-label', name);
      }
    }
  }

  let queued = false;
  function queue() {
    if (queued) return;
    queued = true;
    requestAnimationFrame(() => {
      queued = false;
      label();
    });
  }

  function start() {
    new MutationObserver(queue).observe(document.documentElement, { childList: true, subtree: true });
    label();
  }

  if (document.documentElement) start();
  else document.addEventListener('DOMContentLoaded', start);
})();
