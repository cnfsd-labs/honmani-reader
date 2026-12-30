// @ts-check
/**
 * Audiobook read-along, the page's half (audiobook.js with highlights.js and sentence-follow.js):
 * marking the passage the app says is being heard and reaching it across sections. The app plays
 * the audio and aligns the subtitles, so here it is a stub that sends the messages by hand.
 */
const path = require('node:path');
const { test, expect } = require('@playwright/test');

const ASSETS = path.join(__dirname, '../../shared/assets/honmani');

async function openBook(page, body, { storage = {}, css = '' } = {}) {
  await page.addInitScript((storage) => {
    for (const [key, value] of Object.entries(storage)) localStorage.setItem(key, value);
    window.__messages = [];
    window.__listeners = [];
    window.honmani = {
      postMessage: (message) => window.__messages.push(JSON.parse(message)),
      addEventListener: (type, listener) => window.__listeners.push(listener),
    };
  }, storage);
  for (const script of ['text.js', 'highlights.js', 'sentence-follow.js', 'audiobook.js']) {
    await page.addInitScript({ path: path.join(ASSETS, script) });
  }
  await page.route('**/*', (route) =>
    route.fulfill({
      contentType: 'text/html',
      body: `<!doctype html><meta charset="utf-8"><style>body { font-family: IPAGothic; font-size: 20px; ${css} }</style><body><div class="book-content">${body}</div>`,
    }),
  );
  await page.goto('http://localhost:9/b?id=1');
  await expect.poll(() => page.evaluate(() => window.__messages.some((m) => m.type === 'highlights.request'))).toBe(true);
}

const send = (page, message) => page.evaluate((message) => window.__listeners.forEach((listener) => listener({ data: JSON.stringify(message) })), message);
const sections = (page, list) => send(page, { type: 'highlights', bookId: 1, sections: list, total: 99, items: [] });
const marked = (page) =>
  page.evaluate(() => [...(CSS.highlights.get('honmani-read-aloud') ?? [])].map((range) => range.toString()));

const TWO_SECTIONS =
  '<div id="ttu-a"><p>吾輩は猫である。</p><p>名前はまだ無い。</p></div><div id="ttu-b"><p>どこで生れたか。</p></div>';
// a: 吾輩は猫である (7) + 名前はまだ無い (7) = 14; b starts at 14.
const A_B = [['ttu-a', 0], ['ttu-b', 14]];

test('a passage is marked across paragraphs, in book positions', async ({ page }) => {
  await openBook(page, TWO_SECTIONS);
  await sections(page, A_B);
  await send(page, { type: 'audiobook.mark', gen: 1, start: 3, end: 10 });
  await expect.poll(() => marked(page)).toEqual(['猫である。名前は']);
  await send(page, { type: 'audiobook.mark', gen: 2, start: 14, end: 21 });
  await expect.poll(() => marked(page)).toEqual(['どこで生れたか。']);
});

test('a passage in the second section is found when both are in the page (continuous mode)', async ({ page }) => {
  await openBook(page, TWO_SECTIONS);
  await sections(page, A_B);
  await send(page, { type: 'audiobook.mark', gen: 1, start: 16, end: 18 });
  await expect.poll(() => marked(page)).toEqual(['で生']);
});

test('a passage waits for the sections of a page just opened, and is found in a plain text', async ({ page }) => {
  await openBook(page, '<div id="section-1"><p>吾輩は猫である。</p></div>');
  await send(page, { type: 'audiobook.mark', gen: 1, start: 0, end: 3 });
  await page.waitForTimeout(300);
  expect(await page.evaluate(() => window.__messages.some((m) => m.type === 'audiobook.lost'))).toBe(false);
  await sections(page, [['section-1', 0]]);
  await expect.poll(() => marked(page)).toEqual(['吾輩は']);
});

test('clear removes the mark', async ({ page }) => {
  await openBook(page, TWO_SECTIONS);
  await sections(page, A_B);
  await send(page, { type: 'audiobook.mark', gen: 1, start: 0, end: 3 });
  await expect.poll(() => marked(page)).toEqual(['吾輩は']);
  await send(page, { type: 'audiobook.clear' });
  await expect.poll(() => marked(page)).toEqual([]);
});

test('a passage outside the page that no page turn reaches is reported lost', async ({ page }) => {
  // Only section a is in the page, and no reader turns the page: the passage is in b.
  await openBook(page, '<div id="ttu-a"><p>吾輩は猫である。</p><p>名前はまだ無い。</p></div>');
  await sections(page, A_B);
  await send(page, { type: 'audiobook.mark', gen: 7, start: 16, end: 18 });
  await expect.poll(() => page.evaluate(() => window.__messages.find((m) => m.type === 'audiobook.lost'))).toEqual({ type: 'audiobook.lost', gen: 7 });
  expect(await marked(page)).toEqual([]);
});

