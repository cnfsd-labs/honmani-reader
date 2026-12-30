// @ts-check
const path = require('node:path');
const { test, expect } = require('@playwright/test');

const BRIDGE = path.join(__dirname, '../../shared/assets/honmani/tap-bridge.js');
const TEXT = path.join(__dirname, '../../shared/assets/honmani/text.js');
const FIXTURE = 'file://' + path.join(__dirname, '../fixtures/book.html');

test.beforeEach(async ({ page }) => {
  await page.addInitScript({ path: TEXT });
  // Stand-in for the object WebViewCompat.addWebMessageListener injects.
  await page.addInitScript(() => {
    window.__messages = [];
    window.honmani = { postMessage: (message) => window.__messages.push(JSON.parse(message)), onmessage: null };
  });
  // Same timing as WebViewCompat.addDocumentStartJavaScript.
  await page.addInitScript({ path: BRIDGE });
  await page.goto(FIXTURE);
});

/** Center of the `occurrence`-th match of `char` in the element's own text nodes (rt excluded). */
async function charCenter(page, selector, char, occurrence = 0) {
  return page.evaluate(
    ({ selector, char, occurrence }) => {
      const walker = document.createTreeWalker(document.querySelector(selector), NodeFilter.SHOW_TEXT);
      let seen = 0;
      for (let node = walker.nextNode(); node; node = walker.nextNode()) {
        if (node.parentElement.closest('rt, rp')) continue;
        for (let i = node.data.indexOf(char); i >= 0; i = node.data.indexOf(char, i + 1)) {
          if (seen++ === occurrence) {
            const range = document.createRange();
            range.setStart(node, i);
            range.setEnd(node, i + char.length);
            // First non-empty box; see charRects() in tap-bridge.js.
            const rect = Array.from(range.getClientRects()).find((r) => r.width > 0 && r.height > 0);
            return { x: rect.left + rect.width / 2, y: rect.top + rect.height / 2 };
          }
        }
      }
      throw new Error(`"${char}" not found in ${selector}`);
    },
    { selector, char, occurrence },
  );
}

async function tapChar(page, selector, char, occurrence = 0) {
  const { x, y } = await charCenter(page, selector, char, occurrence);
  await page.mouse.click(x, y);
}

// The haptic cues of a long press ("reader.longPress", "reader.longPressExtend") are checked on their own; lookups are what the rest asserts.
const allMessages = (page) => page.evaluate(() => window.__messages);
const messages = (page) =>
  page.evaluate(() => window.__messages.filter((m) => m.type !== 'reader.longPress' && m.type !== 'reader.longPressExtend' && m.type !== 'lookup.marked'));

test('vertical text: scans forward from the tapped character, skipping furigana', async ({ page }) => {
  await tapChar(page, '#v1', '吾');

  expect(await messages(page)).toEqual([
    {
      type: 'lookup',
      text: '吾輩は猫である。名前はまだ無い。」',
      sentence: '「吾輩は猫である。',
      sentenceOffset: 1,
      tap: 1,
      ruby: [{ start: 3, end: 4, reading: 'ねこ' }],
    },
  ]);
});

test('sends furigana of ruby words in the scanned text: joint, per character and with <rb>', async ({ page }) => {
  await tapChar(page, '#h3', '漢');

  const [message] = await messages(page);
  expect(message.text).toBe('漢字と東京と明日。');
  expect(message.ruby).toEqual([
    { start: 0, end: 2, reading: 'かんじ' },
    { start: 3, end: 4, reading: 'とう' },
    { start: 4, end: 5, reading: 'きょう' },
    { start: 6, end: 8, reading: 'あした' },
  ]);
});

test('leaves out furigana of a ruby word tapped in the middle', async ({ page }) => {
  await tapChar(page, '#h3', '字');

  const [message] = await messages(page);
  expect(message.text).toBe('字と東京と明日。');
  expect(message.ruby.map((span) => span.reading)).toEqual(['とう', 'きょう', 'あした']);
});

test('a tap inside a ruby base offers the whole base with its reading', async ({ page }) => {
  await tapChar(page, '#h3', '字');
  const [message] = await messages(page);
  expect(message.rubyBase).toEqual({ before: '漢', end: 1, reading: 'かんじ' });

  // The app looked the whole base up: the mark starts at its first character.
  await reply(page, { type: 'highlight', length: 2, fromRubyBase: true });
  expect(await highlighted(page)).toEqual(['漢字']);
  // It did not: the mark starts at the tapped character.
  await reply(page, { type: 'highlight', length: 2 });
  expect(await highlighted(page)).toEqual(['字', 'と']);
});

test('a tap inside a word: the furigana before it goes along and the mark can begin earlier', async ({ page }) => {
  await tapChar(page, '#h3', '京');
  const [message] = await messages(page);
  // 漢字と東京と: 京 is the fifth character.
  expect(message.rubyBefore).toEqual([
    { start: -4, end: -2, reading: 'かんじ' },
    { start: -1, end: 0, reading: 'とう' },
  ]);
  await reply(page, { type: 'highlight', length: 2, back: 1 });
  expect((await highlighted(page)).join('')).toBe('東京');
  // Earlier than the text goes: from the tapped character.
  await reply(page, { type: 'highlight', length: 1, back: 40 });
  expect(await highlighted(page)).toEqual(['京']);
  // Another word of the sentence, chosen in the panel, begins later.
  await reply(page, { type: 'highlight', length: 1, back: -1 });
  expect(await highlighted(page)).toEqual(['と']);
});

test('no ruby base is offered for a tap on its first character or on per-character furigana', async ({ page }) => {
  await tapChar(page, '#h3', '漢');
  await tapChar(page, '#h3', '京');
  await tapChar(page, '#h3', '日');
  const [first, perCharacter, withRb] = await messages(page);
  expect(first).not.toHaveProperty('rubyBase');
  expect(perCharacter).not.toHaveProperty('rubyBase');
  expect(withRb.rubyBase).toEqual({ before: '明', end: 1, reading: 'あした' });
});

test('sends no ruby field without furigana in the scanned text', async ({ page }) => {
  await tapChar(page, '#v2', 'ど');

  const [message] = await messages(page);
  expect(message).not.toHaveProperty('ruby');
});

test('tapping ruby base text starts at the base, not the furigana', async ({ page }) => {
  await tapChar(page, '#v1', '猫');

  const [message] = await messages(page);
  expect(message.text).toBe('猫である。名前はまだ無い。」');
  expect(message.sentence).toBe('「吾輩は猫である。');
  expect(message.sentenceOffset).toBe(4);
});

test('taps on ruby still work when the page cancels the click, as ttu does', async ({ page }) => {
  await page.evaluate(() => {
    for (const ruby of document.querySelectorAll('ruby')) {
      ruby.addEventListener('click', (event) => {
        event.preventDefault();
        event.stopImmediatePropagation();
        ruby.classList.add('reveal-rt');
      });
    }
  });

  await tapChar(page, '#v1', '猫');

  const [message] = await messages(page);
  expect(message.text).toBe('猫である。名前はまだ無い。」');
  // The page's own handler still ran.
  expect(await page.locator('#v1 ruby').getAttribute('class')).toBe('reveal-rt');
});

test('sentence includes closing quote and stops at the paragraph', async ({ page }) => {
  await tapChar(page, '#v1', '名');

  const [message] = await messages(page);
  expect(message.text).toBe('名前はまだ無い。」');
  expect(message.sentence).toBe('名前はまだ無い。」');
  expect(message.sentenceOffset).toBe(0);
});

test('the app can change what ends a sentence', async ({ page }) => {
  await page.evaluate(() => {
    window.honmaniSentenceEnds = 'は';
  });
  await tapChar(page, '#v1', '名');

  const [message] = await messages(page);
  expect(message.sentence).toBe('猫である。名前は');
  expect(message.sentenceOffset).toBe(5);
});

test('sends the sentence before the tapped one, within the paragraph', async ({ page }) => {
  await tapChar(page, '#v1', '名');
  await tapChar(page, '#h4', '風');
  await tapChar(page, '#v1', '吾');

  const [second, lineBreak, first] = await messages(page);
  // The opening quote belongs to the sentence it starts, as in "sentence" itself.
  expect(second.previousSentence).toBe('「吾輩は猫である。');
  // A line break ends a sentence.
  expect(lineBreak.previousSentence).toBe('雨ニモマケズ');
  // Nothing before the first sentence of a paragraph: the field is left out.
  expect(first).not.toHaveProperty('previousSentence');
});

test('a word after a quoted sentence starts its sentence after the closing quote', async ({ page }) => {
  await page.evaluate(() => (document.querySelector('#h2').textContent = '「行く。」と言った。'));

  await tapChar(page, '#h2', '言');

  const [message] = await messages(page);
  expect(message.sentence).toBe('と言った。');
  expect(message.sentenceOffset).toBe(1);
  expect(message.previousSentence).toBe('「行く。」');
});

