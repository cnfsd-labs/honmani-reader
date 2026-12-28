# Device testing

Format: do -> expect. Run what a change touches; the Release pass for every release.

## Getting the APK

- Latest green **Android** workflow run -> Artifacts -> **honmani-test-apks**: `app-internal.apk`
  (release code; use for checks and timing) and `app-debug.apk` (WebView inspectable from
  `chrome://inspect`). Each run signs with a new key: uninstall the old build first (clears dictionaries).
  The artifact is kept for 30 days.
- Timing: `adb logcat -s Honmani.lookup` prints each lookup's duration.
- **Reader looks wrong** (blank page): open the book, wait 5 s, back to the library, Settings -> Help and about -> **Share
  diagnostics**, send to cnfsd.labs@gmail.com or an issue. Nothing is sent automatically.
- Test files: `docs/samples/tebukuro.epub` (also on first start; Settings -> Reading -> Sample books has
  eight more; no text = app bug), any DRM-free Japanese EPUB, an Aozora `.txt` (unzip the ルビあり zip).

## Release pass (fresh install of the release build, ~10 min)

- First start (uninstall first; a blocked import worker only shows with nothing cached): open the sample
  from the empty library -> text within seconds.
- Tap words (conjugated, furigana; also in their middle -> the whole word, marked from its start); add an EPUB and an Aozora `.txt`; tap an EPUB in the file manager and
  Chrome downloads -> Honmani under "Open with".
- Text recognition in the **release code** (`app-internal.apk`): read one manga page and convert a short scanned PDF.
- Vertical/horizontal; rotate; dark mode; volume down/up = next/previous page (volume in the library);
  with the panel open a volume press only closes it; after Listen or Read sentence in the panel the
  buttons are volume until it closes.
- Long press a word (own long press, no native selection): word marked while held, panel opens on
  release, no blue handles or Copy toolbar, panel has "Copy word" / "Copy sentence"; moving first cancels.
  Dragging after the mark extends it either way, across ruby and columns (page stays still); the panel's
  bubble shows the whole selection with Copy, no arrows. A quick flick still turns the page.
  A selection of several words with no entry: panel shows the highlight bar (Selection/Sentence chips,
  colours) with no "No entry for" line; a plain tap on text with no entry still shows it.
- AnkiDroid card; Words -> export -> "Anki package", import in desktop Anki (audio in the chosen deck).
- Settings -> Dictionaries: start a download, turn Wi-Fi off at about half and on again -> it goes on
  from there, not from 0. Cancel on the row or in the notification: it stops, the dictionary is
  offered again, a second tap on Download queues it once.
- Force-stop, reopen -> books, dictionaries, position kept.

## Reader settings

- **Immersive** (off): bars hidden in a book (`dumpsys window | grep ITYPE_STATUS_BAR` -> `visible=false`),
  shown in library/tabs/Settings; top-edge swipe shows them briefly over the page; position does not move
  (bar show, switch, rotate, reopen); menu, panel, volume, Back work; hidden again after leaving the app.
- **E-ink** (off): page black on white in any theme (`getComputedStyle(document.body).backgroundColor`,
  `.book-content` via DevTools socket), Reader Settings preview also switches to black on white, no animations/shadows, flat grey word marks, lookup mark black
  with white text; panel opens. The app is light and grey, also with the phone in dark mode (status bar icons dark). Off restores the theme exactly
  (`localStorage.theme` unchanged; Auto follows system).
- **Custom CSS** (empty): field with byte counter (max 20 KB), Save/Clear/Cancel; mismatched braces or
  quotes, too much text -> error, Save off. `p { line-height: 3 }` -> `.book-content p` changes, ttu menu
  and footer not; position kept; lookup works. Empty -> no `<style id="honmani-custom-css">`. Clear
  recovers from broken CSS. `url()` makes no network request (local server behind `adb reverse`:
  background, content, border-image, @font-face).
- **Edge taps** (off): outer 15 % turns the page (vertical: left = next; horizontal reverse); with the
  panel open the first edge tap only closes it; links, footer, top bar, long press, middle unchanged. Off
  -> edge taps look up. "Width of the page edges" (10/15/25 %: just outside looks up, just inside turns);
  "Both edges turn forward" (either edge -> next page).
- **Pictures** (cover/illustration, both directions): tap -> full screen on black; pinch and double-tap
  zoom (second double tap = fit), drag stops at edges; Back/close ("Close picture") -> same page. Text
  beside it still looks up; picture tap never turns a page or looks up; tiny inline pictures and
  pictures in links do nothing new.
- **Lookup panel height**: short/long word, kanji, non-word -> top edge stays ~50 %, content scrolls.
  Drag handle/header up -> ~88 %; tap handle toggles (TalkBack Expand/Collapse); drag down shrinks, then
  closes. New tap opens small; back/kanji keep size. Landscape usable.
- **Folded results**: a tap anywhere on a folded result's row (also right of its text) opens it;
  tapping an open result's word folds it. TalkBack reads one "Show this word" action per folded result.
- **Reader menu hint**: the first book ever opened shows "Swipe up or tap the bottom edge for the reader menu" once (after the
  audiobook snackbar if both apply); a faint grab bar sits in the strip. Reset: `device.xml` key `reader_menu_hint_shown`.
- **Reader menu entry**: on a phone held upright a tap on the top edge opens the bottom menu (ttu's own bar does not show); in
  landscape the bar's row of icons starts with a three-line icon that opens it, in horizontal and vertical text.
- **Reader bottom menu**: tap the strip under the text -> Contents, slider, Add bookmark, Bookmarks,
  Highlights, Search in book, Reader settings, Words from this session, Show progress (page reloads),
  Close book. Strip easy to hit with the gesture bar; edge turns still work. Long swipe up (~1/4 screen,
  straight) opens it in paged text; not short/diagonal/page-turn swipes, not with the panel open;
  continuous horizontal scrolls instead (vertical continuous opens it).

## Lookup panel

- **Grammar words**: tap の or です -> panel shows it, no "Don't save this lookup" in the menu, not in Words.
- **Don't save this lookup**: tap a new word -> undo arrow beside the speaker (largest font: a 5-character match
  not cut). Press -> panel closes, word not in Words, "Lookup of … not saved" with Undo: the lookup counts
  again. On a saved word: lookup count, Learned mark, due
  card, progress go back. Same sentence within the hour: no button. Starred/Anki-added kept. Taps inside
  a definition and "Edit and look up" change nothing. A long press counts nothing and has no button: word
  not in Words, no lookup row, no lapse; Star or Add to Anki in that panel saves the word.