test('a newer mark replaces one still on its way', async ({ page }) => {
  await openBook(page, TWO_SECTIONS);
  await sections(page, A_B);
  await send(page, { type: 'audiobook.mark', gen: 1, start: 0, end: 3 });
  await send(page, { type: 'audiobook.mark', gen: 2, start: 7, end: 10 });
  await expect.poll(() => marked(page)).toEqual(['名前は']);
});

test('a newer mark stops the page turns of one still turning (paginated)', async ({ page }) => {
  // A stand-in for ttu's paginated reader: one paragraph per screen, ArrowDown / ArrowUp turn.
  const paragraphs = Array.from({ length: 30 }, (_, i) => `<p>${String(i).padStart(2, '0')}あいう</p>`).join('');
  await openBook(page, `<div id="ttu-a">${paragraphs}</div>`, { css: 'margin: 0; } p { margin: 0; height: 100vh;' });
  await page.evaluate(() => {
    window.__turns = 0;
    window.addEventListener('keydown', (event) => {
      if (event.code !== 'ArrowDown' && event.code !== 'ArrowUp') return;
      window.__turns++;
      window.scrollBy({ top: event.code === 'ArrowDown' ? innerHeight : -innerHeight, behavior: 'instant' });
    });
  });
  await sections(page, [['ttu-a', 0]]);
  // Each paragraph has 5 characters: paragraph 25 starts at 125, paragraph 1 at 5.
  await send(page, { type: 'audiobook.mark', gen: 1, start: 125, end: 130 });
  await expect.poll(() => page.evaluate(() => window.__turns)).toBeGreaterThanOrEqual(2);
  await send(page, { type: 'audiobook.mark', gen: 2, start: 5, end: 10 });
  await expect.poll(() => marked(page)).toEqual(['01あいう']);
  await expect.poll(() => page.evaluate(() => Math.round(scrollY / innerHeight))).toBe(1);
  await page.waitForTimeout(1_000);
  // The earlier mark gave up at once instead of turning against the newer one up to its limit.
  expect(await page.evaluate(() => Math.round(scrollY / innerHeight))).toBe(1);
  expect(await page.evaluate(() => window.__turns)).toBeLessThan(15);
});

test('a section turned to by the keyboard is followed', async ({ page }) => {
  // A stand-in for ttu: ArrowDown swaps section a for b in the page.
  await openBook(page, '<div id="ttu-a"><p>吾輩は猫である。</p><p>名前はまだ無い。</p></div>');
  await page.evaluate(() => {
    window.addEventListener('keydown', (event) => {
      if (event.code !== 'ArrowDown') return;
      document.querySelector('.book-content').innerHTML = '<div id="ttu-b"><p>どこで生れたか。</p></div>';
    });
  });
  await sections(page, A_B);
  await send(page, { type: 'audiobook.mark', gen: 3, start: 14, end: 18 });
  await expect.poll(() => marked(page)).toEqual(['どこで生']);
  expect(await page.evaluate(() => window.__messages.some((m) => m.type === 'audiobook.lost'))).toBe(false);
});

test('an asynchronous section swap is waited for before reporting lost', async ({ page }) => {
  await openBook(page, '<div id="ttu-a"><p>吾輩は猫である。</p><p>名前はまだ無い。</p></div>');
  await page.evaluate(() => {
    window.addEventListener('keydown', (event) => {
      if (event.code !== 'ArrowDown') return;
      setTimeout(() => {
        document.querySelector('.book-content').innerHTML = '<div id="ttu-b"><p>どこで生れたか。</p></div>';
      }, 100);
    });
  });
  await sections(page, A_B);
  await send(page, { type: 'audiobook.mark', gen: 4, start: 14, end: 18 });
  await expect.poll(() => marked(page)).toEqual(['どこで生']);
  expect(await page.evaluate(() => window.__messages.some((m) => m.type === 'audiobook.lost'))).toBe(false);
});

test('a section cleared before the next arrives is still followed', async ({ page }) => {
  await openBook(page, '<div id="ttu-a"><p>吾輩は猫である。</p><p>名前はまだ無い。</p></div>');
  await page.evaluate(() => {
    window.addEventListener('keydown', (event) => {
      if (event.code !== 'ArrowDown') return;
      document.querySelector('.book-content').innerHTML = '';
      setTimeout(() => {
        document.querySelector('.book-content').innerHTML = '<div id="ttu-b"><p>どこで生れたか。</p></div>';
      }, 100);
    });
  });
  await sections(page, A_B);
  await send(page, { type: 'audiobook.mark', gen: 5, start: 14, end: 18 });
  await expect.poll(() => marked(page)).toEqual(['どこで生']);
  expect(await page.evaluate(() => window.__messages.some((m) => m.type === 'audiobook.lost'))).toBe(false);
});

