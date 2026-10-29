# TODO

Direction (developer, 2026-10-29): Mentes is a Lichess correspondence
client with analysis of finished games, Android and Windows together. See
lichess-client-design-v1.md. AI is dropped.

## Now

- lichess-client-plan-v1.md drafted. M1 design: m1-token-and-games-v1.md
  (awaiting approval). Decisions 2 and 3 (chess rules, piece images) are
  settled in M2's note.

## Later

- Promotion picker: check it in the first real game that reaches a
  promotion.
- Game screen: narrow widths and window resizing need a better design
  (developer, 2026-10-29). Tested for now at a fixed wide window only.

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