- **Nested lookups**: tap a Japanese character in an example sentence or cross-reference -> that entry
  replaces the panel, back arrow. Nest twice, Back twice -> one entry each, first as it was; once more
  closes. English text does nothing. Not in Words, no progress.
- **Ignore word**: panel ⋮ -> "Ignore word" (shows "Stop ignoring"); Words row -> "Ignore word" (Undo).
  Ignored: no tint, out of Learning/Learned/All, card out of the queue, not in book-sheet N%/M/"Words to
  learn". Words ⋮ -> "Ignored words"; "Stop ignoring" restores state. Lookup works; backup keeps it.
- **Panel ⋮ (one menu)**: word actions (Star, Mark as known, Correct furigana, Ignore word) for the open
  entry (the one opened last; first if all folded), a divider, then Read sentence ... Copy sentence. No ⋮ on
  entries. Two entries open (or all folded): the word is named above its actions with its reading ("生 なま"); one open: no name.
- **Mark as known**: open a result that is not the tapped word, panel ⋮ -> "Mark as known": toast
  "<word> moved to Known", word in Words -> Known, the entry gone from that ⋮. The tapped word (just moved
  back to Learning by the lookup) offers it too; tapping that word again later moves it back to Learning.
- **Show pitch accent** (Settings -> Reading, on by default; needs a pitch dictionary, e.g. Kanjium):
  off -> no pitch line over the reading in the reader's panel, Words, Review and search panels; the headword,
  other readings and everything else unchanged; dictionaries still listed. Kill and reopen: stays off.
  Anki card of a word with pitch still has the Pitch field. Backup + restore keeps the switch.
- **Uses in this book** (Settings -> Reading "Show uses in this book", on by default): in a graded book
  (difficulty shown in the library) tap a word used several times: small after the headword "N× in this book"
  (its space kept while counting, so the headword doesn't move; a verb or adjective says "N× in this book,
  all forms"); uses in kana count only for a kana headword or a word usually in kana (事 counts こと,
  橋 not はし); nothing for an ungraded book or a word it never uses. A tap closes the panel and opens Search
  with the form the book uses most filled in (こと for 事 in a book that writes it in kana), for a verb or
  adjective its stem (食べ for 食べる: hits take in 食べた, 食べない, and the odd 食べ物), and its hits listed. Switch off -> no line. Backup + restore keeps the switch.
- **Lookup text size** (Settings -> Reading, slider 85-150 %, 100 % default): headword, reading, glossary,
  tags and kanji card follow it; header, handle and highlight bar stay. At 150 % with a long word and
  furigana, and with the system's largest font: nothing cut, the panel keeps its height and scrolls, buttons
  reachable. 85 % readable. Kill and reopen / backup + restore: keeps the value. Also in Words, Review, Search.

## Word marks and known words

- **"Tell Honmani what you already know"** (Words ⋮, Settings, or the Learning card while under 50
  Known; its X hides it for good): top 500-5000 words (needs a frequency dictionary, e.g. Jiten), a text/CSV
  list (one word per line, optional reading after tab/comma, `#` ignored, over 5 MB refused)
  -> preview (matched, new, already known, not found) before "Mark as known". "Earlier steps" Undo
  removes what the step added, moves back what it moved, keeps words changed since. Top 1000 -> Known
  filter and book "% known" rise; Undo -> fall.
- **Anki deck** (same sheet, Anki settings or the line in Words): pick a deck -> "What I have learned" with counts (known, still learning,
  not studied yet) or "Every word of the deck". "In Anki, as before": the learning words show as in Anki and never come up in Review; "In
  Honmani from now on": they come up on the day Anki had planned. The deck itself stays unchanged. Undo removes all but what was used since.
- **WaniKani** (same sheet; needs a read-only API token from wanikani.com, no permissions): paste
  token (masked; cleared when the dialog closes, saved (encrypted) only with "Remember" ticked; ticked off again it is forgotten) -> preview of vocabulary at Guru
  (stage 5) and above; kanji off by default, tick it for kanji too. Bad token -> readable message;
  airplane mode -> "Could not reach WaniKani". Batch "WaniKani vocabulary", Undo removes it. Settings
  -> Help and about -> Network activity lists "WaniKani" with host api.wanikani.com only. Backup/restore carries no token.
- **Quick quiz** (~45 content words, no particles or pronouns; I know it / I don't know it, Undo last, close button in title) -> "You seem to know about N words" +
  slider; Continue -> preview, nothing marked before "Mark as known". "I don't know it" never marked, "know"
  always. Know up to a point: estimate near it; batch "Quick quiz: about N words", Undo removes it.
- **Mark words**: "Learning" (default): look up, turn a page -> word and forms (食べた, 食べない) tinted;
  "Learned" removes it. Spelling variants are one word (当たり前 looked up -> 当り前 tinted, one unbroken
  mark). "+ New": grey on never-met words; read once, gone. "Off": none. Dark pages: stronger tints.
  First marks after install/dictionary change take seconds, then fade in within ~1 s; a turned page shows
  them at once.
- Optional: hide furigana over known words (once the settings close; lookup brings it back); tint sentences with
  exactly one unknown word.
- A word's tint gets lighter once it is halfway to Known by reading; looked up again it is strong again.
- **Mark words due for review** (on): due-today card -> amber tint (blue if the accent is amber/yellow;
  WebView draws no underlines in highlights). Off -> Learning tint; answered -> Learning tint.
- **Book sheet** of a graded book: "Known words N%" and "M new words": N counts only Known
  (new user 0 %), Learning is neither. Mark Known -> N rises; "Choose what to learn first" lists the
  M, most used first. Difficulty and cover badge unchanged.
- **The road ahead** (sheet of a graded book over ~1,200 words): hills where rarer unknown words are, the part read filled, a post at the
  reading point; open the card's details for what it means. New words row: "Know the 20 most used: 25% → 43% known".
- Book sheet at the largest font: the action tiles (Mark as finished, Reset, Hide, Remove) wrap to two
  per row, labels whole; TalkBack reads each tile once by its label.

## Anki

- Words -> Learning "Check against Anki": forgets the "in Anki" mark of cards deleted in AnkiDroid, marks
  words whose card exists; only the chosen "Card type" note type and saved words. What was learned
  in a deck: see "Anki deck" under Word marks and known words. A deck whose "Expression" field holds sentences still gives its words.
- Settings -> Flashcards -> Anki -> Card type "Honmani" (default) or "Sentence": adding a word creates "Honmani
  Sentence": front = source sentence without mark on the word, back = word, reading, meanings (no
  sentence: the word). "Check against Anki" uses it; export "Anki package" follows; the text file is
  always Honmani type. "My own": mapping fills the user's note type; no field added, template untouched.
