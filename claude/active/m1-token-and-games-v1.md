# M1 -- Token and ongoing games -- v1

Status: implemented (2026-10-29); tests, desktop run and Android install
pass. Windows verified (2026-10-29). Phone checks deferred (see
lichess-client-plan-v1.md).

First milestone of lichess-client-plan-v1.md: paste a Lichess token, see
your ongoing correspondence games, your-turn first. Read-only: nothing is
sent to Lichess except reads and the token test.

## Decisions settled (checked 2026-10-29)

1. **HTTP: Ktor 3.6.0** (latest release on Maven Central), with
   `ktor-client-content-negotiation` and `ktor-serialization-kotlinx-json`.
   Engines: `ktor-client-okhttp` on Android, `ktor-client-java` on desktop
   (the JDK's own HTTP client, nothing extra). Requires the
   `org.jetbrains.kotlin.plugin.serialization` plugin, same version as
   Kotlin. To check on the first build: Ktor 3.6.0 against Kotlin 2.4.20.
2. **Token storage**:
   - Android: `androidx.security:security-crypto` is deprecated in full,
     and Android's reference docs point to the Keystore APIs instead. So:
     an AES-GCM key generated in `AndroidKeyStore` (never leaves the
     secure hardware), the token encrypted with it, the ciphertext and IV
     in the app's private `SharedPreferences`. No extra library.
   - Windows: a plain file `token` in `%APPDATA%\Mentes\`, the user's own
     profile, readable only by them by default. Encryption on desktop
     (DPAPI) is not worth a native bridge for a token that can only play
     correspondence moves; revisit if the scope ever grows.

## Code layout (all in `shared/`, package `io.github.cigizeta.mentes`)

- `lichess/LichessClient.kt` (common): one Ktor `HttpClient`, base URL
  `https://lichess.org`, bearer token. Functions:
  - `testToken(token): TokenInfo` -- `POST /api/token/test`, body = the
    token. The answer is a map from token to `{ userId, scopes, expires }`
    or `null` for an unknown token.
  - `account(): Account` -- `GET /api/account`, for the username as
    written.
  - `playing(): Playing` -- `GET /api/account/playing`.
- `lichess/Models.kt` (common): `@Serializable` classes for the three
  answers, only the fields used, `ignoreUnknownKeys = true`.
- `settings/TokenStore.kt`: an interface with `load()`, `save(token)`,
  `clear()`; `KeystoreTokenStore` in `androidMain`, `FileTokenStore` in
  `jvmMain`. Passed into `App(tokenStore)` by each entry point (not
  `expect`/`actual`: the Android one needs a `Context`).
- Android manifest: `allowBackup="false"`, since a backed-up ciphertext
  cannot be decrypted without this device's Keystore key.
- `ui/App.kt`: two destinations, **Games** and **Settings**, switched by a
  bottom bar on Android and a side rail on desktop (by window width, not
  by platform). No navigation library yet.
- `ui/GamesScreen.kt`, `ui/SettingsScreen.kt`.

`androidApp` gets the `INTERNET` permission in its manifest.

## Behavior

**Settings**
- A token field (masked) and a Save button.
- Save calls `testToken`:
  - unknown token: "Lichess does not know this token."
  - scopes exactly `board:play`: saved; then `account()` gives the
    username, shown as "Signed in as ...".
  - any other scope set (missing `board:play`, or anything extra):
    refused, with the scopes listed and "Create a token with only
    board:play at lichess.org/account/oauth/token".
- A Replace token button shows the token field again (with Cancel); the
  old token stays in use until a new one passes the check. No sign out:
  the app is meant for whoever holds the device (developer, 2026-10-29).
- The token is never logged or shown again once saved.

**Games**
- Without a token: a pointer to Settings.
- With one: `playing()` on open and by a Refresh button.
- Kept: `speed == "correspondence"` and variant `standard`.
- Order: `isMyTurn` first; then by Lichess's own order ("most urgent
  first").
- Header: "Your turn in N games", N counted from the kept games (not
  `nbMyTurn`, which also counts real-time and variant games).
- Row: opponent name and rating, your color, last move, a clear your-turn
  marker. Tapping does nothing yet (M2).
- No material balance anywhere (nothing in M1 shows a position anyway).

**Errors**, shown in place of the list: no network; 401 (token revoked:
"Your Lichess token no longer works; enter a new one in Settings");
429 ("Lichess rate limit; try again in a minute"); anything else as
"Lichess answered HTTP n".

## Tests (`:shared:jvmTest`)

- Parsing: the three JSON answers, from samples written into the tests
  (real field names, invented values; no real usernames or tokens).
- Filtering and ordering of `playing` answers: correspondence + standard
  kept, your-turn first, count.
- Scope check: `board:play` accepted; empty, extra and missing scopes
  refused.

## Verify

- `./gradlew :shared:jvmTest` passes.
- Desktop and phone: a real token with only `board:play` is accepted and
  shows your username; your real ongoing correspondence games appear,
  your-turn first.
- A token with an extra scope is refused on both.
- Replace token: a refused new token leaves the old one working; an
  accepted one replaces it, also after a restart.

## Out of scope

The board, opening a game, moves, seeks, archive, engine, book, OAuth.
