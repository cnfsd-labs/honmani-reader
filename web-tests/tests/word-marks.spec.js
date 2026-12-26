// @ts-check
const path = require('node:path');
const { test, expect } = require('@playwright/test');

const ASSETS = path.join(__dirname, '../../shared/assets/honmani');

/** Opens a ttu-like book page (/b) with `body` inside .book-content and returns the marks requests. */
async function openBook(page, body) {
  await page.addInitScript({ path: path.join(ASSETS, 'text.js') });
  await page.addInitScript(() => {
    window.__messages = [];
    window.honmani = { postMessage: (message) => window.__messages.push(JSON.parse(message)), addEventListener: (type, listener) => (window.__listener = listener) };
  });
  await page.addInitScript({ path: path.join(ASSETS, 'word-marks.js') });
  await page.route('**/*', (route) =>
    route.fulfill({
      contentType: 'text/html',
      body: `<!doctype html><meta charset="utf-8"><body style="font-family: IPAGothic"><div class="book-content">${body}</div>`,
    }),
  );
  await page.goto('http://localhost:9/b?id=1');
  await expect.poll(() => page.evaluate(() => window.__messages.length)).toBeGreaterThan(0);
  return page.evaluate(() => window.__messages.filter((m) => m.type === 'marks.request').flatMap((m) => m.blocks.map((b) => b.text)));
}

test('a line break in the source is a space: it does not split a word in the marks request', async ({ page }) => {
  const texts = await openBook(page, '<p>彼は東京\nに住む。</p><p style="white-space: pre-line">雨が\n降る。</p>');
  expect(texts).toEqual(['彼は東京 に住む。', '雨が\n降る。']);
});

test('a gaiji picture is one placeholder character: no word runs across it, and marks land after it', async ({ page }) => {
  const gif = 'data:image/gif;base64,R0lGODlhAQABAAAAACH5BAEKAAEALAAAAAABAAEAAAICTAEAOw==';
  const texts = await openBook(page, `<p>東<img class="gaiji" src="${gif}" width="24" height="24">京都に行く。</p>`);
  expect(texts).toEqual(['東\uFFFC京都に行く。']);

  const id = await page.evaluate(() => window.__messages.find((m) => m.type === 'marks.request').blocks[0].id);
  await page.evaluate((id) => {
    const request = window.__messages.find((m) => m.type === 'marks.request');
    window.__listener({ data: JSON.stringify({ type: 'marks', requestId: request.requestId, color: '#336699', blocks: [{ id, marks: [[2, 2, 0]] }] }) });
  }, id);
  const marked = () => page.evaluate(() => [...(CSS.highlights.get('honmani-learning') ?? [])].map((range) => range.toString()));
  await expect.poll(marked).toEqual(['京都']);
});

/** The ranges of the due highlight, and the page's mark style. */
const dueMarked = (page) => page.evaluate(() => [...(CSS.highlights.get('honmani-due') ?? [])].map((range) => range.toString()));
const markRequest = (page) => page.evaluate(() => window.__messages.find((m) => m.type === 'marks.request'));

/** Answers the first marks request with `marks` for its first block. */
async function answer(page, marks, color = '#ffc400') {
  await page.evaluate(([marks, color]) => {
    const request = window.__messages.find((m) => m.type === 'marks.request');
    window.__listener({ data: JSON.stringify({ type: 'marks', requestId: request.requestId, color, blocks: [{ id: request.blocks[0].id, marks }] }) });
  }, [marks, color]);
}

/** A screenshot of the paragraph. */
const picture = (page) => page.locator('p').first().screenshot({ animations: 'disabled' });