test('the sentence before is cut to its last 200 characters', async ({ page }) => {
  await page.evaluate(() => {
    document.querySelector('#h2').textContent = `${'あ'.repeat(300)}。ここです。`;
    // The long paragraph pushes the tapped sentence below the screen.
    window.scrollTo(0, 1000);
  });

  await tapChar(page, '#h2', 'こ');

  const [message] = await messages(page);
  expect(message.sentence).toBe('ここです。');
  expect(message.previousSentence).toBe('あ'.repeat(199) + '。');
});

test('a long sentence is cut to a window without splitting a surrogate pair', async ({ page }) => {
  await page.evaluate(() => {
    // Pairs from index 0: the window starts (601 - 200) on the low half of a pair and would end
    // (after the shift) between the halves of the pair at 801.
    document.querySelector('#h2').textContent = `${'\u{20B9F}'.repeat(300)}あこ${'ん'.repeat(199)}\u{20B9F}${'ん'.repeat(50)}`;
    const node = document.querySelector('#h2').firstChild;
    const range = document.createRange();
    range.setStart(node, 601);
    range.setEnd(node, 602);
    window.scrollTo(0, window.scrollY + range.getBoundingClientRect().top - 300);
  });

  await tapChar(page, '#h2', 'こ');

  const [message] = await messages(page);
  const lone = /[\uD800-\uDBFF](?![\uDC00-\uDFFF])|(?<![\uD800-\uDBFF])[\uDC00-\uDFFF]/;
  expect(message.sentence).not.toMatch(lone);
  expect(message.sentence.startsWith('\u{20B9F}')).toBe(true);
  expect(message.sentence.length).toBeLessThanOrEqual(400);
  expect(message.sentence[message.sentenceOffset]).toBe('こ');
});

test('scan text is capped at 20 characters', async ({ page }) => {
  await tapChar(page, '#v2', 'ど');

  const [message] = await messages(page);
  expect(Array.from(message.text)).toHaveLength(17);
  expect(message.text).toBe('どこで生れたかとんと見当がつかぬ。');
});

test('horizontal text works and rp/rt are skipped', async ({ page }) => {
  await tapChar(page, '#h1', '読');

  const [message] = await messages(page);
  expect(message.text).toBe('読みませんでした。リンク');
  expect(message.sentence).toBe('昨日は本を読みませんでした。');
  expect(message.sentenceOffset).toBe(5);
});

test('a tap on an opening bracket looks up the word after it and marks only that', async ({ page }) => {
  await tapChar(page, '#v1', '「');

  const [message] = await messages(page);
  expect(message.text).toBe('吾輩は猫である。名前はまだ無い。」');
  expect(message.sentence).toBe('「吾輩は猫である。');
  expect(message.sentenceOffset).toBe(1);
  expect(message.ruby).toEqual([{ start: 3, end: 4, reading: 'ねこ' }]);

  await reply(page, { type: 'highlight', length: 2 });
  expect(await highlighted(page)).toEqual(['吾輩']);
});

test('a line break ends the scanned text and the sentence', async ({ page }) => {
  await tapChar(page, '#h4', '風');

  const [message] = await messages(page);
  expect(message.text).toBe('風ニモマケズ');
  expect(message.sentence).toBe('風ニモマケズ');
  expect(message.sentenceOffset).toBe(0);
  expect(message.ruby).toBeUndefined();

  // Furigana after a line break still lines up with the text.
  await tapChar(page, '#h4', '雪');
  const [, next] = await messages(page);
  expect(next.text).toBe('雪ニモ');
  expect(next.ruby).toEqual([{ start: 0, end: 1, reading: 'ゆき' }]);
});

test('a <br> inside furigana is no line break in the text (as the word marks count it)', async ({ page }) => {
  await page.evaluate(() => {
    const p = document.createElement('p');
    p.id = 'rtbr';
    p.innerHTML = '前の<ruby>漢字<rt>かん<br>じ</rt></ruby>を読む。';
    document.querySelector('#horizontal').prepend(p);
  });
  await tapChar(page, '#rtbr', '漢');
  const [message] = await messages(page);
  expect(message.text).toBe('漢字を読む。');
  expect(message.sentence).toBe('前の漢字を読む。');
  expect(message.sentenceOffset).toBe(2);
});

test('a line break in the source is a space, not the end of the text or the sentence', async ({ page }) => {
  await page.evaluate(() => {
    document.querySelector('#horizontal').insertAdjacentHTML(
      'afterbegin',
      '<p id="nl">彼は東京\nに住む。</p><p id="tabs">猫が\t\r\n鳴く。</p>' +
        '<p id="keep" style="white-space: pre-line">雨が\n降る。</p>',
    );
  });
  await tapChar(page, '#nl', '彼');
  await tapChar(page, '#tabs', '猫');
  // A source that keeps its line breaks (white-space: pre-line) still breaks there.
  await tapChar(page, '#keep', '雨');

  const [source, tabs, kept] = await messages(page);
  expect(source.text).toBe('彼は東京 に住む。');
  expect(source.sentence).toBe('彼は東京 に住む。');
  expect(tabs.text).toBe('猫が  鳴く。');
  expect(kept.text).toBe('雨が');
});

test('a gaiji picture ends the scanned text, and the text after it still lines up', async ({ page }) => {
  await page.evaluate(() => {
    const gif = 'data:image/gif;base64,R0lGODlhAQABAAAAACH5BAEKAAEALAAAAAABAAEAAAICTAEAOw==';
    document.querySelector('#horizontal').insertAdjacentHTML(
      'afterbegin',
      `<p id="gj">東<img class="gaiji" src="${gif}" width="24" height="24">京都に行く。</p>`,
    );
  });
  await tapChar(page, '#gj', '東');
  await tapChar(page, '#gj', '京');

  const [before, after] = await messages(page);
  expect(before.text).toBe('東');
  expect(before.sentence).toBe('東\u3013京都に行く。');
  expect(before.sentenceOffset).toBe(0);
  expect(after.text).toBe('京都に行く。');
  expect(after.sentenceOffset).toBe(2);

  await reply(page, { type: 'highlight', length: 2 });
  expect(await highlighted(page)).toEqual(['京都']);
});

test('a tap is looked up when the finger goes up, also when its click never comes (it stopped a fling)', async ({ page }) => {
  const { x, y } = await charCenter(page, '#v2', 'ど');
  // Pointer events only, as Chromium sends for a tap right after a page swipe.
  await page.evaluate(({ x, y }) => {
    const target = document.elementFromPoint(x, y);
    const init = { bubbles: true, cancelable: true, clientX: x, clientY: y, isPrimary: true, pointerId: 1 };
    target.dispatchEvent(new PointerEvent('pointerdown', init));
    target.dispatchEvent(new PointerEvent('pointerup', init));
  }, { x, y });
  // At once: no waiting for a click.
  expect(await messages(page)).toHaveLength(1);
  expect((await messages(page))[0].text).toBe('どこで生れたかとんと見当がつかぬ。');
});

test('a click without a tap before it (a keyboard, an accessibility service) is looked up', async ({ page }) => {
  const { x, y } = await charCenter(page, '#v2', 'ど');
  await page.evaluate(({ x, y }) => {
    document.elementFromPoint(x, y).dispatchEvent(new MouseEvent('click', { bubbles: true, clientX: x, clientY: y }));
  }, { x, y });
  expect(await messages(page)).toHaveLength(1);
});

test('a tap with its click is looked up once; a swipe is no tap', async ({ page }) => {
  await tapChar(page, '#v2', 'ど');
  await page.waitForTimeout(500);
  expect(await messages(page)).toHaveLength(1);

  const { x, y } = await charCenter(page, '#v2', 'こ');
  await page.evaluate(({ x, y }) => {
    const target = document.elementFromPoint(x, y);
    const at = (dx) => ({ bubbles: true, clientX: x + dx, clientY: y, isPrimary: true, pointerId: 1 });
    target.dispatchEvent(new PointerEvent('pointerdown', at(0)));
    target.dispatchEvent(new PointerEvent('pointerup', at(80)));
  }, { x, y });
  await page.waitForTimeout(500);
  expect(await messages(page)).toHaveLength(1);
});

test('a tap on furigana looks up the word it reads, from the start of its base', async ({ page }) => {
  await page.click('#v1 rt');
  await page.click('#h3 rt >> nth=2');

  const [cat, tomorrow] = await messages(page);
  expect(cat.text).toBe('猫である。名前はまだ無い。」');
  expect(cat.ruby).toEqual([{ start: 0, end: 1, reading: 'ねこ' }]);
  // Per-character furigana: きょう reads 京 only.
  expect(tomorrow.text).toBe('京と明日。');

  await reply(page, { type: 'highlight', length: 1 });
  expect(await highlighted(page)).toEqual(['京']);
});

