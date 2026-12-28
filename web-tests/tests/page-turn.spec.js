// @ts-check
/**
 * page-turn.js on the real ッツ Ebook Reader build: which way the new page glides in, and that
 * nothing moves while it is off, in e-ink mode or with reduced motion.
 *
 * Needs the ttu build produced by `./gradlew :app:buildTtu` (or set TTU_DIR).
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

const book = {
  name: 'long.epub',
  mimeType: 'application/epub+zip',
  buffer: buildEpub({ title: '長い話', paragraphs: Array.from({ length: 80 }, () => '吾輩は猫である。名前はまだ無い。どこで生れたかとんと見当がつかぬ。') }),
};

/** Opens the book with [settings]; the page notes where each animated page starts from. */
async function openBook(page, settings) {
  await page.addInitScript((settings) => {
    window.__turns = [];
    window.honmani = { postMessage: () => {}, onmessage: null };
    for (const [key, value] of Object.entries(settings)) localStorage.setItem(key, value);
    const animate = Element.prototype.animate;
    Element.prototype.animate = function (frames, options) {
      if (this.classList.contains('book-content-container')) window.__turns.push(parseFloat(frames[0].translate));
      return animate.call(this, frames, options);
    };
  }, settings);
  for (const script of ['text.js', 'ttu-defaults.js', 'page-turn.js']) {
    await page.addInitScript({ path: path.join(ASSETS, script) });
  }
  await page.goto(`${server.url}/manage`);
  await page.locator('input[type=file][accept*="epub"]').first().setInputFiles(book);
  await page.getByText('長い話').first().click();
  await page.waitForURL(/\/b\?id=\d+/);
  await expect(page.locator('.book-content p').first()).toBeVisible();
  await page.waitForTimeout(1_200);
}

/** Turns three pages and one back. */
async function turnPages(page) {
  for (const key of ['PageDown', 'PageDown', 'PageDown', 'PageUp']) {
    await page.keyboard.press(key);
    await page.waitForTimeout(key === 'PageUp' ? 300 : 900);
  }
  return page.evaluate(() => window.__turns);
}

test('vertical pages glide in from the left, and back from the right', async ({ page }) => {
  await openBook(page, { honmaniPageTurn: '1', writingMode: 'vertical-rl', viewMode: 'paginated' });
  const turns = await turnPages(page);
  expect(turns.length).toBe(4);
  expect(turns.at(-1)).toBeGreaterThan(0);
  expect(turns.slice(0, -1).every((from) => from < 0)).toBe(true);
  // Nothing is left behind.
  await page.waitForTimeout(300);
  expect(await page.locator('.book-content-container').evaluate((e) => getComputedStyle(e).opacity)).toBe('1');
});

test('horizontal pages glide in from the right', async ({ page }) => {
  await openBook(page, { honmaniPageTurn: '1', writingMode: 'horizontal-tb', viewMode: 'paginated' });
  const turns = await turnPages(page);
  expect(turns[0]).toBeGreaterThan(0);
  expect(turns.at(-1)).toBeLessThan(0);
});

for (const [name, settings, reduced] of [
  ['while it is off', {}, false],
  ['in e-ink mode', { honmaniPageTurn: '1', honmaniEInk: '1' }, false],
  ['with reduced motion', { honmaniPageTurn: '1' }, true],
]) {
  test(`nothing moves ${name}`, async ({ page }) => {
    if (reduced) await page.emulateMedia({ reducedMotion: 'reduce' });
    await openBook(page, { viewMode: 'paginated', ...settings });
    expect(await turnPages(page)).toEqual([]);
  });
}
