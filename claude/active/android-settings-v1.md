# Settings on Android, v1: navigation and engine options

Status (2026-12-19): in progress. The navigation and the Engine section are
done, checked on the phone and pushed by the developer. Missing sections:

- **Accounts:** done 2026-12-19 (android-accounts-v1.md); the games
  database that uses them is next.
- **Lichess Token:** code written 2026-12-19 (android-token-v1.md).
- **Explain:** waits for Sign in with ChatGPT.

Portrait only (portrait-layout-v1.md,
"Order of work").

## Navigation (developer: option A)

- ☰ > Settings opens a full screen: a **list of sections**, each row with
  its current value. A tap opens the section, full screen.
- The arrow and Android's Back gesture do the same: section, list, board,
  on the tab it was left on. No Save: every change applies at once.
- Not chosen: tabs along the top (four names barely fit, a fifth would
  not), one long page (accounts and text fields make it long).
- **Only the sections that work are listed:** Engine now; Accounts and
  Lichess Token with their features. Explain is left out on Android until
  Sign in with ChatGPT exists (a model on the same machine is for Windows).
- Landscape (later step): list on the left, section on the right, by
  window width, the same on Windows.

## Engine

The desktop's panel, shared: lines, depth (or infinite), threads, hash,
Restore defaults. On the phone the infinite depth's checkbox is labeled
"∞", beside the depth: the word does not fit there, and on a row of its own
(tried first) it looked like another option. The values have a border, like
a text field's, but change only with the buttons (developer).

- **Unticking infinite returns to the previous depth** (developer), saved
  in `settings.json` so it survives closing the app; the default when none
  is known. Restore defaults forgets it. Not chosen: always the default
  (loses the user's depth), the maximum, the depth reached (different on
  each position), no checkbox with ∞ after 40 (too many taps).
- **Hash: 256 MB at most on Android** (1024 on the desktop): more could
  make Android kill the app. Threads: up to all cores, as on the desktop;
  **1 by default on the phone** (developer, 2026-12-19; it was 2).
- Saved at every tap in `settings.json` (private files folder, the
  desktop's format). The engine restarts 600 ms after the last tap, and
  only when the options really changed.

## Steps

1. Manifest: `screenOrientation="portrait"`. (Android ignores it on
   tablets, which still rotate; they wait for the landscape step.)
2. `SettingsStore` to `jvmAndAndroidMain`, folder passed in, file calls
   that Android 12 has (as SessionStore).
3. `maxHashMb` per platform; `EngineOptions.normalized` respects it.
4. The engine panel from the desktop's `SettingsScreen` to the shared
   `ui/EngineSettings.kt`; new `ui/PortraitSettings.kt`.
5. `MainActivity`: loads and saves the settings, restarts the engine,
   handles Back. `App` keeps the board's tab while Settings is open.

## Checks (developer)

- [ ] `./gradlew :shared:jvmTest`
- [ ] `./gradlew :desktopApp:compileKotlin` (compiles only, opens nothing)
- [ ] The phone stays upright when turned.
- [ ] ☰ > Settings > Engine; the arrow and the Back gesture go back one
  step at a time, to the tab left open.
- [ ] Lines 5: the Engine tab shows five lines. Depth 20: the chip stops at
  20. Hash stops at 256 MB.
- [ ] Depth 30, tick ∞, force stop, reopen, untick: 30 again.
- [ ] Force stop, reopen: the options are kept. Restore defaults: 3 lines,
  depth 24, 1 thread, 64 MB.
