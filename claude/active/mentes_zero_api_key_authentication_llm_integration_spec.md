# Aio64: Zero-API-Key LLM Integration via Sign in with ChatGPT

Superseded in part (2026-12-19), see explain-desiderata-v2.md: any keyless URL is allowed, on
Android too, and Sign in with ChatGPT comes last. "Never an API key" stays.

Mentes was renamed Aio64 (2026-11-24); the filename keeps the old name.

Status: spec, verified against OpenAI's developer docs for Sign in with ChatGPT (open-source
plan usage, preview, announced at DevDay 2026). Aio64-specific design decisions (UI, credential
storage, Explain integration) are still open; the implementation plan comes after them.

## 1. Rationale and core constraint

**Aio64 never requires, prompts for, stores, or accepts a metered developer API key (`sk-...`).**

An app given to the world must not be able, even in principle, to financially ruin the people who
use it. A metered API key exposes the user to uncapped pay-as-you-go charges; a subscription does
not. Therefore:

1. **No API keys at all, free or metered.** Free-tier keys (Google AI Studio, OpenRouter, ...)
   are excluded too, since such keys can move to paid billing. Existing API-key handling (the
   Settings key field, the `Authorization` header in `ChatCompletions`, the stored key in
   Credential Manager) is removed, with this rationale inlined in the code where it is removed.
2. **Cloud provider: ChatGPT plan usage.** The user signs in with their existing ChatGPT
   subscription (OAuth 2.0 + PKCE). Usage is bounded by the plan's limits and by a per-app weekly
   cap the user sets in ChatGPT settings (10% to 100% of the allowance). When the limit is hit,
   requests stop; nothing is billed.
3. **Local provider (desktop only): a model on this machine.** For offline, zero-cloud operation
   on desktop. This is a first-class option there, not only a fallback, since plan usage is a
   preview. Rules:
   * **OpenAI-compatible protocol** (`/v1/chat/completions`, `/v1/models`), so Ollama,
     llama.cpp, LM Studio and vLLM all work. The protocol is not a billing barrier and is not
     treated as one.
   * **No credentials, ever:** no key field, and no `Authorization` header at all (not even an
     empty `Bearer`). The user configures their local server not to require a key, which is the
     default for all of the above. This is the real guarantee: a paid API rejects keyless
     requests.
   * **This machine only:** the host is `127.0.0.1` or `localhost`, nothing else, and the
     address it resolves to must be loopback (`127.0.0.0/8` or `::1`). Check the resolved
     address on every connection, not only when saving. No home-network or other addresses.
     Default: `http://127.0.0.1:11434/v1` (Ollama); the port is configurable.
   * **Stated limit:** a determined user can run a proxy on localhost that forwards to a paid
     API with their own key. No app can detect that. Aio64 offers no route to metered billing;
     building one is a deliberate act outside Aio64.

## 2. Eligibility

* **Plans:** OpenAI's developer docs name eligible **ChatGPT Plus and Pro** users. Do not promise
  Go or Free. On Plus, a 5-hour usage window is shared with ChatGPT and Codex; it does not apply
  to Pro. Plan usage draws on the plan's existing allowance, not a separate pool.
* **Apps:** at launch, plan usage is self-serve for open-source projects, personal projects that
  run locally, and selected private apps. Paid or hosted apps need OpenAI's interest form. No
  partner approval and no client secret are needed for Aio64.
* **Rule:** a successful login does not imply inference access. Aio64 enables cloud inference
  only if the granted `scope` contains `chatgpt.tokens.use.direct`.

## 3. Endpoints and constants

* Issuer and discovery: `https://auth.openai.com/.well-known/openid-configuration`. Read
  `revocation_endpoint` and `jwks_uri` from it; do not hardcode them.
* Authorization: `https://auth.openai.com/api/accounts/authorize` (system browser).
* Token: `https://auth.openai.com/api/accounts/oauth/token` (form-encoded POST).
* Resource: `https://api.openai.com/v1`.
* Callback: `http://127.0.0.1:<PORT>/auth/callback`. Must be `127.0.0.1`, not `localhost`; the
  path is fixed; e.g. port `1455`. Only the port may vary, and only on later sign-ins.
