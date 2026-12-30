// @ts-check
/**
 * Tests for continuous scroll behavior (vertical-rl & horizontal-tb), keep-position.js anchor
 * restoration, vertical-snap.js page snapping, and desktop-input.js keyboard/wheel navigation.
 */
const path = require('node:path');
const { test, expect } = require('@playwright/test');

const ASSETS = path.join(__dirname, '../../shared/assets/honmani');

async function loadScripts(page, names) {
  await page.addInitScript(() => {
    window.__messages = [];
    window.honmani = {
      postMessage: (message) => window.__messages.push(JSON.parse(message)),
      onmessage: null,
      addEventListener: () => {},
    };
  });
  for (const name of names) {
    await page.addInitScript({ path: path.join(ASSETS, name) });
  }
}

async function charCenter(page, selector, char) {
  return page.evaluate(
    ({ selector, char }) => {
      const walker = document.createTreeWalker(document.querySelector(selector), NodeFilter.SHOW_TEXT);
      for (let node = walker.nextNode(); node; node = walker.nextNode()) {
        if (node.parentElement.closest('rt, rp')) continue;
        const i = node.data.indexOf(char);
        if (i < 0) continue;
        const range = document.createRange();
        range.setStart(node, i);
        range.setEnd(node, i + char.length);
        const rect = Array.from(range.getClientRects()).find((r) => r.width > 0 && r.height > 0);
        if (rect) return { x: rect.left + rect.width / 2, y: rect.top + rect.height / 2 };
      }
      throw new Error(`"${char}" not found in ${selector}`);
    },
    { selector, char },
  );
}

test.describe('continuous scroll tap lookup', () => {
  for (const writingMode of ['vertical-rl', 'horizontal-tb']) {
    test(`tap lookup works in continuous ${writingMode}`, async ({ page }) => {
      await loadScripts(page, ['text.js', 'tap-bridge.js']);
      await page.route('http://localhost:9/b?id=1', (route) =>
        route.fulfill({
          contentType: 'text/html',
          body: `<!doctype html><html lang="ja"><head><meta charset="utf-8"><style>
            body { margin: 0; font-family: "IPAGothic", serif; font-size: 24px; line-height: 2; }
            .scroller { width: 100vw; height: 100vh; overflow: auto; }
            .book-content { writing-mode: ${writingMode}; }
          </style></head><body><div class="scroller"><div class="book-content"><p id="p1">吾輩は<ruby>猫<rt>ねこ</rt></ruby>である。名前はまだ無い。</p></div></div></body></html>`,
        }),
      );
      await page.addInitScript((wm) => {
        window.localStorage.setItem('viewMode', 'continuous');
        window.localStorage.setItem('writingMode', wm);
      }, writingMode);
      await page.setViewportSize({ width: 480, height: 640 });
      await page.goto('http://localhost:9/b?id=1');

      const { x, y } = await charCenter(page, '#p1', '猫');
      await page.mouse.click(x, y);

      const lookups = await page.evaluate(() => window.__messages.filter((m) => m.type === 'lookup'));
      expect(lookups).toHaveLength(1);
      expect(lookups[0].text).toContain('猫である');
      expect(lookups[0].sentence).toBe('吾輩は猫である。');
    });
  }
});