test('characters outside the BMP are kept whole', async ({ page }) => {
  await tapChar(page, '#h2', '𠮟');

  const [message] = await messages(page);
  expect(message.text).toBe('𠮟られた。');
});

test('a tap on an anchor without href is book text; a link is not', async ({ page }) => {
  await page.evaluate(() => {
    document.querySelector('#h2').innerHTML = '<a id="anchor">アンカー</a>の文。';
  });
  await tapChar(page, '#anchor', 'ン');

  const lookups = (await messages(page)).filter((message) => message.type === 'lookup');
  expect(lookups.map((message) => message.text)).toEqual(['ンカーの文。']);
});

test('taps on links, empty space and non-book text start no lookup', async ({ page }) => {
  await tapChar(page, '#h1', 'リ');
  await page.click('#blank');
  await page.mouse.click(5, 5);
  await tapChar(page, '#outside', '本');

  const types = (await messages(page)).map((message) => message.type);
  expect(types).not.toContain('lookup');
});

test('a tap on book content that is not text asks the app to close the panel', async ({ page }) => {
  await page.click('#blank');
  await tapChar(page, '#outside', '本');
  await tapChar(page, '#h1', 'リ');

  // Blank space is book content but no text; outside text and links are neither.
  expect(await messages(page)).toEqual([{ type: 'dismiss' }]);
});

test('a tap on punctuation or a symbol that starts no word looks nothing up; a word still does', async ({ page }) => {
  await page.evaluate(() => {
    document.querySelector('#h2').textContent = '、私が小さいとき。・★猫…';
  });
  for (const char of ['、', '。', '・', '★', '…']) await tapChar(page, '#h2', char);
  expect((await messages(page)).map((message) => message.type)).toEqual(['dismiss', 'dismiss', 'dismiss', 'dismiss', 'dismiss']);

  await tapChar(page, '#h2', '私');
  const lookups = (await messages(page)).filter((message) => message.type === 'lookup');
  expect(lookups.map((message) => message.text)).toEqual(['私が小さいとき。・★猫…']);
});

/** Sends a reply as the app would, through the handler the bridge installed. */
async function reply(page, message) {
  await page.evaluate((message) => window.honmani.onmessage({ data: JSON.stringify(message) }), message);
}

const highlighted = (page) =>
  page.evaluate(() => {
    const highlight = CSS.highlights.get('honmani-lookup');
    return highlight ? Array.from(highlight).map((range) => range.toString()) : null;
  });

test('the app can highlight the matched text, skipping furigana, and clear it', async ({ page }) => {
  await tapChar(page, '#v1', '猫');
  await reply(page, { type: 'highlight', length: 3 });

  // 猫 is ruby base text; ねこ is skipped and the mark continues into the next text node.
  expect(await highlighted(page)).toEqual(['猫', 'であ']);
  const style = await page.evaluate(() => document.getElementById('honmani-style')?.textContent);
  expect(style).toContain('::highlight(honmani-lookup)');

  await reply(page, { type: 'clear' });
  expect(await highlighted(page)).toBeNull();
});

test('a highlight answering an older tap is ignored; one for the latest tap is drawn', async ({ page }) => {
  await tapChar(page, '#h2', '𠮟');
  await tapChar(page, '#h1', '昨');
  const taps = (await messages(page)).filter((message) => message.type === 'lookup').map((m) => m.tap);
  expect(taps).toEqual([1, 2]);

  await reply(page, { type: 'highlight', length: 2, tap: 1 });
  expect(await highlighted(page)).toBeNull();
  await reply(page, { type: 'highlight', length: 2, tap: 2 });
  expect(await highlighted(page)).toEqual(['昨日']);
});

test('each tap logs how long its steps took until its mark was painted, once', async ({ page }) => {
  const logs = [];
  page.on('console', (message) => {
    if (message.text().startsWith('honmani tap timing')) logs.push(message.text());
  });
  await tapChar(page, '#v1', '猫');
  await reply(page, { type: 'highlight', length: 3 });
  await expect.poll(() => logs.length).toBe(1);
  expect(logs[0]).toMatch(/^honmani tap timing: tap \+\d+ ms after finger up, message \+\d+, marked \+\d+, painted \+\d+$/);

  // The same mark again (a new accent colour, say) is not a new tap.
  await reply(page, { type: 'highlight', length: 3, color: '#8A5CF5' });
  await page.evaluate(() => new Promise((resolve) => requestAnimationFrame(() => requestAnimationFrame(resolve))));
  expect(logs).toHaveLength(1);
});

test('the highlighted word is announced to the word marks, with its colour', async ({ page }) => {
  await page.evaluate(() => {
    window.__lookedUp = [];
    window.addEventListener('honmani-looked-up', (event) =>
      window.__lookedUp.push({ text: event.detail.ranges.map((range) => range.toString()), color: event.detail.color }),
    );
  });
  await tapChar(page, '#v1', '猫');
  await reply(page, { type: 'highlight', length: 3, color: '#8A5CF5' });

  expect(await page.evaluate(() => window.__lookedUp)).toEqual([{ text: ['猫', 'であ'], color: '#8A5CF5' }]);
});

test('a highlight with learning: false marks the text without announcing honmani-looked-up', async ({ page }) => {
  await page.evaluate(() => {
    window.__lookedUp = [];
    window.addEventListener('honmani-looked-up', (event) => window.__lookedUp.push(event.detail));
  });
  await tapChar(page, '#v1', '猫');
  await reply(page, { type: 'highlight', length: 3, color: '#8A5CF5', learning: false });

  expect(await highlighted(page)).toEqual(['猫', 'であ']);
  expect(await page.evaluate(() => window.__lookedUp)).toEqual([]);
});

test('the highlight takes the app\'s accent colour', async ({ page }) => {
  await tapChar(page, '#v2', 'ど');
  await reply(page, { type: 'highlight', length: 2, color: '#8A5CF5' });
  const style = () => page.evaluate(() => document.getElementById('honmani-style')?.textContent);
  expect(await style()).toContain('rgba(138, 92, 245, 0.4)');

  // Anything but #rrggbb falls back to the default mark.
  await reply(page, { type: 'highlight', length: 2, color: 'red; } body { display: none' });
  expect(await style()).toContain('rgba(255, 196, 0, 0.45)');
  expect(await highlighted(page)).toEqual(['どこ']);
});

test('a new tap replaces the highlight; a blank tap clears it', async ({ page }) => {
  await tapChar(page, '#v2', 'ど');
  await reply(page, { type: 'highlight', length: 2 });
  expect(await highlighted(page)).toEqual(['どこ']);

  await tapChar(page, '#h1', '読');
  await reply(page, { type: 'highlight', length: 1 });
  expect(await highlighted(page)).toEqual(['読']);

  await page.click('#v1 rt');
  expect(await highlighted(page)).toBeNull();
});

test('malformed replies are ignored', async ({ page }) => {
  await tapChar(page, '#v2', 'ど');
  await page.evaluate(() => window.honmani.onmessage({ data: 'not json' }));
  await reply(page, { type: 'highlight', length: 'all' });

  expect(await highlighted(page)).toBeNull();
});

/** Rects of the fallback mark's boxes, or null without the overlay. */
const overlayBoxes = (page) =>
  page.evaluate(() => {
    const overlay = document.getElementById('honmani-highlight-overlay');
    return overlay
      ? Array.from(overlay.children).map((box) => {
          const rect = box.getBoundingClientRect();
          return { left: rect.left, top: rect.top, width: rect.width, height: rect.height };
        })
      : null;
  });

/** WebViews before Chromium 105 (e.g. Android 12 phones that never update it) lack the API. */
const withoutHighlightApi = (page) => page.evaluate(() => delete window.Highlight);

test('without the Custom Highlight API the mark is drawn as boxes over the text', async ({ page }) => {
  await withoutHighlightApi(page);
  await tapChar(page, '#v1', '猫');
  await reply(page, { type: 'highlight', length: 1, color: '#8A5CF5' });

  const boxes = await overlayBoxes(page);
  expect(boxes).toHaveLength(1);
  const cat = await charCenter(page, '#v1', '猫');
  const [box] = boxes;
  expect(cat.x).toBeGreaterThan(box.left);
  expect(cat.x).toBeLessThan(box.left + box.width);
  expect(cat.y).toBeGreaterThan(box.top);
  expect(cat.y).toBeLessThan(box.top + box.height);
  const background = await page.evaluate(
    () => document.getElementById('honmani-highlight-overlay').firstElementChild.style.backgroundColor,
  );
  expect(background).toBe('rgba(138, 92, 245, 0.4)');

  await reply(page, { type: 'clear' });
  expect(await overlayBoxes(page)).toBeNull();
});

