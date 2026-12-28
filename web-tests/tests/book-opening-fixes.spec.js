// @ts-check
/**
 * Regression tests for the book-opening optimizations and parked reader lifecycle (Bugs 1–4, 6–8):
 * - Bug 1: TOC chapter jumps, next/prev chapter buttons, internal links (including HTML-escaped ids)
 *          and ttu-action scrollTo on both first-open and stored-counts fast paths.
 * - Bug 2: library.finished suppressed during pre-open, reported on unpark, and flushed on quick leave.
 * - Bug 3: turn-page + immediate park flushes reader.position and awaits bookmark commit before progress().
 * - Bug 4: parking stops auto-scroll, wake lock, reading/stats timers, overlays, selection, highlights,
 *          read-aloud marks, and keep-position lookup state.
 * - Bug 6: background pre-open does not mutate lastBookOpen or write setFirstBookRead until unparked.
 * - Bug 7: book-shown.js waits for requestAnimationFrame unless __honmaniVisualStateCallback is set.
 * - Bug 8: deferred updateLastRead does not resurrect a deleted book or overwrite a newer lastBookModified.
 *
 * Needs `./gradlew :app:buildTtu` (or set TTU_DIR).
 */
const fs = require('node:fs');
const path = require('node:path');
const { test, expect } = require('@playwright/test');
const { startTtuServer } = require('../support/ttu-server');
const { buildEpub } = require('../support/epub');

const ASSETS = path.join(__dirname, '../../shared/assets/honmani');
const TTU_DIR = process.env.TTU_DIR ?? path.join(__dirname, '../../app/build/generated/ttu/ttu');
const hasBuild = fs.existsSync(path.join(TTU_DIR, 'index.html'));

if (process.env.CI && !hasBuild) {
  throw new Error(`ttu build not found at ${TTU_DIR}; run ./gradlew :app:buildTtu first`);
}
test.skip(!hasBuild, `ttu build not found at ${TTU_DIR}; run ./gradlew :app:buildTtu`);

let server;
test.beforeAll(async () => {
  server = await startTtuServer(TTU_DIR);
});
test.afterAll(() => server?.close());

async function setUp(page, settings = {}, { visualStateCallback = false } = {}) {
  await page.addInitScript(({ settings, visualStateCallback }) => {
    for (const [key, value] of Object.entries(settings)) localStorage.setItem(key, value);
    if (visualStateCallback) window.__honmaniVisualStateCallback = true;
    window.__messages = [];
    window.__honmaniListeners = [];
    window.honmani = {
      postMessage: (message) => window.__messages.push(JSON.parse(message)),
      addEventListener: (type, fn) => {
        if (type === 'message') window.__honmaniListeners.push(fn);
      },
      onmessage: null,
    };
  }, { settings, visualStateCallback });
  await page.addInitScript({ path: path.join(ASSETS, 'text.js') });
  await page.addInitScript({ path: path.join(ASSETS, 'ttu-defaults.js') });
  await page.addInitScript({ path: path.join(ASSETS, 'tap-bridge.js') });
  await page.addInitScript({ path: path.join(ASSETS, 'highlights.js') });
  await page.addInitScript({ path: path.join(ASSETS, 'keep-position.js') });
  await page.addInitScript({ path: path.join(ASSETS, 'library-bridge.js') });
  await page.addInitScript({ path: path.join(ASSETS, 'book-end.js') });
  await page.addInitScript({ path: path.join(ASSETS, 'book-shown.js') });
  await page.addInitScript({ path: path.join(ASSETS, 'reading-activity.js') });
  await page.addInitScript({ path: path.join(ASSETS, 'book-frame.js') });
  await page.addInitScript({ path: path.join(ASSETS, 'reader-menu.js') });
  await page.addInitScript({ path: path.join(ASSETS, 'button-labels.js') });
  await page.addInitScript({ path: path.join(ASSETS, 'word-marks.js') });
  await page.addInitScript({ path: path.join(ASSETS, 'book-search.js') });
  await page.addInitScript({ path: path.join(ASSETS, 'sentence-follow.js') });
  await page.addInitScript({ path: path.join(ASSETS, 'read-aloud.js') });
  await page.addInitScript({ path: path.join(ASSETS, 'audiobook.js') });
}