test('a word due for review gets its own tint', async ({ page }) => {
  await openBook(page, '<p style="font-size: 32px">彼は東京に住む。</p>');
  const request = await markRequest(page);
  expect(request.dueMarks).toBe(true);

  // 東京 is due (the app sends the due mark instead of the Learning one).
  await answer(page, [[2, 2, 4]]);
  await expect.poll(() => dueMarked(page)).toEqual(['東京']);
  await page.waitForTimeout(400);
  const css = await page.evaluate(() => document.getElementById('honmani-marks-style').textContent);
  expect(css).toMatch(/::highlight\(honmani-due\) \{ background-color: rgba\(/);
});

test('a nearly known word gets a fainter tint than one just met', async ({ page }) => {
  await openBook(page, '<p style="font-size: 32px">彼は東京に住む。</p>');
  await answer(page, [[2, 2, 5], [5, 2, 0]]);
  const marked = (name) => page.evaluate((name) => [...(CSS.highlights.get(name) ?? [])].map((range) => range.toString()), name);
  await expect.poll(() => marked('honmani-familiar')).toEqual(['東京']);
  await expect.poll(() => marked('honmani-learning')).toEqual(['住む']);
  const css = await page.evaluate(() => document.getElementById('honmani-marks-style').textContent);
  const alpha = (name) => Number(new RegExp(`${name}\\) \\{ background-color: rgba\\([^)]*, ([\\d.]+)\\)`).exec(css)[1]);
  expect(alpha('honmani-familiar')).toBeGreaterThan(0);
  expect(alpha('honmani-familiar')).toBeLessThan(alpha('honmani-learning'));
});

// Amber, unless the accent is near amber (the default yellow): then blue.
for (const [name, background, color, accent, red] of [
  ['light', '#ffffff', '#000000', '#ffc400', 60],
  ['dark', '#000000', '#ffffff', '#ffc400', 60],
  ['dark', '#000000', '#ffffff', '#8f66f6', 230],
]) {
  test(`the due tint is drawn on a ${name} page with the accent ${accent}`, async ({ page }) => {
    await openBook(page, '<p style="font-size: 32px; margin: 20px">彼は東京に住む。</p>');
    await page.evaluate(([background, color]) => {
      document.body.style.background = background;
      document.body.style.color = color;
    }, [background, color]);
    const before = await picture(page);
    await answer(page, [[2, 2, 4]], accent);
    await expect.poll(() => dueMarked(page)).toEqual(['東京']);
    await page.waitForTimeout(400);
    // The tint changes pixels of the paragraph (it is drawn, not just set).
    expect((await picture(page)).equals(before)).toBe(false);
    const css = await page.evaluate(() => document.getElementById('honmani-marks-style').textContent);
    expect(Number(/::highlight\(honmani-due\) \{[^}]*rgba\((\d+),/.exec(css)[1])).toBe(red);
  });
}

test('with the due switch off the page neither asks for nor draws a due mark', async ({ page }) => {
  await page.addInitScript(() => window.localStorage.setItem('honmaniMarkDue', '0'));
  await openBook(page, '<p>彼は東京に住む。</p>');
  expect((await markRequest(page)).dueMarks).toBe(false);
  // Even if the app answered with one, it is not drawn.
  await answer(page, [[2, 2, 0], [2, 2, 4]]);
  await expect.poll(() => page.evaluate(() => [...(CSS.highlights.get('honmani-learning') ?? [])].length)).toBe(1);
  expect(await dueMarked(page)).toEqual([]);
});

/** The ranges of the Learning highlight. */
const learningMarked = (page) => page.evaluate(() => [...(CSS.highlights.get('honmani-learning') ?? [])].map((range) => range.toString()));

test('a Known word looked up again stays Known instead of taking the Learning tint', async ({ page }) => {
  await openBook(page, '<p>彼は東京に住む。</p>');
  await answer(page, [[2, 2, 2]]);
  await page.waitForTimeout(100);
  await page.evaluate(() => {
    const node = document.querySelector('p').firstChild;
    const range = document.createRange();
    range.setStart(node, 2);
    range.setEnd(node, 4);
    window.dispatchEvent(new CustomEvent('honmani-looked-up', { detail: { ranges: [range], color: '#336699' } }));
  });
  await page.waitForTimeout(100);
  expect(await learningMarked(page)).toEqual([]);
});

test('a paragraph whose text nodes are replaced is asked about again, so its marks come back', async ({ page }) => {
  await openBook(page, '<p>彼は東京に住む。</p>');
  await answer(page, [[2, 2, 0]]);
  await expect.poll(() => learningMarked(page)).toEqual(['東京']);
  const requests = () => page.evaluate(() => window.__messages.filter((m) => m.type === 'marks.request').length);
  expect(await requests()).toBe(1);
  await page.evaluate(() => {
    const p = document.querySelector('p');
    p.replaceChildren(document.createTextNode(p.textContent));
  });
  await expect.poll(requests).toBe(2);
  await page.evaluate(() => {
    const request = window.__messages.filter((m) => m.type === 'marks.request')[1];
    window.__listener({ data: JSON.stringify({ type: 'marks', requestId: request.requestId, color: '#ffc400', blocks: [{ id: request.blocks[0].id, marks: [[2, 2, 0]] }] }) });
  });
  await expect.poll(async () => (await learningMarked(page)).filter(Boolean)).toEqual(['東京']);
});

/** Many short paragraphs, more than the screen and the distance asked about ahead of it hold. */
const manyParagraphs = Array.from({ length: 300 }, (_, i) => `<p>第${i + 1}段落。彼は東京に住む。</p>`).join('');

/** The text of every block asked about so far. */
const requestedTexts = (page) =>
  page.evaluate(() => window.__messages.filter((m) => m.type === 'marks.request').flatMap((m) => m.blocks.map((b) => b.text)));

test('a reset asks again about the same paragraphs near the screen, without watching every paragraph anew', async ({ page }) => {
  await page.addInitScript(() => {
    window.__observeCalls = 0;
    const observe = IntersectionObserver.prototype.observe;
    IntersectionObserver.prototype.observe = function (target) {
      window.__observeCalls++;
      return observe.call(this, target);
    };
  });
  await openBook(page, manyParagraphs);
  await page.waitForTimeout(1_000);
  const first = await requestedTexts(page);
  // Only the paragraphs near the screen were asked about.
  expect(first.length).toBeGreaterThan(5);
  expect(first.length).toBeLessThan(300);

  // A lookup changed the reader's words.
  const before = first.length;
  await page.evaluate(() => {
    window.__observeCalls = 0;
    window.__listener({ data: JSON.stringify({ type: 'marks.reset' }) });
  });
  await page.waitForTimeout(1_000);
  const again = (await requestedTexts(page)).slice(before);
  expect(new Set(again)).toEqual(new Set(first));
  expect(again).toHaveLength(first.length);
  // Nothing was observed again: the browser did not have to report all 300 paragraphs.
  expect(await page.evaluate(() => window.__observeCalls)).toBe(0);
});

test('marks for paragraphs off screen are drawn at once; only those on screen fade in', async ({ page }) => {
  await openBook(page, manyParagraphs);
  await page.waitForTimeout(500);
  const result = await page.evaluate(() => {
    const blocks = window.__messages
      .filter((m) => m.type === 'marks.request')
      .flatMap((m) => m.blocks.map((b) => ({ ...b, requestId: m.requestId })));
    const paragraph = (text) => [...document.querySelectorAll('p')].find((p) => p.textContent === text);
    const below = blocks.filter((b) => paragraph(b.text).getBoundingClientRect().top >= innerHeight);
    const onScreen = blocks[0];
    const offScreen = below[below.length - 1];
    const answers = new Map();
    for (const b of [onScreen, offScreen]) {
      if (!answers.has(b.requestId)) answers.set(b.requestId, []);
      answers.get(b.requestId).push({ id: b.id, marks: [[b.text.indexOf('東京'), 2, 0]] });
    }
    for (const [requestId, answered] of answers) {
      window.__listener({ data: JSON.stringify({ type: 'marks', requestId, color: '#336699', blocks: answered }) });
    }
    const paragraphsOf = (name) => [...(CSS.highlights.get(name) ?? [])].map((range) => range.startContainer.data.split('。')[0]);
    return {
      below: below.length,
      onScreen: onScreen.text.split('。')[0],
      offScreen: offScreen.text.split('。')[0],
      fresh: paragraphsOf('honmani-learning-fresh'),
      settled: paragraphsOf('honmani-learning'),
    };
  });
  expect(result.below).toBeGreaterThan(0);
  expect(result.fresh).toEqual([result.onScreen]);
  expect(result.settled).toEqual([result.offScreen]);
  // The fade ends with both among the settled marks.
  await expect.poll(() => page.evaluate(() => CSS.highlights.get('honmani-learning').size)).toBe(2);
});