test('the fallback mark skips furigana and lets taps through to the book', async ({ page }) => {
  await withoutHighlightApi(page);
  await tapChar(page, '#v1', '猫');
  await reply(page, { type: 'highlight', length: 3 });
  // 猫 and であ are separate text nodes, so two boxes; none for ねこ.
  expect(await overlayBoxes(page)).toHaveLength(2);

  // A tap on the marked text reaches the book and starts a new lookup.
  await tapChar(page, '#v1', 'で');
  const lookups = (await messages(page)).filter((message) => message.type === 'lookup');
  expect(lookups.map((message) => message.text[0])).toEqual(['猫', 'で']);
  expect(await overlayBoxes(page)).toBeNull();
});

test('the fallback mark follows the text when the page scrolls', async ({ page }) => {
  await withoutHighlightApi(page);
  await page.evaluate(() => {
    const spacer = document.createElement('div');
    spacer.style.height = '3000px';
    document.body.appendChild(spacer);
  });
  await tapChar(page, '#v2', 'ど');
  await reply(page, { type: 'highlight', length: 2 });
  const [before] = await overlayBoxes(page);

  await page.evaluate(() => window.scrollBy(0, 40));
  await page.evaluate(() => new Promise((resolve) => requestAnimationFrame(resolve)));
  const [after] = await overlayBoxes(page);
  expect(after.top).toBeCloseTo(before.top - 40, 0);
});

test('no lookup while text is selected', async ({ page }) => {
  await page.evaluate(() => {
    window.localStorage.setItem('honmaniSelectionLookup', '0');
    const range = document.createRange();
    range.selectNodeContents(document.querySelector('#v2'));
    window.getSelection().addRange(range);
  });
  await tapChar(page, '#v2', '生');

  expect(await messages(page)).toEqual([]);
});

test('elements in the book with the script\'s ids are not taken over', async ({ page }) => {
  await page.evaluate(() => {
    document.body.insertAdjacentHTML(
      'afterbegin',
      '<style id="honmani-style" data-book>p { color: red }</style><div id="honmani-highlight-overlay" data-book></div>',
    );
  });
  await tapChar(page, '#v1', '猫');
  await reply(page, { type: 'highlight', length: 3 });

  const book = await page.evaluate(() => ({
    style: document.querySelector('style[data-book]').textContent,
    overlayChildren: document.querySelector('div[data-book]').children.length,
    styles: Array.from(document.querySelectorAll('style')).filter((e) => e.textContent.includes('::highlight(honmani-lookup)')).length,
  }));
  // The book's own elements are untouched; the script made its own.
  expect(book.style).toBe('p { color: red }');
  expect(book.overlayChildren).toBe(0);
  expect(book.styles).toBe(1);
});

/** Selects from (selector's text node `from`, offset) to (node `to`, offset), as a long press and its handles do. */
async function select(page, selector, from, to) {
  await page.evaluate(
    ({ selector, from, to }) => {
      const texts = [];
      const walker = document.createTreeWalker(document.querySelector(selector), NodeFilter.SHOW_TEXT);
      for (let node = walker.nextNode(); node; node = walker.nextNode()) {
        if (!node.parentElement.closest('rt, rp')) texts.push(node);
      }
      const range = document.createRange();
      range.setStart(texts[from[0]], from[1]);
      range.setEnd(texts[to[0]], to[1]);
      const selection = window.getSelection();
      selection.removeAllRanges();
      selection.addRange(range);
    },
    { selector, from, to },
  );
}

// The page looks up a selection 250 ms (SELECTION_SETTLE) after its last change. A timer set in
// the page afterwards, for longer, fires after that one: no guess about how fast the machine is.
const settle = (page) =>
  page.evaluate(() => new Promise((resolve) => requestAnimationFrame(() => setTimeout(resolve, 300))));

test('a selection is looked up once it has settled, with the selected text as the query', async ({ page }) => {
  // 猫である: the ruby base, then the text after it.
  await select(page, '#v1', [1, 0], [2, 3]);
  expect(await messages(page)).toEqual([]);
  await settle(page);

  expect(await messages(page)).toEqual([
    {
      type: 'lookup',
      text: '猫である',
      sentence: '「吾輩は猫である。',
      sentenceOffset: 4,
      tap: 1,
      ruby: [{ start: 0, end: 1, reading: 'ねこ' }],
      selection: true,
    },
  ]);
});

test('a looked-up selection is cleared, so Android shows no handles or toolbar', async ({ page }) => {
  await select(page, '#v2', [0, 0], [0, 3]);
  expect(await page.evaluate(() => window.getSelection().toString())).toBe('どこで');
  await settle(page);

  expect((await messages(page)).length).toBe(1);
  expect(await page.evaluate(() => window.getSelection().isCollapsed)).toBe(true);
});

test('a selection that keeps changing is looked up once, at its final extent', async ({ page }) => {
  await select(page, '#v2', [0, 0], [0, 2]);
  await page.waitForTimeout(150);
  await select(page, '#v2', [0, 0], [0, 4]);
  await settle(page);

  const lookups = await messages(page);
  expect(lookups.map((message) => message.text)).toEqual(['どこで生']);
});

test('the same selection is not looked up twice, a new one after it is', async ({ page }) => {
  await select(page, '#v2', [0, 0], [0, 3]);
  await settle(page);
  await page.evaluate(() => document.dispatchEvent(new Event('selectionchange')));
  await settle(page);
  expect((await messages(page)).length).toBe(1);

  await select(page, '#v2', [0, 3], [0, 5]);
  await settle(page);
  expect((await messages(page)).map((message) => message.text)).toEqual(['どこで', '生れ']);
});

test('a long selection is capped at the 20 characters of a tap', async ({ page }) => {
  await page.evaluate(() => {
    document.querySelector('#h2').textContent = 'あ'.repeat(40);
  });
  await select(page, '#h2', [0, 0], [0, 40]);
  await settle(page);

  const lookups = await messages(page);
  expect(lookups.at(-1).text).toBe('あ'.repeat(20));
});

test('a selection stops at a line break and skips furigana', async ({ page }) => {
  // From 雨ニモ... through the <br> into the next line.
  await select(page, '#h4', [0, 0], [1, 3]);
  await settle(page);

  const [message] = await messages(page);
  expect(message.text).toBe('雨ニモマケズ');
});

test('the switch honmaniSelectionLookup = 0 turns selection lookups off, and the selection stays', async ({ page }) => {
  await page.evaluate(() => window.localStorage.setItem('honmaniSelectionLookup', '0'));
  await select(page, '#v2', [0, 0], [0, 3]);
  await settle(page);

  expect(await messages(page)).toEqual([]);
  expect(await page.evaluate(() => window.getSelection().toString())).toBe('どこで');
});

test('a selection outside the book is not looked up', async ({ page }) => {
  await select(page, '#outside', [0, 0], [0, 3]);
  await settle(page);

  expect(await messages(page)).toEqual([]);
});

test('the app can highlight a selection lookup like a tap', async ({ page }) => {
  await select(page, '#v2', [0, 0], [0, 3]);
  await settle(page);
  await page.evaluate(() => window.honmani.onmessage({ data: JSON.stringify({ type: 'highlight', length: 3, tap: 1 }) }));

  expect(await page.evaluate(() => CSS.highlights.has('honmani-lookup'))).toBe(true);
});

