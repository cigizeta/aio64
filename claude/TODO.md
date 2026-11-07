# TODO

Direction (developer, 2026-11-07): Mentes is a chess database
application (in the spirit of ChessBase) with engine analysis and AI
explanations through any API key. Lichess and Chess.com are import
sources, by username only. Windows first; the phone later. To resume,
read in order: this file, roadmap-v1.md (direction and steps),
analysis-screen-v1.md (the agreed v1 design), v1-plan.md (the v1 plan,
awaiting review).

## Status (2026-11-07)

- Done on Windows, committed, and carried over: module split (shared,
  desktopApp, androidApp), chess rules with perft tests, cburnett board,
  game screen with local move input.
- Superseded: the Lichess correspondence client (token, ongoing games,
  playing, seeks).
- **v1 is analysis only, no database** (roadmap-v1.md, "v1"): board from
  the initial position, live engine, moves with variations, an Explain
  button (no chat). No FEN input and no tabs for now. Design in
  analysis-screen-v1.md.
- **Next: review v1-plan.md** (draft, 2026-11-07); implement only after
  approval, step by step.
- Before designing the database: try En Croissant hands-on.

## Housekeeping

- Move to `claude/done/`: m1-token-and-games-v1.md,
  m2-chess-core-and-board-v1.md (their code is done; M1 is superseded,
  so it could go to `archived/` instead).
- Removing the Lichess token code and the M1 Games screen is step 0 of
  v1-plan.md.

## Later

- Promotion picker: check it on the analysis board.
- Android (step 2): `androidApp` is dormant meanwhile, not built or
  tested. The emulator machine's setup (android-setup-v1.md section 5,
  steps 1-4) and `bin/emulate.sh && ./gradlew :androidApp:installDebug`
  there wait until then.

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
