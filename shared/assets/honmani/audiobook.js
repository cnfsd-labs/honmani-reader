/*
 * Audiobook read-along, the page's half, injected at document start into the ッツ Ebook Reader
 * (ttu) WebView. The app plays the audio and knows which subtitle is being heard; it works out
 * (CueAligner) where each subtitle is in the book, as book positions: counted characters, the
 * same units as the highlights (highlights.js). This script only draws the passage it is told
 * to and keeps it on screen (sentence-follow.js); it has no timing of its own.
 *
 * App to page:
 *   { type: 'audiobook.mark', gen, start, end }   the passage [start, end) is being heard
 *   { type: 'audiobook.clear' }                    remove the mark
 *
 * Page to app:
 *   { type: 'audiobook.lost', gen }   the passage could not be brought on screen (its section is
 *                                     too far away to turn to, or the text is not in the page)
 *
 * In paginated mode the page holds one section, so a passage in another section is reached by
 * turning pages the reader's own way (honmaniFollow.keepOnScreen does that within the section);
 * a few turns at most, then the app is told and decides (it can open the book there instead).
 * Marks come one at a time, in order: a newer one replaces one still on its way.
 */
(() => {
  'use strict';

  if (window.honmaniAudiobook) return;

  /** Section changes tried at most for one passage; each can take many page turns, so this is generous. */
  const SECTIONS_WAIT_MS = 5000;
  const MAX_SECTION_TURNS = 60;
  /** Max time to wait for ttu to load and render the next section after a turn at a section edge. */
  const SECTION_WAIT_MS = 500;

  const nextFrame = () => new Promise((resolve) => requestAnimationFrame(() => resolve()));

  let latest = 0;
  let cancelWait = null;

  function bumpLatest() {
    latest++;
    if (cancelWait) cancelWait();
    return latest;
  }

  function post(message) {
    const app = window.honmani;
    if (app && typeof app.postMessage === 'function') app.postMessage(JSON.stringify(message));
  }

  function firstOnScreen() {
    const root = document.querySelector('.book-content');
    return root && window.honmaniText.firstCharOnScreen(root, 'rt, rp', false);
  }

  function sameChar(a, b) {
    return !!(a && b && a.node === b.node && a.offset === b.offset);
  }

  /**
   * Waits briefly for a slow asynchronous section swap (or scroll) after a page-turn key, resolving
   * once the target range or a new first character appears on screen, or when SECTION_WAIT_MS elapses.
   */
  function waitForAdvance(before, start, end, token) {
    return new Promise((resolve) => {
      if (token !== latest) {
        resolve();
        return;
      }
      let settled = false;
      let observer = null;
      let timer = null;
      const done = () => {
        if (settled) return;
        settled = true;
        if (cancelWait === done) cancelWait = null;
        if (observer) observer.disconnect();
        if (timer !== null) clearTimeout(timer);
        window.removeEventListener('scroll', check, true);
        resolve();
      };
      const check = () => {
        if (token !== latest) {
          done();
          return;
        }
        if (window.honmaniHighlights.rangeAt(start, end).range) {
          done();
          return;
        }
        const first = firstOnScreen();
        if (first && !sameChar(before, first)) done();
      };
      cancelWait = done;
      const target = document.body || document.documentElement;
      if (target && typeof MutationObserver !== 'undefined') {
        observer = new MutationObserver(check);
        observer.observe(target, { childList: true, subtree: true });
      }
      window.addEventListener('scroll', check, { capture: true, passive: true });
      timer = setTimeout(done, SECTION_WAIT_MS);
    });
  }

  /** The Range of the passage, turning pages while its section is not in the page; null when out of reach. */
  async function reach(start, end, token) {
    for (let turns = 0; turns < MAX_SECTION_TURNS; turns++) {
      const found = window.honmaniHighlights.rangeAt(start, end);
      if (found.range) return found.range;
      if (!found.direction) return null;
      const code = found.direction > 0 ? 'ArrowDown' : 'ArrowUp';
      const before = firstOnScreen();
      window.dispatchEvent(new KeyboardEvent('keydown', { code, key: code, bubbles: true }));
      await nextFrame();
      await nextFrame();
      if (token !== latest) return null;
      const after = window.honmaniHighlights.rangeAt(start, end);
      if (after.range) return after.range;
      const afterFirst = firstOnScreen();
      if (!afterFirst || sameChar(before, afterFirst)) {
        await waitForAdvance(before, start, end, token);
        if (token !== latest) return null;
        await nextFrame();
        if (token !== latest) return null;
        const settled = window.honmaniHighlights.rangeAt(start, end);
        if (settled.range) return settled.range;
        // Still the same first character after waiting: the end (or start) of the book; more turns won't help.
        if (sameChar(before, firstOnScreen())) return null;
      }
    }
    return null;
  }

  async function mark(message) {
    const token = bumpLatest();
    // A page just opened: where its sections begin is still on the way.
    const since = Date.now();
    while (!window.honmaniHighlights.ready() && Date.now() - since < SECTIONS_WAIT_MS) {
      await new Promise((resolve) => setTimeout(resolve, 50));
      if (token !== latest) return;
    }
    const follow = window.honmaniFollow;
    // The reader took control: the mark moves with the audio, but no page is turned for it.
    // A passage already in the page needs no turn, so it does not count as our own scrolling.
    const inPage = window.honmaniHighlights.rangeAt(message.start, message.end).range;
    const range = inPage || follow.detached() ? inPage : await follow.auto(() => reach(message.start, message.end, token));
    if (token !== latest) return;
    if (follow.detached() && !range) return;
    if (!range) {
      post({ type: 'audiobook.lost', gen: message.gen });
      return;
    }
    follow.mark(range);
    await follow.keepOnScreen(range);
  }

  function clear() {
    bumpLatest();
    window.honmaniFollow.clear();
  }

  function onAppMessage(event) {
    let message;
    try {
      message = JSON.parse(event.data);
    } catch (error) {
      return;
    }
    if (!message || typeof message.type !== 'string' || !message.type.startsWith('audiobook.')) return;
    if (message.type === 'audiobook.mark') {
      if (Number.isInteger(message.gen) && Number.isFinite(message.start) && Number.isFinite(message.end)) mark(message);
    } else if (message.type === 'audiobook.clear') {
      clear();
    }
  }

  function listen() {
    const app = window.honmani;
    if (app && !app.__honmaniAudiobook && app.addEventListener) {
      app.__honmaniAudiobook = true;
      app.addEventListener('message', onAppMessage);
    }
  }

  window.honmaniAudiobook = Object.freeze({ clear });
  listen();
})();
