# Honmani

Honmani (本まに, from the Kansai ほんまに, "really?!") is a Japanese ebook and manga reader for
Android and Windows Desktop with a pop-up dictionary. Open a book, tap any word and see what it means, even when it's
conjugated: 食べさせられなかった leads straight to 食べる.

- Dictionaries with one tap on the first start (English or Japanese definitions), or any
  Yomitan dictionary; a download can be cancelled and picks up where it stopped
- EPUB and text files (Aozora Bunko too); text shared from another app or pasted becomes a book; an
  optional catalogue of about 17,000 public-domain Aozora works to search and add (online only after a tap)
- Vertical or horizontal text, furigana, reader fonts, continuous scroll and horizontal vertical
  page-snap; pages turn with a tap, a swipe or the volume buttons. Optional: immersive mode, e-ink mode
  (black on white, no animations, grey marks), your own CSS. A tap on a picture opens it full screen with zoom
- On-device Japanese PDF OCR → EPUB: optional on-demand NDLOCR-Lite v2 models convert scanned Japanese
  PDFs into reflowable EPUBs locally on CPU (Apache PDFBox + ONNX Runtime). Every PDF is read this way, also one
  that already has text in it
- Manga Reader: five reading modes (RTL paged, LTR paged, double spread, continuous vertical, and
  vertical snap), `.mokuro` overlay support, optional on-demand live manga OCR (comic-text-detector +
  CharSpot) and region re-OCR, reading panel by panel, Mihon in-place watched folders (no duplicate copies), single `.cbz` and PDF files,
  ahead-only `.tachibk` progress sync, and Anki panel screenshot cards
- Windows desktop app: books (in WebView2, offline, same Content-Security-Policy) with lookup by click or Shift + hover as in
  Yomitan, bookmarks, highlights and enlarged pictures; the same library, book servers, Aozora catalogue, words, review, dictionaries,
  progress, settings, backup and sync screens as on Android; manga, PDF OCR and AI explanations; Anki through AnkiConnect
  (`127.0.0.1:8765`), words and sentences spoken by the Windows voice. Not on Windows yet: read aloud, audiobooks
- Optional AI sentence explanation (BYOK via Google Gemini API): off by default, sends only the selected
  sentence, the word, up to 3 sentences on either side and your own question (or a single cropped manga bubble JPEG for Vision
  re-read) on explicit tap with your own encrypted API key
- Search in the open book (reader menu): every match with its surroundings and place; a tap opens the
  book there and marks it