test.describe('long press (own selection)', () => {
  /** Puts a finger down on the character, through the browser's touch input (CDP). */
  async function touchDown(page, selector, char, occurrence = 0, dx = 0) {
    const { x, y } = await charCenter(page, selector, char, occurrence);
    const cdp = await page.context().newCDPSession(page);
    await cdp.send('Input.dispatchTouchEvent', { type: 'touchStart', touchPoints: [{ x: x + dx, y }] });
    return { cdp, x, y };
  }
  const touchUp = (cdp) => cdp.send('Input.dispatchTouchEvent', { type: 'touchEnd', touchPoints: [] });
  const marked = (page) => page.evaluate(() => CSS.highlights.has('honmani-lookup'));
  const markedText = (page) =>
    page.evaluate(() =>
      Array.from(CSS.highlights.get('honmani-lookup') || [])
        .map((range) => range.toString())
        .join(''),
    );

  test('marks the word under a held finger and looks it up when the finger lifts', async ({ page }) => {
    const { cdp } = await touchDown(page, '#v2', '生');
    await page.waitForTimeout(150);
    expect(await marked(page)).toBe(false);
    await page.waitForTimeout(500);

    // Marked while held, nothing looked up yet, nothing natively selected.
    expect(await marked(page)).toBe(true);
    expect(await markedText(page)).not.toBe('');
    expect(await messages(page)).toEqual([]);
    expect(await allMessages(page)).toEqual([{ type: 'reader.longPress' }]);
    expect(await page.evaluate(() => window.getSelection().toString())).toBe('');

    await touchUp(cdp);
    const lookups = await messages(page);
    expect(lookups.length).toBe(1);
    expect(lookups[0]).toMatchObject({ type: 'lookup', selection: true, tap: 1 });
    expect(lookups[0].text.length).toBeGreaterThan(0);
    expect(await page.evaluate(() => window.getSelection().toString())).toBe('');
  });

  test('the mark is the looked-up text, and a book cannot be selected natively', async ({ page }) => {
    const { cdp } = await touchDown(page, '#v2', 'と', 0);
    await page.waitForTimeout(600);
    const mark = await markedText(page);
    await touchUp(cdp);
    const [message] = await messages(page);
    expect(message.text).toBe(mark);
    expect(await page.evaluate(() => getComputedStyle(document.querySelector('#v2')).userSelect)).toBe('none');
  });

  test('a long press on furigana text looks up the word of its base', async ({ page }) => {
    const { cdp } = await touchDown(page, '#v1', '猫');
    await page.waitForTimeout(600);
    expect(await markedText(page)).toContain('猫');
    await touchUp(cdp);
    const [message] = await messages(page);
    expect(message.selection).toBe(true);
    expect(message.text.startsWith('猫')).toBe(true);
    expect(message.ruby[0]).toEqual({ start: 0, end: 1, reading: 'ねこ' });
  });

  test('the app can recolour the mark with its answer', async ({ page }) => {
    const { cdp } = await touchDown(page, '#v2', '生');
    await page.waitForTimeout(600);
    await touchUp(cdp);
    await reply(page, { type: 'highlight', length: 2, color: '#336699', tap: 1 });
    expect(await marked(page)).toBe(true);
    expect(await page.evaluate(() => document.querySelector('#honmani-style').textContent)).toContain('51, 102, 153');
  });

  test('a finger that moves before the time is up looks nothing up', async ({ page }) => {
    const { cdp, x, y } = await touchDown(page, '#v2', '生');
    await page.waitForTimeout(150);
    await cdp.send('Input.dispatchTouchEvent', { type: 'touchMove', touchPoints: [{ x: x + 60, y }] });
    await page.waitForTimeout(600);
    expect(await marked(page)).toBe(false);
    await touchUp(cdp);
    expect(await messages(page)).toEqual([]);
  });

  /** Holds a character until it is marked, then drags in steps to another, as a finger does. */
  async function holdAndDrag(page, selector, from, to, toSelector = selector) {
    const { cdp, x, y } = await touchDown(page, selector, from);
    await page.waitForTimeout(600);
    expect(await marked(page)).toBe(true);
    const end = await charCenter(page, toSelector, to);
    for (let step = 1; step <= 4; step++) {
      await cdp.send('Input.dispatchTouchEvent', {
        type: 'touchMove',
        touchPoints: [{ x: x + ((end.x - x) * step) / 4, y: y + ((end.y - y) * step) / 4 }],
      });
    }
    return cdp;
  }

  test('a drag in vertical text extends the mark, and the lookup starts at its start', async ({ page }) => {
    const cdp = await holdAndDrag(page, '#v2', 'と', 'が');
    expect(await markedText(page)).toBe('とんと見当が');
    expect(await messages(page)).toEqual([]);
    const cues = (await allMessages(page)).map((m) => m.type);
    expect(cues[0]).toBe('reader.longPress');
    expect(cues.filter((type) => type === 'reader.longPressExtend').length).toBeGreaterThan(0);
    await touchUp(cdp);
    const lookups = await messages(page);
    expect(lookups.length).toBe(1);
    expect(lookups[0]).toMatchObject({ type: 'lookup', selection: true, text: 'とんと見当が' });
  });

  test('a drag in horizontal text extends the mark across ruby, leaving the furigana out', async ({ page }) => {
    const cdp = await holdAndDrag(page, '#h1', '本', 'ま');
    expect(await markedText(page)).toBe('本を読みま');
    await touchUp(cdp);
    expect((await messages(page))[0]).toMatchObject({ selection: true, text: '本を読みま' });
  });

  test('a drag onto furigana counts as its base', async ({ page }) => {
    const { cdp, x, y } = await touchDown(page, '#h3', 'と');
    await page.waitForTimeout(600);
    const box = await page.evaluate(() => {
      const rect = document.querySelectorAll('#h3 rt')[2].getBoundingClientRect();
      return { x: rect.left + rect.width / 2, y: rect.top + rect.height / 2 };
    });
    await cdp.send('Input.dispatchTouchEvent', { type: 'touchMove', touchPoints: [{ x: x + 2, y: y + 2 }] });
    await cdp.send('Input.dispatchTouchEvent', { type: 'touchMove', touchPoints: [box] });
    expect(await markedText(page)).toBe('と東京');
    await touchUp(cdp);
  });

  test('a drag backwards moves the start, and the lookup starts there', async ({ page }) => {
    const cdp = await holdAndDrag(page, '#v2', 'た', '生');
    expect((await markedText(page)).startsWith('生れた')).toBe(true);
    await touchUp(cdp);
    expect((await messages(page))[0].text.startsWith('生れた')).toBe(true);
  });

  test('a drag backwards stops short of punctuation, so the lookup still has a word to start on', async ({ page }) => {
    const { cdp } = await touchDown(page, '#v1', '名');
    await page.waitForTimeout(600);
    const stop = await charCenter(page, '#v1', '。');
    await cdp.send('Input.dispatchTouchEvent', { type: 'touchMove', touchPoints: [stop] });
    expect((await markedText(page)).startsWith('名')).toBe(true);
    await touchUp(cdp);
    expect((await messages(page))[0].text.startsWith('名')).toBe(true);
  });

  test('a drag can leave the paragraph; the lookup text stays in the first', async ({ page }) => {
    const cdp = await holdAndDrag(page, '#v1', '無', 'ど', '#v2');
    expect(await markedText(page)).toContain('無い。」');
    expect(await markedText(page)).toContain('ど');
    await touchUp(cdp);
    const [message] = await messages(page);
    expect(message.text.startsWith('無い。」')).toBe(true);
    expect(message.text).not.toContain('ど');
  });

  test('a drag does not scroll the page, and only a marked hold stops scrolling', async ({ page }) => {
    await page.evaluate(() => {
      window.__moves = [];
      window.addEventListener('touchmove', (event) => window.__moves.push(event.defaultPrevented));
    });
    const cdp = await holdAndDrag(page, '#v2', 'と', 'が');
    await touchUp(cdp);
    const moves = await page.evaluate(() => window.__moves);
    expect(moves.length).toBeGreaterThan(0);
    expect(moves.every(Boolean)).toBe(true);

    await page.evaluate(() => (window.__moves = []));
    const { cdp: second, x, y } = await touchDown(page, '#v2', '生');
    await second.send('Input.dispatchTouchEvent', { type: 'touchMove', touchPoints: [{ x, y: y + 60 }] });
    await touchUp(second);
    expect((await page.evaluate(() => window.__moves)).some(Boolean)).toBe(false);
  });

  test('the end of a long press is cancelled for the swipe up, a plain swipe is not', async ({ page }) => {
    await page.evaluate(() => {
      window.__ends = [];
      window.addEventListener('touchend', (event) => window.__ends.push(event.defaultPrevented));
    });
    const cdp = await holdAndDrag(page, '#v2', 'と', 'が');
    await touchUp(cdp);
    const { cdp: second, x, y } = await touchDown(page, '#v2', '生');
    await second.send('Input.dispatchTouchEvent', { type: 'touchMove', touchPoints: [{ x, y: y + 60 }] });
    await touchUp(second);
    expect(await page.evaluate(() => window.__ends)).toEqual([true, false]);
  });

  test('when the browser cancels a held touch, the marked word is still looked up', async ({ page }) => {
    const { cdp } = await touchDown(page, '#v2', '生');
    await page.waitForTimeout(600);
    expect(await marked(page)).toBe(true);
    await cdp.send('Input.dispatchTouchEvent', { type: 'touchCancel', touchPoints: [] });
    await expect.poll(() => messages(page)).toHaveLength(1);
    expect((await messages(page))[0]).toMatchObject({ type: 'lookup', selection: true });
  });

  test('a touch cancelled before the mark looks nothing up', async ({ page }) => {
    const { cdp } = await touchDown(page, '#v2', '生');
    await page.waitForTimeout(100);
    await cdp.send('Input.dispatchTouchEvent', { type: 'touchCancel', touchPoints: [] });
    await page.waitForTimeout(500);
    expect(await marked(page)).toBe(false);
    expect(await messages(page)).toEqual([]);
  });

  test('a second finger drops the mark', async ({ page }) => {
    const { cdp, x, y } = await touchDown(page, '#v2', '生');
    await page.waitForTimeout(600);
    await cdp.send('Input.dispatchTouchEvent', {
      type: 'touchStart',
      touchPoints: [{ x, y, id: 0 }, { x: x + 80, y, id: 1 }],
    });
    expect(await marked(page)).toBe(false);
    await touchUp(cdp);
    expect(await messages(page)).toEqual([]);
  });

  test('a quick tap still looks up as a tap, without the selection flag', async ({ page }) => {
    const { x, y } = await charCenter(page, '#v2', '生');
    await page.touchscreen.tap(x, y);
    const lookups = await messages(page);
    expect(lookups.length).toBe(1);
    expect(lookups[0].selection).toBeUndefined();
  });

  test('a drag can shrink inside a segmented multi-kanji word or pick a single kanji', async ({ page }) => {
    await page.evaluate(() => {
      const p = document.createElement('p');
      p.id = 'compound';
      p.textContent = '今度学校に行く';
      document.querySelector('#horizontal').prepend(p);
      p.scrollIntoView({ block: 'center' });
    });
    // Hold on 今: initial hold marks the whole segmented word (e.g. 今度学校 or 今度).
    const { cdp, x, y } = await touchDown(page, '#compound', '今');
    await page.waitForTimeout(600);
    expect(await marked(page)).toBe(true);
    // Drag onto 度: narrows/sets selection to 今度.
    const second = await charCenter(page, '#compound', '度');
    await cdp.send('Input.dispatchTouchEvent', { type: 'touchMove', touchPoints: [{ x: second.x, y: second.y }] });
    expect(await markedText(page)).toBe('今度');
    // Drag back onto 今: shrinks down to the single kanji 今.
    await cdp.send('Input.dispatchTouchEvent', { type: 'touchMove', touchPoints: [{ x, y }] });
    expect(await markedText(page)).toBe('今');
    await touchUp(cdp);
    const lookups = await messages(page);
    expect(lookups.length).toBe(1);
    expect(lookups[0]).toMatchObject({ type: 'lookup', selection: true, text: '今' });
  });

  test('a long press on punctuation or off the text looks nothing up', async ({ page }) => {
    const { cdp } = await touchDown(page, '#v2', '。');
    await page.waitForTimeout(600);
    expect(await marked(page)).toBe(false);
    await touchUp(cdp);
    expect((await messages(page)).filter((message) => message.selection)).toEqual([]);
  });

  test('the switch honmaniSelectionLookup = 0 leaves the text selectable and the press alone', async ({ page }) => {
    await page.evaluate(() => window.localStorage.setItem('honmaniSelectionLookup', '0'));
    const { cdp } = await touchDown(page, '#v2', '生');
    await page.waitForTimeout(600);
    expect(await marked(page)).toBe(false);
    await touchUp(cdp);
    expect((await messages(page)).filter((message) => message.selection)).toEqual([]);
    expect(await page.evaluate(() => document.querySelector('#honmani-noselect'))).toBeNull();
  });

  test('the context menu is blocked on book text', async ({ page }) => {
    const prevented = await page.evaluate(() => {
      const event = new MouseEvent('contextmenu', { bubbles: true, cancelable: true });
      document.querySelector('#v2').dispatchEvent(event);
      return event.defaultPrevented;
    });
    expect(prevented).toBe(true);
  });
});