// With the screen off the page is hidden and draws no frames (the audio plays on); ttu shows the
// next section on a frame, and the page turns wait for frames too.
test('a section turned to with the screen off is followed', async ({ page }) => {
  await page.addInitScript(() => {
    let off = false;
    const frame = window.requestAnimationFrame.bind(window);
    window.requestAnimationFrame = (callback) => frame((time) => off || callback(time));
    Object.defineProperty(document, 'hidden', { configurable: true, get: () => off });
    window.__turnScreenOff = () => {
      off = true;
      document.dispatchEvent(new Event('visibilitychange'));
    };
  });
  await openBook(page, '<div id="ttu-a"><p>吾輩は猫である。</p><p>名前はまだ無い。</p></div>');
  await page.evaluate(() => {
    window.addEventListener('keydown', (event) => {
      if (event.code !== 'ArrowDown') return;
      requestAnimationFrame(() => {
        document.querySelector('.book-content').innerHTML = '<div id="ttu-b"><p>どこで生れたか。</p></div>';
      });
    });
    window.__turnScreenOff();
  });
  await sections(page, A_B);
  await send(page, { type: 'audiobook.mark', gen: 3, start: 14, end: 18 });
  await expect.poll(() => marked(page)).toEqual(['どこで生']);
  expect(await page.evaluate(() => window.__messages.some((m) => m.type === 'audiobook.lost'))).toBe(false);
});

// A frame asked for by someone else that throws must not take the others down with it: the next
// section would never be shown.
test('a throwing frame callback with the screen off does not strand the page turn', async ({ page }) => {
  await page.addInitScript(() => {
    let off = false;
    const frame = window.requestAnimationFrame.bind(window);
    window.requestAnimationFrame = (callback) => frame((time) => off || callback(time));
    Object.defineProperty(document, 'hidden', { configurable: true, get: () => off });
    window.__turnScreenOff = () => {
      off = true;
      document.dispatchEvent(new Event('visibilitychange'));
    };
  });
  await openBook(page, '<div id="ttu-a"><p>吾輩は猫である。</p><p>名前はまだ無い。</p></div>');
  await page.evaluate(() => {
    window.addEventListener('keydown', (event) => {
      if (event.code !== 'ArrowDown') return;
      requestAnimationFrame(() => {
        throw new Error('a callback of the page');
      });
      requestAnimationFrame(() => {
        document.querySelector('.book-content').innerHTML = '<div id="ttu-b"><p>どこで生れたか。</p></div>';
      });
    });
    window.__turnScreenOff();
  });
  await sections(page, A_B);
  await send(page, { type: 'audiobook.mark', gen: 3, start: 14, end: 18 });
  await expect.poll(() => marked(page)).toEqual(['どこで生']);
});

test('a scroll by hand detaches: the mark moves on, and follow.attach or clear follows again', async ({ page }) => {
  await openBook(page, TWO_SECTIONS, { storage: { viewMode: 'continuous' }, css: 'height: 5000px;' });
  await sections(page, A_B);
  const detached = () => page.evaluate(() => window.honmaniFollow.detached());
  const scrollByHand = async () => {
    await page.waitForTimeout(700); // past the time our own scrolling may still cause scroll events
    await page.evaluate(() => window.scrollTo(0, window.scrollY + 1000));
    await expect.poll(detached).toBe(true);
  };

  await send(page, { type: 'audiobook.mark', gen: 1, start: 0, end: 3 });
  await expect.poll(() => marked(page)).toEqual(['吾輩は']);
  expect(await detached()).toBe(false);
  await scrollByHand();
  expect(await page.evaluate(() => window.__messages.filter((m) => m.type === 'follow.detached').length)).toBe(1);

  const scrolled = await page.evaluate(() => window.scrollY);
  await send(page, { type: 'audiobook.mark', gen: 2, start: 7, end: 10 });
  await expect.poll(() => marked(page)).toEqual(['名前は']);
  expect(await page.evaluate(() => window.scrollY)).toBe(scrolled);

  await send(page, { type: 'follow.attach' });
  await expect.poll(detached).toBe(false);

  await send(page, { type: 'audiobook.mark', gen: 3, start: 0, end: 3 });
  await expect.poll(() => marked(page)).toEqual(['吾輩は']);
  await scrollByHand();
  await send(page, { type: 'audiobook.clear' });
  await expect.poll(detached).toBe(false);
});
