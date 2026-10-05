# TODO

Build order (developer, 2026-10-05): database, then Stockfish, then
Lichess, then AI last. The ACP spike only proved AI is feasible; it does
not move AI earlier.

## Now: Windows move and Android

- First session on Windows: in Git Bash, run `./gradlew :composeApp:jvmTest`
  to confirm the build. Set `git config --global core.longpaths true`; keep
  the clone near the drive root.
- Settle the five open decisions in mentes-design-summary.md section 11
  (Android from the start), then plan the module restructure.

## AI (last)

- On Windows, the ACP spike needs re-verifying: `npx` is `npx.cmd` there
  (fix `ProcessBuilder` in the spike), Node via Volta for Windows, a fresh
  `claude auth login`.

- Confirm on the claude.ai usage page that the ACP hello counted against
  the Pro subscription (acp-hello-spike-v1.md), then move that doc to
  `done/`.
- Spike: what a client can control through claude-agent-acp -- system
  prompt, skills, MCP servers, model choice (SDK `setModel`, session config
  options). Goal: the leanest possible request, per the economy principle in
  acp-hello-spike-v1.md.

## Build

- Gradle 10 deprecations (checked 2026-10-05): none in our scripts. Both
  come from the `org.jetbrains.compose.hot-reload` plugin, applied by
  Compose Multiplatform 1.12.1 (`Configuration.setVisible(boolean)`,
  `HotReloadUsageType` as attribute value type). Recheck on each Compose
  upgrade; nothing to do on our side.