- Both Honmani types end in `FuriganaPlain` (`飛[と]び 散[ち]る`, for `{{furigana:FuriganaPlain}}`), shown
  by no template. The first card to an older type adds it without asking (once per run; if refused, the
  card goes in without). Changing a note type moves `scm`: next AnkiWeb sync is one-way, sync all devices
  first. Importing an `.apkg` over an older type makes "Honmani Sentence+". Settings -> Flashcards -> Anki -> Sentence
  ends: end characters for new cards, sentence highlights and tint; old cards unchanged.

## Dictionary search and radicals

- Words -> Dictionary: results while typing, from the top, the first one larger: 食べる, たべる, taberu,
  neko, "cat" (猫 first);
  saved words in "In your words". Tap a result -> entry, query joins "Recent searches". Right after a
  dictionary install a note says English search is getting ready (~1 min); Japanese/romaji work at once.
  Launcher long-press "Search" opens Words with the field focused.
- Radicals: 部 at the end of the field -> sheet by stroke count. 木 + 日 -> kanji with both (東, 杳, ...),
  dead ends dimmed, "Reset" clears. Tap a kanji -> inserted at the cursor, sheet closes, search runs.
  Largest font on a narrow phone: nothing clipped; TalkBack "Radical 木, 4 strokes", checkboxes.

## Review

- Look up words in a book; next day the Review tab (first in Words; Words always opens on it) shows
  "Review · n" and an icon badge. Page: a stack of cards with today's number, one chip (what to review), a
  large Start and "Review settings". With no words yet: "No words yet", no Start button or chip. Button answers,
  swiping past the commit point, the end of a session, panel review/Mark as known/Anki results,
  long-press selection extension, panel close threshold, and milestones give predefined haptics
  (system touch feedback, logged under `Honmani.haptic`) and, with Sounds on (see Appearance below), a
  sound. The end screen shows the result and animates in. Front = sentence with
  the word marked; tap = answer; Forgot / Got it (or swipe); Undo; Back mid-session keeps answers.
- ⋮: Skip until tomorrow, Mark as known, Don't review, Review now, Edit meaning, Correct furigana (field per
  kanji part, kana only, Reset; also in the panel ⋮; changes only Honmani's built furigana, never the
  book), Add/Edit note (max 500 chars; back of the card; empty removes; survives re-lookup, remove and
  take back, restore; Words shows it), Look up, Open in book (at the sentence; Back -> Words), Not a
  word, Remove.
- Speakers (Settings -> Flashcards -> "Speakers on cards", on by default): a "Word" button (the
  corrected furigana's reading) and, if the card shows a sentence, "Sentence" (a clip of the paired
  audiobook if found, else the phone voice at the Anki sentence speed) sit above the answer buttons, front and
  back. Other audio ducks meanwhile and comes back after. Home, Back or a new card stops the sound; a press
  without a voice shows a message. Logs: `adb logcat -s ReviewAudio` (`play word|sentence source=... rate=...`,
  `focus ...`, `stopped reason=...`).
- Auto-play (Settings -> Flashcards -> "Play audio by itself": Off default / When the answer shows (suggested) / When the card
  shows, then Word or Sentence; the chips are disabled with "Speakers on cards" off). When the answer shows: Show answer
  says the card once; rotate, edit the meaning, reveal again: no replay. When the card shows: each new front plays
  (reading is given away), Undo plays the front again, a fast Got it never lets the old card's sound play over
  the next. Always the phone voice, even with a Google key voice chosen. With the ringer on silent or vibrate
  nothing plays (log `ReviewAudio auto skipped ringer`); the speaker buttons still do. Logs prove the path,
  not the sound: listen once on a real phone, ringer normal.
- "Reviews only": due cards, no new ones. Chips other than these two (This book, A book..., Starred, All
  learning) review early, ignore the limit.
- "Reviews per day" (50/100 default/200/No limit): 120 due, 100 chosen -> Words and badge say 100,
  session asks 100, most overdue first, 20 carry over; after 30 answers 70 left (new words use "New
  words a day"); an Again returns today. 200/No limit shows 120. Book due tint follows the same cards.
- Settings -> Goal and time -> "Day starts at" (Midnight, 1-6 am): with 4 am, 02:00 reading/reviews count for
  the day before (statistics, goal, streak, new words a day, reviews today, due); applies from the
  change.
- Stability >= 365 days retires a card (never due; badge/tint ignore it); a lookup after it is overdue
  lapses it, back next day.
- Reading counts: a due word read moves later (once a day), a lookup makes it due; closing the book shows
  how many due words you passed.
- Review in the panel (Settings -> Flashcards -> "Review due words while reading", on): tap a word tinted
  due -> "Due for review" with Forgot / Got it under its header. Got it -> "<word>: next review in n days"
  with Undo (Undo brings the line back), counted in reviews today, word no longer tinted; Forgot -> next
  review tomorrow. Not offered on a long press, for a word over the daily limit or outside the review
  scope, or with the switch off. TalkBack reads "Got it, <word>, review".
- Book sheet -> "Choose what to learn first" -> "Learn n words": with the book's sentences, most used
  first; words in Learning not listed; "Top 20" ticks the 20 most used.
- Largest font: chips wrap uncut, buttons and menu usable.
- Progress: reviews today, review time, retention, words in review. Statistics -> "Export for Refold
  (CSV)": only reading not exported before (today's included; Refold adds rows up, so a second same-day
  export has only new minutes); "Export everything again" only for a new account. Reading with an audiobook
  or Read aloud playing goes out as a second row per day and book, "Interactive Reading w/ Audio" (10101);
  Statistics shows the total "of it with audio" under the time.