async function importBook(page, file, title) {
  await page.goto(`${server.url}/manage`);
  await page.locator('input[type=file][accept*="epub"]').first().setInputFiles(file);
  await expect(page.getByText(title).first()).toBeVisible({ timeout: 5_000 });
}

async function openByTitle(page, title) {
  await page.getByText(title).first().click();
  await page.waitForURL(/\/b\?id=\d+/);
  await expect(page.locator('div.fixed.inset-0.text-7xl')).toHaveCount(0, { timeout: 5_000 });
  return Number(new URL(page.url()).searchParams.get('id'));
}

async function readBookRecord(page, id) {
  return page.evaluate((id) => new Promise((resolve, reject) => {
    const req = indexedDB.open('books');
    req.onsuccess = () => {
      const db = req.result;
      const tx = db.transaction('data', 'readonly');
      const getReq = tx.objectStore('data').get(id);
      getReq.onsuccess = () => { db.close(); resolve(getReq.result || null); };
      getReq.onerror = () => { db.close(); reject(getReq.error); };
    };
    req.onerror = () => reject(req.error);
  }), id);
}

async function readStatisticsForTitle(page, title) {
  return page.evaluate((title) => new Promise((resolve, reject) => {
    const req = indexedDB.open('books');
    req.onsuccess = () => {
      const db = req.result;
      if (!db.objectStoreNames.contains('statistic')) { db.close(); resolve([]); return; }
      const tx = db.transaction('statistic', 'readonly');
      const getReq = tx.objectStore('statistic').getAll();
      getReq.onsuccess = () => {
        db.close();
        resolve((getReq.result || []).filter((s) => s.title === title));
      };
      getReq.onerror = () => { db.close(); reject(getReq.error); };
    };
    req.onerror = () => reject(req.error);
  }), title);
}

// --- Bug 1: TOC jump, next/prev chapter, internal link (escaped id), ttu-action ---

const multiChapterEpub = {
  name: 'chapters.epub',
  mimeType: 'application/epub+zip',
  buffer: buildEpub({
    title: '三章の本',
    raw: true,
    chapters: [
      [
        '<p>第一章の本文です。</p>',
        '<p><a id="jump-link" href="ch3.xhtml#note&amp;3">注釈へ飛ぶ</a></p>',
      ],
      [
        '<p>第二章の本文です。</p>',
        '<p id="cue-target">第二章の目印の文です。</p>',
      ],
      [
        '<p>第三章の本文です。</p>',
        '<p id="note&amp;3">第三章の注釈です。</p>',
      ],
    ],
  }),
};

