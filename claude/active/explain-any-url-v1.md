# Explain with any URL, never a key: design and plan, v1

Status (2026-12-19): design and plan approved by the developer; **code
written, not yet compiled, tested or checked on the phone** (see Checks).
Feature 1 of explain-desiderata-v2.md. Phone and
desktop share the code; the new screen is the phone's, portrait only.

## Protocol: OpenAI-compatible, nothing else

Any server that speaks the OpenAI-compatible protocol works (developer). The
developer will use Ollama, through its general endpoint, so no code depends
on Ollama: only `POST <base>/chat/completions` (streamed) and
`GET <base>/models` (Test), with the base URL usually ending in `/v1`.
Ollama's own `/api/...` is never called. Ollama appears only in help texts,
as an example. Already so in `ChatCompletions`.

A server without `/models` may still answer questions: a 404 on Test says
that the list of models was not found, not that Explain cannot work.

## What was checked

- **`http://` on Android:** blocked by default; it can be allowed for every
  address in the network security configuration. No documented way to allow
  address ranges only. The user types the address, so: allowed for all.
- **Home network:** an app targeting Android 17 needs the runtime permission
  `ACCESS_LOCAL_NETWORK` ("Nearby devices" group). Without it a connection
  typically times out. Not needed for internet addresses. Google's page does
  not list the address ranges, nor say what happens with a VPN.
- **Ollama** listens only on its own machine by default:
  `OLLAMA_HOST=0.0.0.0:11434`, restart, perhaps a firewall rule. It asks for
  no password: for trusted networks only.
- **HTTP client:** Explain uses Ktor, whose only engine here is the
  desktop's (`java.net.http`, missing on Android).

## Decisions

1. **OkHttp through Ktor** on Android (Apache-2.0), so that the code stays
   shared and Stop is expected to act at once. Not chosen: Ktor's Android
   engine (Stop may lag while the model is silent).
2. **Addresses:** any `http://` or `https://`. Refused: a user or password
   before the host, and anything after `?` or `#`. A key hidden in the path
   cannot be recognized. No `Authorization` header, ever.
3. **Note, not blocking:** on `http://` to an address that is neither this
   machine nor a home one, "The question travels unencrypted."
4. **Permission** asked on Test and on Explain, only for home addresses:
   private and link-local IPs (IPv4 and IPv6), 100.64.0.0/10 (used by some
   VPNs; asking is harmless), names ending in `.local`, `.lan`, `.home` or
   `.home.arpa`, names without dots. If refused: "Aio64 may not reach
   devices on your network: allow Nearby devices in Android's settings."
5. **No player names in the question,** on both platforms: today the first
   line has the board's name, which for a played or pasted game is the two
   players. The answer's title on the screen keeps it.
6. **A running answer survives opening Settings:** today it would stop,
   because it belongs to the screen that Settings replaces.

## Steps

1. **Dependency.** `libs.versions.toml`: `ktor-client-okhttp`.
   `shared/build.gradle.kts`: in `androidMain`.
2. **Addresses.** New `explain/EndpointUrl.kt` (commonMain, no platform
   code): `refusal(url)`, `isHome(url)`, `isThisMachine(url)`,
   `note(url)`. `ChatCompletions` uses `refusal` on every request, as now;
   its own version and the "this PC" texts go. The 401/403 message becomes
   "The server asks for a key: Aio64 never uses one."
3. **Question.** `Explain.message` loses the label;
   `AnalysisState.explain` builds the title from the label separately.
4. **Running answer.** `AnalysisState` gets its own scope for Explain,
   instead of the screen's; `explain()` takes no scope. A hook the app may
   set (`beforeExplain: suspend () -> String?`, null when allowed) lets
   Android ask its permission before anything is sent.
5. **Shared settings panel.** New `ui/ExplainSettings.kt`, moved from the
   desktop's `SettingsScreen`: URL, model, Test, the refusal or the note.
   Both platforms use it. Help text: "Any OpenAI-compatible server that
   needs no key, such as Ollama or LM Studio." On the phone also:
   "localhost is the phone itself", and that a server on a PC must accept
   other devices (for Ollama, the setting above, trusted networks only).
6. **Phone.** `SettingsSection.Explain` in `PortraitSettings`, after
   Engine; its value in the list is the model, or "Not set".
   `MainActivity`: sets the explainer at startup and on every change, saves
   the two fields, asks the permission.
7. **Manifest.** `ACCESS_LOCAL_NETWORK`, and
   `res/xml/network_security_config.xml` allowing `http://`, each with the
   reason in a comment.
8. **Desktop.** `Main.kt` follows the new signatures; nothing else.
9. **Texts.** README ("Explain" and "No API keys"), and the KDoc that says
   "this machine only".
10. **Tests.** `LocalOnlyTest` becomes `EndpointUrlTest`: accepted, refused
    (user and password, `?key=`, no scheme), home or not, edges of the
    private ranges, the note. `ExplainTest`: the question without label.
    Requests against a small local server: the two paths, no
    `Authorization` header, a streamed answer, 401, 404 on `/models`.

## Notes from the implementation

- The permission is asked only from Android 17 (API 37); on older versions
  it is assumed not to exist (Google's page does not say).
- The network calls moved off the UI thread, where Android forbids them.
- A connection that times out now has its own message (address, or the
  server does not accept other devices), instead of "60 seconds".
- One HTTP client for the whole app, not one per change in Settings.
- The APK leaves out a useless OSGi file that several libraries may ship at
  the same path, as a precaution against a packaging error.

## Checks (developer)

- [ ] `./gradlew :shared:jvmTest`
- [ ] `./gradlew :desktopApp:compileKotlin`
- [ ] `./gradlew :androidApp:installDebug`
- [ ] Settings > Explain: the URL of Ollama on the PC, ending in `/v1`, and
  a model. Test: Android asks for Nearby devices, then "Connected".
- [ ] Permission refused: the message says so, with no long wait.
- [ ] A wrong model name: Test says it is not in the list.
- [ ] `https://api.openai.com/v1`: accepted; Test says that the server asks
  for a key. `?key=abc` at the end: refused at once.
- [ ] Explain on an analysis: the answer streams below the board. Stop
  works at once, also while the model is thinking.
- [ ] While it streams: open Settings and come back, the answer is still
  arriving.
- [ ] A finished game: the title has the players.
- [ ] Force stop, reopen: URL and model are kept.
- [ ] An ongoing game: Explain stays off.

For the desktop, after the Android work: Settings > Explain with the same
URL, and an answer.