test.describe('edge taps (honmaniEdgeTaps)', () => {
  const edgeOn = (page) => page.evaluate(() => window.localStorage.setItem('honmaniEdgeTaps', '1'));
  const rowY = (page, selector) =>
    page.evaluate((selector) => {
      const rect = document.querySelector(selector).getBoundingClientRect();
      return rect.top + rect.height / 2;
    }, selector);
  const width = (page) => page.evaluate(() => innerWidth);

  test('off by default: an edge tap still looks up', async ({ page }) => {
    const y = await rowY(page, '#h2');
    await page.mouse.click(5, y);
    expect((await messages(page)).map((m) => m.type)).toEqual(['lookup']);
  });

  test('on: the right edge of horizontal text turns to the next page, the left to the previous', async ({ page }) => {
    await edgeOn(page);
    const y = await rowY(page, '#h2');
    const w = await width(page);
    await page.mouse.click(w - 5, y);
    await page.mouse.click(5, y);
    expect(await messages(page)).toEqual([
      { type: 'turnPage', next: true },
      { type: 'turnPage', next: false },
    ]);
  });

  test('on: vertical text (right to left) turns next at the left edge, previous at the right', async ({ page }) => {
    await edgeOn(page);
    // ttu's book fills the page; the fixture's block is only as wide as its lines.
    await page.addStyleTag({ content: '#vertical { width: 100%; }' });
    const y = await rowY(page, '#v2');
    const w = await width(page);
    await page.mouse.click(5, y);
    await page.mouse.click(w - 5, y);
    expect(await messages(page)).toEqual([
      { type: 'turnPage', next: true },
      { type: 'turnPage', next: false },
    ]);
  });

  test('on: the zone is 15 percent of the width; a tap on a word further in looks up', async ({ page }) => {
    await edgeOn(page);
    const w = await width(page);
    const y = await rowY(page, '#blank');
    await page.mouse.click(w * 0.14, y);
    await page.mouse.click(w * 0.86, y);
    expect((await messages(page)).map((m) => m.type)).toEqual(['turnPage', 'turnPage']);
    await page.mouse.click(w * 0.5, y);
    await tapChar(page, '#h3', '東');
    expect((await messages(page)).map((m) => m.type)).toEqual(['turnPage', 'turnPage', 'dismiss', 'lookup']);
  });

  test('on: links and text outside the book are left alone', async ({ page }) => {
    await edgeOn(page);
    const w = await width(page);
    const outside = await rowY(page, '#outside');
    await page.mouse.click(5, outside);
    await page.mouse.click(w - 5, outside);
    expect((await messages(page)).filter((m) => m.type === 'turnPage')).toEqual([]);
  });

  test('on, but continuous mode: edge taps keep looking up', async ({ page }) => {
    await edgeOn(page);
    await page.evaluate(() => window.localStorage.setItem('viewMode', 'continuous'));
    const y = await rowY(page, '#h2');
    await page.mouse.click(5, y);
    expect((await messages(page)).map((m) => m.type)).toEqual(['lookup']);
  });
});

test.describe('edge zone width and both edges forward', () => {
  const set = (page, values) =>
    page.evaluate((values) => {
      window.localStorage.setItem('honmaniEdgeTaps', '1');
      for (const [key, value] of Object.entries(values)) window.localStorage.setItem(key, value);
    }, values);
  const rowY = (page, selector) =>
    page.evaluate((selector) => {
      const rect = document.querySelector(selector).getBoundingClientRect();
      return rect.top + rect.height / 2;
    }, selector);
  const width = (page) => page.evaluate(() => innerWidth);
  const types = async (page) => (await messages(page)).map((m) => m.type);

  for (const [zone, share] of [['narrow', 0.1], ['medium', 0.15], ['wide', 0.25], [null, 0.15], ['bogus', 0.15]]) {
    test(`zone ${zone ?? 'unset'}: turns inside ${share * 100} percent, looks up just beyond`, async ({ page }) => {
      await set(page, zone === null ? {} : { honmaniEdgeZone: zone });
      const w = await width(page);
      const y = await rowY(page, '#blank');
      await page.mouse.click(w * (share - 0.01), y);
      await page.mouse.click(w * (1 - share + 0.01), y);
      expect(await types(page)).toEqual(['turnPage', 'turnPage']);
      // Just beyond the zone it is a tap on the book, not on a page edge.
      await page.mouse.click(w * (share + 0.01), y);
      await page.mouse.click(w * (1 - share - 0.01), y);
      expect(await types(page)).toEqual(['turnPage', 'turnPage', 'dismiss', 'dismiss']);
    });
  }

  test('wide zone: a word 20 percent in turns the page instead of looking up; medium looks it up', async ({ page }) => {
    await set(page, { honmaniEdgeZone: 'wide' });
    const w = await width(page);
    const y = await rowY(page, '#h2');
    await page.mouse.click(w * 0.2, y);
    await page.mouse.click(w * 0.8, y);
    expect(await types(page)).toEqual(['turnPage', 'turnPage']);
    await page.evaluate(() => window.localStorage.setItem('honmaniEdgeZone', 'medium'));
    await page.mouse.click(w * 0.2, y);
    expect((await types(page)).slice(2)).not.toContain('turnPage');
  });

  test('beside the text: a character at the edge is looked up, the free page there turns', async ({ page }) => {
    await set(page, { honmaniEdgeZone: 'beside' });
    const char = await page.evaluate(() => {
      const node = document.createTreeWalker(document.querySelector('#h2'), NodeFilter.SHOW_TEXT).nextNode();
      const range = document.createRange();
      range.setStart(node, 0);
      range.setEnd(node, 1);
      const rect = range.getClientRects()[0];
      return { x: rect.left + rect.width / 2, y: rect.top + rect.height / 2 };
    });
    expect(char.x).toBeLessThan((await width(page)) * 0.15);
    await page.mouse.click(char.x, char.y);
    expect(await types(page)).not.toContain('turnPage');
    await page.mouse.click(5, await rowY(page, '#blank'));
    expect((await types(page)).at(-1)).toBe('turnPage');
  });

  test('both edges forward, horizontal text: left and right both go to the next page', async ({ page }) => {
    await set(page, { honmaniEdgeForward: '1' });
    const w = await width(page);
    const y = await rowY(page, '#h2');
    await page.mouse.click(5, y);
    await page.mouse.click(w - 5, y);
    expect(await messages(page)).toEqual([
      { type: 'turnPage', next: true },
      { type: 'turnPage', next: true },
    ]);
  });

  test('both edges forward, vertical text: left and right both go to the next page', async ({ page }) => {
    await set(page, { honmaniEdgeForward: '1' });
    await page.addStyleTag({ content: '#vertical { width: 100%; }' });
    const w = await width(page);
    const y = await rowY(page, '#v2');
    await page.mouse.click(5, y);
    await page.mouse.click(w - 5, y);
    expect(await messages(page)).toEqual([
      { type: 'turnPage', next: true },
      { type: 'turnPage', next: true },
    ]);
  });

  test('both edges forward does nothing while edge taps are off, and keeps the middle for lookups', async ({ page }) => {
    await page.evaluate(() => window.localStorage.setItem('honmaniEdgeForward', '1'));
    const y = await rowY(page, '#h2');
    await page.mouse.click(5, y);
    expect(await types(page)).toEqual(['lookup']);
    await set(page, { honmaniEdgeForward: '1' });
    await tapChar(page, '#h3', '東');
    expect(await types(page)).toEqual(['lookup', 'lookup']);
  });
});