for (const mode of ['first-open', 'fast-path']) {
  test(`Bug 1 (${mode}): TOC jump, next/prev chapter, escaped internal link and ttu-action`, async ({ page }) => {
    const errors = [];
    page.on('pageerror', (err) => {
      const msg = String(err);
      if (!msg.includes('service-worker.js')) errors.push(msg);
    });

    await setUp(page, { viewMode: 'paginated', writingMode: 'horizontal-tb' });
    await importBook(page, multiChapterEpub, '三章の本');
    const id = await openByTitle(page, '三章の本');

    if (mode === 'fast-path') {
      // Stored section counts were written on first open; reload so prepareBook takes the lazy fast path.
      const stored = await page.evaluate(() => localStorage.getItem('honmani-sec-counts-v1'));
      expect(stored).toBeTruthy();
      await page.reload();
      await expect(page.locator('div.fixed.inset-0.text-7xl')).toHaveCount(0, { timeout: 5_000 });
    }

    await expect(page.locator('.book-content')).toContainText('第一章の本文です。');

    // 1. Open TOC and jump to chapter 2.
    await page.evaluate(() => window.honmaniReaderMenu.openContents());
    await expect(page.locator('[title="Close Table of Contents"]')).toBeVisible({ timeout: 3_000 });
    await page.locator('ul li, [role="button"], div').filter({ hasText: /^2$/ }).first().click();
    await expect(page.locator('.book-content')).toContainText('第二章の本文です。', { timeout: 3_000 });

    // The open chapter is marked, and only that one.
    await page.evaluate(() => window.honmaniReaderMenu.openContents());
    await expect(page.locator('[data-honmani-here]')).toHaveText(/^2/, { timeout: 3_000 });
    await expect(page.locator('[data-honmani-contents-head]')).toBeVisible();
    await page.evaluate(() => window.honmaniReaderMenu.closeContents());

    // 2. Next chapter button inside TOC -> chapter 3, then Previous chapter -> chapter 2 -> chapter 1.
    await page.evaluate(() => window.honmaniReaderMenu.openContents());
    await expect(page.locator('[title="Next Chapter"]')).toBeVisible({ timeout: 3_000 });
    await page.locator('[title="Next Chapter"]').click();
    await expect(page.locator('.book-content')).toContainText('第三章の本文です。', { timeout: 3_000 });

    await page.locator('[title="Previous Chapter"]').click();
    await expect(page.locator('.book-content')).toContainText('第二章の本文です。', { timeout: 3_000 });
    await page.locator('[title="Previous Chapter"]').click();
    await expect(page.locator('.book-content')).toContainText('第一章の本文です。', { timeout: 3_000 });
    await page.evaluate(() => window.honmaniReaderMenu.closeContents());

    // 3. Internal link to an id that requires HTML entity escaping (id="note&amp;3" -> "note&3").
    await page.locator('#jump-link').click();
    await expect(page.locator('.book-content')).toContainText('第三章の注釈です。', { timeout: 3_000 });

    // 4. ttu-action cue into chapter 2 (uses getTargetSection).
    await page.evaluate(() => {
      document.dispatchEvent(new CustomEvent('ttu-action', { detail: { type: 'cue', selector: '#cue-target' } }));
    });
    await expect(page.locator('.book-content')).toContainText('第二章の目印の文です。', { timeout: 3_000 });

    expect(errors).toEqual([]);
    expect(id).toBeGreaterThan(0);
  });
}

// --- Bug 2: library.finished during pre-open and on quick leave ---

test('Bug 2: pre-opened book on last page reports library.finished only after unpark, and quick leave flushes it', async ({ page }) => {
  const shortEpub = {
    name: 'short-end.epub',
    mimeType: 'application/epub+zip',
    buffer: buildEpub({
      title: '短い本',
      paragraphs: ['最後の文です。'],
    }),
  };
  await setUp(page, { viewMode: 'paginated', writingMode: 'horizontal-tb' });
  await importBook(page, shortEpub, '短い本');
  const id = await page.evaluate(() => new Promise((resolve) => {
    const req = indexedDB.open('books');
    req.onsuccess = () => {
      const db = req.result;
      const getAll = db.transaction('data').objectStore('data').getAll();
      getAll.onsuccess = () => { db.close(); resolve(getAll.result[0].id); };
    };
  }));

  // Pre-open in the background: must NOT post library.finished while parked.
  await page.evaluate((id) => window.honmaniLibrary.preopen({ ttuId: id }), id);
  await page.waitForURL(/\/b\?id=\d+/);
  await expect(page.locator('div.fixed.inset-0.text-7xl')).toHaveCount(0, { timeout: 5_000 });
  await page.waitForTimeout(700);
  const whileParked = await page.evaluate(() => window.__messages.filter((m) => m.type === 'library.finished'));
  expect(whileParked).toEqual([]);

  // Activate (unpark): now library.finished MUST be posted.
  await page.evaluate(() => window.honmaniLibrary.park({ parked: false }));
  await expect.poll(
    () => page.evaluate(() => window.__messages.filter((m) => m.type === 'library.finished')),
    { timeout: 3_000 },
  ).toEqual([{ type: 'library.finished', id }]);

  // Second case: turn to last page of a 2-page book and park immediately (< 400 ms).
  const twoPageEpub = {
    name: 'two-page.epub',
    mimeType: 'application/epub+zip',
    buffer: buildEpub({
      title: '二頁の本',
      chapters: [
        ['一章の文です。'.repeat(20)],
        ['二章の最後の文です。'],
      ],
    }),
  };
  await importBook(page, twoPageEpub, '二頁の本');
  const id2 = await openByTitle(page, '二頁の本');
  await page.evaluate(() => { window.__messages.length = 0; });
  // Jump to last chapter and immediately park with flush before CHECK_MS (400 ms).
  await page.keyboard.press('ArrowDown');
  await expect(page.locator('.book-content')).toContainText('二章の最後の文です。', { timeout: 3_000 });
  await page.evaluate(() => window.honmaniLibrary.park({ parked: true, flush: true }));
  const afterQuickLeave = await page.evaluate(() => window.__messages.filter((m) => m.type === 'library.finished'));
  expect(afterQuickLeave).toEqual([{ type: 'library.finished', id: id2 }]);
});