* Registration placeholder client ID: `dynamic_agent_client`.
* Scopes: `openid profile email offline_access resource.invoke chatgpt.tokens.use.direct`.
  Identity: `openid profile email`. Plan usage: `offline_access resource.invoke
  chatgpt.tokens.use.direct`.

## 4. Sign-in flow (OAuth 2.0 + PKCE)

### 4.1 Host ID (`ext_agent_host_id`)

One stable, opaque identifier per installation, reused across restarts, refreshes and sign-ins.
Accepted formats: `urn:ietf:params:oauth:jwk-thumbprint:...` (recommended), `urn:uuid:<UUIDv4>`
(supported), `did:key:...`. Never an e-mail or user ID. It is not a credential.

### 4.2 Authorization request

1. Start the loopback listener on `127.0.0.1` **before** opening the browser.
2. Generate fresh `state`, `nonce`, and PKCE `code_verifier` for every attempt;
   `code_challenge = BASE64URL(SHA256(code_verifier))`, method `S256` (the only one supported).
3. Query parameters (all URL-encoded):
   * `client_id`: the saved issued ID, or `dynamic_agent_client` on first registration.
   * `agent_name_hint=Aio64`: only on first registration.
   * `ext_agent_host_id`, `response_type=code`, `redirect_uri`, `scope`,
     `resource=https://api.openai.com/v1`, `state`, `nonce`, `code_challenge`,
     `code_challenge_method=S256`.
   * Optional `prompt=consent` to request consent again.
4. Open the URL in the system browser; show it in the UI as a fallback.

### 4.3 Callback

1. Verify `state`; extract `code`.
2. Save the **issued** `client_id` (format `oaiapp_...`) returned on the callback. Never save or
   exchange with `dynamic_agent_client`.
3. Shut the listener down.

### 4.4 Code exchange

Form-encoded POST to the token endpoint with `grant_type=authorization_code`, the issued
`client_id`, `code`, `code_verifier`, the identical `redirect_uri`, and
`resource=https://api.openai.com/v1`. No client secret.

Response: `access_token` (`expires_in: 3600`), `refresh_token` (30 days), `id_token`,
`token_type`, `scope`, `earliest_refresh_at`.

### 4.5 Verification

1. Verify the `id_token` signature against the JWKS from discovery; check `iss`, `aud` (issued
   client ID), `exp`, `nonce`.
2. Check `scope` for `chatgpt.tokens.use.direct`. If missing (user unchecked plan usage, or plan
   not eligible): keep the identity, mark plan usage as not granted, tell the user plainly, and
   point to the local provider. Send no inference requests.
3. Store credentials in OS-protected storage (decision open). Never in the repository.

## 5. Token lifecycle

* **Refresh:** form-encoded POST with `grant_type=refresh_token`, issued `client_id`,
  `refresh_token`, `resource=https://api.openai.com/v1`; omit `scope`. Refresh near expiry
  (not before `earliest_refresh_at`) or on a 401.
* **Rotation:** every refresh returns a new refresh token with a fresh 30-day life. Replace
  access token, expiry, scopes and refresh token together, atomically. Serialize refreshes so two
  callers never race (a reused refresh token fails with `refresh_token_reused`).
* Re-check `chatgpt.tokens.use.direct` after each refresh.
* **Sign out:** POST to `revocation_endpoint` with `token`, `token_type_hint=refresh_token`, issued
  `client_id`. An empty 200 is success, even for an already-invalid token. Then delete local
  tokens; keep host ID and issued client ID.
* Signing out of Aio64 does not disconnect it from ChatGPT; the user does that in ChatGPT
  Settings > Security. OpenAI does not notify the app; Aio64 learns it from a failed refresh or
  request.

## 6. Inference rules

* **Endpoints:** `GET https://api.openai.com/v1/models` (response has a `models` array; show only
  `visibility == "list"`; never hardcode a model) and `POST https://api.openai.com/v1/responses`.
  Nothing else: no Chat Completions, no ChatGPT `backend-api` routes.
* **Required on every request:** `store: false` and `stream: true`.
* **Input:** `input` must be an array. Put system guidance in `instructions` (or developer
  messages); explicit `role: "system"` items are rejected.
* **Rejected fields:** `background`, `conversation`, `max_output_tokens`, `max_tool_calls`,
  `metadata`, `moderation`, `multi_agent`, `previous_response_id`, `prompt`,
  `prompt_cache_retention`, `safety_identifier`, `temperature`, `top_logprobs`, `top_p`,
  `truncation`, `user`.