test.describe('pictures (zoom viewer)', () => {
  /**
   * Adds pictures to the horizontal book, as ttu shows them: blob: URLs in <img> and in SVG
   * <image>. `big` fills the width of the page (edge taps would turn the page there).
   */
  async function addPictures(page) {
    await page.evaluate(async () => {
      const png = (width, height, color) =>
        new Promise((resolve) => {
          const canvas = document.createElement('canvas');
          canvas.width = width;
          canvas.height = height;
          const context = canvas.getContext('2d');
          context.fillStyle = color;
          context.fillRect(0, 0, width, height);
          canvas.toBlob((blob) => resolve(URL.createObjectURL(blob)), 'image/png');
        });
      const root = document.querySelector('#horizontal');
      const html = (id, markup) => root.insertAdjacentHTML('beforeend', `<div id="${id}">${markup}</div>`);
      html('big', `<img src="${await png(600, 300, '#c00')}" style="width:100%;display:block">`);
      html('small', `<p>字<img src="${await png(8, 8, '#00c')}" style="width:20px;height:20px">字</p>`);
      html('gaiji', `<p>字<img class="gaiji" src="${await png(300, 300, '#0c0')}" style="width:100px;height:100px">字</p>`);
      html('linked', `<a href="#x"><img src="${await png(300, 300, '#0cc')}" style="width:200px;display:block"></a>`);
      html('cover', `<svg viewBox="0 0 300 400" style="width:100%;display:block"><image width="300" height="400" href="${await png(300, 400, '#cc0')}"/></svg>`);
    });
  }

  const center = (page, selector) =>
    page.evaluate((selector) => {
      const element = document.querySelector(selector);
      element.scrollIntoView({ block: 'center' });
      const rect = element.getBoundingClientRect();
      return { x: rect.left + rect.width / 2, y: rect.top + rect.height / 2 };
    }, selector);

  const edgeOn = (page) => page.evaluate(() => window.localStorage.setItem('honmaniEdgeTaps', '1'));

  test('a tap on a picture posts its bytes, and never a lookup or a page turn', async ({ page }) => {
    await addPictures(page);
    await edgeOn(page);
    const { y } = await center(page, '#big img');
    // The left edge of the picture is also the edge-tap zone.
    await page.mouse.click(4, y);
    await expect.poll(async () => (await messages(page)).length).toBe(1);
    const [message] = await messages(page);
    expect(message.type).toBe('image');
    expect(message.data).toMatch(/^data:image\/png;base64,[A-Za-z0-9+/]+=*$/);
  });

  test('a picture in SVG (a cover page) opens the viewer too', async ({ page }) => {
    await addPictures(page);
    const { x, y } = await center(page, '#cover svg');
    await page.mouse.click(x, y);
    await expect.poll(async () => (await messages(page)).length).toBe(1);
    expect((await messages(page))[0].type).toBe('image');
  });

  test('pinching out on an SVG cover page opens the zoom viewer', async ({ page }) => {
    await addPictures(page);
    const { x, y } = await center(page, '#cover svg');
    const cdp = await page.context().newCDPSession(page);
    await cdp.send('Input.dispatchTouchEvent', {
      type: 'touchStart',
      touchPoints: [
        { x: x - 20, y, id: 0 },
        { x: x + 20, y, id: 1 },
      ],
    });
    await cdp.send('Input.dispatchTouchEvent', {
      type: 'touchMove',
      touchPoints: [
        { x: x - 70, y, id: 0 },
        { x: x + 70, y, id: 1 },
      ],
    });
    await cdp.send('Input.dispatchTouchEvent', { type: 'touchEnd', touchPoints: [] });
    await expect.poll(async () => (await messages(page)).length).toBe(1);
    expect((await messages(page))[0].type).toBe('image');
  });

  test('a picture too big to send as it is comes as a smaller JPEG', async ({ page }) => {
    await page.evaluate(async () => {
      const canvas = document.createElement('canvas');
      canvas.width = 3000;
      canvas.height = 2000;
      const context = canvas.getContext('2d');
      // Noise does not compress: the PNG is far over the limit for sending as it is.
      const noise = context.createImageData(3000, 2000);
      for (let i = 0; i < noise.data.length; i++) noise.data[i] = i % 4 === 3 ? 255 : Math.floor(Math.random() * 256);
      context.putImageData(noise, 0, 0);
      const blob = await new Promise((resolve) => canvas.toBlob(resolve, 'image/png'));
      document.querySelector('#horizontal').insertAdjacentHTML(
        'beforeend',
        `<img id="huge" src="${URL.createObjectURL(blob)}" style="width:100%;display:block">`,
      );
      // Until it is decoded the picture has no height, and the click below would miss it.
      await document.querySelector('#huge').decode();
    });
    const { x, y } = await center(page, '#huge');
    await page.mouse.click(x, y);
    await expect.poll(async () => (await messages(page)).length, { timeout: 30000 }).toBe(1);
    const [message] = await messages(page);
    expect(message.type).toBe('image');
    expect(message.data.startsWith('data:image/jpeg;base64,')).toBe(true);
    expect(message.data.length).toBeLessThanOrEqual(3000000);
  });

  test('tiny inline pictures, gaiji and pictures in links do not open the viewer', async ({ page }) => {
    await addPictures(page);
    for (const selector of ['#small img', '#gaiji img', '#linked img']) {
      const { x, y } = await center(page, selector);
      await page.mouse.click(x, y);
    }
    await page.waitForTimeout(300);
    expect((await messages(page)).filter((m) => m.type === 'image')).toEqual([]);
  });

  test('text beside a picture still looks up', async ({ page }) => {
    await addPictures(page);
    await center(page, '#small p');
    await tapChar(page, '#small p', '字');
    expect((await messages(page)).map((m) => m.type)).toEqual(['lookup']);
  });
});