// --- Bug 3: turn page + immediate park flushes reader.position and awaits bookmark before progress() ---

test('Bug 3: turning a page and parking immediately preserves reader.position and fresh progress()', async ({ page }) => {
  const pagedEpub = {
    name: 'paged.epub',
    mimeType: 'application/epub+zip',
    buffer: buildEpub({
      title: '頁めくりの本',
      paragraphs: Array.from({ length: 40 }, (_, i) => `段落${i + 1}。吾輩は猫である。名前はまだ無い。`),
    }),
  };
  await setUp(page, { viewMode: 'paginated', writingMode: 'horizontal-tb' });
  await importBook(page, pagedEpub, '頁めくりの本');
  const id = await openByTitle(page, '頁めくりの本');
  await page.waitForTimeout(100);

  // Turn a page and IMMEDIATELY park + request progress in the same JS turn (before debounceTime(0) fires).
  const result = await page.evaluate(async (id) => {
    window.__messages.length = 0;
    window.dispatchEvent(new KeyboardEvent('keydown', { code: 'ArrowDown', key: 'ArrowDown', bubbles: true }));
    window.honmaniLibrary.park({ parked: true, flush: true });
    window.honmaniLibrary.progress();
    const deadline = Date.now() + 3000;
    while (Date.now() < deadline) {
      const prog = window.__messages.find((m) => m.type === 'library.progress');
      if (prog) {
        const positions = window.__messages.filter((m) => m.type === 'reader.position' && m.id === id);
        return { positions, bookProgress: prog.books.find((b) => b.id === id) || null };
      }
      await new Promise((r) => setTimeout(r, 20));
    }
    return null;
  }, id);

  expect(result).not.toBeNull();
  expect(result.positions.some((p) => p.characters > 0)).toBe(true);
  expect(result.bookProgress).not.toBeNull();
  expect(result.bookProgress.characters).toBeGreaterThan(0);
  expect(result.bookProgress.progress).toBeGreaterThan(0);
});

// --- Bug 4: parked book cleans up overlays, selection, highlights, read-aloud, wake lock, lookup jump ---