test.describe('keep-position.js continuous scroll restore', () => {
  test('restores horizontal-tb anchor inside an offset inner scroller after resize', async ({ page }) => {
    await loadScripts(page, ['text.js', 'keep-position.js']);
    const paragraphs = Array.from({ length: 40 }, (_, i) => `<p id="p${i}">段落${String(i).padStart(2, '0')}の文章です。</p>`).join('');
    await page.addInitScript(() => {
      window.localStorage.setItem('viewMode', 'continuous');
      window.localStorage.setItem('writingMode', 'horizontal-tb');
    });
    await page.route('http://localhost:9/b?id=1', (route) =>
      route.fulfill({
        contentType: 'text/html',
        body: `<!doctype html><html lang="ja"><head><meta charset="utf-8"><style>
          body { margin: 0; font-family: "IPAGothic", serif; font-size: 22px; }
          header { height: 50px; }
          #scroller { height: calc(100vh - 50px); overflow-y: auto; }
          p { margin: 0; padding: 24px 16px; }
        </style></head><body><header>Bar</header><div id="scroller"><div class="book-content" style="writing-mode: horizontal-tb">${paragraphs}</div></div></body></html>`,
      }),
    );
    await page.setViewportSize({ width: 480, height: 640 });
    await page.goto('http://localhost:9/b?id=1');

    await page.evaluate(() => {
      const scroller = document.getElementById('scroller');
      scroller.scrollTop = 1000;
      window.addEventListener('resize', () => {
        scroller.scrollTop = 0;
      });
    });
    await page.waitForTimeout(450);

    const anchorText = await page.evaluate(() => {
      const root = document.querySelector('.book-content');
      const hit = window.honmaniText.firstCharOnScreen(root, 'rt, rp', true);
      return hit ? hit.node.parentElement.id : null;
    });
    expect(anchorText).toBeTruthy();

    await page.setViewportSize({ width: 480, height: 520 });
    await expect.poll(
      () =>
        page.evaluate((id) => {
          const rect = document.getElementById(id).getBoundingClientRect();
          const scrollerRect = document.getElementById('scroller').getBoundingClientRect();
          return rect.bottom > scrollerRect.top && rect.top < scrollerRect.bottom;
        }, anchorText),
      { timeout: 3000 },
    ).toBe(true);
  });

  test('restores vertical-rl continuous anchor on resize', async ({ page }) => {
    await loadScripts(page, ['text.js', 'keep-position.js']);
    const paragraphs = Array.from({ length: 40 }, (_, i) => `<p id="p${i}">縦段落${String(i).padStart(2, '0')}の文章です。</p>`).join('');
    await page.addInitScript(() => {
      window.localStorage.setItem('viewMode', 'continuous');
      window.localStorage.setItem('writingMode', 'vertical-rl');
    });
    await page.route('http://localhost:9/b?id=1', (route) =>
      route.fulfill({
        contentType: 'text/html',
        body: `<!doctype html><html lang="ja"><head><meta charset="utf-8"><style>
          body { margin: 0; font-family: "IPAGothic", serif; font-size: 22px; }
          #scroller { width: 100vw; height: 100vh; overflow-x: auto; overflow-y: hidden; writing-mode: vertical-rl; }
          .book-content { writing-mode: vertical-rl; height: 100vh; }
          p { margin: 0; padding: 16px 32px; }
        </style></head><body><div id="scroller"><div class="book-content">${paragraphs}</div></div></body></html>`,
      }),
    );
    await page.setViewportSize({ width: 480, height: 640 });
    await page.goto('http://localhost:9/b?id=1');

    await page.evaluate(() => {
      const scroller = document.getElementById('scroller');
      scroller.scrollLeft = -1000;
      window.addEventListener('resize', () => {
        scroller.scrollLeft = 0;
      });
    });
    await page.waitForTimeout(450);

    const anchorId = await page.evaluate(() => {
      const root = document.querySelector('.book-content');
      const hit = window.honmaniText.firstCharOnScreen(root, 'rt, rp', true);
      return hit ? hit.node.parentElement.id : null;
    });
    expect(anchorId).toBeTruthy();

    await page.setViewportSize({ width: 420, height: 640 });
    await expect.poll(
      () =>
        page.evaluate((id) => {
          const rect = document.getElementById(id).getBoundingClientRect();
          return rect.right > 0 && rect.left < innerWidth;
        }, anchorId),
      { timeout: 3000 },
    ).toBe(true);
  });
});

