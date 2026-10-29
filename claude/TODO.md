# TODO

Direction (developer, 2026-10-29): Mentes is a Lichess correspondence
client with analysis of finished games, Android and Windows together. See
lichess-client-design-v1.md. AI is dropped.

## Now

- Move the superseded docs to `claude/archived/` (each carries a
  "superseded" note): mentes-design-summary.md, chip-wishlist-v4.md,
  chip-workbench-ui-architecture-v3.md, acp-hello-spike-v1.md,
  bip-artifact-library-v1.md.
- Implement android-setup-v1.md (module restructure, hello screen on
  desktop and the Android emulator); it now also removes `acpSpike/`.
- Then: implementation plan for lichess-client-design-v1.md.

## Windows build

- Windows build confirmed (2026-10-10): `./gradlew :composeApp:jvmTest`
  passes in Git Bash. Still set `git config --global core.longpaths true`;
  keep the clone near the drive root.

## Build

- Gradle 10 deprecations (checked 2026-10-05): none in our scripts. Both
  come from the `org.jetbrains.compose.hot-reload` plugin, applied by
  Compose Multiplatform 1.12.1 (`Configuration.setVisible(boolean)`,
  `HotReloadUsageType` as attribute value type). Recheck on each Compose
  upgrade; nothing to do on our side.
