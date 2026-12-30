// @ts-check
/**
 * page-look.js on the real ッツ Ebook Reader build: a look tried from the app shows on the page, keeps the place and
 * saves nothing; page numbers stand before the percentage. Needs `./gradlew :app:buildTtu` (or set TTU_DIR).
 */
const fs = require('node:fs');
const path = require('node:path');
const { test, expect } = require('@playwright/test');
const { startTtuServer } = require('../support/ttu-server');
const { buildEpub } = require('../support/epub');

const ASSETS = path.join(__dirname, '../../shared/assets/honmani');
const TTU_DIR = process.env.TTU_DIR ?? path.join(__dirname, '../../app/build/generated/ttu/ttu');
const hasBuild = fs.existsSync(path.join(TTU_DIR, 'index.html'));
test.skip(!hasBuild, `ttu build not found at ${TTU_DIR}; run ./gradlew :app:buildTtu`);

let server;
test.beforeAll(async () => {
  server = await startTtuServer(TTU_DIR);
});
test.afterAll(() => server?.close());
test.use({ viewport: { width: 411, height: 890 } });

const book = {
  name: 'look.epub',
  mimeType: 'application/epub+zip',
  buffer: buildEpub({ title: '見た目', paragraphs: Array.from({ length: 300 }, (_, i) => `第${i}段。吾輩は猫である。名前はまだ無い。どこで生れたかとんと見当がつかぬ。`) }),
};
const LOOK = { background: '#f7f6eb', text: '#332211', font: 'sans-serif', fontSize: 40, lineHeight: 2, margin: 24 };

async function openBook(page, settings) {
  await page.addInitScript((settings) => {
    window.__posted = [];
    window.honmani = { postMessage: (message) => window.__posted.push(JSON.parse(message)), onmessage: null };
    for (const [key, value] of Object.entries(settings)) localStorage.setItem(key, value);
  }, settings);
  for (const script of ['text.js', 'ttu-defaults.js', 'book-frame.js', 'page-centre.js', 'page-look.js']) {
    await page.addInitScript({ path: path.join(ASSETS, script) });
  }
  await page.goto(`${server.url}/manage`);
  await page.locator('input[type=file][accept*="epub"]').first().setInputFiles(book);
  await page.getByText('見た目').first().click();
  await page.waitForURL(/\/b\?id=\d+/);
  await expect(page.locator('.book-content p').first()).toBeVisible();
  await page.waitForTimeout(1_200);
}

const firstOnScreen = (page) => page.evaluate(() => {
  const found = window.honmaniText.firstCharOnScreen(document.querySelector('.book-content'), 'rt, rp');
  return Number(/第(\d+)段/.exec(found.node.parentElement.closest('p').textContent)[1]);
});
const pageNumber = (page) => page.evaluate(() => {
  const span = document.querySelector('#ttu-page-footer [title="Click to copy Progress"] > span:last-child');
  return getComputedStyle(span, '::before').content;
});
const bookmarks = (page) => page.evaluate(() => new Promise((resolve) => {
  const open = indexedDB.open('books');
  open.onsuccess = () => {
    const all = open.result.transaction('bookmark').objectStore('bookmark').getAll();
    all.onsuccess = () => resolve(JSON.stringify(all.result));
  };
}));

for (const writingMode of ['vertical-rl', 'horizontal-tb']) {
  test(`a look shows at once and keeps the place (${writingMode})`, async ({ page }) => {
    await openBook(page, { writingMode });
    for (let i = 0; i < 6; i++) {
      await page.keyboard.press('PageDown');
      await page.waitForTimeout(300);
    }
    await page.waitForTimeout(800);
    const before = await firstOnScreen(page);
    const saved = await bookmarks(page);
    expect(before).toBeGreaterThan(5);

    for (const fontSize of [32, 36, 40]) await page.evaluate((look) => window.honmaniPageLook.show(look), { ...LOOK, fontSize });
    await page.waitForTimeout(900);

    const shown = await page.locator('.book-content').evaluate((e) => {
      const style = getComputedStyle(e);
      return [style.fontSize, style.lineHeight, style.color, style.fontFamily, getComputedStyle(document.body).backgroundColor];
    });
    expect(shown).toEqual(['40px', '80px', 'rgb(51, 34, 17)', 'sans-serif', 'rgb(247, 246, 235)']);
    expect(Math.abs((await firstOnScreen(page)) - before)).toBeLessThanOrEqual(3);
    expect(await bookmarks(page)).toBe(saved);
    // The strips around the page follow.
    expect(await page.evaluate(() => window.__posted.filter((m) => m.type === 'reader.background').at(-1).color)).toBe('#f7f6eb');
  });

  test(`the page in the chapter stands before the percentage (${writingMode})`, async ({ page }) => {
    await openBook(page, { writingMode });
    const first = /^"1 \/ (\d+) · "$/.exec(await pageNumber(page));
    expect(first).not.toBeNull();
    expect(Number(first[1])).toBeGreaterThan(10);
    await page.keyboard.press('PageDown');
    await expect.poll(() => pageNumber(page)).toBe(`"2 / ${first[1]} · "`);
  });
}

test('a chapter of one page has no page number: "1 / 1" would look like a book of one page', async ({ page }) => {
  await openBook(page);
  await expect.poll(() => pageNumber(page)).not.toBe('none');
  await page.evaluate(() => {
    [...document.querySelectorAll('.book-content p')].slice(3).forEach((p) => p.remove());
    window.dispatchEvent(new Event('resize'));
  });
  await expect.poll(() => pageNumber(page)).toBe('none');
});

test('no page number when it is off, or in a scrolled book', async ({ page }) => {
  await openBook(page, { honmaniChapterPage: '0' });
  expect(await pageNumber(page)).toBe('none');
});

test('nothing dangerous gets into the style', async ({ page }) => {
  await openBook(page, {});
  await page.evaluate((look) => window.honmaniPageLook.show(look), { ...LOOK, font: 'x; } * { display: none }', background: 'red; }' });
  const css = await page.evaluate(() => document.getElementById('honmani-page-look').textContent);
  expect(css).not.toContain('display');
  expect(css).not.toContain('red');
});