- Read aloud (reader menu, or "Read aloud from here" in the lookup panel): the phone's Japanese voice
  (Android's text-to-speech settings) reads from the page on screen or the looked-up sentence, marks the sentence it says and turns the pages by itself;
  play/pause, previous and next sentence and speed (0.5 to 2.0) are in a bar over the page.
  Pronunciations (reader menu): per book, "read this text as these kana" for names the voice gets wrong
- Audiobook (reader menu, EPUB and text files): pair a book with an audio file and a subtitle file (SRT or WebVTT);
  subtitles are matched to the book's text, the sentence being heard is marked and the pages turn by
  themselves. Previous/next move one subtitle, speed 0.5 to 2.0, per-book sync offset (-4.0 s to +4.0 s), the place is remembered per book.
  Subtitles not in the book are skipped; if fewer than half are found, the bar asks whether the files fit.
  Or make one with your own Google Cloud voice (costs money, shown before you start, with a spending cap).
  "Export audiobook" (the audiobook dialog or a book's sheet in the library) saves the audio and an SRT into a folder you pick
- Read aloud and the audiobook keep playing with the screen off or another app in front (a notification
  with play/pause and stop; Settings → Reading turns it off) and stop when you leave the book
- Named bookmarks (reader menu): as many places per book as you like, jump from a list, rename or delete
  (Undo); a slider over the book shows the place as % and characters and jumps on release. After a jump,
  "Back to where you were" returns. Bookmarks are in the backup
- Highlights in four colours (EPUB): long press a word, choose what to mark (selection, sentence, or paragraph; a sentence
  at first, then the one you chose last) and a colour in the lookup panel; a new highlight replaces any it overlaps. They
  show in every theme; a tap on one shows the word's meaning, then its colours and a bin (Undo); the reader menu
  lists them and jumps to one; Progress shows all of all books as small pages, and any can be shared as a picture. In the backup. Making them needs "Look up selected text" (existing ones
  stay when it is off)
- Readings, definitions, word frequency, pitch accent and kanji details for every tap; tap a Japanese
  word inside a definition or example sentence to look it up in turn (Back steps out, nothing counted);
  Settings → Reading can hide the pitch accent (dictionaries stay installed) and resize the panel's text
- "N× in this book" next to a word in a graded book: how often the book uses it (all its forms); a tap
  searches the book for it (Settings → Reading can hide it)
- Example sentences from your own books: under "Examples", up to three sentences with the word from what you
  have already read, never from what is still ahead
- Marks in the book on words you are learning or have not met yet, and a list of the words a book (or the
  chapter ahead) holds that you don't know; "Ignore word" sets aside names and wrongly split words (no mark, no card, not
  counted), with a list in Words to undo it
- Every tapped word is saved with its sentence, except grammar words such as の or です ("Don't save this lookup" in the panel takes it back, with Undo; a long press
  to select text saves nothing); send words to Anki
  (AnkiDroid or an `.apkg` for Anki on a computer). Cards use Honmani's own note type, a sentence-first
  variant, or your own note type (Lapis, Marvin's Mining Note or any other): you choose which field gets
  what, and Honmani never adds fields to it or changes its template
- Search the dictionaries in Japanese, romaji or English (Words, or the launcher shortcut "Search"); the
  button 部首 finds a kanji by its parts (radical search)
- Flashcard review of the words you are learning, with the sentence you met them in (and, for a word from a manga, its panel): two buttons
  (Forgot / Got it), a memory model (FSRS) that also counts words you read in books, new words ordered
  by the book you are reading, a daily review limit (50, 100, 200 or none), words due today tinted in the
  book and answered right in the lookup panel when you tap one (Settings → Flashcards), cards known for a year retired, speaker buttons for the word and the sentence (optionally played by
  themselves, with the phone's voice), and a book's words learned before you read it (book sheet)
- Coming from Anki or WaniKani: bring over what you learned in an Anki deck, with the progress of the words you are still learning
  (review them on in Anki or in Honmani), your WaniKani vocabulary, a word list, or take a quick quiz; every step can be undone
- Look up words in other apps: select text, or share a screenshot (a game, a chat) and tap its words; the picture is read on the
  device, after a one-time download (Android)
- "You can read this now": sentences you once needed several lookups for, shown again when you know all their words (Progress)
- Reading statistics (time, characters, speed), a reading level with titles, milestones as red seals in a stamp book, a map of all
  everyday kanji that fills as you read, optional soft sounds, rain, stream or sea in the background (with a timer for reading in bed), a day that starts
  at 04:00, or when you choose (Settings → Goal and time); reading time per day and book (time with an audiobook or Read aloud playing is counted
  separately) can be exported as a CSV for the Refold app (Progress, Statistics)
- A reading summary of any past or current month or year (Progress → Overview → Reading summary): time,
  characters, books finished, new words, words learned, most looked-up word, best streak, level change, busiest day;
  shared as a picture, never shown unasked
- Book difficulty from 1 to 100, worked out on the phone from the text
- Your own book server (OPDS, such as Calibre-Web): browse, search, download; "Japanese books" at the top
  of its start page lists only those. A folder on the phone: add
  it once, or watch it (Settings → Books and sync) and its new books join when the library opens
- Manga from your own Komga, Kavita or other OPDS server: download chapters or a whole series, have new chapters come by themselves, and
  go on at the page you left on another device
- Accent colours, a second one for manga, or a random one every day or every launch (Settings → Appearance)
- A home-screen widget: continue reading (cover, title, % read; a tap opens the book), cards to review (a tap
  opens the review) and today's reading goal. It updates when you use Honmani; placing it asks whether
  it should also update every hour (Settings → Goal and time, off by default). A second widget shows a word you are
  learning: a tap gives its reading and meaning, the next tap another word
- Reading progress sync with KOReader (e-readers, Calibre-Web Automated, Komga), to the character
  (Komga keeps the chapter), with the last sync and error shown in Settings
- Back up settings, progress, statistics, saved words and flashcard reviews to one file, for a new
  phone; Android's own backup takes them along too, and a new install offers to restore them
- Coming from ッツ Ebook Reader or Hoshi Reader? Bring your reading history along: time, characters and your place in each book
- No account, no ads, no tracking ([privacy policy](docs/privacy-policy.md))

## Status

In testing before its first release on Google Play (Android 8.0 and later). The Android app will be offered
on Google Play only; there is no APK download here. Windows builds are the artifacts `honmani-windows-msi`
and `honmani-windows-portable` of the Windows workflow.

## Building

Requires JDK 21, the Android SDK (platform 37.2), and Node.js 24 with pnpm 12 (for ッツ Ebook Reader).

```sh
git clone --recurse-submodules <repo>    # or: git submodule update --init
./gradlew :shared:jvmTest :shared-ui:jvmTest :desktop:test
./gradlew lintDebug testDebugUnitTest assembleRelease assembleInternal assembleDebug
scripts/check-apk.sh app/build/outputs/apk/release/app-release-unsigned.apk
```

Browser tests for the reader's JavaScript run against the ttu build Gradle produces:

```sh
cd web-tests && npm ci && npx playwright install --with-deps chromium && npx playwright test
```

Playwright has no Chromium build for Ubuntu 26.04 yet: there, set
`PLAYWRIGHT_HOST_PLATFORM_OVERRIDE=ubuntu24.04-x64` for both the install and the run.

The Windows app needs its native bridge `honmani_win32.dll` (CMake, MSVC, WebView2 SDK), which is not in git:
[`.github/workflows/windows.yml`](.github/workflows/windows.yml) shows how it is built, then runs
`:desktop:createDistributable :desktop:packageMsi` and drives the built app once through `:desktop:smokeTest`.
On other systems `./gradlew :desktop:run` starts the app without the book page.

`check-apk.sh` is the release gate CI runs on every push: 16 KB page alignment of native libraries, a
complete bundled reader, and no Play-restricted permissions.

## How it fits together

- **Reader.** [ッツ Ebook Reader](https://github.com/ttu-ttu/ebook-reader) (ttu) is a pinned submodule,
  built with the small patches in `third_party/patches/` (each explained in its README) and served
  offline in a WebView on `https://appassets.androidplatform.net`. Scripts in
  `shared/assets/honmani/` are injected at document start: they report taps, page turns and
  positions to the app, hand books to ttu, and read and write ttu's settings. ttu shows a book's HTML
  as it is, so pages carry a Content-Security-Policy that keeps scripts in books from running
  (`ReaderPolicy`), and links leave the reader only on a tap.
- **Multi-module architecture (Kotlin Multiplatform).**
  - `:shared`: core data, Room database, lookup/deinflection, OCR catalogs/pipelines, manga/Mihon
    library & `.tachibk` sync, backup/`SyncFolder`, Anki/AnkiConnect, and Gemini REST client.
  - `:shared-ui`: Compose Multiplatform UI shared across Android and Desktop.
  - `:app`: Android host (WebView, Keystore, SAF, `PlaybackService`, Glance widget, AnkiDroid).
  - `:desktop`: Windows Desktop host (WebView2, DPAPI, Windows TTS/Media Foundation, AnkiConnect);
    `desktop/native` is its C++ bridge.
  - `buildSrc` builds ttu; `web-tests` holds the browser tests of the injected JavaScript.
- **Library.** Honmani keeps the book files (named by SHA-256) and feeds them to ttu, whose storage is
  only a cache. Text files are converted to UTF-8; Aozora Bunko texts become EPUBs with furigana,
  headings and notation (`data/library/`). Shared or pasted text (`ui/library/SharedText`, at most
  5 MB) takes the same way in as a text file named after its title.
- **Lookup.** Honmani's own deinflection rules (`lookup/Deinflector`, test corpus in
  `app/src/test/resources/`) over Yomitan dictionaries imported into Room (`data/dictionary/`,
  definitions stored compressed). The panel draws Yomitan's structured content natively. Optional
  Tatoeba example sentences (`data/examples/`) show as a collapsed "Examples (n)" row.
- **Words and Anki.** Every tapped word is saved and ranked by a decayed score (`data/words/`); cards go to
  AnkiDroid through its content provider or into an Anki package (`anki/`). Spellings one dictionary
  entry lists together (当たり前, 当り前) count as one word for marks and progress (`SpellingVariants`).
- **Book servers and sync.** OPDS 1.x catalogues with Basic or Digest login (`data/opds/`), and
  KOReader's sync protocol with exact positions between KOReader's XPointers and ttu's character count
  (`data/sync/`). Passwords are encrypted with an Android Keystore key; over plain http a login is sent
  only once the server asks (`data/net/`). Plain http and certificates from the user's own CA are
  allowed for these home servers only; the public services Honmani downloads from need https with a
  public certificate (`res/xml/network_security_config.xml`).
- **Statistics.** Reading time and characters per book and day (`data/stats/`).
- **Reading history from elsewhere.** Settings → Backup → Bring your reading history takes the zip export of ッツ Ebook Reader or Hoshi Reader
  (`TtuHistory`): time and characters per day and the place in each book, matched by title.
- **Backups.** One zip of JSON through the system file picker (`data/backup/`): everything but the
  books, which are named by content hash (review cards, logs and read days ride on their word, matched
  by spelling and reading); a restore merges and keeps what books not in the library had until the same
  file is added again.
- **Sync folder.** Settings → Backup → Sync folder: each device writes its own
  `honmani-sync-<id>.zip` (backup format plus edit times and deletion markers, no passwords) to a folder
  you pick when the app goes to the background, and merges the other devices' files on its next start
  (`SyncFolder`, `SyncMerge`).

## Licence

Honmani is free software under the [GNU General Public License v3.0](LICENSE) or (at your option) any
later version. It comes with no warranty.

It includes [ッツ Ebook Reader](https://github.com/ttu-ttu/ebook-reader) (BSD 3-Clause) and the
libraries listed in the app under Settings → Help and about → About Honmani. The review scheduler implements the published [FSRS-6](https://github.com/open-spaced-repetition/fsrs4anki) formulas and default parameters (Open Spaced Repetition, MIT). Dictionaries and fonts are downloaded from
their publishers and keep their own licences. The radical search ships EDRDG's RADKFILE, KRADFILE and
KANJIDIC2 data (© Electronic Dictionary Research and Development Group,
[CC BY-SA 4.0](https://www.edrdg.org/edrdg/licence.html)), converted by
`scripts/radicals/build_radicals.py`. Aozora Bunko gaiji notes (第3水準/第4水準) are read with a JIS X 0213
table from Unicode's [Unihan database](https://www.unicode.org/Public/UCD/latest/ucd/Unihan.zip)
(Unicode 18.0.0, [Unicode License v3](https://www.unicode.org/license.txt)), converted by
`scripts/jisx0213/build_jisx0213.py`. The optional example sentences (Settings → Reading → Example sentences,
off until switched on) are from [Tatoeba](https://tatoeba.org) (Japanese sentences with English
translations, [CC BY 2.0 FR](https://creativecommons.org/licenses/by/2.0/fr/)), packed by
`scripts/examples/build_examples.py` and downloaded from this repository's GitHub releases only when
the reader turns them on. Every network use is listed in the [privacy policy](docs/privacy-policy.md).