test('Bug 4: parking closes overlays and clears selection, highlights, marks, wake lock, and lookup state', async ({ page }) => {
  await page.addInitScript(() => {
    window.__wakeLockReleased = 0;
    window.__wakeLockRequested = 0;
    Object.defineProperty(navigator, 'wakeLock', {
      configurable: true,
      value: {
        request: async () => {
          window.__wakeLockRequested++;
          const listeners = [];
          const sentinel = {
            released: false,
            addEventListener: (t, fn) => { if (t === 'release') listeners.push(fn); },
            release: async () => {
              if (!sentinel.released) {
                sentinel.released = true;
                window.__wakeLockReleased++;
                listeners.forEach((fn) => fn());
              }
            },
          };
          return sentinel;
        },
      },
    });
  });

  await setUp(page, { viewMode: 'paginated', writingMode: 'horizontal-tb', enableReaderWakeLock: '1' });
  await importBook(page, multiChapterEpub, '三章の本');
  await openByTitle(page, '三章の本');
  // Wait for ttu's 500 ms wake lock request timer.
  await expect.poll(() => page.evaluate(() => window.__wakeLockRequested), { timeout: 3_000 }).toBeGreaterThan(0);

  // Open TOC, create a DOM selection, trigger a lookup highlight, and set a read-aloud mark.
  await page.evaluate(() => {
    window.honmaniReaderMenu.openContents();
    const text = document.querySelector('.book-content p')?.firstChild;
    if (text) {
      const range = document.createRange();
      range.setStart(text, 0);
      range.setEnd(text, 3);
      window.getSelection().removeAllRanges();
      window.getSelection().addRange(range);
      window.honmaniFollow.mark(range);
      document.dispatchEvent(new CustomEvent('honmani:lookup', { detail: { node: text, offset: 0 } }));
      if (window.CSS && CSS.highlights) {
        CSS.highlights.set('honmani-lookup', new Highlight(range));
        CSS.highlights.set('honmani-search-hit', new Highlight(range));
      }
    }
  });
  await expect(page.locator('[title="Close Table of Contents"]')).toBeVisible({ timeout: 3_000 });

  // Park the book.
  await page.evaluate(() => window.honmaniLibrary.park({ parked: true, flush: true }));

  await expect(page.locator('[title="Close Table of Contents"]')).toHaveCount(0);
  const state = await page.evaluate(() => ({
    selectionEmpty: (window.getSelection()?.toString() || '') === '',
    followActive: window.honmaniFollow.following(),
    lookupHighlight: Boolean(window.CSS && CSS.highlights && CSS.highlights.has('honmani-lookup')),
    searchHighlight: Boolean(window.CSS && CSS.highlights && CSS.highlights.has('honmani-search-hit')),
    wakeLockReleased: window.__wakeLockReleased,
    headerOpen: Boolean(document.querySelector('div.fixed.inset-x-0.top-0')),
  }));
  expect(state.selectionEmpty).toBe(true);
  expect(state.followActive).toBe(false);
  expect(state.lookupHighlight).toBe(false);
  expect(state.searchHighlight).toBe(false);
  expect(state.wakeLockReleased).toBeGreaterThan(0);
  expect(state.headerOpen).toBe(false);
});

// --- Bug 6: background pre-open does not run updateLastRead / setFirstBookRead / lastBookOpen ---

test('Bug 6: pre-open does not touch lastBookOpen or statistics until the user actually opens the book', async ({ page }) => {
  await setUp(page, { viewMode: 'paginated', writingMode: 'horizontal-tb' });
  await importBook(page, multiChapterEpub, '三章の本');
  const id = await page.evaluate(() => new Promise((resolve) => {
    const req = indexedDB.open('books');
    req.onsuccess = () => {
      const db = req.result;
      const tx = db.transaction('data', 'readwrite');
      const store = tx.objectStore('data');
      const getAll = store.getAll();
      getAll.onsuccess = () => {
        const book = getAll.result[0];
        book.lastBookOpen = 12345;
        store.put(book);
        tx.oncomplete = () => { db.close(); resolve(book.id); };
      };
    };
  }));

  await page.evaluate((id) => window.honmaniLibrary.preopen({ ttuId: id }), id);
  await page.waitForURL(/\/b\?id=\d+/);
  await expect(page.locator('div.fixed.inset-0.text-7xl')).toHaveCount(0, { timeout: 5_000 });
  await page.waitForTimeout(1100);

  const duringPreopen = await readBookRecord(page, id);
  expect(duringPreopen.lastBookOpen).toBe(12345);
  const statsDuringPreopen = await readStatisticsForTitle(page, '三章の本');
  expect(statsDuringPreopen).toEqual([]);

  // Now unpark (user opens the book): deferred metadata writes MUST run.
  await page.evaluate(() => window.honmaniLibrary.park({ parked: false }));
  await page.waitForTimeout(1100);
  const afterOpen = await readBookRecord(page, id);
  expect(afterOpen.lastBookOpen).toBeGreaterThan(12345);
  const statsAfterOpen = await readStatisticsForTitle(page, '三章の本');
  expect(statsAfterOpen.length).toBeGreaterThan(0);
});

// --- Bug 7: book-shown.js waits for rAF on desktop, posts immediately on Android ---

