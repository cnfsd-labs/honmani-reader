# Engineering notes

Design decisions and lessons, by area: the why that the code can't show. List the areas with `grep -n '^## '` and read the one
you change; the rules that apply everywhere are in `CLAUDE.md`. Don't reopen a decision without new facts. A new entry goes under its
area, only if the code can't show it: the reason and what breaks otherwise, not how a screen looks. One to three lines.

## Builds, versions, releases

- **Application ID** `app.honmani.reader` is permanent. Play bundles come from the "Release bundle"
  workflow (tag `release/<version>`: version name from the tag, version code = run number × 10 + attempt); other builds stay unsigned or debug-signed. `scripts/play-upload` puts one into the
  closed test (key outside git, testing tracks only; it stops if an earlier version is still in review).
- **Versions:** AGP 9.5 with built-in Kotlin (no `org.jetbrains.kotlin.android`), Gradle 9.9, Kotlin
  2.5, KSP 2.3 (move together), compileSdk 37.2 (Compose 1.13 needs 37.1+), targetSdk 36 (raise deliberately).
- **Database:** one Room database, schema version 2 (frozen since 2026-12-30) in `app/schemas` (configured by `shared/build.gradle.kts`), manual DI in `AppContainer` / `DesktopContainer`
  (no Hilt). Version 1 is frozen since 2026-12-22, for the closed test; it was edited in place before, so
  an install from before that day must be uninstalled (identity-hash crash, "Room cannot
  verify the data integrity": dev machines only, since both backup rule files exclude the DB).
  Day columns: `reading_day.day` is `yyyy-MM-dd` text, `read_day.day` an epoch-day number (both local dates; permanent). A change needs a new version, a migration in `HonmaniDatabase.MIGRATIONS`, a test
  in `DatabaseMigrationTest` and the exported JSON committed. No destructive fallback. `app/schemas/released.txt` lists the frozen versions: the
  "Release bundle" workflow refuses one that is missing there, `ReleasedSchemasTest` fails if a listed one is edited or has no migration. Write a
  migration with `migrate(connection: SQLiteConnection)`: Android and the desktop use different SQLite drivers.
- **Android backup** keeps the `settings` preferences and `files/auto-backup/` (`AutoBackup`: the
  Settings backup zip, rewritten when the reader leaves a book or the app goes to the background, only
  if its content changed (never on start), dropped over 10 MB, offered once on a new install). Everything tied to this phone (first start, encrypted keys,
  AnkiDroid ids, sync account) is in `device` preferences, never backed up (`BackupRulesTest`). Backed-up setting names and types, the backup file name and the Anki note type ids are permanent (`BackupSettingKeysTest`).
- **Windows version:** `0.1.<run number>` from CI (`HONMANI_DESKTOP_VERSION`): Windows Installer replaces an installed version only by a higher one.
  `upgradeUuid` is permanent.
- **Shrunk builds:** native code finds Java classes by name, which R8 can't see. Every text recognition ended the release app until 2026-12-23,
  unnoticed because the phone checks used the debug build: check native code in `app-internal.apk`. `check-apk.sh` now looks for ONNX Runtime's
  classes. A native crash can't be caught and WorkManager starts the job again each time, so `JobCrashGuard` gives up after three starts.
- Lint fails on a literal BOM in source (write escapes). Overriding `ComponentActivity.dispatchKeyEvent`
  is a RestrictedApi error: use `onKeyDown`/`onKeyUp`.
- Room in-memory test DBs need `allowMainThreadQueries()` for raw queries. `MigrationTestHelper` fails
  on Windows; passes on Linux CI.

## App structure, settings, look

- **One set of screens:** library, words, review, dictionaries, progress, settings and backup live in `:shared-ui` and are the same on Android and
  Windows; only the reader (page, bars, lookup panel) is separate. Platform differences go through `HonmaniContainer`, `PlatformActions`,
  the pickers and expect/actual. A screen used by both is tested from `:app`, so what its tests need is `public`.
- **One of each for both apps:** `BookSearchScreen` (search inside a book) and `GlossLines` (definitions, also in the manga panel). Don't rebuild them.
- **Settings index:** `ui/settings/SettingsIndex.kt` is the one list behind the Settings pages and their search:
  a new setting needs a `SettingsEntry` (title, details, search words), a new block a `SettingsRow`
  (`SettingsIndexTest` fails otherwise). Both apps use it; `isShown(hasCatalogs, isDesktop)` leaves out what the platform lacks.
- **Reader settings:** ttu's localStorage is the only store (Honmani's own as `honmani*` keys); theme
  follows the system until the reader picks one (`honmaniAutoTheme`).
- **Motion and sounds.** Animations use the springs in `ui/theme/Motion.kt` and run only when
  `LocalMotionEnabled` (Appearance "Animations" switch on, not E-ink, Android animator scale above 0): new animations must check it.
  Interface sounds are self-made (computed koto strings, bowl and wood: `scripts/sounds`, listed in `AboutScreen`; the desktop build takes the same files), played by
  `UiSounds`, never while read aloud or audio plays; the Appearance "Sounds" switch (off by default) gates them; they use the media stream (the
  sonification stream is muted by ringer silent/vibrate); haptics follow the system setting
  (rules in `ui/theme/Haptics.kt`: one pulse per moment, also when animations are off).
- **Wide windows** (`LayoutMode.Expanded`): the shelf's buttons stand on top, tabs keep a normal width; on a phone everything is in thumb reach.
- **App icon in the accent colour** (`AppIcon`, off by default): one manifest alias per colour over `HonmaniActivity`; `.MainActivity` stays the purple one's name. It follows the books' accent, never the manga one; wallpaper colours take the nearest icon.
  Switching an alias off closes the screens started from it, so the icon waits while a book, manga or review is open.
- **Manga's own accent** (off by default): `HonmaniAppTheme` shows it while manga is read or the library was left on its manga
  side. The book page takes its colours from `LocalBookColors`, never the theme's. The fade
  is a picture of the old screen: fading the colours themselves composed everything at each step (30-40 ms a frame).
- **Background sound's timer** lives in `AmbiencePlayer` only, never in the settings: tonight's timer must not silence tomorrow's book.
- **Background sound** (off by default; rain, stream, sea): CC0 field recordings of a minute or two (`scripts/sounds/ambience.sh` lists their sources and
  makes the files), which `AmbienceSound` plays to their end and melts into another place near their beginning each time (short random stretches repeated single waves). IMA ADPCM, because a few
  lines of Kotlin unpack it the same on both platforms. Computed sounds were tried for a whole evening and always sounded synthetic; a fire was left out, as its snaps startle.
  `AmbiencePlayer` plays only while a book or manga is on screen and the app in front, fades, and gets softer under read aloud.
  A new recording must be CC0 at its source, free of voices and sudden noises, and pass `AmbienceRecordingsTest` (loudness).