- Back of a card: the reading with its pitch accent (pitch dictionary installed, "Pitch accent" on). End of a session: "Worth another look"
  lists the words forgotten.

## Search in the book

Reader menu -> Search in book: a repeated word -> matches in bold with surroundings and place (%), in
reading order; furigana not matched. Tap a later match -> opens there, yellow briefly (also far down a
long paragraph; vertical/horizontal, paged/continuous). Back -> earlier page. Check speed in a long book;
keyboard does not cover the list.

## Read aloud

Needs a Japanese voice (Android Settings, Text-to-speech) and audible media volume. Reader menu -> Read
aloud, on a page with furigana.

- Bar (close, previous, play/pause centred, next, speed); first sentence marked grey, then spoken; the mark
  follows the sentence, in a long one the words; visible beside word marks, highlights, in e-ink.
- Ruby words are read as their furigana.
- Volume buttons change the volume (no page turn) while the bar is up. A swipe or tap-zone turn detaches:
  speech and mark go on, the page stays, "Follow" (above the bar) brings it back; closing the bar resets.
- Page end: the book turns itself (a sentence crossing the break turns when the rest is off the page);
  paged/continuous, both directions. Close and reopen: on the page reached.
- Pause/play resumes at the sentence start; next/previous move a sentence, also paused. Speed:
  a slider, 0.5 to 2.0, kept for all books. Fits at 360 dp and the largest font; TalkBack reads each button.
- Back ends read aloud, the book stays open; a second Back leaves the book.
- Tap a word: pauses while the panel is open, resumes from the sentence start on close; the panel's word
  audio never plays over the voice.
- Another player or unplugging headphones pauses it for good; the screen stays on only while reading.
- Screen off or Home (Settings -> Reading -> "Read aloud with the screen off", on by default): speech goes
  on, pages turn (also across a chapter), a notification and the lock screen show play/pause and stop; on
  Android 13+ the notification permission is asked when read aloud starts. Back to the library or closing
  the app ends it and the notification. Switch off: screen off or Home pauses.
- Lookup panel -> "Read aloud from here": starts at the looked-up sentence (also inside a ruby word), the
  panel closes; Stop leaves that passage on screen.
- A notification sound while reading (phone muted): speech pauses and then goes on from the sentence
  start by itself (logcat ReadAloud "audio focus lost for a moment", "audio focus back"); same after a
  call. Pause by hand during the sound: it stays paused.
- No Japanese voice: bar says so, offers "Voice settings". Book end: it stops and says so.
- Rotate, change font, close the book while reading: no crash, no voice left.
- Reader menu -> Pronunciations: add "text in the book" + "read as (kana)", Save; Read aloud speaks the
  kana (logcat tag ReadAloud, "speak" line); delete shows Undo; removing the book removes its entries;
  backup restore brings them back (a restored phone keeps its own reading).

## Audiobook

Needs an EPUB, an audio file and an SRT/WebVTT matching the text; use a silent recording (media volume
0). Reader menu -> Audiobook: pick audio, then subtitles.

- Bar, "Matching the subtitles to the book..." briefly, audio plays, the heard subtitle is marked; pages
  turn at page end (both directions, paged/continuous) and count as reading: with progress sync the
  position reaches the server (a far jump does not).
- Subtitles not in the book change nothing (mark stays); under half found -> the bar says so.
- Same bar order, volume buttons, swipe-away/Follow and Back as read aloud.
- Next/previous move one subtitle (previous first restarts the current), also paused. Speed:
  a slider, 0.5 to 2.0, kept.
- Screen off or Home: keeps playing with the notification, as read aloud (switch off: paused, screen no
  longer kept on, Play continues). Another player or unplugging headphones pauses;
  a notification sound or call pauses until it is over, then the audio goes on; a word tap pauses while
  the panel is open.
- Read aloud and the audiobook stop each other.
- Export: the audiobook dialog (reader menu -> Audiobook) and the library book sheet show "Export audiobook"
  only with a paired or finished generated audiobook (not a partial one, not a book without one). Pick a
  folder: "<title>.<audio extension>" (.mp3 for a generated one) and "<title>.srt" appear, the audio plays
  elsewhere, the SRT is UTF-8; exporting again makes "(1)" names. Delete the audio file first: "audio file
  could not be read", nothing left in the folder. A full folder/volume: readable sentence, no half file.
- Remove: pairing, subtitle copy, position gone. Delete the audio file, play -> "audio is gone", "Change
  files". Unplayable audio, empty subtitles, non-EPUB -> readable message, no crash.

## Audiobook made with a Google voice

Needs your own Google Cloud API key (Settings -> Flashcards -> Voice) with billing on; a short test book
(about 2,000 characters, roughly $0.06 with a Chirp 3 voice) keeps the cost small. Silent: media volume 0.

- Reader menu -> Audiobook: the button "Make one with a Google voice (costs money)". A TXT book: disabled,
  "EPUB only". No key: tapping it explains where to enter one and nothing else happens.
- The sheet: counting, then the voices with a price each; characters, length, size, estimated USD; the bold
  "This costs money" line, free-tier note, "Your book's text is sent to Google"; cap (estimate + 10%),
  "Also on mobile data" off. A cap under the estimate or a voice without a price (type one) keeps Start off.
  A wrong key shows Google's reason and nothing is billed.
- Start (asks for notifications on Android 13+): notification "Making audiobook" with Cancel and n / N
  sentences; leave the reader, lock the phone: it goes on (logcat tag Honmani.audiobookmaker).
- Menu -> Audiobook while it runs: n / N, $ so far; Cancel keeps the audio, Continue goes on; Delete partial
  audio asks "Making it again costs money".
- A small cap stops it ("Spending cap reached"); "Raise cap and continue" goes on from the same sentence.
  Airplane mode: it waits and resumes. Wi-Fi off with mobile data off: it waits for Wi-Fi.