test('Bug 7: book-shown.js waits for requestAnimationFrame unless __honmaniVisualStateCallback is set', async ({ page }) => {
  // Desktop mode (default: no __honmaniVisualStateCallback): hold rAF callbacks and verify bookShown waits.
  await page.addInitScript(() => {
    window.__heldRafs = [];
    const origRaf = window.requestAnimationFrame.bind(window);
    window.__origRaf = origRaf;
    window.__holdRaf = false;
    window.requestAnimationFrame = (cb) => {
      if (window.__holdRaf) {
        window.__heldRafs.push(cb);
        return window.__heldRafs.length;
      }
      return origRaf(cb);
    };
  });
  await setUp(page, { viewMode: 'paginated', writingMode: 'horizontal-tb' }, { visualStateCallback: false });
  await page.goto(`${server.url}/manage`);
  await page.evaluate(() => {
    window.__messages.length = 0;
    window.__holdRaf = true;
    const div = document.createElement('div');
    div.className = 'book-content';
    div.innerHTML = '<p>本文</p>';
    document.body.replaceChildren(div);
    history.pushState({}, '', '/b?id=42');
    document.dispatchEvent(new CustomEvent('ttu:book-ready'));
  });
  // Without flushing rAF, desktop must not have posted bookShown yet.
  expect(await page.evaluate(() => window.__messages.filter((m) => m.type === 'bookShown'))).toEqual([]);
  await page.evaluate(() => {
    window.__holdRaf = false;
    while (window.__heldRafs.length) window.__heldRafs.shift()(performance.now());
  });
  expect(await page.evaluate(() => window.__messages.filter((m) => m.type === 'bookShown'))).toEqual([
    { type: 'bookShown', id: 42 },
  ]);

  // Android mode (__honmaniVisualStateCallback = true): posts immediately without waiting for rAF.
  await page.evaluate(() => {
    window.__messages.length = 0;
    window.__honmaniVisualStateCallback = true;
    window.__holdRaf = true;
    history.pushState({}, '', '/b?id=43');
    document.dispatchEvent(new CustomEvent('ttu:book-ready'));
  });
  expect(await page.evaluate(() => window.__messages.filter((m) => m.type === 'bookShown'))).toEqual([
    { type: 'bookShown', id: 43 },
  ]);
});

// --- Bug 8: deferred updateLastRead cannot resurrect a deleted book or overwrite a newer record ---

test('Bug 8: deferred updateLastRead does not resurrect a deleted book or overwrite a newer lastBookModified', async ({ page }) => {
  await setUp(page, { viewMode: 'paginated', writingMode: 'horizontal-tb' });
  await importBook(page, multiChapterEpub, '三章の本');
  const id = await openByTitle(page, '三章の本');

  // Immediately delete the book before the 800 ms deferred updateLastRead fires.
  await page.evaluate((id) => new Promise((resolve, reject) => {
    const req = indexedDB.open('books');
    req.onsuccess = () => {
      const db = req.result;
      const tx = db.transaction('data', 'readwrite');
      tx.objectStore('data').delete(id);
      tx.oncomplete = () => { db.close(); resolve(); };
      tx.onerror = () => { db.close(); reject(tx.error); };
    };
  }), id);

  await page.waitForTimeout(1100);
  expect(await readBookRecord(page, id)).toBeNull();

  // Second case: re-import, open, and immediately replace with a newer lastBookModified before 800 ms.
  await importBook(page, multiChapterEpub, '三章の本');
  const id2 = await openByTitle(page, '三章の本');
  const newerModified = Date.now() + 100_000;
  await page.evaluate(({ id2, newerModified }) => new Promise((resolve, reject) => {
    const req = indexedDB.open('books');
    req.onsuccess = () => {
      const db = req.result;
      const tx = db.transaction('data', 'readwrite');
      const store = tx.objectStore('data');
      const getReq = store.get(id2);
      getReq.onsuccess = () => {
        const rec = getReq.result;
        rec.lastBookModified = newerModified;
        rec.elementHtml = '<div id="ttu-new"><p>新しい版</p></div>';
        store.put(rec);
      };
      tx.oncomplete = () => { db.close(); resolve(); };
      tx.onerror = () => { db.close(); reject(tx.error); };
    };
  }), { id2, newerModified });

  await page.waitForTimeout(1100);
  const after = await readBookRecord(page, id2);
  expect(after.lastBookModified).toBe(newerModified);
  expect(after.elementHtml).toContain('新しい版');
});

