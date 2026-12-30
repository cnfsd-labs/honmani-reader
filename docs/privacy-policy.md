# Privacy policy for Honmani

*Last updated: 2026-12-29.*

Honmani is a free reader for Japanese books and manga for Android and Windows, published by CNFSD Labs. It has no
account, no ads, no analytics and no tracking. CNFSD Labs does not receive any data from the app.

## What stays on your device

Your books, imported dictionaries, saved words, flashcard reviews, recent searches, reading statistics, manga progress with
covers and recognised text, and settings are kept in Honmani's own storage on your phone or computer. On Android, uninstalling
the app deletes them; on Windows they stay in the folder `%LOCALAPPDATA%\Honmani` until you delete it (see "Deleting your
data"). Android's backup can copy part of them to your Google account (see below); it is on by default on most phones.

Text you select in another app and look up with Honmani (the "Honmani" entry in the selection or share menu) is looked
up on your phone, and the word is saved with your other words. Text you share to Honmani as a book ("Add as a book")
becomes a text book in your library. Neither is sent anywhere.

If you pair an audiobook with a book (reader menu, Audiobook), Honmani plays the audio file you chose
where it is (it keeps no copy), and keeps a copy of the subtitle file and where you stopped. These stay
on your phone, are not part of Android's backup, and are deleted when you remove the audiobook or the book. If you
export an audiobook, Honmani writes the audio and subtitles only into the folder you choose and sends
them nowhere.

If Android's backup to your Google account is on (or you move to a new phone with
Android's transfer), Android includes Honmani's settings (such as the accent colour and the Anki
deck) and a copy Honmani keeps of its own backup file (see below: your saved words with their
sentences, your flashcard reviews, reading progress, statistics, bookmarks and highlights, the titles, authors and folders of
your books, the series and chapter titles of your manga with your progress, when you looked words up, lists of known words,
corrected readings, your phone's model and a random id Honmani made for this installation). On a new phone Honmani
offers to restore it. Books, dictionaries, book servers, passwords and keys are never part of it.

Settings → Backup writes your settings, reading progress, statistics, saved words
and flashcard reviews to a file in a place you choose, such as your phone's storage or a cloud storage app you picked.
Honmani sends it nowhere itself. The file holds no passwords or keys (note that if a book server puts an API key in its
address, such as Kavita, that address is part of the file); it does hold your saved
words with their sentences, your bookmarks and highlights, everything else listed for Android's backup above, the addresses
and user names of your book servers and the name of the device (so a restore can say which one made it), so keep it where only
you can read it. You can also choose a backup folder: Honmani then keeps a copy of its automatic backup there by itself.
The name of the device is the phone's model on Android and **the computer's name** on Windows.

On Windows, closing the app also writes a backup into Honmani's own folder.

Settings → Backup → Sync folder: each device writes one file with your progress, saved words (with their sentences),
flashcard reviews, reading time, bookmarks, highlights, manga progress, a few settings for review and the day, and the name
of the device (no passwords or keys) into a folder you choose, and reads the
files of your other devices from it. The file is not encrypted. Honmani makes no network connection for this; a sync app
(Syncthing, Nextcloud, OneDrive, Dropbox, Google Drive and the like) that you point at that folder can move the files off your device.

### Pictures you share

A picture you share to Honmani to look up its words (a screenshot, for example) is read on your device, is not sent anywhere and
is not kept. A word you look up in it is saved with its sentence, like one from a book.

### Manga

Honmani reads manga folders you choose where they are: it asks for no access to all files and keeps no copy of the chapters
(a single `.cbz` or PDF you import is copied). It keeps a small cover per series and the text it recognised in speech bubbles, so a page
is not read twice. A Mihon backup (`.tachibk`) in a chosen folder is read on your device only, to take over how far you have
read. "Send progress to Mihon" makes a small file of the chapters you read and hands it to Mihon on the same device, only when you tap it. Honmani's backups and sync files hold the progress and titles of your manga, never pictures or recognised text.

### Windows

Everything is in the folder `%LOCALAPPDATA%\Honmani`, including an automatic backup and the copy of opened books that the
reader page keeps. Logins and keys in it are encrypted with Windows' own protection for your user account (DPAPI); the rest is not
encrypted.

Books are shown with **Microsoft Edge WebView2**, a part of Windows made by Microsoft. Honmani blocks the page's requests to
other sites and switches off WebView2's SmartScreen check and its crash reports to Microsoft. Microsoft still collects
diagnostic data it calls required from WebView2, more if "Diagnostic data" is on in Windows' settings, and keeps WebView2 up to
date over the internet. An app cannot switch that off.
[Microsoft's privacy statement](https://www.microsoft.com/privacy/privacystatement) applies.

Words and sentences are spoken by the Japanese voices installed in Windows.

### Speech on Android

Read aloud, and the phone's voice for words and flashcards, hand the text to the speech engine set in Android's settings (on most
phones Google's). Many voices work offline; what an engine sends, if anything, is up to that engine and the voice you chose there.

Exporting your library writes copies of your book files only into the folder you choose.

## When Honmani connects to the internet

Honmani only connects to the internet for these things, and only to these places. They are the same on Android and Windows,
except that only the Android app makes audiobooks with a Google voice and only the Windows app talks to Anki on the same
computer. "Your device" below is your phone or your computer. Every request names the app
only as "Honmani (Android)" on Android or "Honmani (Windows)" / "Honmani (Desktop)" on desktop in its headers,
not your device's model or operating system version (progress sync sends the name of the device itself, see below).

- **Dictionaries and reader fonts** you choose to download, and a check for dictionary
  updates when the app starts (for dictionaries you imported yourself that offer updates, the check goes to the
  update address the dictionary names, which can be any https address): GitHub (github.com, raw.githubusercontent.com; downloads are redirected to other
  githubusercontent.com hosts), Hugging Face (huggingface.co, redirected to hf.co) and Jiten (api.jiten.moe), always over an encrypted connection (https).
  These sites see an ordinary download request (your IP address and the app's name); Honmani
  sends no personal data. Their own privacy
  policies apply.
- **Example sentences**, only if you switch them on in Settings: one file (about 4 MB) from
  GitHub (github.com), over https, with the same request details as above. The sentences are
  looked up on your device; nothing about the words you look up is sent.
- **Free books (Aozora Bunko), only if you open "Free books" and tap "Load the list"**: Honmani
  asks cnfsd-labs.github.io (GitHub Pages) for the list of public-domain works (about 2.5 MB,
  less compressed), and, when you tap "Download and read" on a book, downloads that book's text
  from www.aozora.gr.jp. Both over https. Nothing is sent but the request itself (the address
  asked for and the app's name; no account, no identifier, nothing about your reading or
  searches: the search runs on your device). Neither host is contacted before you tap, and
  the list is kept on your device until you refresh it. Their own privacy policies apply.
- **Book servers you add yourself** (OPDS catalogues such as Calibre-Web). Honmani connects only
  to the addresses you enter, and to the addresses those servers' catalogues link to for covers, pages, search
  and book files (without your login), when the app starts if automatic import is on (it is by default for a new server; on a phone not over mobile data unless you allow it), when you refresh the library and when you open
  the catalogue; a search you type in a server's catalogue is sent to that server. If you give a user name and password, the password is stored
  encrypted on your device and sent only to that server. With manga from such a server, "Download new chapters automatically" for a series
  (off by default) asks it for new chapters at the same moments. For chapters from Komga or Kavita, Honmani also asks your server which page you
  are at there and tells it the page you have read to, with the name of your device; "Keep your page on your manga server" (Settings → Books, manga
  and sync) turns that off.
  At an unencrypted address (`http://`) anyone on the same network can read a password that
  is sent, and on another Wi-Fi the address can belong to someone else's device. There Honmani
  sends the login only after the server has asked for one, and asks again on every new
  network; on a hotspot with a login page (as in cafés and hotels) it sends none. A device
  that asks on purpose still gets it, so use `https://` or a VPN away from home. The same
  applies to reading progress sync.
- **Reading progress sync, only if you sign in** (Settings → Books, manga and sync) to a
  KOReader sync server of your choice: for EPUB books, Honmani sends that server an identifier
  computed from the book file (not its title or text), your reading position and percentage,
  the name of your device (as "Honmani (name)", also when sync uses a book server's login: the phone's model on Android,
  the computer's name on Windows) and a random id Honmani made for this device (so the server can
  tell your devices apart), and reads back the position saved by your other devices: when you
  open a book, and once when you download a book from a book server. After a failed sync, "Sync now"
  (reader menu or Settings) and refreshing the library send the positions not sent yet; if none were waiting, the reader
  reads the open book's position back again, and Settings and the library check your login with the server. You can
  also turn this on from a book server's settings, with that server's address and login.
  For KOReader's sync servers Honmani keeps only an MD5 hash of your password, encrypted on
  your device, as KOReader does. Calibre-Web Automated checks your Calibre-Web password
  itself: for it, the password is stored encrypted on your device and sent only to that server.
  Signing out deletes the stored login.
  The server's operator's privacy policy applies.
- **Google Cloud text-to-speech, only if you turn it on** and enter your own Google Cloud API
  key (stored encrypted on your device, sent only to Google): to make audio for Anki cards, and to say a word when you tap its speaker in a lookup or on a
  flashcard, Honmani sends the word or example sentence and your key to Google
  (texttospeech.googleapis.com), over an encrypted connection. Google's privacy policy applies. The default voice is your
  device's own (see "Speech on Android" and "Windows"). Sound that a flashcard plays by itself (the "Play audio by itself" setting) always uses
  the device's voice, never this service.
- **Audiobook made with a Google voice, only if you start it for a book** (reader menu, Audiobook, "Make one
  with a Google voice (costs money)"; needs your own Google Cloud API key): Honmani sends the book's text,
  sentence by sentence (with the readings written out in place of furigana), and your key to Google
  (texttospeech.googleapis.com), over an encrypted connection, until the audiobook is done or you stop it.
  Opening this dialog, or Settings → Flashcards → Voice, with a key sends your key to Google to list the available
  voices (no text).
  The "Listen" button in the same dialog (and in Settings → Flashcards → Voice) sends one fixed short sample sentence, not
  your book's text, and your key to Google when you tap it.
  Google charges the account of your key per character sent; Honmani shows an estimate and keeps your
  spending cap, but cannot see your usage or free allowance. The audio stays on your phone, is kept out of
  Android's backup and is deleted with the book or when you delete it. Google's privacy policy applies.
- **On-demand OCR models**, only when you explicitly start downloading them in Settings or when opening an OCR action:
  - **NDLOCR-Lite v2** (about 80 MB, CC BY 4.0) for on-device Japanese PDF OCR to EPUB.
  - **comic-text-detector + CharSpot** (about 79 MB, GPL-3.0 / Apache-2.0) for on-device manga speech-bubble OCR.

  Both come from Honmani's own releases on GitHub (github.com, redirected to githubusercontent.com) over https.
  Every model download is SHA-256 verified and stored in non-backed-up local storage (`noBackupFilesDir` on Android,
  local app data on Windows), excluded from Android AutoBackup, and deletable at any time in Settings. GitHub sees
  only an ordinary download request; pages are read on your device only. Honmani switches off the usage reports (telemetry) of
  ONNX Runtime, the Microsoft library that runs the models.
- **Recorded words, only if you download them** (Settings → Flashcards → Voice): one archive of about 74 MB with words spoken
  by native speakers, from Kanji alive's server (media.kanjialive.com, CC BY 4.0) over an encrypted connection. Kanji alive sees an
  ordinary download with your IP address and the app's name, not which words you look up: they are played from your device. You can
  delete it there at any time.
- **Your own address for recorded words, only if you enter one** (the same page; none is set): for a word without a recording on your
  device that you have spoken aloud or put on a card, Honmani asks that address for the word and its reading, and keeps the answer. Who
  runs that server sees the word, its reading, your IP address and the app's name. Sound that plays by itself never asks it. Such an
  address can begin with http://; then the request is not encrypted. The address is part of your backups.
- **Manga covers from AniList, only if you switch on "Get missing covers online"** (Settings → Books, manga and sync, the plus menu
  of the manga page or its one-time offer; off by default, and Honmani asks before it starts): Honmani sends the titles of the manga on your device that have no
  cover picture of their own, one at a time, to AniList (graphql.anilist.co) and downloads the matching covers
  (from anilist.co servers), over an encrypted connection: when you switch it on, when a new manga appears, and again after 30 days for those
  not found. AniList sees the title, your IP address and the app's name; no account, no identifier, no
  chapters and nothing about your reading. Switching it off deletes the covers it brought.
  AniList's own [terms and privacy policy](https://anilist.co/terms) apply.
- **Your list on AniList, only if you sign in there** (Settings → Books, manga and sync → "Keep your AniList up to date", or the one-time offer on the manga page; off by
  default): when you finish a manga chapter, Honmani looks the manga up on AniList (graphql.anilist.co) by its title, reads what
  your list there says about it, and sets the chapter or volume number and whether you are reading or have finished it, over an encrypted
  connection. AniList sees this with your account, your IP address and the app's name. You sign in on AniList's own page in the
  browser; Honmani never sees your password. It keeps AniList's sign-in token encrypted on the device, uses it for nothing else, and
  never backs it up; it also keeps your user name there and which manga belongs to which entry. Nothing about books or words is sent.
  You can leave single manga out. "Sign out" deletes all of this from the device; your list stays with AniList, where you can delete it and
  take back Honmani's access. AniList's own [terms and privacy policy](https://anilist.co/terms) apply.
- **WaniKani, only when you start it** (Settings or Words → Tell Honmani what you already know → WaniKani):
  Honmani sends the read-only API token you pasted to WaniKani (api.wanikani.com), over an encrypted connection, and
  reads back which vocabulary words (and, if you ask, kanji) you have at Guru (stage 5) or above, to mark them as known. The token
  is used for that one run only and is not stored, unless you tick "Remember the token": then it is kept encrypted on your
  device (Android Keystore on Android, Windows DPAPI on Windows). It is never backed up or logged, and Honmani still contacts WaniKani only when you start it. WaniKani's privacy policy applies.
- **Optional AI sentence explanation (bring your own key via Google Gemini API):** 100% optional and off by default.
  Honmani makes zero network calls to Gemini unless you enable the feature, provide your own API key (a dedicated Gemini
  API key or, optionally, a reused Google Cloud key), and explicitly tap to explain a sentence or re-read a manga bubble.
  Your key is stored encrypted on your device (Android Keystore on Android, Windows DPAPI on Windows), never backed up,
  and sent exclusively in the `x-goog-api-key` header to `generativelanguage.googleapis.com` over https (redirects are
  disabled so the header is never forwarded elsewhere). Explaining a sentence sends that sentence, the word you looked up, up to
  three sentences before and three after it (at most about 1,200 characters in all, never whole chapters), the question you
  type, if any, and for a further question the answers so far. "Report this answer" opens a message to CNFSD Labs in your
  mail program with the last answer in it; you can change it, and nothing is sent until you send it there. Google allows
  its Gemini API only to people aged 18 or over, and in the EEA, Switzerland and the UK only with a key on its paid tier. Re-reading a speech bubble with AI Vision sends only the
  picture of that bubble. "Test connection" in Settings sends a short fixed text with your key. Note that Google's Gemini API applies different data
  handling terms to its free tier and paid tier (Google may use prompts and outputs submitted on the free tier to improve
  its products, whereas paid-tier API usage is subject to Google's paid API terms). Review the
  [Gemini API Additional Terms of Service](https://ai.google.dev/gemini-api/terms) and
  [Google's privacy policy](https://policies.google.com/privacy).

- **Anki on the same computer (Windows), only when you add a word to Anki or test the connection:** Honmani hands the card
  (word, reading, meaning, sentence, book title, and a sound or manga picture if there is one) to the AnkiConnect add-on at
  `127.0.0.1:8765`, which is your own computer. Anki may then sync it, as you have set it up there.

Links you tap (a publisher's page, a licence, a link in a book) open in your browser.

The book reader itself never loads anything from the internet. On Android, Honmani tells the system's WebView not to send usage
statistics about it to Google.

Settings → Help and about → Network activity lists the latest requests Honmani made (when, what for, the server's
name and how it went; requests to Anki on the same computer are not in it). The list is kept in memory on your device only: it holds no addresses,
logins or keys, is not sent anywhere unless you share the diagnostics yourself, and is gone when
the app stops.

## Deleting your data

- **On your phone:** uninstall Honmani, or clear its storage (Android Settings → Apps → Honmani → Storage → Clear
  storage). This deletes everything Honmani keeps there.
- **On Windows:** uninstall Honmani, then delete the folder `%LOCALAPPDATA%\Honmani` (paste that into the address bar of the
  file explorer). Uninstalling alone keeps your books and words.
- **Logins and keys:** signing out of progress sync, deleting a book server, or clearing an API key removes it from your device.
- **Downloaded OCR models:** delete the book or manga OCR models at any time in Settings; clearing app storage or uninstalling also removes them.
- **Android's backup:** Google keeps it in your Google account. You can turn backup off in Android's settings
  (Google → Backup) and delete a phone's backup in the Google Drive app or on drive.google.com (Storage → Backups).
- **Files you wrote yourself** (backup files, the sync folder, exports) stay where you put them until you delete them.
- **Elsewhere:** what your own book or sync server keeps, what you added to AnkiDroid and your Google Cloud account
  are yours; delete it there. CNFSD Labs holds no data about you, so there is nothing to ask us to delete.

## Other apps

- **AnkiDroid:** if you add words to Anki, Honmani hands them to the AnkiDroid app on your phone,
  after you allow it. If you switch on "Share reviews with AnkiDroid", it also tells AnkiDroid how you answered
  the cards of a deck you added, and reads there how you answered them in AnkiDroid. "Undo" after adding a card deletes that card again. Honmani sends nothing off your phone for this; AnkiDroid may sync with AnkiWeb if you set that up there.
- **Files for Anki on a computer:** saving your words as an Anki package or text file writes it
  where you choose in Android's save dialog. Honmani sends it nowhere.
- **Export for Refold:** the reading time per day and book (with the book titles) is written to a CSV file
  and Android's share menu opens. You choose who receives it, if anyone. Honmani sends it nowhere.
- **Sharing highlights or a reading summary** opens Android's share menu with the text or picture. You choose who receives it.
- **Share diagnostics:** only when you tap it in Settings, Honmani prepares a short technical
  report (app and Android version, the reader's log, why the app last crashed or was closed by
  Android, layout details of the last opened book, which can include short excerpts of its text, and the
  latest network requests with server names only)
  and opens Android's share menu. You choose who receives it, if anyone. The record of the last
  crash stays in the app's storage on your phone.

## Permissions on Android

- **Internet** and **view network connections:** the connections listed above; whether you are on mobile data, and whether the
  network changed before a login is sent over `http://`.
- **Foreground service**, **keep awake** and **run at startup:** downloads, imports, text recognition and playback that go on while
  you use another app, and work you asked for that was cut off by a restart (such as an hourly widget update, if you switched it on).
- **Notifications:** their progress, the playback controls, and a daily review reminder if you switch it on. Asked for when one starts.
- **AnkiDroid's database:** adding cards, reading your decks, and sharing reviews both ways if you switch it on. Asked for when you first use one of these.

Honmani asks for no location, contacts, camera, microphone or access to all your files.

## Children

Honmani is not directed at children under 13.

## Changes

If this policy changes, the new version will be published here with a new date.

## Contact

CNFSD Labs – cnfsd.labs@gmail.com

Source code: https://github.com/cnfsd-labs/honmani-reader (GPL-3.0-or-later)