* **Tools:** function and custom tools are supported. Not supported: image generation, file
  search, Code Interpreter, computer use, hosted MCP/connectors.
* **Inputs:** text, images, files. No audio or video.
* **Completion:** success only on `response.completed`. Handle `response.failed` and
  `response.incomplete`; an interrupted stream is a failure.

## 7. Errors and recovery

| Status | Code | Behavior |
| :--- | :--- | :--- |
| 429 | `subscription_sharing_usage_limit_exceeded` | Pause plan requests; link to ChatGPT Settings > Usage. Do not guess a reset time. May arrive mid-stream as `response.failed`. Never offer an API key. |
| 403 | `subscription_sharing_user_not_eligible` | Explain the restriction; do not retry or loop through OAuth; suggest the local provider. |
| 503 | `subscription_sharing_usage_unavailable`, `subscription_sharing_user_unavailable` | Retry with bounded backoff. |
| 400 | `subscription_sharing_unsupported_capability` | Check `error.param`, remove the offending field or tool; never resend the same body. |
| 403 | `subscription_sharing_route_not_supported` | Bug: wrong method or endpoint. |
| 401 | `subscription_sharing_invalid_user` | Sign in again only after confirmed revocation or a terminal refresh error. |
| 403 | `chatpass_v2_scope_not_authorized`, `chatpass_v2_invalid_authorization_context` | Treat as missing grant; re-check scope, sign in again. |
| 401 | expired access token | Refresh once, retry once. |

Pre-stream failures may carry `{"detail": "..."}` instead of an `error` object.

Refresh errors `invalid_grant`, `invalid_refresh_token`, `token_expired`, `refresh_token_expired`,
`refresh_token_invalidated`, `refresh_token_reused`: clear tokens, mark signed out, prompt to sign
in again with the saved client ID. `invalid_client`: configuration bug.

## 8. Branding and terms

* The sign-in button reads **"Continue with ChatGPT"** and follows OpenAI's UI/UX guidelines.
* Review OpenAI's terms, policies and the DevKit license before distribution (not yet read).

## 9. Platform scope: Windows now, Android-ready

Aio64 ships for Windows only in this work, but the code must generalize to Android as a future
step without a rewrite:

* **Common code:** all provider, OAuth (URL building, PKCE, token exchange, refresh, revoke),
  Responses API streaming and error-handling logic lives in `commonMain`, using multiplatform
  libraries (Ktor client, kotlinx.serialization). No `java.net.http`, no `ProcessBuilder`, no
  other JVM-only APIs there.
* **Platform seams:** these sit behind `expect`/`actual` (or injected interfaces), implemented
  for desktop only for now:
  * credential storage (Windows Credential Manager on desktop; Android Keystore later);
  * opening the system browser (default browser on desktop; Custom Tab later);
  * the loopback callback listener on `127.0.0.1`.
* **Android sign-in is unverified.** OpenAI documents only the `127.0.0.1` loopback callback with
  the system browser and is silent on mobile (no custom schemes or app links). A loopback listener
  plus a Custom Tab probably works technically, but is not documented as supported. When Android
  becomes a goal, its first step is a minimal on-device sign-in test against a Plus account,
  before building more of the Android app.
* **Android supports the subscription provider only.** Running a local model is a niche, desktop
  pursuit; on a phone it would mean a server elsewhere on the home network, a cleartext-HTTP
  exception and address checks. None of that ships on Android: no local provider, no cleartext
  exception. The `Provider` abstraction stays common; the local provider is desktop-only.

## 10. Open design questions (for the implementation plan)

1. First consumer: the free Explain endpoints. Input (position, move, game, engine lines) and
   output shape.
2. Provider rollout: ChatGPT plan and local together, or ChatGPT first.
3. UI: a settings panel with "Continue with ChatGPT", account and scope status, Sign out, and the
   local endpoint URL.
4. Credential storage: OS credential store (Windows Credential Manager, macOS Keychain, Secret
   Service) via a JVM library, or an encrypted file in the app data directory.
5. Kotlin shape: a `sealed interface Provider` with `ChatGptPlan` and `LocalMachine`
   (desktop-only).
6. Removal of any existing API-key handling, with the rationale inlined in the code.