- Finished: Play follows the audio with the marks like a paired recording; seek/next sentence land within
  ~50 ms. "Delete audio (N MB)" asks, then the pairing and `files/audiobook/generated/<hash>/` are gone
  (run-as ls). Removing the book from the library deletes them too.
- The folder is not in a backup (`bmgr`, see Back up and restore) and the Network activity screen lists "Google audiobook voice".

## Bookmarks and the reading slider

Reader menu top: place ("42%", "10,350 / 24,847"), slider with a notch at each chapter, time left in the chapter and the book (after ten minutes of reading), Add bookmark, Bookmarks. Paged and
continuous, vertical and horizontal, EPUB and TXT:
- Drag: label follows, nothing moves until release; then reload there and "Jumped to N%" with "Back to
  where you were" (exact earlier page).
- Add bookmark: saved at once, named after the text there; the snackbar's Rename edits the name; place =
  current page; on a bookmarked page the menu offers Remove bookmark (Undo). List in reading order; tap
  jumps, pencil renames, bin deletes (Undo). Removing the book removes them.
- Backup then restore on a fresh install with the same book: bookmarks there; twice adds nothing.
- Progress sync (EPUB): after a slider/bookmark jump nothing is sent until a page is turned; the other
  device is not asked about a backward jump.
- Long press and tap still look up after a jump.

## Highlights

Needs an EPUB and "Look up selected text" on. Light, dark, sepia, black; vertical/horizontal;
paged/continuous; with/without furigana:
- Long press (see Release pass) -> panel: Selection / Sentence / Paragraph (Sentence at first, then the
  last one chosen, also after a force-stop) with its text in one line, and "Highlight" with four colours; one tap saves, closes, "Highlight saved" (Undo). A sentence ends at
  。！？ or a line break and keeps a closing 」; a paragraph can span pages; furigana is no part of either and is not coloured.
- A new highlight replaces overlapping ones (any colour); Undo brings them back.
- Reopen, change font size, rotate -> same text highlighted.
- Tap inside one: the word's meaning comes first, under it the colours (current ticked) and a bin in one row; another colour
  changes it; the bin deletes (Undo), the button beside it shares the passage as a picture. A highlight that begins after 「 covers the 「 too. Nothing found: the colours stand alone.
- TalkBack on the colours: each is a radio button ("Yellow" ...), the current one read as selected.
- Reader menu -> Highlights: passage, colour dot, place; tap jumps ("Back to where you were"), bin
  removes (Undo). Removing the book removes them. Backup/restore on a fresh install keeps them.