// --- Leaving a book: only an unsaved page turn is saved ---

/** ttu's stored reading position of book [id], or null. */
async function readBookmark(page, id) {
  return page.evaluate((id) => new Promise((resolve, reject) => {
    const req = indexedDB.open('books');
    req.onsuccess = () => {
      const db = req.result;
      const getReq = db.transaction('bookmark').objectStore('bookmark').get(id);
      getReq.onsuccess = () => { db.close(); resolve(getReq.result || null); };
      getReq.onerror = () => { db.close(); reject(getReq.error); };
    };
    req.onerror = () => reject(req.error);
  }), id);
}

for (const viewMode of ['paginated', 'continuous']) {
  test(`A book looked at without turning a page keeps its position and its time (${viewMode})`, async ({ page }) => {
    const epub = {
      name: 'looked-at.epub',
      mimeType: 'application/epub+zip',
      buffer: buildEpub({
        title: '覗いた本',
        paragraphs: Array.from({ length: 60 }, (_, i) => `段落${i + 1}。吾輩は猫である。名前はまだ無い。`),
      }),
    };
    await setUp(page, { viewMode, writingMode: 'horizontal-tb' });
    await importBook(page, epub, '覗いた本');
    const id = await openByTitle(page, '覗いた本');
    // As synced from another phone: a place inside a page, read some time ago.
    await page.evaluate((id) => window.honmaniLibrary.setBookmark({
      requestId: 1, ttuId: id, characters: 333, progress: 0.3, modified: 1_700_000_000_000,
    }), id);
    await expect.poll(async () => (await readBookmark(page, id))?.exploredCharCount).toBe(333);
    await page.reload();
    await expect(page.locator('div.fixed.inset-0.text-7xl')).toHaveCount(0, { timeout: 5_000 });
    await page.waitForTimeout(500);
    const before = await readBookmark(page, id);
    expect(before.lastBookmarkModified).toBe(1_700_000_000_000);

    await page.evaluate(() => window.honmaniLibrary.park({ parked: true, flush: true }));
    await page.waitForTimeout(500);
    expect(await readBookmark(page, id)).toEqual(before);
  });
}

test('A book opened straight from a parked one starts with a page of its own', async ({ page }) => {
  const other = {
    name: 'other.epub',
    mimeType: 'application/epub+zip',
    buffer: buildEpub({ title: '別の本', paragraphs: ['別の本の文です。'] }),
  };
  await setUp(page, { viewMode: 'paginated', writingMode: 'horizontal-tb' });
  await importBook(page, other, '別の本');
  const second = await openByTitle(page, '別の本');
  await importBook(page, multiChapterEpub, '三章の本');
  const first = await openByTitle(page, '三章の本');
  // Its own message may come a frame after the spinner is gone.
  await expect.poll(() => page.evaluate((id) => window.__messages.some((m) => m.type === 'bookShown' && m.id === id), first)).toBe(true);
  await page.evaluate(() => {
    window.__oldReader = document.querySelector('.book-content');
    window.__messages.length = 0;
    window.honmaniLibrary.park({ parked: true, flush: true });
  });
  await page.evaluate((id) => {
    window.honmaniLibrary.park({ parked: false });
    window.honmaniLibrary.open({ ttuId: id });
  }, second);
  await expect(page.locator('.book-content')).toHaveCount(1);
  await expect(page.locator('.book-content')).toContainText('別の本の文です。');
  expect(await page.evaluate(() => window.__oldReader.isConnected)).toBe(false);
  await expect.poll(() => page.evaluate(() => window.__messages.filter((m) => m.type === 'bookShown')))
    .toEqual([{ type: 'bookShown', id: second }]);
  // The parked book was not opened again on the way: it has no newer reading record.
  await page.waitForTimeout(1100);
  expect((await readBookRecord(page, second)).lastBookOpen)
    .toBeGreaterThan((await readBookRecord(page, first)).lastBookOpen);
});

