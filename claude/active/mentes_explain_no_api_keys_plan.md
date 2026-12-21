# Plan: Explain without API keys

Superseded (2026-12-19), see explain-desiderata-v2.md, except for Sign in with ChatGPT.

Mentes was renamed Aio64 (2026-11-24); the filename keeps the old name.

Status: draft (2026-11-14), for review. Branch `barnaba`. Implements
mentes_zero_api_key_authentication_llm_integration_spec.md (the spec); read it first. Nothing is
implemented before the developer approves this plan; then step by step, each step tested and
committed before the next.

## Goal

Explain keeps working exactly as today for the user (same prompt, streaming, Markdown, thinking
block), but its endpoint becomes one of two providers, and no API key exists anywhere:

* **This machine:** an OpenAI-compatible server on `127.0.0.1` or `localhost` (Ollama, llama.cpp,
  LM Studio, vLLM), no key.
* **ChatGPT:** Sign in with ChatGPT (plan usage), Responses API, `store: false`.

## Starting point (what exists)

* `Explainer` interface and `ChatCompletions` client in `commonMain` (Ktor), streaming SSE,
  reasoning in a separate field or a `<think>` block. Explain.kt builds the prompt.
* `Settings` holds `explainBaseUrl` and `explainModel`; the API key is in Windows Credential
  Manager under `Aio64/ExplainKey` (`CredentialStore`, JNA, `jvmMain`).
* SettingsScreen.kt: base URL, model, API key fields, Test button, applied shortly after typing.
* Main.kt builds the `ChatCompletions` from settings and the stored key.

## Decisions proposed (confirm or change during review)

Review progress (2026-11-14): the developer reviews these one question at a time.

* Decision 1: **confirmed** (port only).
* Decision 2: **changed:** no startup deletion code. The developer deletes the old
  `Aio64/ExplainKey` credential manually; the old `explainBaseUrl` is simply ignored.
* Decision 3: **changed:** store all tokens in Credential Manager, splitting any token larger
  than one entry (2560 bytes) across several entries. On rotation, write the new refresh token
  first so a crash midway never loses it.
* Decisions 4 to 9: **pending.** Resume by asking decision 4 (ID token: claims only vs full
  signature check), then 5 to 9, one question at a time.

The text below is the original proposal; update it once all answers are in.

1. **Settings shape.** Replace `explainBaseUrl` with:
   `explainProvider: ExplainProvider` (`None`, `ThisMachine`, `ChatGpt`), `localPort: Int`
   (default 11434), `localModel`, `chatGptModel`, `chatGptHostId`, `chatGptClientId`. The last two
   are identifiers, not secrets, so they live in the settings file. The local URL is built, never
   typed: `http://127.0.0.1:<port>/v1`. Only the port is user-editable, which makes "this machine
   only" true by construction; the resolved-address check stays as a second guard.
2. **No migration.** Like the databases, only the current settings format is known: an old
   `explainBaseUrl` is ignored (unknown keys already tolerated, or the developer re-enters).
   The old `Aio64/ExplainKey` credential is deleted once at startup, with the rationale in a
   comment.
3. **What is stored where.** Credential Manager blobs are limited to 2560 bytes, too small for an
   access token, ID token and refresh token together. So only the **refresh token** is stored
   (Credential Manager, `Aio64/ChatGptRefresh`). The access token lives in memory; at startup
   (or first Explain) Aio64 refreshes to get one. The ID token is used once at sign-in and
   discarded; the account's e-mail and the granted scopes go in memory, refreshed with each
   token refresh.
4. **ID token checks.** Check `iss`, `aud`, `exp`, `nonce`. Skip the JWKS signature check: the
   token comes straight from the token endpoint over TLS, which OpenID Connect Core (3.1.3.7)
   accepts in place of a signature check, and it avoids a JWT/crypto library. The spec says to
   verify the signature; this is a deliberate, documented deviation, to be confirmed.
5. **Host ID format:** `urn:uuid:<UUIDv4>` (supported by OpenAI; the recommended JWK thumbprint
   needs a key pair Aio64 has no other use for).
6. **Callback port:** fixed 1455 first; if busy, any free port (allowed on later sign-ins only,
   so on first registration a busy 1455 is an error asking to free it).
7. **Loopback listener:** the JDK's `com.sun.net.httpserver` (module `jdk.httpserver`) in
   `jvmMain`; no new dependency. Packaging (step 10, deferred) must then include that module.
8. **Model choice:** a dropdown filled from the provider's model list (`/v1/models`; for ChatGPT,
   `models[]` with `visibility == "list"`), with the saved choice kept if still listed.
9. **Reasoning on ChatGPT:** show reasoning summary events (`response.reasoning_summary_text.delta`)
   in the existing thinking block if the gateway sends them; otherwise none. Not requested
   explicitly unless the docs allow it (to be checked in step 3).

## Steps

### Step 1: Remove the API key

* `ChatCompletions`: drop `apiKey` and both `Authorization` headers; inline the rationale (an app
  given to the world must not be able to financially ruin its users; free keys can move to paid
  billing). Its 401/403 message becomes "The server asked for a key; Aio64 never sends one.
  Configure the local server not to require one."