- **Settings search** sits below the list on a phone (reach) and above it in wide windows; tapping the open Settings tab again starts it.

## ttu and the book page

- **ttu** is a pinned submodule built by `:shared:buildTtu` (copied by `:app:buildTtu`) with `third_party/patches/` applied. Keep
  patches minimal; prefer scripts injected from `shared/assets/honmani/`. Patches 0001 and 0003
  are proposed upstream (ttu-ttu/ebook-reader#549, #548): drop them once merged.
- **Reader origin** `https://appassets.androidplatform.net` (`WebViewAssetLoader`) must never change
  (ttu's library lives in its IndexedDB). The WebView blocks network loads. Book HTML is not sanitised
  by ttu: pages carry a Content-Security-Policy (`ReaderPolicy`, mirrored in
  `web-tests/support/ttu-server.js`); links leave the reader only on a tap.
- **Rotation while a book loads:** ttu loses the place if the page changes size while it lays the book out, so `ReaderWebView` holds the
  screen's orientation until the book is shown and `keep-position.js` has noted its place.
- **Opening a book fast:** the book left last stays laid out in the hidden WebView ("parked", `ParkedBookState`), and at the library the one
  under "Continue reading" is laid out in advance, so opening either only uncovers it. A parked book must be silent and count as nothing:
  `honmaniLibrary.park` stops timers, wake lock, marks and overlays (`honmani:park`), and every new injected script with a timer or a
  message must check `window.__honmaniParked`. What changes a book or its settings calls `TtuPage.onBookInvalidated`, so it is loaded
  anew. Leaving saves only a page turn not saved yet (`__honmaniUnsavedTurn`): saving always gave an old place a new time, which
  progress sync takes for the newest. A reload at the library loads the book list, never the parked book's address.
- **Patch 0008** splits a book into chapters without parsing it when their character counts are stored (localStorage
  `honmani-sec-counts-v1`, by id and `lastBookModified`). Raise that `v1` whenever counting or the import changes, or places shift.
  The page is measured at once, so before its layout is final: `measureAgainOnceSettled` must stay, or places are off by a paragraph.
- **Way back after a jump** (`WayBack`): the snackbar is gone in seconds, so the reader menu (Windows: the bar) keeps it, also after closing the book, until the reader
  has read `READ_ON` characters at the new place. A chapter chosen in ttu's contents is a jump too; ttu doesn't say so, `contentsFrom` compares the next saved place.
- **Resize in continuous mode:** the text wraps anew while the scroll offset stays, so the page showed text thousands of characters away until ttu was done;
  `keep-position.js` puts it back in the same frame (ResizeObserver).
- **Chapters in the reader menu** are the book's documents (`BookText.chapters`), as ttu's table of contents often has no usable places; tiny ones
  (cover, title page) count to the next. **Highlight of the day** (`HighlightOfTheDay`, Progress) needs no stored state: the day picks it.
- **Soft page turn** (`page-turn.js`, off by default) only animates `translate` and `opacity` after ttu has scrolled; the old page is not kept, so a turn is never late.
- **Centred lines** (`page-centre.js`): ttu fills a page from the right and pads paragraphs with furigana by 10 px, so margins and line counts differed from page
  to page; it narrows the box before ttu measures and lets single lines stand (`orphans`/`widows` 1). Desktop Chromium widens lines with furigana, the phone doesn't.
  A page's first line is some pixels wider with furigana: the box lends that room on the left, or the last line falls off the page.
- **Page look** (the reader's settings over an open book): `page-look.js` lays a style over ttu's until the sheet closes and the page reloads. ttu's own layout is
  not told, so nothing may be saved from it. It also writes "3 / 12" before the percentage: the page in ttu's section, not in the book, whose length in pages nobody knows.
- **The lookup panel over a book** is light over a light page and dark over a dark one (`PageTheme`), whatever the app's theme.
- **The book page slides up** when the lookup panel would cover the word (`lookup.marked` from `tap-bridge.js`, `pageShift` in `ReaderScreen`), as over
  manga: moved with `offset`, never laid out again, which would repaginate ttu.
- **Search in a book** compares in half width and small letters; only when the text itself is nowhere are the dictionary's spellings of its reading tried.
- Android WebView differs from desktop Chromium (e.g. blank vertical pages without an explicit height):
  reproduce in Chromium by forcing the reported condition, fix, add a regression test with realistic
  books (paragraphs longer than a screen, mobile emulation, DPR 4). `Range.getClientRects()` gives
  inline boxes, not lines. WebView paints no `text-decoration` or `-webkit-text-stroke` in CSS
  `::highlight()` (background, colour, `text-shadow` work); desktop Chromium does, so check marks on
  the phone. It also cuts characters that stand alone in their piece of text (one kanji under furigana) once a mark lies on
  them, in vertical text; an invisible `text-shadow` on the book text prevents it (`WHOLE_CHARACTERS`).
- History steps go through `history.go` in the page, not `WebView.goBackOrForward` (Chromium's back
  skips entries added without a tap).
- ttu cancels clicks on `<ruby>`: the tap bridge listens in the capture phase.
- ttu's Popper popovers land off screen in the WebView: `help-text.js` pins them to the bottom. ttu
  reserves some font families (`reservedFontNames`) without their files: downloaded fonts use their own
  family ("Honmani Klee One"), or books wait for ttu's 30 s font timeout. Fonts the reader adds (`OwnFont`) are named by
  their content, so a restored setting fits again once the same file is added; a file Compose can't draw would crash the list, so it is asked first.
- A long press can't grow into a passage via native selection: the page clears it after 250 ms and the
  WebView sends `touchcancel` once it selects. Honmani uses its own long press (mark while held, a drag
  extends it, lookup on release); highlights take their extent from the lookup panel. Test selection features with more
  than one character.

## Library, imports, backup

- **Library:** Honmani owns the book files (app storage, named by SHA-256); ttu's IndexedDB is a
  rebuildable cache fed through ttu's import input (`library-bridge.js`). Watched book folder: one (manga has its own list of folders), rescanned
  when the library opens, no background work; a book removed from it stays away (`removed_book`).
- **Hide finished** (`library_hide_finished`, in the order menu of both shelves) is a lasting wish and so no fourth filter button: the three counters stay
  one tap each. A search and the finished counter still show those books, and a line after the last cover says how many are left out.
- **Stacked covers** (`ShelfStacks`, on for folders and series): `BookStacks` turns the shelf's sorted books into stacks, a folder before a series. A series is read from the titles
  (`SeriesTitle`: a number at the end or before a subtitle, at least two different numbers, same author; another author in one file is forgiven unless the name is short or the volume is there twice) and never saved, so nothing has to be migrated and a wrong guess is taken apart with
  "Show as single books" (`seriesApart`). The cover is the volume being read, else the first unread one; a volume never leaves the
  stack by being read, only the Reading counter shows it alone. Closing a stack that reading moved to the front takes the shelf there. Search and the three counters show single books; hide finished drops a stack only once all of it is finished.
- **Library pages:** Books and Manga are a pager over one tab bar (`PageTabRow`, the same as in Words and Progress); each page has its own toolbar and tells when its search hides the tabs.
  The bottom bar's Books/Manga follows the page being slid to (`MangaShelfSettings.named`), at once; so does manga's accent (`tinted`), without
  its fade, whose picture would stand still over the slide. `open` waits for the settled page.
- ttu reads TXT as UTF-8 or Shift_JIS only and drops furigana: `TextEncoding` converts to UTF-8 and
  Aozora texts become EPUBs (`AozoraText`, `AozoraEpub`); the hash stays the original file's.
  A plain text's sections (`section-N`, for highlights and read-along) are worked out by `EpubPositions.plainTextSections`, a copy of ttu's `generate-txt-html.ts`: change both together.
- **History of ッツ and Hoshi Reader** (`TtuHistory`): their zip export becomes a `BackupFile`, so the restore merges it and a second import adds nothing. It names books by title only: the key
  is `ttu:` + the title without spaces and widths, found in the library or waiting until a book of that title is added. Its days carry the device `ttu`: they add to what was read here on the same day
  and never go to Refold. A sync file leaves out what still waits (its key would change with the book and count twice). Hoshi's other backup (`.hoshi`) is not read.
- Restored files get a 1970 modified date: read dates from file contents (`exportedAt`). Try backup with
  `bmgr` (`docs/device-testing.md`).

## Lookup

- **Lookup:** tap-based, scan length 20, longest match first, except an entry the book's furigana
  contradicts ranks below those it agrees with; a match that ends inside the next word (もので in ものです, `cutsNextWord`; in kana also when a shorter match plus the word after it are more common in kana, by Jiten's ㋕: は + まだ in 私はまだ, not 浜 + だ) ranks below the shorter ones; text in kana ranks by how common a word is in kana (Jiten's ㋕) plus the Segmenter's inflection cost, then by dictionary order; a tap inside a ruby base scans from the base's start only
  when the best entry there covers the whole base with its furigana; a tap in the middle of a word means the word (`WholeWord`: where it begins comes from the word marks' split, loaded with
  them; the dictionary's word must reach the tap, else the tapped character counts. Measured on 118,000 characters of real books: half stand inside a word, and what they gave by themselves was mostly
  nonsense (りこん in はいりこんで); about 1% now give a longer phrase than meant. Holding and dragging takes exactly what it marks); own deinflection (`lookup/Deinflector`; an entry without word classes borrows those of the same
  expression+reading in another dictionary (not a kana entry of a dictionary that has word classes), else matches uninflected text only; ます and です inflect; a lemma a dictionary's form-of entry names without it conjugating to that form ranks below shorter matches; a kana rank counts only for the verb class the first dictionary gives that kana word); glossaries
  stored deflated (`GlossaryPacker`). The word marks' splitter (`WordMarker.wordEnds`, waited for at most 80 ms; without it the longest match wins as before) keeps a match found only by its reading from running over the first word
  (はどう is は + どう, not 波動; `isGlued`); a kana entry that only shares its spelling with an everyday word stands behind it (こと: 事, not the particle; `namesakes`); a katakana run that merely sounds like a rare verb is a name
  (トム, not 富む) and gets the message "probably a name"; the text *before* the tap decides in `SentenceContext` (人 after a number: にん; 降ります after 雨: ふる) and gives a grammar word one line on what it does there (`SentenceNote`: な, ん, って …), since the dictionary leads with "don't" or "yes; yeah". Judged on 4,800 taps in spoken sentences and manga: tune against whole sentences, since a rule for one word nearly always broke another.
- **Spaces are word borders** (`ParticlePlace`): children's books in kana put them between the parts of a sentence. By rank alone は + な beats はな, so the splitter
  charges a one-letter particle extra after a space or where a sentence starts, and `SentenceContext` prefers the longest word there. Check changes on real
  sentences with every dictionary, not only on the unit tests: a rule for one sentence easily breaks another.
- **Homophones in kana** (`Homophones`): a table of rules that name a word and its surroundings (海に すむ: 住む; 花の した: 下), counters after a number
  (三まい: 枚), and a common noun instead of a command or て form before を or の. Spaces of children's books are left out of what a rule sees. A rule may not
  replace a longer match (あなた is no 穴), except to name いる.
- **Kana where the dictionary has kanji** (`MixedSpelling`: 日よう日, 気もち, きょ年): asked only if nothing longer than the leading kanji or kana matched, on the
  reading index; the kana left must be read as the word is, the kanji left as it is by itself. `WholeWord` uses it for taps on よう or the last 日.
  Both were tuned on 6,200 taps in 31 children's books and then changed 5 of 12,000 taps in 60 other works: measure like that, with a diff of all taps, before adding a rule.
- **Short view:** three meanings, then "2 more meanings" (`LookupGroups.brief`, `leftOut`); before な the meanings as a な-adjective come first, with the dictionary's own numbers (`beforeNa`), also on
  cards. "All meanings at once" opens everything; "Always show all" under opened meanings switches it on.
- **Back from a word looked up in the panel** the first one is as it was left (opened entries, scroll position): `PanelPlace` (books) and `LookupPlace` (manga,
  desktop) keep it per depth and are dropped by the next tap. Coming back is not recorded as a second lookup.
- **Correcting a match** (the arrows of the lookup panel) replaces the saved lookup of the match before it, or parts of words land in the review.

## Word marks, saved words, highlights

- **What a word's mark says:** its tint fades as reading takes it from new over learning and familiar (`WordProgress.FAMILIAR`) to known,
  so a known page is a clean page. "Met before" in the lookup shows the last *other* sentence of a word (`EarlierMeeting`).
  `ReadSentences` adds sentences of books read before to "Examples": only parts already read (no spoilers), not for words a book uses all the time;
  each word's first place per book stays in memory, the sentence is read from the file when the row is opened.
- **Saved words:** recorded on every tap lookup except of a grammar word (の, です: `LookupGroups.isGrammarWord`,
  as Anki "Add all" uses; the panel still shows it) (a long press records nothing until a panel action saves
  the word), and of a word only the names dictionary has as an ignored one (`LookupGroup.isName`: no review card, no mark; a star takes it back), ranked by a decayed score (half-life 14 days), never
  deleted for age. Finished words are "Known" (they include words marked from lists or Anki, never looked up); the tick action is "Mark as known". Said by hand (`WordRepository.markKnown`), a card still in review is put off as well (`calledKnown`), and undo brings it back; a bulk import of known words leaves the cards alone. Anki cards are suggested, never pushed.
  A due word tapped in a book offers Forgot / Got it in the panel (`PanelReview`): graded from the card as
  it was before the tap's lapse, outside a session (no 10-minute return).
- **"New words: only starred"** also leaves words that were only looked up without a mark in books (`pickedWords`: starred or answered in review; a due card still shows).
- **Drawing order in a page:** word marks (-5, -4), the page's own colour under highlights (-3, hides the marks: violet through yellow was brown), highlights (-2), read aloud (-1), lookup and search (0).
- **Spelling variants** (`SpellingVariants`): kanji forms of 2+ characters listed together by one
  dictionary entry count as one word for marks, coverage and progress; single kanji excluded; the
  vocabulary estimate and grading keep exact forms.
- **Colours of a highlight stand under the first word** (`HighlightControls.underWord`): a tap inside one is mostly a question about the word.
  For a new highlight they stand on top, as that is what the long press was for.
- **Notes on highlights:** the last character of the passage is marked more strongly in the page (no lines in `::highlight()`). A new highlight over older ones takes their notes along. In backup and sync files
  `note` null means "written before there were notes" and never empties one.

## Review

- **No decks of one's own:** the "What to review" sheet lists today's cards, starred words, all words and every book with its counts (`ReviewPool`, the same
  rule as `ReviewSession.start`). Own named decks would be upkeep and leave due cards lying in some of them.
- **Lookups on a review card:** once the answer shows, a tap on the sentence or the word opens the lookup panel like in a book, with origin REVIEW:
  nothing is saved (only by "+ Learn") and no card lapses. Before that every tap reveals the answer.
- **A forgotten card comes back after six others** (`ReviewSession.RETRY_AFTER`), not at the end: in a session of a hundred that was half an hour later. Counted
  in cards, not minutes, so it never waits for a timer. From eight lapses the answer offers a note or "Don't review" (Anki's leeches, without acting by itself).
- **A day apart** is decided by the review day, not by 24 hours (`ReviewRules.grade`): late evening and next morning count as a day, or FSRS takes the answer for one of the same session.
- **A card carried over from Anki** has no log row here before its first review; `elapsed_days` of that row tells that it is no new word (`REVIEWED_BEFORE`).
- **New words asked twice** (`ReviewSession.newTwice`): the first pass writes nothing, only the second is graded. Grading both gave two reviews a minute apart, a button that promised days, and a
  lost second question for who left in between.
  Which words passed once today is kept in `ReviewSettings.passedOnce` (this device, this day), and Undo reaches ten minutes into the session left before
  (`ReviewSession.follow`): two judges from Anki left a review half way and called the lost answer the one reason not to switch.
- **The day's limit of new words** can be passed on request ("Learn 5 more now", `ReviewRepository.learnMoreToday`): for that day only, not stored.
- **Intervals from 3 days are spread** like Anki's (`ReviewRules.spreadInterval`), the same for a card each time, as the button names the day.
- **Editing a card's sentence** changes the kept lookups (`WordRepository.setSentence`); a merge tells lookups by time and written text, not by sentence,
  or the long one would come back.
- **Meanings on the answer** (`FurtherMeanings.kt`): the next two dictionary senses follow in small text only while the card still
  shows the unedited first sense; own wording and a deck's meaning stand alone. Looked up, not stored.
- **Wrong word saved** (`WordRepository.replace`, "Wrong word?" under Edit): the sentences move to the word that was meant, the reviews do not: they asked for another word. Furigana that
  only voices the word's reading (太鼓 read だいこ) names no other word (`Furigana.unvoiced`); it used to put 大根 first.
- **"The word alone"** hides the sentence on the front only; the answer shows it, its translation and its sound.
- **One count of reviews:** the end of a review and Statistics both count the rows of the review log; a new word's first pass is in neither; the end of a review and the word's history say so. The list there is the day's forgotten words and is named so.
- **Fitting the schedule to the reader** (not built; wants several hundred reviews): the log holds enough. A new word's first pass is not missing, as the card's memory starts
  with the second answer. Where `at - elapsed_days` is not the row before, a lookup or reading moved the card in between (`read_day` tells which); 0 means it started anew.
- **How much to remember** (`ReviewSchedule`: 85, 90 or 93%, in Advanced any share, FSRS parameters and a longest gap) changes intervals from a card's next answer, never cards already waiting.
  "Known" and retiring go by FSRS stability, so they don't move with it. An Anki deck shared with its options brings the reader's parameters and share (`AnkiPackage.schedule`), but only if it was
  studied: a deck of others carries its author's. AnkiWeb allows no other clients to sync (its terms), so Anki on other devices is reached through AnkiDroid.
- **Start stays in sight** on the Review page: it stands below the part that scrolls. A question added above it once pushed it off the screen, and a first-time user found no way to begin.
- **A saved meaning is never replaced by a lookup** (`WordRepository.record`): it used to be, which undid the reader's own wording. A deck's word met in a
  book first takes the deck's meaning (`LookupRecorder`); its card shows the book's sentence, two dictionary senses in small text and the deck's own
  sentence below.
- **"Ask again on…" and "Start over"** (`ReviewRepository.askOn`, `startOver`; also for a selection in Words) change the card, never the review log; a word not asked yet waits by `buriedUntil`.
- **A look into the card's book** (`ReviewViewModel.waitForBook`): back within ten minutes the same card is there; later, or if the word was answered in the book, a new session starts.
- **Half a pair of quote marks** (`Sentences.withoutHalfQuotes`) is left out when a card is shown or exported, not when it is saved: the audiobook clip is found by the sentence as saved.
- **A forgotten card stays in the day** (`ReviewRules.grade`): "in 10 minutes" is capped before the day's end, else a card forgotten at 23:55 left the
  day's count and the page said "done". Weeks in Statistics run Monday to Sunday like the calendar, the current one named as unfinished.
- **First book:** 去年の木, two pages in simple words (`SampleBook.FIRST`); 手袋を買いに (about N3) was too hard for the first tap of a beginner and is offered as the longer one.
- **Review reminder** (`ReviewReminderWorker`): off by default, silent, a device setting (not backed up). Each run plans the next, so it keeps its hour over a clock change.

## Anki

- **Anki:** own client for AnkiDroid's content provider (not the LGPL library). Note types "Honmani"
  (deck "Honmani"), "Honmani Sentence" (`SentenceCard`, `anki_card_style`) and "My own" (`CardMapping.kt`:
  per-field `CardSource` mapping as JSON, presets Lapis/JPMN/generic): fills a user's note type, never
  adds a field or changes its template (that forces a one-way AnkiWeb sync). Before the very first
  card, a well-known note type found in Anki is offered once (`rememberCardAccess`). Lapis' `Is…Card` fields stay empty by default: `TICK` ("x") is the reader's choice. `.apkg` (schema 11, fixed
  note type ids, guid from the word) or a text file (Honmani type only) for desktop Anki. The Google Cloud key is
  Keystore-encrypted and only sent in `X-Goog-Api-Key`.
- **Bringing over an Anki deck:** without studied words nothing becomes known by default; only when Anki gives no progress at all is every word offered, and the dialog says so.
- **What was learned in Anki** (`DeckProgressReader`, `KnownWords.planStudied`): no Anki interface hands out many cards' schedules quickly, but all take
  Anki's search, so the notes are asked for in ranges (`prop:ivl`, `prop:due`). Words known by Honmani's own line become Known, those being learned
  come with their interval, new ones stay out. A one-time copy into an undoable batch, nothing is ever written to the deck; reviews stay in Anki
  unless the reader moves them. A batch word with `created` and status Learning is one still being learned.
- **Answers go to AnkiDroid and come from it** (`AnkiAnswers`, off by default): its provider answers any card (update on `schedule/`), swallows its own errors and has no undo, hence the wait of
  ten minutes and the search `rated:1` first (a card answered in Anki that day is left alone). Cards are found by the note id of the deck's file, checked against the word. Answers come back when
  the app opens, by whole days (`rated:1`, `rated:2` less `rated:1`, … a week back; `rated:1:3` for the answer): the provider gives no review log. What one side told the other is kept as "day:note",
  so no answer goes in circles, and a word answered here that day keeps that answer. AnkiWeb itself allows only approved clients.
- **Package with progress** (`anki/AnkiPackage.kt`): reviewed words go out as review cards (`due` in days from `crt`, `ivl` reaching back to the last review, FSRS memory in `cards.data`, answers in `revlog`, `schedVer` 2: without it Anki turns first "Good" answers into "Easy"),
  so Anki goes on where Honmani was; Anki asks before importing it ("Import any learning progress"). Words Anki reviews itself go out without. A deck's own recordings, picture and sentence come before a made voice,
  and a saved meaning that is no dictionary's first sense was chosen and stands alone. Check against the real program: `uv pip install anki`, `Collection.import_anki_package` with `with_scheduling=True`.
- **Added Anki decks** (`data/decks`, `ui/decks`): `AnkiPackage` reads .apkg files itself (three formats; the newest is Zstandard, hence zstd-jni).
  A deck is files under `filesDir/decks`, no table: its words are not the reader's until a review starts them (`ReviewRepository.introduceNew`), or
  1,500 of them would flood the word list, the book's marks, every count and the backup. `started.json` keeps a deleted word from coming back. Own
  words and each deck take turns (`NewOrder` changes that; `options.json` holds a deck's pause and its own number of new words a day, which "Learn more now" lifts); a deck keeps its order. Started words are ordinary ones and are backed up; the deck goes into backups as text (0.4 MB for
  1,500 cards), not into sync files, and without media (add the file again, it finds its words by their key). A deck's accent field (`DeckText.downstep` reads
  the drawing) goes before the dictionaries', which have none for most kana words. Kana words keep the deck's spelling, others become the dictionary's, so a deck's word and one looked up
  in a book are the same. Anki's collation `unicase` does not exist here: never sort or compare names in SQL.
  Real files: `HONMANI_TEST_DECK=<file.apkg> ./gradlew :shared:jvmTest --tests '*AnkiPackageTest*' --info`.

## Progress and Statistics

- **Lookups per 1,000 characters** (Statistics, all time) come from `lookup_event`, which is never pruned; a week with under 1,000 characters is a gap.
- **Jumps are not reading** (`ReadingTracker.isJump`): the app's own jumps announce themselves (`onJump`), and any move much longer than the book's last pages (ttu's contents) counts as the one page left, however long that was on
  screen; the time limit alone credited thousands of characters after a page with many lookups.
- **Look of Statistics** (`StatsArt.kt`): what was read is shown as paper (`PrintedAmount`: 600 characters a page, 200 pages a paperback) and
  read days as red seals. The faint kanji behind a number never decide a card's height and are left out on e-ink; everything that grows
  goes through `rememberGrowth`, which stands still without motion.
  A period shows the covers of what was read (tap opens it) and its best day under a 最高 seal; the columns of a seal run from the right.
- **Milestones are stamps** (`SealStamp`, `MilestoneStamp`): each red seal is drawn from its text and a seed, a little worn, so it looks the same
  every time and needs no picture files. 読了 marks finished books, on the end card and as a small 了 on the cover.
- **The road ahead** (`BookRoad`) counts only words beyond the most common ones: common words not known yet are everywhere alike and would flatten it.
- **Welcome back** (`WelcomeBack`) shows once, over a book last read 3 or more days ago in which something was looked up that day; Android only
  (the desktop's WebView2 cannot have Compose drawn over it).
- **"You can read this now"** (`NowReadable`, Progress): a sentence in which several words were looked up long ago and all are known by now. The day picks it;
  nothing is stored.

## Read aloud, audiobook, word audio, widget

- **Keep playing:** read aloud and the audiobook go on with the screen off or the app in the background
  (owner's call 2026-11-20: user-started playback, so the switch "Read aloud with the screen off" is on
  by default, an exception to no background work). `PlaybackService` (mediaPlayback foreground service,
  framework `MediaSession`, no media3) only shows and controls what the reader screen plays
  (`PlaybackHub`); leaving the book for the library or closing the app ends it. Off = pause on ON_STOP.
- **Shown over every screen** means three places: `SharedHonmaniApp` is the desktop's root, Android's are `HonmaniActivity` and `LookupActivity`.
- **Recorded words** (`WordRecordings`): deck recording, then Kanji alive's archive (kept as one zip, AAC plays everywhere), then the reader's own address, then
  the voice. `shared/assets/word-recordings.txt` is made from `language-data/ka_data.csv` of kanjialive/kanji-data-media: the n-th example of a kanji is
  `<kname>_06_<n-th letter>`; checked by comparing lengths of words and files (0.81 against 0.25 when shifted by one). No address is suggested:
  JapanesePod101's terms are unclear. Yomitan's list answers (`audioSourceList`) work, so its local audio servers do too.
- **Widget** (`widget/`, Glance): refreshed by `HonmaniWidget.refresh` on app use (leaving a book, app to the
  background, review session done, goal changed). Hourly refresh is a user-chosen exception to no background
  work: asked when the widget is placed (`WidgetConfigActivity`), Settings switch off by default, in `device`
  prefs (widgets are per phone); the periodic work exists only while the switch is on and a widget is placed.
  `WordWidget` asks a word being learned and answers on a tap; it never counts as a review (that would answer cards without the reader's judgement).
  Its sentence stays away when the book is hidden: the home screen is open to anybody who looks.
- Android 13+ shows no notifications without `POST_NOTIFICATIONS`, even a foreground service's; an
  Android 12 phone proves nothing. Ask when the work starts (`rememberWithNotifications`).

## Servers and sync

- **Credentials and servers:** OPDS 1.x only, own parser and `HttpURLConnection` client. Passwords are
  AES-GCM with a Keystore key (not androidx security-crypto). A login goes only to the server's own
  origin; redirects are followed by hand. Plain http and user CAs are allowed for home servers, with a
  warning; over http a login goes only after the server's 401 (the progress sync client also accepts Komga's 403), per server and Android network, never
  on a captive-portal hotspot (`data/net/`).
- **Progress sync:** KOReader's protocol, EPUB only, document id = KOReader's partial MD5, exact
  positions (`EpubPositions` follows ttu's character counting). Calibre-Web Automated wants its web
  password as HTTP Basic at `<address>/kosync`. No account creation in Honmani (Play would require
  account deletion; the protocol has none).
- **Manga from the reader's own server** (`MangaServers`, `MangaPositions`): any OPDS catalogue with `.cbz` files; tried with Komga 1.30 and Kavita
  0.9. Chapters are downloaded, not streamed: OCR, lookups and reading away from home need the file. Kavita's entry ids repeat between series, so a
  chapter is known by its address; what is noted leaves out the server's own part, which holds Kavita's key. A followed series brings only what
  was not there when it was followed, and nothing deleted comes back. The page read to goes both ways with the catalogue's own login, no
  second account: Komga by its Readium progression (`read-progress` wants PATCH, which Java's client cannot send), Kavita by the KOReader
  sync it serves for the key in the address (page from one, last page + 1 = finished). What only one side changed counts, else the further page.

## Manga: library and Mihon

- **Manga:** the library is `manga-library.json`, not Room; recognised text is cached per page outside the backup. Text comes from a `.mokuro`
  file, then the cache, then the models; one page at a time (`MangaPageOcrService`), a new chapter job replaces the running one.
- **Manga categories** are names on the series in `manga-library.json` and the backup; null means never chosen, and only then Mihon's come in with its
  backup (`TachibkSync.categoriesOf`; a manga names a category by its *order*). A category without manga does not exist, so there is no list to keep.
- **Marking whole series** (`MangaLibraryStore.markSeries`): "read" takes the chapters on the device, "unread" all known ones. Undo (`restoreMarks`) writes
  the old state with a new date, so another device follows.
- **What was read when** (`MangaShelf.history`) comes from the chapters' own dates (`MangaChapter.readAt`). Marking a chapter as read gives both dates the same moment,
  which is how it is told apart from reading.
- **Deleting chapters** (`MangaChapterFiles`) reaches the reader's own folders too, but only what was selected and confirmed, never by itself. A folder of
  pictures loses its pages and goes only when it is empty then: Android's document provider deletes a folder with everything in it. A `.mokuro` file stays.
- **Chapter bookmarks** are in `manga-library.json` and the backup; the newer change wins, unlike "read", which never goes back in a merge.
- **Manga chapters whose numbers start again in each volume** ("Vol.2 Ch.1") count as different chapters; the same number from two translators
  is one chapter. Every chapter of the later volumes then goes by its name (`nameKey`), not only the colliding ones, and keeps that key when the first volume is deleted.
- **Chimahon** keeps Mihon's folders and backup format; a real backup of 2.6.1 was read with titles, read marks and pages (`MangaShelf.isMihons` knows its name).
- **Search in Mihon** (while searching the shelf, only if Mihon is installed): action `eu.kanade.tachiyomi.SEARCH` with the extra `query`, sent to that
  package only; it opens Mihon's search over all sources (checked with 0.21.3). The app itself knows no sources.
- **What Mihon read** is only in its backups (`Mihon/autobackup/*.tachibk`), beside `downloads`; Android lets the app look into the picked folder
  only. So the app asks for the folder "Mihon" itself; it replaces watched folders inside it, but only after a complete scan, so progress is kept.
  Mihon's covers are in its private storage, out of reach: `cover.jpg` in the series folder, a picture the reader picks, one found online, or the first page.
- **Progress to Mihon** (`TachibkProgress`, "+" on the manga page): no other app can write Mihon's progress, and it pulls it only from "enhanced" trackers (Komga, Kavita …), not
  from AniList. But it opens a `.tachibk` from another app on its restore page (ACTION_VIEW, the address must end in `.tachibk`). The file is cut from Mihon's own
  newest backup: only chapters that are further here, without categories and tracking. Mihon's restore merges (`RestoreRepositoryImpl` in 0.21.3): read marks and pages only go
  forward, local details stay. A series added in Mihon since its last backup is missing from it.
- **Scans** (`MangaScanMemory`): page count and ComicInfo of an archive are kept by size and date in a cache file, as opening
  each one through Android's file access is slow. When what is read from an archive changes, raise the number in the file name.
- **Online covers** (`MangaCoverFinder`, off by default): AniList allows 30 requests a minute, forbids collecting in bulk and may hold adult entries, so
  one title at a time, only for manga on the device, `isAdult: false`, and only on an exact title. The dialog before switching on is the
  "prominent disclosure" the Play data safety answers rest on: keep it. The file name (`.chosen-`, `.online-`) tells where a cover is from.
- **AniList list** (`MangaTracking`): one way, and only ever forward; there is no queue, what is still to be sent is the shelf minus `Notes.told`. Signing
  in sends nothing by itself: a whole shelf set on a public list at once could not be taken back. Only a single exact title is linked by itself; otherwise the reader chooses.
  Implicit grant (AniList has no scopes, refresh tokens or PKCE; a token lasts a year): the phone gets it at `honmani://anilist`, accepted only within 30 minutes of the reader's
  own tap, as any page could open such an address; the computer has no address, so a second registration shows the token to paste. The API's 403 means "switched off
  for a while", not a refused sign-in. Without the numbers in `MangaTracking` the setting is hidden.
- **Manga as PDF** (`MangaArchive.PdfChapterSource`): pages are drawn when wanted, 2000 pixels high, by the renderer the PDF books use; nothing is converted.
  In a chosen folder PDFs count only inside a series' folder, or where there are no folders: next to folders they are more likely papers.

## Manga: viewer

- **Double tap in a manga while the pages settle:** the pager takes the first touch to stop them, so the page never sees it.
  `onDoubleTapWhileMoving` listens on the pager itself in the initial pass and zooms the page coming to rest.
- **A tap on a page's edge turns at once**, without waiting for a second one. If a second one follows quickly at the same place, the page comes back
  and is zoomed there (`MangaEdgeRhythm`); a third means leafing, and all three turn. Between the edges a double tap is waited for as usual. While pages still slide, the pager swallows the touch, so `onDoubleTapWhileMoving` takes edge taps itself, and `turningTo` counts on from the
  page being turned to. Waiting cost a Mihon user three of four quick taps.
- **Taps on a page's edge** (`MangaEdgeTaps`, asked through `MangaViewerState.edgeTurn` everywhere): sides, always on, or off. In a strip
  (`stripTurn`) an edge scrolls 80 % of the window on, its top third back; a magnified strip only shows and hides the bars. The volume buttons follow
  the book setting until something is chosen for manga (`MangaShelfSettings.volumeKeys` is null): the book setting lives in the web view.
- **Page size and zoom** (`MangaPageFit`): "full width" and "full height" are a zoom the page comes in with (`MangaZoomController.rest`), so ask
  `isMagnified` for "zoomed by the reader" and `isZoomed` only for "larger than the window". An edge tap first moves such a page on (`panStep`).
- **Double pages** (one picture, wider than high): in halves they are two panels of `MangaZoomController`; next to other pages they stand alone.
  Which ones are double is only known once they are loaded (`wide`), so the pairs are laid out anew when one is found and no page is turning.
- **How manga pages look** (`MangaPageLook`): one colour matrix in the page's own draw call, not a blend over it: Difference and Multiply need Android 10.
- **Between manga chapters:** after the last page and before the first one a card says what comes next or came before, and one more turn goes there;
  turning back opens the chapter before at its end (`backInto`), its arrow at its start. In a strip there is no card in the way: scrolling on 96 dp past
  either end does it. A zoomed page only turns by a swipe that began at its edge (`startOffsetAxis`), or looking at the edge lost the page.
- **Beside or below:** in a window wider than high (from 560 dp) the manga's lookup stands beside the page, on phones too; `LocalLayoutMode` is
  overridden for the panel alone. On a phone a tap still closes it, in the wide layout it stays.
- **The lookup panel over manga** (and on the desktop) draws words with the book panel's `LookupGroupItem`; the page slides up while the panel
  would cover the bubble (`MangaGestureMath.shiftAbovePanel`).
- **Zoom in continuous mode** (`MangaStripZoom`): the list is laid out shorter by the factor it is magnified, so it scrolls to both ends by itself.
- **Reading time in a manga** is counted only while the viewer is visible (`repeatOnLifecycle(STARTED)`): a manga left open in the background read on
  for hours. Hiding its bars hides the system bars too; leaving the viewer brings them back.
- **Two pages sideways**: a right-to-left series becomes pairs while the window is wider than high (`shownMode`), except panel by panel; the series'
  own mode is not changed. Panels as wide as the page come in two overlapping halves on an upright screen (`panelSteps`).
- **Empty manga margins** (`PageMargins`, off by default): only the fitted rectangle changes, so taps, bubbles and zoom work with the whole page's
  coordinates as before. In a strip the page is laid out without its margins; `pageRect` is where the whole page would lie, and
  `MangaStripZoom.contentOf` tells the panel's shift the same.
- **Screen and margins per series** (`MangaSeries.rotation`, `cropMargins`; null: as for all): chosen in the viewer they belong to the manga, in the
  settings to all; back at the value for all they are null again. The two icons beside the page number do the same.
- **Panel by panel** (`MangaPanels`, off by default): own detection, no model. A page is cut along straight gutters (slanted too) that are at least
  80 % paper, so a bubble may lie over them, with something drawn along both sides; rows before columns. Tuned on 39 pages of ブラックジャックによろしく:
  looking further than a few pixels for a frame beside a gutter finds "gutters" inside drawings, unless it is a full one (`FRAME`). It takes about
  0.1 s a page and runs after the pictures are loaded. Pictures on cards show the panel too (`MangaCut.scene`).
  "Whole page first" puts the page itself before its panels (`wholeFirst`); `panelAt` must never choose it, since it holds every point.

## Manga: words, cards

- **Taps in a manga** mean a word, not a character as in a book: a finger hides several. `MangaBubble.characters` has the place of each character
  (CharSpot's boxes, a `.mokuro` line shared evenly); `WordAtTap` goes back to the word's start. The sentence in the panel still takes single characters.
- **Manga lookups** keep series, chapter and page (`word_lookup.manga_*`, names as in the manga library, so the same on every device) for "Open in
  manga". Opening a page that way moves the reader's place only once a page is turned.
- **Drawn sounds are no words** (`SoundEffect`): kana alone with one of them three times in a row (プルルルル) say so in the panel and are not recorded;
  the dictionary found 縷々 in them. ドキドキ stays a word, but a bubble of nothing else (`isDrawnSound`) is only saved with the star.
- **A tap beside every known bubble** reads the place (`readSpot`); kana that begin with no word (`SpotText`) are a misreading and open nothing; the same for a known bubble of a few such kana in a very large box.
- **Names in kanji** (`UnknownName`): 2 to 4 kanji of which no dictionary has two together (斉藤) are said to be a possible name, and the single
  character's entry below is not recorded.
- **A sign that leans on the letter before it** (ー, 〜, 々; `JapaneseText.leansOnBefore`): a tap on it means the word before it, in books too, and one
  alone is never recorded. The dictionaries do have entries for them.
- **A word tapped beside the one meant** is taken back by the next tap in the same bubble within 3 s (`LookupRecorder.recordTap`), unless something was
  done with it. The panel keeps the word before until the next is found, and its height over one bubble only grows, so it does not jump.
- **Particles get no card** (`PARTICLES` in `ReviewDao`) unless starred: in a manga a finger often lands on の. They stay in the word list.
- **Manga picture on review answers** (`MangaPictures`, `MangaPictureStore`): the panel around the bubble is cut out of the page when a word is
  looked up and kept in `noBackupDir/manga-pictures`, because chapters get deleted while their words are still learned. Words of one panel share a file;
  over 200 MB the oldest go, never one the reader chose ("Change picture"). Without a kept one it is cut from the page as before; the sentence is
  found in the page's recognised text, which may differ a little.

## Text recognition and AI

- **OCR, AI, and Mihon invariants:**
  - ONNX Runtime telemetry stays off: `OnnxRuntime` on both platforms, and strip `ai.onnxruntime.TelemetryInitializer` in `app/src/main/AndroidManifest.xml` (verified by `scripts/check-apk.sh`).
  - OCR models download from the release `ocr-models-1` of this repository (`OcrModelCatalog.BASE_URL`, both sets); `scripts/ocr-models/build_models.py`
    makes them. Never replace a file in a release: its hash is pinned in published apps. New models get a new release (`ocr-models-2`) and new file names.
  - Optional Gemini API calls (`GeminiClient`) stay strictly opt-in, off by default, header-only (`x-goog-api-key`), redirects disabled, and context-capped.
  - Mihon integration is zero-copy over watched folders (no `MANAGE_EXTERNAL_STORAGE`) with decoupled, ahead-only `.tachibk` progress sync.
  - Keep `Backup.SETTING_TYPES` aligned with persisted/restored setting keys and types (`BackupSettingKeysTest`).
- **An open chapter is read ahead to its end**, then the pages before, stopped when the chapter is left: it is read anyway, and "Find in this chapter" needs it.
- **Reading ahead** (`MangaReadAhead`, off by default) runs through the same scheduler as a chapter asked for, which replaces it; a cancel keeps it
  quiet until it is switched on or asked for again. Switched off, it still reads up to `SAMPLE_PAGES` of each series, over several short chapters if need be, unannounced, for the
  level on the cover (`Difficulty` needs 500 words) (not with levels hidden or the battery low). `MangaGrader` grades from the cached text, per device, apart from the books' grades.
- **Two bubbles in one box, small numbers, large signs** (`MangaTextColumns`, `ComicTextDetector`): the columns of one bubble begin at the same height,
  so a box is cut where a column begins more than 1.2 characters off or stands more than 3.2 away. Numbers standing upright in a column are read once
  more from a larger cut-out, taken only if that gives more digits. Boxes between 0.2 and 0.4 count where nothing surer is. All three measured on 39
  pages of ブラックジャックによろしく (every number right, both joined pairs apart, no wrong cut). Pages read by an earlier version keep their text.
- **Slanted and painted signs** (`MangaPageOcrService.readSpot`): the detector gives them 0.08 to 0.3, too little for a page read on its own. A tap
  beside all text looks again with 0.07, on the whole page and then closer up, scaled down smoothly (without that a board fell from 0.16 to nothing), and keeps what it finds; the bars react at once, and anything done
  meanwhile calls it off. 57 taps on drawings gave no false text. At an edge, which turns the page, holding offers "Look up the text here".
- **PDF OCR:** every PDF is read by OCR; a checkpoint per page lets a retry go on; the EPUB keeps the PDF's hash, so the same PDF is recognised.
  Ask an ONNX model for its input size: `deim-s-1024x1024` takes 800 x 800, and no PDF could be read until 2026-12-22 because tests only used fake
  models. After a change to models or preprocessing, convert a real PDF on the phone.
  Conversions run one at a time (each needs most of the memory and cores); the library's card shows the working one, else a waiting one,
  else the one that ended last (`shownJob`), as WorkManager lists jobs in no useful order. Leftovers of abandoned ones are swept at the start.
- **OCR speed (measured on a Snapdragon 855):** half the cores, split between lines or bubbles read side by side and threads for each (`OcrThreads`);
  every core at once was slower, as the small ones hold the others up. Manga: CharSpot reads a whole bubble in one step (character errors 2.1 %
  against 5.7 % with manga-ocr on 400 bubbles, 4 times faster). Books: most of the loading time was unrolled PARSeq graphs, so preparing models
  in advance (ORT's optimised files) is not worth its storage. CharSpot wants Pillow's bicubic resizing with antialiasing (`resizeBicubic`) and a
  margin around the detector's box, else a final 。 is lost. Per-pixel Kotlin loops need whole numbers and no calls, and tensors a direct buffer:
  that alone was 3.5 of 5 seconds a page. Measure in the app, not only the models.
- **Numbers upright in vertical text** (25 in the room of one character): PARSeq sees the column turned on its side and reads some kanji instead (4 of 10
  right with two digits, none with three). `UprightNumbers` finds them by shape, they are read upright on their own (8 and 5 of 10; no kana or kanji
  taken for one, one extra short reading in about 190 characters). Manga goes through CharSpot and is not covered.
- **Shared pictures** (`PictureReader`, `PictureLookupScreen`): read with the PDF models, which know horizontal and vertical lines; dark screens are
  inverted first. An overlay over other apps was decided against: it needs the accessibility or screen-capture permissions Play asks to justify.
  Tall pictures (a long screenshot) are read in overlapping slices; photos are turned by their EXIF note first (`PhotoRotation`).
- **AI answers** can be reported (a mail to CNFSD Labs, written and sent by the reader): Google Play asks for it. Google's terms allow the Gemini API
  only from age 18 and in the EEA, Switzerland and the UK only with a paid key: the consent dialog says both.

## Desktop (Windows)

- **Desktop reader:** one native library (`desktop/native`, WebView2 + Windows voices + Media Foundation), built only by `windows.yml`;
  without it (Linux, tests) everything but the book page runs. All WebView2 calls run on its own thread; its global objects are never
  destroyed on purpose (Windows kills the threads first, a destructor then crashes the exit). There is no `WebViewAssetLoader`:
  `DesktopAssetServer` answers the same origin, everything else gets 403. SmartScreen and crash upload are off (privacy policy).
- **Desktop layers:** WebView2 is a real window above Compose, which can't draw over it. It stays mounted and is hidden
  (`readerVisible` in `SharedHonmaniApp`) for every other screen; a message over an open book stands in the bar above it, in place of the title.
  Hidden, its `SwingPanel` must have size 0: Compose holds it in an opaque panel that otherwise covers the whole window in grey.
  A book opens only after its page has the window's size (`onRegisterAwaitShown`): ttu loses the place if the size changes while it loads.
- **Desktop keyboard focus** is shared by two windows: closing the lookup gives it back to the page (`NativeWin32Bridge.focus`), or its keys are dead
  until a click. Dropped files reach only Compose's own drop target (`FileDropTarget`), never one set on the AWT window.
- **Desktop Escape:** `PlatformBackHandler` registers in `BackHandlers`, last one first, like Android's back. Escape on the page arrives
  as `BridgeMessage.Escape`, elsewhere as a key of the window; both call `BackHandlers.back()`.
- **Smoke test:** `WindowsSmokeTest` drives the packaged app from outside: data folder through `LOCALAPPDATA`, the page through WebView2's
  own policy key (the environment variable is ignored for administrators), clicks and keys through `Robot`. Close with the
  window's X: `taskkill` also hits the launcher's hidden window and hangs it. Keep the shipped app free of test hooks.
- **One Honmani at a time on Windows** (`SingleInstance`, a file lock in the data folder): two would overwrite each other's settings and progress.
  A second start brings the open window to the front; one started while the first is closing waits for it.
- **What the desktop's reader page reports** goes to `ReadingTracker` and `ProgressSync`, as on Android. Never write a book's characters beside
  the tracker: it measures a page by the characters saved before, and counted nothing whenever the other write came first (until 2026-12-24).
- **The page is a native window above Compose:** every dialog or lookup over the open book must hide it (`pageCovered` in `SharedHonmaniApp`); hiding the whole reader instead
  would end the panel's coroutines, and with them the card being made.

## Compose and Android traps

- **Compose callbacks: `{ x -> local(x) }`, not `::local`.** Two references to a local function are equal even if they captured different state, so
  `rememberUpdatedState` keeps the old one: after a second tap in a bubble the panel's sentence did nothing (2026-12-23).
- A continuation resumed from callbacks on other threads must resume at most once (`AtomicBoolean`).
  Catch exceptions from other apps' content providers.
