# TODO

Direction (developer, 2026-10-29): Mentes is a Lichess correspondence
client with analysis of finished games, Android and Windows together, one
codebase. AI is dropped. Read these, in order, to resume:

1. lichess-client-design-v1.md: what Mentes is (features, fair-play lock,
   no position input of any kind).
2. lichess-client-plan-v1.md: milestones M1 to M7 and the working rules
   (verify on Windows first, Android tested later; two layouts per screen
   by width).
3. The current milestone's note (below).

## Status (2026-10-29)

- Done on Windows, committed: module split (shared, desktopApp,
  androidApp; runs on a physical phone too), M1 (token, ongoing games
  list), M2 (own chess rules with perft tests, cburnett board, game screen
  with local move input; Confirm still disabled).
- **Next: M3 (playing).** Design note m3-playing-v1.md is written and
  awaits the developer's review; implement only after approval.

## Later

- Promotion picker: check it on the free analysis board (M6).
- Game screen: narrow widths and window resizing need a better design
  (developer, 2026-10-29). Tested for now at a fixed wide window only.
- Android: tested on the phone only once the whole flow works on Windows;
  `./gradlew :androidApp:assembleDebug` must keep passing meanwhile.

## Windows build

- Windows build confirmed (2026-10-29, new module layout): `./gradlew
  :shared:jvmTest` passes in Git Bash. Still set `git config --global core.longpaths true`;
  keep the clone near the drive root.

## Build

- Gradle 10 deprecations (checked 2026-10-05): none in our scripts. Both
  come from the `org.jetbrains.compose.hot-reload` plugin, applied by
  Compose Multiplatform 1.12.1 (`Configuration.setVisible(boolean)`,
  `HotReloadUsageType` as attribute value type). Recheck on each Compose
  upgrade; nothing to do on our side.