* Remove `SecretStore` usage for Explain, the key field and `hasKey` in SettingsScreen, and the
  key plumbing in Main.kt. Delete `Aio64/ExplainKey` once at startup.
* `CredentialStore` stays (it gets a new target in step 4).
* Tests: ExplainTest and SettingsTest updated; a test that no request carries `Authorization`.

### Step 2: "This machine" provider

* Settings fields from decision 1 (provider, port, local model).
* `LocalEndpoint` (commonMain): builds `http://127.0.0.1:<port>/v1`; before every request,
  resolves the host and refuses unless the address is loopback (`127.0.0.0/8`, `::1`). Address
  resolution is behind an `expect`/`actual` (desktop: `InetAddress`).
* SettingsScreen, Explain tab: provider choice ("None", "This machine", "ChatGPT"); for
  This machine: port, model dropdown, Test. Text names Ollama as the default.
* Tests: URL building, port validation, loopback check (127.0.0.1, 127.5.5.5, ::1 accepted;
  192.168.x.x, 10.x refused).
* Manual: Explain with local Ollama, as today.

### Step 3: Responses API client (ChatGPT inference, no sign-in yet)

* `ChatGptResponses : Explainer` (commonMain), given an access-token supplier:
  * `POST https://api.openai.com/v1/responses` with `model`, `instructions` (the system prompt),
    `input` (array with one user message), `store: false`, `stream: true`; nothing else.
  * SSE parser for `response.output_text.delta`, reasoning summary deltas (decision 9),
    `response.completed`, `response.failed`, `response.incomplete`, `error`; an interrupted
    stream is a failure. Maps `incomplete` with a max-tokens reason to the existing "Truncated"
    status.
  * Error mapping per spec section 7 into `ExplainException` messages (usage limit with the
    ChatGPT Settings > Usage hint, not eligible, unavailable with bounded retry, unsupported
    capability, `{"detail": ...}` bodies). A 401 asks the token source to refresh once and
    retries once.
  * `models()`: `GET /v1/models`, filtered by `visibility == "list"`.
* Tests on canned SSE streams and error bodies (no network).

### Step 4: Sign in with ChatGPT

* commonMain `ChatGptAuth`:
  * discovery from `/.well-known/openid-configuration` (revocation endpoint);
  * PKCE (verifier, S256 challenge), `state`, `nonce`; random bytes and SHA-256 behind
    `expect`/`actual` (desktop: `SecureRandom`, `MessageDigest`);
  * authorization URL (spec 4.2, `agent_name_hint` only on first registration);
  * callback handling: check `state`, take `code` and the issued `client_id`, save the latter;
  * code exchange, refresh, revoke (form-encoded, `resource` on exchange and refresh);
  * ID token claims check (decision 4); scope check for `chatgpt.tokens.use.direct`;
  * a `Mutex` so refreshes never run concurrently; rotated refresh token saved before use;
  * terminal refresh errors clear the token and set state to signed out.
* Platform seams (`expect`/`actual` or injected interfaces), desktop only: open browser
  (`java.awt.Desktop`), loopback listener (decision 7, answers the browser with a short
  "You can close this tab" page), refresh-token store (`CredentialStore("Aio64/ChatGptRefresh")`).
* State exposed to the UI: signed out / signing in / signed in (e-mail, plan usage granted or
  not) / error.
* Tests: PKCE vector, URL parameters, callback validation (bad state, missing client_id),
  token-response parsing, scope check, claims check, refresh rotation and serialization, error
  classification, all with a fake HTTP engine (Ktor MockEngine) and fake seams.

### Step 5: ChatGPT in Settings and Explain

* SettingsScreen, Explain tab, ChatGPT: a "Continue with ChatGPT" button (OpenAI's wording;
  check their UI/UX guidelines and terms first), status line (signed in as, plan usage granted
  or not, with the reason), model dropdown, Sign out (revokes, then deletes the stored token).
  When plan usage is not granted, say why and suggest This machine.
* Main.kt builds the `Explainer` from the provider: `ChatCompletions` with `LocalEndpoint`, or
  `ChatGptResponses` with `ChatGptAuth` as its token source.
* Explain pane: "Asking <model>..." unchanged; new statuses for usage limit and not signed in.

### Step 6: End-to-end check with a Plus account

* The developer subscribes to Plus only now. Sign in, Explain a few positions, sign out, sign
  in again (reuses the issued client ID), restart the app (refresh at startup), disconnect Aio64
  in ChatGPT Settings > Security and confirm Aio64 notices on next use, set a low per-app cap to
  see the usage-limit message.
* Record results in the TODO; move spec and plan to `done/` once verified.

## Out of scope

* Android (spec section 9): only the seams are kept clean; no Android code.
* Packaging (v1 plan step 10, deferred): note `jdk.httpserver` when it resumes.
* Prompt changes to Explain.

## Open questions for the review

* Decisions 1 to 9 above, especially 3 (refresh token only), 4 (no signature check) and 1
  (port only, no typed URL).
