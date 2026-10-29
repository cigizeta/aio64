# TODO

Direction (developer, 2026-10-29): Mentes is a Lichess correspondence
client with analysis of finished games, Android and Windows together. See
lichess-client-design-v1.md. AI is dropped.

## Now

- android-setup-v1.md implemented and building (2026-10-29). Run it on
  the emulator, then on a physical phone; then move the doc to `done/`.
- Then: implementation plan for lichess-client-design-v1.md.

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
