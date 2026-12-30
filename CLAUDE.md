# Honmani

Reader for Japanese books and manga with tap-to-look-up (Android + Windows desktop, Kotlin Multiplatform).
Books are rendered by ッツ Ebook Reader (ttu) in a WebView / WebView2; the rest is Compose Multiplatform.

- `:shared` data and logic, incl. `shared/assets/honmani/` (JS injected into ttu); `:shared-ui` the
  screens of both apps (the reader screen is per platform); `:app` Android; `:desktop` Windows (C++ bridge in `desktop/native`).
- **Before changing an area, read its section in `docs/engineering-notes.md`** (decisions, lessons); phone checks:
  `docs/device-testing.md`. List the sections with `grep -n '^## '` and read only the one you need, never the whole file.
- Source files and logs: search first, then print only the part you need (up to about 200 lines), not whole files.
- Maintainer's notes (state, open tasks): private repository `cnfsd-labs/notes`, `honmani/README.md`
  (`~/projects/notes`, or `gh api repos/cnfsd-labs/notes/contents/<path> --jq .content | base64 -d`).
  This repository is public: never copy those notes or personal details into it.

## Rules

- **Works without setup:** everything configurable has a default and stays optional.
- **Identity:** "CNFSD Labs" everywhere; no personal names in app, docs or commits.
- **Licence** GPL-3.0-or-later. May copy from GPL-3.0+, LGPL-3.0, Apache-2.0, MPL-2.0, MIT, BSD, ISC,
  0BSD, CC0; not GPL-2.0-only, "non-commercial" or unlicensed; AGPL: ask first. Copied code keeps its notice,
  names repo, path and commit, and is credited in `AboutScreen`.
- **Network:** any new use goes into `docs/privacy-policy.md` in the same commit. Gemini stays opt-in.
- **Permanent, never change:** application id `app.honmani.reader`, reader origin
  `https://appassets.androidplatform.net`, backed-up setting names and types, Anki note type ids.
- **Database:** versions in `app/schemas/released.txt` are frozen (1 and 2, in the closed test). Every change needs the
  next version, a migration and a test; never a destructive fallback.
- **New setting:** a `SettingsEntry` in `SettingsIndex.kt`, and `Backup.SETTING_TYPES` if backed up.
- **New animation:** check `LocalMotionEnabled`.
- Strings live in resources; user-facing errors are readable sentences. Behaviour changes come with tests.
- Work goes to `main` (`git push origin HEAD:main`), no PRs unless asked. Pushing cancels the running
  build: don't while someone waits for an APK.

## Build and test

JDK 21, Android SDK 37.2, Node 24 + pnpm, `git submodule update --init`. This PC has 2 cores: one Gradle
build at a time with `--no-daemon --max-workers=1`; leave full lint (over an hour) to CI.

- JVM and desktop: `./gradlew :shared:jvmTest :shared-ui:jvmTest :desktop:test`. Windows only: `:desktop:smokeTest`
- Android: `./gradlew testDebugUnitTest assembleDebug`, then `scripts/check-apk.sh <apk>`
- Injected JS: `cd web-tests && npx playwright test` (needs `:app:buildTtu`; on Ubuntu 26.04 set
  `PLAYWRIGHT_HOST_PLATFORM_OVERRIDE=ubuntu24.04-x64`)
- CI: `android.yml` and `windows.yml` on every push. Test APK: artifact `honmani-test-apks`; each run signs
  with a new key, so uninstall first. The token can't rerun jobs: push a small commit.

## Traps

- Changing an interface: update every implementation, test fakes included (`grep -rn ": InterfaceName"`).
- WebView calls belong on the main thread: no `BookAdder.add` / `TtuLibrary` inside `withContext(IO)`.
- Android's regex is stricter than the JVM's: escape `{` and `}`. Never write `/*` inside KDoc (comments nest).
- A `= runBlocking { ... }` test must end in a statement. Unit tests have no `com.sun.net.httpserver`.
- Desktop Chromium differs from Android's WebView: check reader visuals on the phone.
