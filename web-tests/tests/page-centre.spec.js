// @ts-check
/**
 * page-centre.js on the real ッツ Ebook Reader build: the lines of a vertical page stand in its middle, whatever the
 * text size, margins and furigana. Needs the ttu build produced by `./gradlew :app:buildTtu` (or set TTU_DIR).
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

const LONG = '吾輩は猫である。名前はまだ無い。どこで生れたかとんと見当がつかぬ。'.repeat(8);
const RUBY = '<ruby>吾輩<rt>わがはい</rt></ruby>は<ruby>猫<rt>ねこ</rt></ruby>である。名前はまだ無い。';
const book = (paragraphs) => ({
  name: 'centre.epub',
  mimeType: 'application/epub+zip',
  buffer: buildEpub({ title: '真ん中', paragraphs }),
});

async function openBook(page, settings, paragraphs, centred = true) {
  await page.addInitScript((settings) => {
    window.honmani = { postMessage: () => {}, onmessage: null };
    for (const [key, value] of Object.entries(settings)) localStorage.setItem(key, value);
  }, settings);
  for (const script of ['text.js', 'ttu-defaults.js', ...(centred ? ['page-centre.js'] : [])]) {
    await page.addInitScript({ path: path.join(ASSETS, script) });
  }
  await page.goto(`${server.url}/manage`);
  await page.locator('input[type=file][accept*="epub"]').first().setInputFiles(book(paragraphs));
  await page.getByText('真ん中').first().click();
  await page.waitForURL(/\/b\?id=\d+/);
  await expect(page.locator('.book-content p').first()).toBeVisible();
  await page.waitForTimeout(1_200);
}

/** The free space left and right of the lines on screen, and how many lines there are. */
const sides = (page) => page.evaluate(() => {
  const boxes = [];
  const range = document.createRange();
  for (const p of document.querySelectorAll('.book-content p')) {
    range.selectNodeContents(p);
    for (const box of range.getClientRects()) if (box.top >= 0 && box.top < innerHeight && box.height > 40) boxes.push(box);
  }
  return {
    left: Math.min(...boxes.map((b) => b.left)),
    right: innerWidth - Math.max(...boxes.map((b) => b.right)),
    lines: new Set(boxes.map((b) => Math.round(b.left))).size,
  };
});

for (const fontSize of ['22', '28', '31', '40']) {
  test(`a full page of ${fontSize} px text has the same space on both sides`, async ({ page }) => {
    await openBook(page, { fontSize }, Array.from({ length: 20 }, () => LONG));
    for (let turn = 0; turn < 3; turn++) {
      const { left, right } = await sides(page);
      expect(Math.abs(left - right), `${left} and ${right}`).toBeLessThan(3);
      await page.keyboard.press('PageDown');
      await page.waitForTimeout(500);
    }
  });
}

for (const width of [360, 411]) {
  for (const fontSize of ['14', '22', '28', '31', '40']) {
    test(`furigana in the first line costs no line: ${fontSize} px on ${width}`, async ({ page }) => {
      await page.setViewportSize({ width, height: 800 });
      // One paragraph with furigana everywhere, so every page begins with some.
      await openBook(page, { fontSize }, [RUBY.repeat(200)]);
      for (let turn = 0; turn < 3; turn++) {
        const { left, right } = await sides(page);
        // Its first line makes room for the furigana, a few pixels; a missing line would be far more.
        expect(Math.abs(left - right), `${left} and ${right}`).toBeLessThan(Number(fontSize) / 2);
        await page.keyboard.press('PageDown');
        await page.waitForTimeout(300);
      }
    });
  }
}

test('a chosen margin is kept, and shared evenly', async ({ page }) => {
  await openBook(page, { fontSize: '28', firstDimensionMargin: '30' }, Array.from({ length: 20 }, () => LONG));
  const { left, right } = await sides(page);
  expect(Math.abs(left - right)).toBeLessThan(3);
  expect(left).toBeGreaterThan(44);
});

test('no page holds fewer lines than without it, and the first furigana is inside', async ({ page, browser }) => {
  const paragraphs = Array.from({ length: 80 }, () => RUBY);
  await openBook(page, { fontSize: '31' }, paragraphs);
  const plain = await (await browser.newContext({ viewport: { width: 411, height: 890 } })).newPage();
  await openBook(plain, { fontSize: '31' }, paragraphs, false);
  expect((await sides(page)).lines).toBeGreaterThanOrEqual((await sides(plain)).lines);
  const inside = await page.evaluate(() => {
    const furigana = document.querySelector('.book-content rt').getBoundingClientRect();
    return furigana.right <= document.querySelector('.book-content').getBoundingClientRect().right;
  });
  expect(inside).toBe(true);
  await plain.context().close();
});

test('horizontal and scrolled books are left as they are', async ({ page }) => {
  await openBook(page, { writingMode: 'horizontal-tb' }, [LONG]);
  expect(await page.evaluate(() => document.getElementById('honmani-page-centre')?.textContent || '')).toBe('');
});