test.describe('desktop mouse drag-select and AI context', () => {
  test('single mouse click emits a normal lookup without selection', async ({ page }) => {
    await tapChar(page, '#h1', '本');

    const lookups = (await messages(page)).filter((m) => m.type === 'lookup');
    expect(lookups).toHaveLength(1);
    expect(lookups[0].text).toContain('本を読');
    expect(lookups[0]).not.toHaveProperty('selection');
  });

  test('mouse drag-select marks text, emits selection lookup with highlight, and suppresses trailing click', async ({ page }) => {
    const HIGHLIGHTS = path.join(__dirname, '../../shared/assets/honmani/highlights.js');
    // Override window.honmani before highlights.js runs so it can receive its sections map.
    await page.addInitScript(() => {
      const listeners = [];
      window.__messages = [];
      window.honmani = {
        postMessage: (message) => window.__messages.push(JSON.parse(message)),
        onmessage: null,
        addEventListener: (type, fn) => {
          if (type === 'message') listeners.push(fn);
        },
        __send: (message) => {
          for (const fn of listeners) fn({ data: JSON.stringify(message) });
        },
      };
    });
    await page.addInitScript({ path: HIGHLIGHTS });
    await page.route('http://localhost:9/b?id=1', (route) =>
      route.fulfill({
        contentType: 'text/html',
        body: `<!doctype html><html lang="ja"><head><meta charset="utf-8"><style>body{margin:0;font-size:24px;line-height:2;font-family:"IPAGothic",serif;}</style></head><body><div class="book-content"><div id="ttu-s1"><p id="p1">昨日は本を読みませんでした。</p></div></div></body></html>`,
      }),
    );
    await page.goto('http://localhost:9/b?id=1');
    await page.evaluate(() => {
      window.honmani.__send({ type: 'highlights', bookId: 1, sections: [['ttu-s1', 0]], items: [] });
    });

    const start = await charCenter(page, '#p1', '昨');
    const end = await charCenter(page, '#p1', '本');
    await page.mouse.move(start.x, start.y);
    await page.mouse.down({ button: 'left' });
    await page.mouse.move(end.x, end.y, { steps: 6 });

    expect(await page.evaluate(() => CSS.highlights.has('honmani-lookup'))).toBe(true);

    await page.mouse.up({ button: 'left' });
    await page.waitForTimeout(200);

    const lookups = (await messages(page)).filter((m) => m.type === 'lookup');
    expect(lookups).toHaveLength(1);
    expect(lookups[0].selection).toBe(true);
    expect(lookups[0].text).toContain('昨日は本');
    expect(lookups[0].highlight).toBeTruthy();
    expect(lookups[0].highlight.word).toMatchObject({ start: 0, text: expect.stringContaining('昨日は本') });
  });

  test('window.honmaniTapBridge.getContext returns null before tap and gathers sentences across blocks', async ({ page }) => {
    expect(await page.evaluate(() => window.honmaniTapBridge.getContext(3, 3))).toBeNull();

    await page.evaluate(() => {
      const root = document.querySelector('#horizontal');
      root.innerHTML =
        '<p id="b0">第一の文。<ruby>第二<rt>だいに</rt></ruby>の文。</p>' +
        '<p id="b1">第三の文。ここが<ruby>対象<rt>たいしょう</rt></ruby>の文。第四の文。</p>' +
        '<p id="b2">第五の文。第六の文。</p>';
    });
    await tapChar(page, '#b1', '対');

    const ctx = await page.evaluate(() => window.honmaniTapBridge.getContext(3, 3));
    expect(ctx).toEqual({
      before: ['第一の文。', '第二の文。', '第三の文。'],
      sentence: 'ここが対象の文。',
      after: ['第四の文。', '第五の文。', '第六の文。'],
    });

    const narrow = await page.evaluate(() => window.honmaniTapBridge.getContext(1, 0));
    expect(narrow).toEqual({
      before: ['第三の文。'],
      sentence: 'ここが対象の文。',
      after: [],
    });
  });
});

test.describe('desktop Shift + hover lookup (Yomitan-style)', () => {
  test('holding Shift while moving mouse over text looks up the hovered word and highlights on reply', async ({ page }) => {
    const { x, y } = await charCenter(page, '#h1', '本');
    await page.keyboard.down('Shift');
    await page.mouse.move(x, y);
    await page.waitForTimeout(120);

    const lookups = (await messages(page)).filter((m) => m.type === 'lookup');
    expect(lookups).toHaveLength(1);
    expect(lookups[0].text).toContain('本を読');

    await reply(page, { type: 'highlight', length: 1, tap: lookups[0].tap });
    expect(await page.evaluate(() => CSS.highlights.has('honmani-lookup'))).toBe(true);
    await page.keyboard.up('Shift');
  });

  test('hovering over a character first and then pressing Shift immediately looks it up', async ({ page }) => {
    const { x, y } = await charCenter(page, '#h1', '本');
    await page.mouse.move(x, y);
    await page.waitForTimeout(120);
    expect(await messages(page)).toEqual([]);

    await page.keyboard.down('Shift');
    await page.waitForTimeout(50);

    const lookups = (await messages(page)).filter((m) => m.type === 'lookup');
    expect(lookups).toHaveLength(1);
    expect(lookups[0].text).toContain('本を読');
    await page.keyboard.up('Shift');
  });

  test('Shift after the pointer has left the page looks nothing up', async ({ page }) => {
    const { x, y } = await charCenter(page, '#h1', '本');
    await page.mouse.move(x, y);
    // As when the pointer moves on to the title bar or the lookup panel.
    await page.evaluate(() => document.documentElement.dispatchEvent(new PointerEvent('pointerout', { bubbles: true, pointerType: 'mouse' })));
    await page.keyboard.down('Shift');
    await page.waitForTimeout(120);
    await page.keyboard.up('Shift');
    expect((await messages(page)).filter((m) => m.type === 'lookup')).toEqual([]);
  });

  test('moving the mouse without Shift emits no lookup', async ({ page }) => {
    const a = await charCenter(page, '#h1', '本');
    const b = await charCenter(page, '#h1', '読');
    await page.mouse.move(a.x, a.y);
    await page.waitForTimeout(120);
    await page.mouse.move(b.x, b.y);
    await page.waitForTimeout(120);

    expect(await messages(page)).toEqual([]);
  });

  test('movement within the same character does not duplicate lookups; moving to another character does', async ({ page }) => {
    const a = await charCenter(page, '#h1', '本');
    const b = await charCenter(page, '#h1', '読');
    await page.keyboard.down('Shift');
    await page.mouse.move(a.x, a.y);
    await page.waitForTimeout(120);
    await page.mouse.move(a.x + 1, a.y + 1);
    await page.waitForTimeout(120);

    expect((await messages(page)).filter((m) => m.type === 'lookup')).toHaveLength(1);

    await page.mouse.move(b.x, b.y);
    await page.waitForTimeout(120);
    const lookups = (await messages(page)).filter((m) => m.type === 'lookup');
    expect(lookups).toHaveLength(2);
    expect(lookups[1].text.startsWith('読')).toBe(true);
    await page.keyboard.up('Shift');
  });

  test('releasing Shift, clearing, and pressing Shift again re-triggers lookup on the same character', async ({ page }) => {
    const { x, y } = await charCenter(page, '#h1', '本');
    await page.mouse.move(x, y);
    await page.keyboard.down('Shift');
    await page.waitForTimeout(50);
    expect((await messages(page)).filter((m) => m.type === 'lookup')).toHaveLength(1);

    await page.keyboard.up('Shift');
    await reply(page, { type: 'clear' });
    await page.keyboard.down('Shift');
    await page.waitForTimeout(50);
    expect((await messages(page)).filter((m) => m.type === 'lookup')).toHaveLength(2);
    await page.keyboard.up('Shift');
  });

  test('Shift + hover over punctuation, outside book content, or over a picture emits nothing', async ({ page }) => {
    await page.evaluate(() => {
      document.querySelector('#horizontal').insertAdjacentHTML(
        'beforeend',
        '<p id="punct">、。</p><img id="pic" alt="" src="data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==" style="width:120px;height:120px;display:block">',
      );
    });
    const punct = await charCenter(page, '#punct', '。');
    const outsideBox = await page.locator('#outside').boundingBox();
    const picBox = await page.locator('#pic').boundingBox();
    const outside = { x: outsideBox.x + outsideBox.width / 2, y: outsideBox.y + outsideBox.height / 2 };
    const pic = { x: picBox.x + picBox.width / 2, y: picBox.y + picBox.height / 2 };

    await page.keyboard.down('Shift');
    await page.mouse.move(punct.x, punct.y);
    await page.waitForTimeout(120);
    await page.mouse.move(outside.x, outside.y);
    await page.waitForTimeout(120);
    await page.mouse.move(pic.x, pic.y);
    await page.waitForTimeout(120);
    await page.keyboard.up('Shift');

    expect(await messages(page)).toEqual([]);
  });

  test('Shift + drag with left mouse button pressed does not trigger hover lookup', async ({ page }) => {
    const start = await charCenter(page, '#h1', '本');
    const end = await charCenter(page, '#h1', '読');
    await page.mouse.move(start.x, start.y);
    await page.keyboard.down('Shift');
    await page.waitForTimeout(50);
    const beforeDrag = (await messages(page)).filter((m) => m.type === 'lookup').length;

    await page.mouse.down({ button: 'left' });
    await page.mouse.move(end.x, end.y, { steps: 4 });
    await page.waitForTimeout(120);

    const duringDrag = (await messages(page)).filter((m) => m.type === 'lookup').length;
    expect(duringDrag).toBe(beforeDrag);
    await page.mouse.up({ button: 'left' });
    await page.keyboard.up('Shift');
  });
});

test('tells where the marked word is, as shares of the page height', async ({ page }) => {
  await tapChar(page, '#v1', '吾');
  await reply(page, { type: 'highlight', length: 2 });
  const marked = (await allMessages(page)).filter((m) => m.type === 'lookup.marked').at(-1);
  const { y } = await charCenter(page, '#v1', '吾');
  const end = await charCenter(page, '#v1', '輩');
  const height = await page.evaluate(() => innerHeight);
  expect(marked.top).toBeLessThan(y / height);
  expect(marked.bottom).toBeGreaterThan(end.y / height);
  expect(marked.bottom - marked.top).toBeLessThan(0.5);
});