test.describe('vertical-snap.js', () => {
  async function setupSnapPage(page, { viewMode, writingMode, snap, eInk = '0' }) {
    await loadScripts(page, ['text.js', 'vertical-snap.js']);
    await page.addInitScript(
      ({ viewMode, writingMode, snap, eInk }) => {
        window.localStorage.setItem('viewMode', viewMode);
        window.localStorage.setItem('writingMode', writingMode);
        window.localStorage.setItem('honmaniVerticalSnap', snap);
        window.localStorage.setItem('honmaniEInk', eInk);
      },
      { viewMode, writingMode, snap, eInk },
    );
    const paragraphs = Array.from({ length: 40 }, (_, i) => `<p>行${i} あいうえおかきくけこ</p>`).join('');
    await page.route('http://localhost:9/b?id=1', (route) =>
      route.fulfill({
        contentType: 'text/html',
        body: `<!doctype html><html lang="ja"><head><meta charset="utf-8"><style>
          body { margin: 0; font-family: "IPAGothic", serif; font-size: 22px; }
          #scroller { width: 100vw; height: 600px; overflow: auto; }
          .book-content { writing-mode: ${writingMode}; }
          p { margin: 0; padding: 24px 16px; }
        </style></head><body><div id="scroller"><div class="book-content">${paragraphs}</div></div></body></html>`,
      }),
    );
    await page.setViewportSize({ width: 480, height: 600 });
    await page.goto('http://localhost:9/b?id=1');
  }

  test('snaps by viewport step on wheel in horizontal-tb continuous when enabled', async ({ page }) => {
    await setupSnapPage(page, { viewMode: 'continuous', writingMode: 'horizontal-tb', snap: '1', eInk: '1' });
    await page.evaluate(() => {
      const target = document.querySelector('.book-content p');
      window.__calls = [];
      const scroller = document.getElementById('scroller');
      const orig = scroller.scrollBy.bind(scroller);
      scroller.scrollBy = (opts) => {
        window.__calls.push(opts);
        return orig(opts);
      };
      target.dispatchEvent(new WheelEvent('wheel', { deltaY: 20, bubbles: true, cancelable: true }));
    });
    const result = await page.evaluate(() => ({
      calls: window.__calls,
      scrollTop: document.getElementById('scroller').scrollTop,
    }));
    expect(result.calls).toEqual([{ top: 552, behavior: 'instant' }]);
    expect(result.scrollTop).toBe(552);
  });

  test('uses smooth behavior when e-ink and reduced motion are off', async ({ page }) => {
    await page.emulateMedia({ reducedMotion: 'no-preference' });
    await setupSnapPage(page, { viewMode: 'continuous', writingMode: 'horizontal-tb', snap: '1', eInk: '0' });
    const calls = await page.evaluate(() => {
      const scroller = document.getElementById('scroller');
      const recorded = [];
      scroller.scrollBy = (opts) => recorded.push(opts);
      document.querySelector('.book-content p').dispatchEvent(
        new WheelEvent('wheel', { deltaY: 40, bubbles: true, cancelable: true }),
      );
      return recorded;
    });
    expect(calls).toEqual([{ top: 552, behavior: 'smooth' }]);
  });

  test('is a no-op in vertical-rl continuous mode', async ({ page }) => {
    await setupSnapPage(page, { viewMode: 'continuous', writingMode: 'vertical-rl', snap: '1', eInk: '1' });
    const handled = await page.evaluate(() => {
      const event = new WheelEvent('wheel', { deltaY: 40, bubbles: true, cancelable: true });
      document.querySelector('.book-content p').dispatchEvent(event);
      return event.defaultPrevented;
    });
    expect(handled).toBe(false);
  });

  test('is a no-op in paginated mode', async ({ page }) => {
    await setupSnapPage(page, { viewMode: 'paginated', writingMode: 'horizontal-tb', snap: '1', eInk: '1' });
    const handled = await page.evaluate(() => {
      const event = new WheelEvent('wheel', { deltaY: 40, bubbles: true, cancelable: true });
      document.querySelector('.book-content p').dispatchEvent(event);
      return event.defaultPrevented;
    });
    expect(handled).toBe(false);
  });
});

test.describe('desktop-input.js', () => {
  async function setupDesktopPage(page, viewMode = 'paginated', writingMode = 'vertical-rl') {
    await loadScripts(page, ['text.js', 'desktop-input.js']);
    await page.addInitScript(
      ({ viewMode, writingMode }) => {
        window.localStorage.setItem('viewMode', viewMode);
        window.localStorage.setItem('writingMode', writingMode);
      },
      { viewMode, writingMode },
    );
    await page.route('http://localhost:9/b?id=1', (route) =>
      route.fulfill({
        contentType: 'text/html',
        body: `<!doctype html><html lang="ja"><head><meta charset="utf-8"></head><body><input id="field"><div class="book-content" style="writing-mode: ${writingMode}"><p>本文</p></div></body></html>`,
      }),
    );
    await page.goto('http://localhost:9/b?id=1');
    await page.evaluate(() => {
      window.__keys = [];
      window.addEventListener('keydown', (event) => {
        if (event.code === 'ArrowDown' || event.code === 'ArrowUp') window.__keys.push(event.code);
      });
    });
  }

  test('Escape posts reader.escape and Ctrl+F posts reader.search', async ({ page }) => {
    await setupDesktopPage(page);
    await page.keyboard.press('Escape');
    const findPrevented = await page.evaluate(() => {
      const event = new KeyboardEvent('keydown', { key: 'f', ctrlKey: true, bubbles: true, cancelable: true });
      document.body.dispatchEvent(event);
      return event.defaultPrevented;
    });
    expect(findPrevented).toBe(true);
    expect(await page.evaluate(() => window.__messages)).toEqual([
      { type: 'reader.escape' },
      { type: 'reader.search' },
    ]);
  });

  test("Escape closes ttu's contents and bar first and leaves its gallery alone", async ({ page }) => {
    await setupDesktopPage(page);
    await page.evaluate(() => {
      const open = ['contents', 'bar'];
      const close = (name) => () => open[0] === name && Boolean(open.shift());
      window.honmaniReaderMenu = { closeContents: close('contents'), closeBar: close('bar') };
    });
    await page.keyboard.press('Escape');
    await page.keyboard.press('Escape');
    expect(await page.evaluate(() => window.__messages)).toEqual([]);

    await page.evaluate(() => {
      const gallery = document.createElement('div');
      gallery.className = 'z-[60]';
      document.body.appendChild(gallery);
    });
    await page.keyboard.press('Escape');
    expect(await page.evaluate(() => window.__messages)).toEqual([]);

    await page.evaluate(() => document.querySelector('.z-\\[60\\]').remove());
    await page.keyboard.press('Escape');
    expect(await page.evaluate(() => window.__messages)).toEqual([{ type: 'reader.escape' }]);
  });

  test('Space and Shift+Space turn the page in paginated mode; PageDown and PageUp are left to ttu', async ({ page }) => {
    await setupDesktopPage(page, 'paginated');
    await page.keyboard.press('Space');
    await page.keyboard.press('Shift+Space');
    await page.keyboard.press('PageDown');
    await page.keyboard.press('PageUp');
    expect(await page.evaluate(() => window.__keys)).toEqual(['ArrowDown', 'ArrowUp']);
  });

  test('ignores keyboard events when an input is focused', async ({ page }) => {
    await setupDesktopPage(page, 'paginated');
    await page.focus('#field');
    await page.keyboard.press('Escape');
    await page.keyboard.press('Space');
    await page.keyboard.press('PageDown');
    expect(await page.evaluate(() => ({ messages: window.__messages, keys: window.__keys }))).toEqual({
      messages: [],
      keys: [],
    });
  });
});