- Share on a highlight -> "As text" or "As a picture": the passage set vertically (brackets, long dash and small kana turned right), three
  papers (cream, night, the cover's colour); Share picture -> preview shows the same card.
- Progress -> "From your highlights" -> "All N" (from two on): small pages of every book, newest first; a colour chip shows only
  that colour, a second tap all; a tap shows the whole passage, from there the book opens or it is shared.
- Selection lookup off: none can be made; existing ones drawn, listed, removable. TXT offers no Highlight.
- E-ink: four solid light greys (220, 200, 180, 160); word mark translucent black over them; lookup mark
  and search hit solid, cover it. Word mark, lookup mark, search hit never hide the text.

## Reading progress sync (KOReader)

Setup: KOReader on an e-reader (or Calibre-Web Automated with its "CWA Progress Sync" plugin; in Honmani
its plain address and Calibre-Web login suffice), same sync server, same EPUB on both. Settings ->
Books, manga and sync -> Reading progress sync, sign in, read a few pages, back to the library.
- KOReader offers Honmani's position (top of the shown page). Read on there, open in Honmani ->
  "Continued at ...% from ..." at KOReader's page. Aozora-converted books match only with the same EPUB.
- Offline: read in Honmani, back to the library, reconnect (or restart on home Wi-Fi) -> without
  reopening the book KOReader offers the last page. Conflict: read on offline in Honmani, open in
  KOReader at its older place and close, reconnect, open in Honmani -> "Where to continue?"; "Stay at
  ..." keeps Honmani's page (KOReader offers it next), "Go to ..." jumps back.
- Komga: the user needs the KOREADER_SYNC role and the library "KOReader hash"; sign in with its address,
  an API key as user name and any password. Komga keeps the chapter only: KOReader/Honmani open at the
  chapter start from the other device (Honmani then uses the percentage). Kavita (untested): the API key
  is part of the address, `<address>/api/koreader/<API key>`, with any user name and password.
- Status: Settings -> Books, manga and sync shows "Last synced ... ago" / "Not synced yet". Server off, turn a page -> "Last
  attempt failed ...: server unreachable" (or wrong login, HTTP status); that book's reader menu starts
  with "Progress sync failed: ..." and "Sync now"; other books no hint. Server back -> "Sync now" (or the
  next sync) clears both.
- A forward jump from the server ("Continued at ...% from ...") offers "Back to n%" in the reader.

## Back up and restore

- Settings -> Backup -> Back up..., save. Uninstall, reinstall, get a dictionary, Restore...
  -> accent colour, reader settings, Words (progress), Progress (level, streak, calendar, milestones,
  skill), Statistics return. Re-add a book: old progress, old page, its statistics. Same file twice
  changes nothing. Review cards keep due dates (answer after the backup, restore -> backup's date);
  Progress -> Overview shows the review tiles.
- Progress sync signed in: read on in KOReader after the backup, restore, add the book -> opens at
  KOReader's page ("Continued at ..."), not the backup's.
- Without a file: Honmani's own backup (rewritten on leaving a book and on going to the background, only
  when something changed; the backup folder's copy with it) rides
  Android's Google backup or phone transfer. New phone's first start: "Restore from your previous
  phone?" (with date); Restore = from file; settings already restored by Android.
- Back up to a folder: pick a folder holding another install's `honmani-backup.zip` -> it is renamed
  `honmani-backup-<date>.zip`, "Restore the backup in this folder?" lists its contents, a new
  `honmani-backup.zip` is written. Off and on again with the same folder: no offer. "Back up now"
  updates "Last folder backup". Turn pages, back to the library -> `files/auto-backup/honmani-backup.zip`
  and the folder copy are newer; Home without a change -> neither is rewritten.
- Sync folder (Settings -> Backup): pick a folder, press Home: `honmani-sync-<id>.zip` is
  there (no `.part` file); its JSON has `syncFormat`, `deviceId`, no `settings`/`catalogs`. Remove the
  folder in the file app: "Folder unavailable: choose it again". Default off. Two phones, one folder
  (copying the `honmani-sync-*.zip` by hand is enough; a folder app is not needed): a word, a word
  deleted, a further position and reading on both reach the other phone on its next start ("Synced with
  <phone>"): the reading adds up, and starting again changes nothing and doesn't rewrite the file. A
  file from a newer Honmani: "<phone> has a newer Honmani".
- Export library (Settings -> Backup, also the Library's + sheet): pick a folder -> "Exporting N of M: <title>"
  with Cancel in the row, then "Exported N books"; a second export can't start meanwhile; one started
  from the + sheet shows its progress in Settings too (and the Library's progress row for either).
- Android's backup over USB without a Google account (debug-only local transport; the phone's backup
  setting is off by default, undo afterwards):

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

- Settings -> Books, manga and sync -> Watched folder (default none, no network, no background work). Push
  a few EPUBs into a new folder (`adb push x.epub /sdcard/Documents/honmani-watch/`; Android 11+
  refuses the root of Downloads), choose it, open the library: the books appear, one summary line
  ("N new books from the watched folder"); opening the library again shows nothing and does not read
  the files again.
- Push another file: it appears on the next library open. Remove one of the books in Honmani: it stays
  away on the next open although its file is still there (`removed_book` row, source FOLDER, the book's
  hash). Force-stop and open again: the folder is still watched.
- Delete the folder in the file app (or revoke access): the row says "Cannot read ..." in red, the
  library shows no error. "Stop watching" keeps every imported book.

## Shared pictures

- Share a screenshot (gallery, or the screenshot's own share button) to "Look up words": the first time it offers the download (80 MB), then text gets
  frames within seconds. Tap a word -> marked, panel, the picture moves up if the panel would cover it. Pinch zooms. Horizontal and vertical text,
  light and dark screens. A picture without Japanese says so. Back closes the panel, then the picture. Airplane mode works after the download.
- A long screenshot (several screens high) starts at its top, full width, and its words down to the last line can be tapped;
  a photo taken upright shows upright.

## Shared and pasted text

- In Chrome select an article, Share -> **Add as a book** (beside "Look up"): the library opens the
  book at once, titled after the page title or the first line. Share the same text again: "already in
  your library" and the book opens. Share from an app with no title: the first line is the title; with
  only symbols: "Shared text <date>".
- Copy some Japanese text, Library -> + -> **Paste text**: dialog shows the length and the start, the
  Title field is optional (the grey hint is the default). Add: the book opens. With an empty clipboard:
  "There is no text to add". A very long text (over 5 MB): "too long" message, no book added.
- Aozora-style text with ruby (`漢字《かんじ》`) pasted: becomes an EPUB with furigana like a file.

## Free books (Aozora Bunko)

- Airplane mode, Library -> + -> **Free books (Aozora Bunko)** (or "Browse free books" in an empty
  library): the intro names cnfsd-labs.github.io and www.aozora.gr.jp. Nothing is listed under Settings ->
  Help and about -> Network activity before you tap **Load the list** (the screen updates live as requests run). Tap it: a readable "could not be loaded, check your
  internet connection" message, no crash, the button still there.
- Internet back, Load the list: about 17,000 works ("17,xxx works · list of <date>"), Network activity lists
  one request to cnfsd-labs.github.io. Close the screen and open it again offline: the list is still there.
- Search 吾輩: 吾輩は猫である. Search 夏目 (author) and なつめ / ナツメ (readings, hiragana or katakana alike):
  Natsume's works. Two words (夏目 こころ) both must match. A search with no hit: "No works match".
- The old-spelling switch: with it off, a work in 旧仮名 (e.g. こゝろ) is missing and works marked 旧仮名
  never show; switch on: they appear with a 旧仮名 label.
- Tap a work -> details (author, 旧仮名/旧字 notes, length) -> **Download and read**: progress shows, the
  book appears in the library and opens with furigana over the kanji (not 《》 marks) and the work's title.
  Network activity shows www.aozora.gr.jp.
- Add the same work twice: the second time the usual "already in your library" notice, no duplicate.
- **Refresh list**: second request (a short "not modified" answer if nothing changed), the list stays.
- Add a large work (e.g. a long novel) and cancel while it downloads (or close the details): the
  download stops, no book appears, adding it again afterwards works. In airplane mode **Download and read**
  shows a readable error and can be retried.

## Library selection

- Long press a cover: selection starts with it (tint, outline, check); taps now select or unselect, no
  book opens. The bar shows "N selected" and icons for Details (greyed unless one book is selected), Add
  to folder, Hide (Unhide on the hidden shelf), Mark as finished and Remove, no overflow menu; on a 360 dp
  phone all icons stay visible (the count may shrink to the number). Back or X ends the selection; so does
  every action. Rotating keeps it; a book hidden or removed meanwhile drops out.
- Mark as finished on several books: no end cards, one "Marked N books as finished" snackbar whose Undo
  puts back each one. Remove on several: one dialog ("Remove N books?") with the statistics checkbox.
- TalkBack reads a selected cover as "Selected".

## Tabs, Progress, Appearance

- Tapping the open tab: Words and Progress go to their next page and wrap (Words restarts at Review);
  Settings returns to its list. Tabs fade into each other.
- Progress: the level has a title (New Reader, Page Turner, ...) next to its number; the streak shows
  only when a daily goal is set and counts goal days ("goal streak"). A milestone or level-up shows a
  banner at the top of the Library once (swipe it away; not again on the next start; nothing on the first
  run after install). Words in Learning show one progress bar, also on collapsed rows.
- The library's tab is named after its side (本 Books, 漫 Manga), also seen from Words. Settings -> Appearance -> Own
  colour for manga (off by default): that side, manga series and chapters take the second colour with a short fade; a
  book opened from Progress shows the books' colour, and its word marks never change.
- Progress, two or more words of one sentence looked up long ago and known by now -> "You can read this now": "Show the words" shows
  the words' readings and meanings, "Open in book" the place.
- Settings -> Appearance -> Sounds (off by default): short tones for review answers, session end and
  milestones on the media stream (ringer silent or vibrate does not mute them), never while read aloud,
  an audiobook or other media plays.
- Settings -> Reading -> Background sound (also in the reader menu and a manga's ⋮): starts within a second, stops on Home, screen off,
  or back in the library; softer while read aloud speaks; interface sounds still play over it. "Fade out after" 15 min (reader
  menu): quieter in the last minute, then silent; the next book opened plays again.
- A book last read 3+ days ago with a lookup that day opens with "Welcome back" (last sentence, last words): goes with a tap or the next page.
- Settings -> Appearance -> Animations (on by default): off, E-ink mode or Android's animations off stop
  tab fades, panel slides, card moves and growing progress bars (the screens still change); on brings
  them back at once.
- Progress -> Statistics -> All time: the calendar fits the width, arrows step through older weeks, a swipe on it
  turns the page. Level and milestones each have their own info text.
- Progress -> Overview -> Reading summary (bottom card; never opens by itself): Month shows this month,
  the left arrow earlier months, the right arrow is off at the current period; Year likewise. Figures
  match Statistics for the same days (time, characters), books finished in the period, new words (first
  looked up then), words learned (made Known by the tick or by review then; not list or Anki imports),
  most looked-up word, best streak inside the period, level "before -> after", busiest
  day. A period without reading says "No reading in this period" and Share is off. Share -> the share
  sheet shows a picture preview of the card (period, figures, "Read with Honmani"); send it to e.g. Files
  or a chat and check the image. Back closes the summary.
- Settings -> Appearance -> random accent: Every launch changes on a cold start only, Every day with the
  day ("Day starts at"), never the same twice; choosing a colour by hand turns it off.

## Home-screen widget

- Long press the home screen -> Widgets -> Honmani: the picker shows a preview and the description. Place
  it: a dialog asks "Refresh every hour?" with "Every hour" and "Only when I use Honmani"; either answer
  (or Back) adds the widget, and the answer shows in Settings -> Goal and time -> "Refresh the widget every hour".
- Content: the book opened last (cover in the larger size, title, % read), "N cards due" and, in the larger
  size, today's minutes against the daily goal ("Set a goal in Progress" while it is off). Resize it: below about
  3x2 cells the cover and goal go away.
- Taps: the book opens that book in the reader (also from inside another open book); the due count opens
  the review; the goal line refreshes the widget; the rest opens the app.
- Refresh: read a bit and go back to the library, or finish a review session, or change the goal, or leave
  the app: the widget follows. With the hourly switch on, `adb shell dumpsys jobscheduler | grep -i honmani`
  lists a periodic job while a widget is placed; removing the last widget or turning the switch off drops it.
- "Honmani: your words": the word, a tap its reading and meaning, the next tap another word; one row high the answer takes the word's
  place. Without saved words it says so, and a tap opens the app.

## Library: refresh

- With a book server (automatic import on), a watched folder or progress sync: pull the books down, or plus -> "Refresh" -> "Looking for new
  books", then one message with what came of it; server off, mobile data and a missing folder are named. Nothing set up -> no pull, no entry.

## Manga: own server

- Komga or Kavita on this PC, on 127.0.0.1 only, reached from the phone with `adb reverse tcp:25600 tcp:25600`. Manga page: plus -> "Add a manga
  server": Komga with its bare address and login, Kavita with the OPDS link of the account settings. It opens at once.
- A series: "Download all chapters" (cancel in between, too), one alone, then a tap on one that is there opens it. The switch for new chapters: add a
  file on the server, scan there, pull the manga page down -> only that one comes. Delete it (hold the chapter -> bin) and refresh -> it stays away.
- Turn some pages, leave, and look at the page on the server; set another page there and open the chapter -> it opens there. Same without a
  connection: told after the next start.

## Manga: shelf and folders

- Tap the Library tab again, swipe, or the switch at the top -> Books and Manga in turn, the tab bar stays put; leave the tab or the app and
  come back -> the page left open.
- Plus -> "Add a manga folder": with Mihon installed it first says to choose "Mihon", not "downloads". Folder inside a watched one or around it:
  one entry stays, progress kept. The folders are listed there and in Settings; the bin asks first, and keeps the reading history.
- Plus -> refresh, or pull down -> new and removed chapters. "Import a .cbz or PDF file" -> its series is on the shelf. A PDF in a
  series' folder is a volume of it; its pages open, turn and are read like the others.
- Tap a cover -> the chapter to go on with (everything read: the chapters), back -> the shelf. Long press -> details, "Show chapters".
- Filters, sort and search at the bottom; the keyboard covers the tabs while searching. Own cover from the details (stays after a refresh).
- Series -> chapters on the device and "No longer on this device"; delete a chapter file and refresh -> it moves there with its status.
- "OCR" without the models -> the download page; back -> the chapters.
- A newer Mihon `.tachibk` in a folder, refresh -> a notice that Mihon is further ahead: Update takes the progress over, never backwards;
  Skip never asks again for that file, also with two folders that each hold one. "Mihon progress auto-sync" on: taken over without asking.
- "Read text in advance" on -> the next chapters of started series, one of new ones, then a difficulty; "OCR" on another chapter goes first;
  Cancel in the notification ends it.
- "Get missing covers online" (plus menu or Settings) -> asks first, then covers appear one by one, only where the folder has none; "Use the
  original cover" in the details keeps the first page for good. Off -> first pages again. Network activity lists graphql.anilist.co and s4.anilist.co.

## Manga: viewer

- All five reading modes, kept per series; edge taps, swipe, slider and chapter arrows go the right way in right-to-left; the bars stay clear
  of the clock, camera and gesture bar.
- Continuous mode: pinch, double tap, then drag in any direction and to the very first and last page; words can still be tapped; Back zooms out.
- Tap the page's middle -> the bars and Android's status bar go, the page doesn't move; leave the viewer -> the status bar is back.
- Tap a bubble low on the page: the page slides up until the bubble is over the panel, and back when it closes. A word learned there:
  its review answer shows the panel (Settings -> Flashcards -> manga picture), a tap makes it large.
- The picture stays after the chapter's file is deleted. Review menu -> "Change picture" (or tap the picture in Words): Panel, Whole page, a part
  moved and pinched, No picture; the card shows it at once.
- Turn the phone while reading right to left -> two pages, back -> one, on the same page. Menu -> "Find in this chapter" -> a word -> its page.
  Panel by panel upright: a panel as wide as the page comes in two halves, right one first. After five pages the bar says "about N min left".
- Tap one edge quickly, about three times a second -> every tap turns a page, none is lost; the bars go away with the first turn.
- Volume buttons turn pages (Settings -> Reading page -> volume buttons); outside the manga they change the volume again.
- Past the last page the next chapter is announced; one more swipe or edge tap opens it, a swipe back stays.
- The slider button at the top: darker, warmer, white on black, rotation lock (free again after leaving), page number; two pages: only sideways,
  "the other way round" shifts the pairs. Hold a finger on a page -> save, send, use as cover.
- Chapter list: hold a chapter -> choose several, "Read up to here", bookmark; Unread and Bookmarked, first or last on top.
- Leave a manga open, lock the phone for ten minutes -> Progress, Statistics: "Today" has not grown.
- The panel's definitions look as in a book: furigana above example sentences, nothing underlined; a tap on a character looks it up.
- Slider: a tick for each page, the thumb stays under the finger (`logcat -s Honmani.haptic`). Speech bubble symbol -> frames on and off.
- Double tap right after a swipe, while the page still moves -> it zooms at once; a single tap then still only stops or shows the bars.
- Tap a word in a bubble, also in its middle -> that word, marked on the page; a tap on another word of its sentence in the panel moves both.
- Menu or slider button -> "Panel by panel": the page opens on its first panel, the rest is dimmed; edge taps, swipes and volume buttons go panel by
  panel and on to the next page, back comes in on the last panel. Double tap -> whole page, again -> the panel tapped. Words can be tapped, Back leaves.
- Slider button -> "Cut empty page margins" (off by default; not in continuous mode): the drawing fills the screen, taps still hit their words,
  double tap and pinch as before; two pages side by side meet without a gap. Off -> whole pages.
- "Read the bubble again" in the word's menu (⋮), then tap another bubble at once: the panel stays on the second.
- Long-press drag or the pencil -> the box is read; no text recognition -> the download page, back -> the same page; "Download" in the hint starts it in place, with its progress; `.mokuro` chapters work anyway.
- Add to Anki -> card with the panel's picture; without AnkiDroid's permission it is asked for first.
- "Prepare text" on a chapter: notification with progress and Cancel, goes on in the background, resumes.
- A word looked up in a bubble: Words -> the word -> "Open in manga" shows that page; back without turning a page -> the chapter still
  continues where it was. Chapter file deleted and scanned -> no "Open in manga". The review card's menu has it too.
- Last page -> end card (next chapter, back); reopen -> same page.
- Turn pages quickly -> the next one is there at once, without a loading circle.
- A chapter with a damaged picture -> "This page can't be shown" on that page only, in every reading mode; the pages around it work.

## Scanned PDF to EPUB

- + -> a PDF -> pages and estimated minutes; Cancel adds nothing. First time: model download (about 80 MB).
- Leave the app and lock: the notification goes on. Cancel, add the PDF again -> goes on where it stopped.
- Result: right reading order, furigana, chapters, cover, pictures, no page numbers; lookup works. Same PDF again -> "already in your library".
- Two PDFs one after the other -> the second waits for the first; the card's "Open" opens the one that ended last. A damaged PDF, or the model
  download without internet -> a readable sentence.

## AI explanations (own key, may cost money)

- Off: no "Explain sentence", no "Re-read with AI Vision", nothing in Network activity.
- On with a key: "Test connection", explain, a further question; Japanese in the answer looks up; "Report this answer" opens a mail with it. Wrong key or airplane mode -> a readable sentence.

## Windows app

CI starts the built app on every push, opens a book, looks a word up, turns pages, closes and reopens it (`:desktop:smokeTest`; screenshots
and log in the artifact `windows-smoke-test`). By hand on a real PC:

- Start Honmani again while it is open -> the open window comes to the front, no second one.
- First start without dictionaries; download one; add EPUB, TXT, PDF and CBZ by + and by dropping them on the window.
- Click and Shift + hover look up; Escape steps back one lookup, then closes the panel, then the book; keys work right after opening a book.
- Page keys, wheel, Ctrl+F; no white or black rectangle over search, settings, review or manga; resize; move to a monitor with other scaling.
- Speakers use the Japanese Windows voice; AnkiConnect: test, add a card with sound and with a manga picture.
- Read a few pages -> Progress, Statistics: today's characters grow. With progress sync (KOReader) on, close the book -> the phone opens it there.
- Close the window in the middle of a manga chapter -> its reading time is there at the next start.
- Sync folder with a phone: words, progress and highlights arrive (highlights are drawn in the book).
- Drag over text -> highlight, colour, note, undo; click a picture -> enlarged, wheel zooms, Escape closes it.
- Bookmark button above the book: add and remove one here, rename, jump ("Back to where you were"); the Highlights tab lists, jumps, copies.
- Install a newer MSI over an older one: one entry in Windows' app list, books and words still there.
- Settings -> Backup: save to a chosen file, restore it; "Back up to a folder".
- Refold export, cancel the save -> the next export still has the time.

## Known limitations (no need to report)

- Diagnostics show "Failed to register a ServiceWorker" (ttu's offline cache, unneeded).
- ttu's Google Drive / OneDrive sync and backup downloads do not work.
- Dictionary images are not shown.
- ttu's web fonts (chosen in its settings) bring back a 10 s wait on opening books (not bundled).

## Manga: between chapters, landscape, categories, history

- Zoom a page, drag it to its edge: it stops; the next swipe from there turns.
- Page 1 of a later chapter: a tap or swipe back shows the card "The chapter begins here", once more opens the last page of the chapter before.
- Long strip: scroll on at the end card -> next chapter; scroll back at the top -> the chapter before, at its end.
- Hold the phone sideways, tap a word: the panel stands beside the page; a tap beside it closes it. Also in the long strip: the bubble stays in view.
- Hold a cover -> New category; the row of categories above the shelf's buttons filters, the pencil renames or deletes.
- Clock button -> chapters by day; a tap goes on reading.
- "Back to series" on the end card opens the chapters, also when the manga was opened from "Continue reading".