test('An import never closes a book being read, but makes a parked one go', async ({ page }) => {
  await setUp(page, { viewMode: 'paginated', writingMode: 'horizontal-tb' });
  await importBook(page, multiChapterEpub, '三章の本');
  const id = await openByTitle(page, '三章の本');
  await page.route('**/new.epub', (route) => route.fulfill({
    body: buildEpub({ title: '新しい本', paragraphs: ['新しい本の文です。'] }),
  }));
  const ensure = () => page.evaluate(() => window.honmaniLibrary.ensure({ requestId: 7, url: '/new.epub', fileName: 'new.epub' }));
  await ensure();
  await page.waitForTimeout(700);
  expect(new URL(page.url()).searchParams.get('id')).toBe(String(id));
  await page.evaluate(() => window.honmaniLibrary.park({ parked: true, flush: true }));
  await ensure();
  await page.waitForURL(/\/manage/);
  await expect.poll(() => page.evaluate(() => window.__messages.some((m) => m.type === 'library.ready')), { timeout: 5_000 }).toBe(true);
});

for (const writingMode of ['vertical-rl', 'horizontal-tb']) {
  test(`A layout that settles just after the book is shown still gives the right counts and page (${writingMode})`, async ({ page }) => {
    await setUp(page, { showCharacterCounter: '1', viewMode: 'paginated', writingMode, fontFamilyGroupOne: 'IPAGothic', fontFamilyGroupTwo: 'IPAGothic' });
    // The text grows in the same frame the reader measured it in ('late'), or before it ('early').
    await page.addInitScript(() => {
      const grow = () => {
        const style = document.createElement('style');
        style.textContent = '.book-content p { margin: 23px !important; }';
        document.head.append(style);
      };
      const when = sessionStorage.getItem('grow');
      if (when === 'late') document.addEventListener('ttu:book-ready', grow, { once: true });
      if (when === 'early') document.addEventListener('DOMContentLoaded', grow, { once: true });
    });
    const paragraphs = Array.from({ length: 60 }, (_, i) => `第${i + 1}段落。吾輩は猫である。名前はまだ無い。どこで生れたかとんと見当がつかぬ。`);
    await importBook(page, { ...multiChapterEpub, name: 'settle.epub', buffer: buildEpub({ title: '落ち着く本', paragraphs }) }, '落ち着く本');
    const id = await openByTitle(page, '落ち着く本');
    const count = async () => Number((await page.getByText(/^\s*\d+ \/ \d+/).first().textContent()).match(/\d+/)[0]);
    const reopen = async (when) => {
      await page.evaluate((when) => sessionStorage.setItem('grow', when), when);
      await page.goto(`${server.url}/b?id=${id}`);
      await expect(page.locator('div.fixed.inset-0.text-7xl')).toHaveCount(0, { timeout: 5_000 });
      await page.waitForTimeout(300);
    };
    const readOn = async () => {
      const counts = [];
      for (let turn = 0; turn < 4; turn++) {
        await page.keyboard.press(writingMode === 'vertical-rl' ? 'ArrowLeft' : 'ArrowRight');
        await page.waitForTimeout(60);
        counts.push(await count());
      }
      return counts;
    };
    const setBookmark = (exploredCharCount) => page.evaluate(({ id, exploredCharCount }) => new Promise((resolve, reject) => {
      const request = indexedDB.open('books');
      request.onerror = () => reject(request.error);
      request.onsuccess = () => {
        const transaction = request.result.transaction('bookmark', 'readwrite');
        transaction.objectStore('bookmark').put({ dataId: id, exploredCharCount, progress: 0, lastBookmarkModified: Date.now() });
        transaction.oncomplete = () => { request.result.close(); resolve(undefined); };
      };
    }), { id, exploredCharCount });
    const scrolled = () => page.evaluate(() => {
      const el = document.querySelector('.book-content');
      return [el.scrollLeft, el.scrollTop, el.firstElementChild.style.transform];
    });

    await setBookmark(0);
    await reopen('early');
    const expected = await readOn();
    await setBookmark(0);
    await reopen('late');
    expect(await readOn()).toEqual(expected);

    await setBookmark(expected[3]);
    await reopen('early');
    const expectedPage = await scrolled();
    await setBookmark(expected[3]);
    await reopen('late');
    expect(await count()).toBe(expected[3]);
    expect(await scrolled()).toEqual(expectedPage);
  });
}
