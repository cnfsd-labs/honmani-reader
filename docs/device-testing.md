# Device testing

Format: do -> expect. Only what tests can't prove: setups, real devices, other apps, things that broke before. How a screen
looks and behaves in detail is in the code and its tests. List the sections with `grep -n '^## '`, read the one your change
touches; the Release pass for every release. A new entry needs a reason a test can't cover it: one or two lines.

## Getting the APK

- Latest green **Android** workflow run -> Artifacts -> **honmani-test-apks**: `app-internal.apk` (release code; use for checks
  and timing) and `app-debug.apk` (WebView inspectable from `chrome://inspect`). Each run signs with a new key: uninstall the
  old build first (clears dictionaries). The artifact is kept for 30 days.
- Timing: `adb logcat -s Honmani.lookup` prints each lookup's duration.
- **Reader looks wrong** (blank page): open the book, wait 5 s, back to the library, Settings -> Help and about -> **Share
  diagnostics**, send to cnfsd.labs@gmail.com or an issue. Nothing is sent automatically.
- Test files: `docs/samples/tebukuro.epub` (also on first start; Settings -> Reading -> Sample books has eight more; no text =
  app bug), any DRM-free Japanese EPUB, an Aozora `.txt` (unzip the ルビあり zip).

## Release pass (fresh install of the release build, ~10 min)

- First start (uninstall first; a blocked import worker only shows with nothing cached): open the sample from the empty library
  -> text within seconds.
- Tap words (conjugated, furigana; also in their middle -> the whole word, marked from its start); add an EPUB and an Aozora
  `.txt`; tap an EPUB in the file manager and Chrome downloads -> Honmani under "Open with".
- Text recognition in the **release code** (`app-internal.apk`): read one manga page and convert a short scanned PDF.
- Vertical/horizontal; rotate; dark mode; volume down/up = next/previous page (volume in the library); with the panel open a
  volume press only closes it.
- Long press a word: marked while held, panel on release, no blue handles or Copy toolbar; moving first cancels. Dragging after
  the mark extends it across ruby and columns, the page stays still. A quick flick still turns the page.
- AnkiDroid card; Words -> export -> "Anki package", import in desktop Anki (audio in the chosen deck).
- Settings -> Dictionaries: start a download, Wi-Fi off at about half and on again -> it goes on from there. Cancel -> it stops
  and is offered again.
- Force-stop, reopen -> books, dictionaries, position kept.

## Reader settings

- **Immersive**: bars hidden in a book (`dumpsys window | grep ITYPE_STATUS_BAR` -> `visible=false`), shown elsewhere; a swipe
  from the top edge shows them briefly; the position does not move (bar show, switch, rotate, reopen).
- **E-ink**: black on white in any theme (`getComputedStyle(document.body).backgroundColor` through the DevTools socket), no
  animations; off restores the theme exactly (`localStorage.theme` unchanged).
- **Custom CSS**: `p { line-height: 3 }` changes the book, not ttu's menu; position kept; lookup works. `url()` makes no network
  request (local server behind `adb reverse`: background, content, border-image, @font-face).
- **Edge taps**: just outside the chosen width looks up, just inside turns (vertical: left = next); links, footer, long press and
  middle unchanged; with the panel open the first tap only closes it.
- **Pictures**: tap -> full screen, pinch and double tap zoom, Back -> same page; text beside it still looks up.
- **Reader menu**: a tap on the strip under the text or a long swipe up opens it, with the gesture bar on; short, diagonal and
  page-turn swipes don't. Its one-time hint comes back by removing `reader_menu_hint_shown` in `device.xml`.

## Lookup panel

- Short and long word, kanji, non-word -> the top edge stays at about half, content scrolls; drag up, down, closed. Landscape usable.
- 150 % lookup text and the system's largest font, long word with furigana -> nothing cut, buttons reachable.
- Nested lookups: a character in an example -> its entry, Back one at a time, not in Words.
- "Don't save this lookup" -> word not in Words, Undo brings it back; on a saved word count, card and progress go back.
- "Uses in this book" needs a graded book; pitch accent needs a pitch dictionary (e.g. Kanjium).

## Word marks and known words

- Look up a word, turn the page -> its forms tinted. First marks after an install or dictionary change take seconds, then fade in
  within about 1 s; a turned page shows them at once. WebView draws no underlines in highlights: check marks on the phone.
