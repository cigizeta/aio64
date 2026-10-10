# TODO

Build order (developer, 2026-10-05): database, then Stockfish, then
Lichess, then AI last. The ACP spike only proved AI is feasible; it does
not move AI earlier.

## Now: Windows move and Android

- Windows build confirmed (2026-10-10): `./gradlew :composeApp:jvmTest`
  passes in Git Bash, launcher started by Temurin 21 from winget. Still
  set `git config --global core.longpaths true`; keep the clone near the
  drive root.
- Settle the five open decisions in mentes-design-summary.md section 11
  (Android from the start), then plan the module restructure.

## AI (last)

- No longer a blocker (2026-10-10): besides the ACP route on claude.ai
  Pro, OpenAI's "Sign in with ChatGPT" (expanded at DevDay, 2026-09-29)
  lets Plus/Pro users spend their plan allowance in third-party apps via
  OAuth 2.0 + PKCE, no API key. Open-source apps get self-serve access;
  commercial apps only a limited trial via interest form. Each app gets a
  weekly cap of 10-100% of the user's allowance. Docs:
  developers.openai.com/siwc. Build order unchanged; when AI comes up,
  consider a "Sign in with ChatGPT" hello spike alongside ACP.
- Android is never blocked by AI (developer, 2026-10-10). SIWC documents
  only an HTTP loopback redirect on 127.0.0.1 (no mobile, custom scheme or
  app links), so on Android it needs an emulator spike. AI goes behind a
  provider interface in shared code; desktop implementations come first.
  Fallback on Android: call an LLM endpoint with a key, served by a model
  running on one of the developer's PCs.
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