// Text wraps anew when the page is resized (read aloud's bar) while the scroll position stays: far away in a long chapter.
// The place has to be back before that is painted, not only once the resize has settled.
for (const writingMode of ['vertical-rl', 'horizontal-tb']) {
  test(`a resize never shows another place of the book (continuous, ${writingMode})`, async ({ page }) => {
    await loadScripts(page, ['text.js', 'keep-position.js']);
    const text = Array.from({ length: 1500 }, (_, k) => `第${k}番目の文です。`).join('');
    await page.route('http://localhost:9/b?id=1', (route) =>
      route.fulfill({
        contentType: 'text/html',
        body: `<!doctype html><html lang="ja"><head><meta charset="utf-8"><style>
          body { margin: 0; font-family: "IPAGothic", serif; font-size: 24px; line-height: 2; }
          .scroller { width: 100vw; height: 100vh; overflow: auto; overflow-anchor: none; }
          .book-content { writing-mode: ${writingMode}; ${writingMode === 'vertical-rl' ? 'height: 100vh' : 'width: 100vw'}; }
        </style></head><body><div class="scroller"><div class="book-content"><p style="margin:0">${text}</p></div></div></body></html>`,
      }),
    );
    await page.addInitScript(() => localStorage.setItem('viewMode', 'continuous'));
    await page.setViewportSize({ width: 412, height: 860 });
    await page.goto('http://localhost:9/b?id=1');
    await page.evaluate((vertical) => {
      const scroller = document.querySelector('.scroller');
      if (vertical) scroller.scrollLeft = scroller.scrollWidth * 0.3; // here the book ends at the left edge, 0
      else scroller.scrollBy({ top: scroller.scrollHeight * 0.7 });
    }, writingMode === 'vertical-rl');
    await page.waitForTimeout(600); // the place is remembered
    await page.evaluate(() => {
      const place = () => window.honmaniText.firstCharOnScreen(document.querySelector('.book-content'), 'rt, rp', true).offset;
      window.__before = place();
      window.__seen = [];
      // After each painted frame of the first moments, well before a resize counts as settled.
      addEventListener('resize', () => {
        const until = performance.now() + 400;
        const look = () => {
          const { port1, port2 } = new MessageChannel();
          port1.onmessage = () => {
            window.__seen.push(place());
            if (performance.now() < until) requestAnimationFrame(look);
            else window.__done = true;
          };
          port2.postMessage(0);
        };
        requestAnimationFrame(look);
      }, { once: true });
    });
    await page.setViewportSize(writingMode === 'vertical-rl' ? { width: 412, height: 780 } : { width: 380, height: 860 });
    await page.waitForFunction(() => window.__done);
    const { before, seen } = await page.evaluate(() => ({ before: window.__before, seen: window.__seen }));
    expect(before).toBeGreaterThan(5000);
    expect(Math.max(...seen.map((at) => Math.abs(at - before)))).toBeLessThan(100);
  });
}