- Known by frequency needs a frequency dictionary (e.g. Jiten). Top 1000 -> the book's "% known" rises; Undo -> falls.
- **Anki deck**: "As before" -> nothing of it in Review; "In Honmani from now on" -> due on Anki's day; the deck unchanged.
- **WaniKani** (a read-only token from wanikani.com): bad token and airplane mode -> readable messages; Network activity lists only
  api.wanikani.com; a backup carries no token.

## Anki

- Delete a card in AnkiDroid, Words -> "Check against Anki" -> the mark goes; a card made there -> marked.
- Card types "Honmani", "Sentence", "My own" (fills the user's note type, no field added, template untouched).
- The first card to an older Honmani type adds `FuriganaPlain` once. Changing a note type moves `scm`: the next AnkiWeb sync is
  one-way, sync all devices first. Importing an `.apkg` over an older type makes "Honmani Sentence+".

## Review

- Answer by button and swipe, Undo, Back mid-session -> answers kept. Haptics: `adb logcat -s Honmani.haptic`.
- Sound: logs prove the path, not the sound (`adb logcat -s ReviewAudio`: `play word|sentence source=...`, `focus ...`,
  `auto skipped ringer`). Home, Back or a new card stops it; other audio ducks and comes back; ringer silent -> no auto-play. On
  a phone that may play sound, listen once.
- "Day starts at" 4 am: 02:00 reading and reviews count for the day before.
- A word tinted due, tapped in a book -> Forgot / Got it; Got it -> tint gone, Undo brings it back. Not on a long press.
- "Open in book" -> at the sentence, Back -> the same card. Largest font: chips and buttons uncut.
- Refold export twice on one day -> the second has only the new minutes.

## Search in the book

A repeated word -> hits in reading order; a late one opens there, yellow briefly (also far down a long paragraph, vertical and
horizontal, paged and continuous). Check the speed in a long book; the keyboard does not cover the list.

## Read aloud

Needs a Japanese voice (Android Settings, Text-to-speech) and audible media volume, so not on a phone that must stay silent:
there check the bar, the marks and `adb logcat -s ReadAloud`.

- The mark follows sentence and words; the book turns itself at the page's end, in both directions, paged and continuous. A swipe
  detaches, "Follow" brings it back.
- Tap a word -> pauses, goes on when the panel closes. Another player or unplugged headphones -> paused for good; a notification
  sound or call -> goes on by itself ("audio focus lost for a moment", "audio focus back").
- Screen off or Home -> goes on, also across a chapter, with a notification; the library or closing the app ends it.
- Rotate, change font, close the book while reading -> no crash, no voice left. No Japanese voice -> the bar says so.
- Reader menu -> Pronunciations: the kana are spoken ("speak" line in the log).

## Audiobook

Needs an EPUB, an audio file and an SRT/WebVTT matching the text; use a silent recording. Reader menu -> Audiobook.

- The heard subtitle is marked, pages turn and count as reading (progress sync gets the position, not after a far jump).
- Subtitles not in the book change nothing; under half found -> the bar says so. Interruptions and screen off as in Read aloud.
- Export -> audio and UTF-8 SRT play elsewhere; twice -> "(1)" names; a full folder -> readable sentence, no half file.
- Delete the audio file, play -> "audio is gone", "Change files". Unplayable audio, empty subtitles -> readable message.

## Audiobook made with a Google voice

Costs money: needs your own Google Cloud API key (Settings -> Flashcards -> Voice) with billing on; a book of about 2,000 characters
is roughly $0.06 with a Chirp 3 voice.

- No key, wrong key, TXT book, cap under the estimate -> it can't start and says why, nothing billed.
- Start, leave the reader, lock the phone -> goes on (`adb logcat -s Honmani.audiobookmaker`). A small cap stops it, "Raise cap and
  continue" goes on from the same sentence. Airplane mode -> waits and resumes.
- Finished -> marks follow within about 50 ms. "Delete audio" or removing the book -> `files/audiobook/generated/<hash>/` gone
  (`run-as ls`).

## Bookmarks and the reading slider

Paged and continuous, vertical and horizontal, EPUB and TXT: drag the slider -> nothing moves until release, then "Back to where
you were" returns to the exact page. A bookmark opens its page. With progress sync nothing is sent after a jump until a page is turned.

## Highlights

EPUB; light, dark, sepia, black, e-ink; vertical/horizontal; paged/continuous; with and without furigana.

- Selection / Sentence / Paragraph, also over a page break -> right text coloured, furigana not. Reopen, change font size, rotate
  -> same text. A new one replaces overlapping ones, Undo brings them back.
- Word mark, lookup mark and search hit never hide the text over a highlight.
- Share as a picture -> brackets, long dash and small kana turned right; the preview shows the same card.

## Reading progress sync (KOReader)

Setup: KOReader on an e-reader (or Calibre-Web Automated with its "CWA Progress Sync" plugin; in Honmani its plain address and
Calibre-Web login suffice), same sync server, same EPUB on both. Settings -> Books, manga and sync -> Reading progress sync.

- Each side offers the other's page ("Continued at ...% from ..."). Aozora-converted books match only with the same EPUB.
- Offline: read in Honmani, back to the library, reconnect -> KOReader gets the last page without reopening the book. Conflict: read
  on offline in Honmani, open and close at the older place in KOReader, reconnect -> "Where to continue?".
- Komga: the user needs the KOREADER_SYNC role and the library "KOReader hash"; sign in with its address, an API key as user name
  and any password; it keeps the chapter only. Kavita (untested): `<address>/api/koreader/<API key>`, any user name and password.
- Server off, turn a page -> "Last attempt failed ...", also in that book's menu; server back, "Sync now" -> cleared.

## Back up and restore

- Back up to a file, uninstall, reinstall, get a dictionary, restore -> colours, reader settings, Words, Progress, Statistics return.
  Re-add a book -> old page. The same file twice changes nothing.
- With progress sync, read on in KOReader after the backup, restore, add the book -> KOReader's page, not the backup's.
- Folder with another install's `honmani-backup.zip` -> renamed with its date and offered. Turn pages, back to the library -> folder
  copy and `files/auto-backup/honmani-backup.zip` are newer; Home without a change -> neither is rewritten.
- Sync folder, two phones (copying `honmani-sync-*.zip` by hand is enough): words, deletions, position and reading reach the other on
  its next start; starting again changes nothing and doesn't rewrite the file. No `.part` file stays.
- Android's backup over USB without a Google account (debug-only local transport; undo afterwards):

```sh
adb shell bmgr enable true
adb shell bmgr transport com.android.localtransport/.LocalTransport
# open the app once and send it to the background, then:
adb shell bmgr backupnow app.honmani.reader.debug      # "Success"
adb uninstall app.honmani.reader.debug && adb install app-debug.apk   # restores at install
# the first start offers the restore; check the words and settings
adb shell bmgr transport com.google.android.gms/.backup.BackupTransportService
adb shell bmgr enable false
```

## Watched folder

`adb push x.epub /sdcard/Documents/honmani-watch/` (Android 11+ refuses the root of Downloads), Settings -> Books, manga and sync ->
Watched folder, open the library -> the books appear once. Remove one in Honmani -> it stays away. Force-stop -> still watched. Delete
the folder -> the settings row says "Cannot read ...", no error in the library.

## Shared pictures and text

- Share a screenshot to "Look up words" -> the first time an 80 MB download, then frames within seconds, also in airplane mode;
  horizontal and vertical, light and dark. A long screenshot can be tapped down to its last line; a photo stands upright.
- Chrome, select an article, Share -> "Add as a book" -> it opens, titled after the page. Library -> + -> "Paste text" with ruby
  (`漢字《かんじ》`) -> furigana. Empty clipboard, over 5 MB -> a message.

## Free books (Aozora Bunko)

- Network activity stays empty until "Load the list"; then one request to cnfsd-labs.github.io, www.aozora.gr.jp only for a book.
- Airplane mode -> readable errors, retry works; the loaded list is still there. Cancel a large work -> no book appears, again works.
- 夏目 / なつめ / ナツメ find the same author; a work opens with furigana, not 《》.

## Library, tabs, Progress

- Select several books at 360 dp -> all icons visible; "Mark as finished" and Remove -> one Undo or dialog for all.
- Animations off, E-ink or Android's animations off -> nothing moves, screens still change.
- Interface sounds use the media stream: ringer silent does not mute them. Never while read aloud, an audiobook or other media plays.
- Background sound -> stops on Home, screen off, or in the library; softer under read aloud.
- Reading summary -> Share -> check the picture in another app. Figures match Statistics for the same days.
- Pull to refresh with a server, folder or sync -> one message; server off, mobile data and a missing folder are named.

## Home-screen widget

- Place it -> "Refresh every hour?", either answer adds it. Resize -> below about 3x2 cells cover and goal go away.
- The book opens in the reader, also from inside another book; the due count opens the review.
- Hourly on -> `adb shell dumpsys jobscheduler | grep -i honmani` lists a periodic job; removing the last widget drops it.

## Manga: own server

- Komga or Kavita on this PC, on 127.0.0.1 only, reached from the phone with `adb reverse tcp:25600 tcp:25600`. Manga page: plus ->
  "Add a manga server": Komga with its bare address and login, Kavita with the OPDS link of the account settings.
- Follow a series, add a file on the server, scan there, refresh -> only that one comes. Delete it, refresh -> it stays away.
- Turn pages and leave -> the page is on the server; set another there -> the chapter opens at it. Without a connection: told after
  the next start.

## Manga: shelf and folders

- Add a folder: with Mihon installed it says to choose "Mihon", not "downloads". A folder inside or around a watched one -> one entry
  stays, progress kept. Delete a chapter file and refresh -> "No longer on this device", status kept.
- Hold a chapter in a watched folder, bin -> the question names the folder, the size and what is unread; after it the file is gone, "No longer on this device".
- "+" → Send progress to Mihon: Mihon opens on its restore page; after Restore the chapters are read there and nothing else changed.
- A newer Mihon `.tachibk`, refresh -> a notice; Update never goes backwards, Skip never asks again for that file.
- "Read text in advance" -> next chapters of started series first; "OCR" on another goes first; Cancel in the notification ends it.
- "Get missing covers online" asks first; Network activity lists graphql.anilist.co and s4.anilist.co.
- "Keep your AniList up to date": sign in through the browser and back into the app; finish a chapter -> the list there and the line on the manga's page move; airplane mode -> sent after the next start.

## Manga: viewer

- All five reading modes: edge taps, swipe, slider and chapter arrows go the right way; the bars stay clear of clock, camera and
  gesture bar. Leaving brings the status bar back and frees a locked rotation.
- Tap one edge quickly, about three times a second -> every tap turns a page. Double tap right after a swipe -> zooms at once.
- Zoomed: drag to the edge -> stops, the next swipe turns. Long strip: pinch, drag to the first and last page, words can be tapped.
- Tap a bubble low on the page -> the page slides up, and back when the panel closes. Sideways the panel stands beside the page.
- Tap a word in its middle -> that word. "Cut empty page margins", two pages, panel by panel -> taps still hit their words.
- Turn the phone in a right-to-left series -> two pages, back -> one, on the same page.
- Past the last page or before the first -> a card, once more -> the next chapter or the end of the one before.
- Leave a manga open, lock the phone for ten minutes -> Statistics "Today" has not grown.
- "Prepare text" -> goes on in the background, resumes. Without models: download page, back -> same page. `.mokuro` works anyway.
- Delete the chapter's file -> the review card keeps its picture. Damaged picture -> a message on that page only.

## Scanned PDF to EPUB

- First time a model download (about 80 MB). Leave the app and lock -> goes on. Cancel, add again -> goes on where it stopped.
- Result: reading order, furigana, chapters, cover, no page numbers; lookup works. Same PDF again -> "already in your library".
- Two PDFs -> one after the other. A damaged PDF, no internet for the download -> a readable sentence.

## AI explanations (own key, may cost money)

- Off -> no menu entries, nothing in Network activity. On -> "Test connection", explain, a further question, "Report this answer" opens
  a mail. Wrong key, airplane mode -> a readable sentence.

## Windows app

CI starts the built app on every push, opens a book, looks a word up, turns pages, closes and reopens it (`:desktop:smokeTest`;
screenshots and log in the artifact `windows-smoke-test`). By hand on a real PC:

- Start Honmani again while it is open -> the open window comes to the front, no second one.
- First start without dictionaries; download one; add EPUB, TXT, PDF and CBZ by + and by dropping them on the window.
- Click and Shift + hover look up; Escape steps back one lookup, then closes the panel, then the book; keys work right after opening a book.
- Page keys, wheel, Ctrl+F; no white or black rectangle over search, settings, review or manga; resize; move to a monitor with other scaling.
- Speakers use the Japanese Windows voice; AnkiConnect: test, add a card with sound and with a manga picture.
- Read a few pages -> Statistics: today's characters grow. With progress sync on, close the book -> the phone opens it there.
- Close the window in the middle of a manga chapter -> its reading time is there at the next start.
- Sync folder with a phone: words, progress and highlights arrive. Drag over text -> highlight; click a picture -> enlarged.
- Install a newer MSI over an older one: one entry in Windows' app list, books and words still there.
- Settings -> Backup: save to a chosen file, restore it. Refold export, cancel the save -> the next export still has the time.

## Known limitations (no need to report)

- Diagnostics show "Failed to register a ServiceWorker" (ttu's offline cache, unneeded).
- ttu's Google Drive / OneDrive sync and backup downloads do not work.
- Dictionary images are not shown.
- ttu's web fonts (chosen in its settings) bring back a 10 s wait on opening books (not bundled).
