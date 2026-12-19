# Settings > Lichess Token on Android, v1

Status (2026-12-19): works on the phone (developer); the explanation, now
shown with a token too, is to be looked at. Until playing on Lichess arrives on Android, the token is stored but
nothing uses it.

## Design

- **Optional:** only for playing correspondence games on Lichess. Nothing
  else in Aio64 needs it, and the section says so.
- **"Get token from Lichess", no copying.** The browser opens on Lichess,
  the user authorizes Aio64, and the phone returns to the app with the token
  stored. A first version opened Lichess's token form and had a dialog to
  paste the token; replaced before release (developer: "Try, surprise me").
  The Lichess mobile app cannot be used: no token screen there, as far as
  known.
- **Three permissions, exactly:** `board:play` (moves, resigning, draws,
  seeks), `challenge:read` (list challenges), `challenge:write` (send,
  accept, decline, cancel). Listed in the section, with what the token is
  for, both before and after there is one (developer). Tokens with extra ones are refused on both platforms; one
  already saved on the desktop keeps working.
- "Revoke token" (developer: not "Remove", which leaves Lichess in doubt)
  asks first, deletes it from the phone and revokes it on Lichess; offline, it says that the revoking is left to do.
- As on the desktop: one token; its owner joins the accounts if missing
  (refused at the maximum, and the new token revoked); deleting that
  account drops the token, and the question says so.
- The desktop still pastes a token; the same flow there is for the Windows
  pass (the browser would answer to a local address).

## How (OAuth with PKCE)

Lichess needs no registration of the app and there is no secret in it.

- Return address `io.github.cigizeta.aio64://lichess-token` (Lichess wants
  dots in an app's scheme), in the manifest and in `LichessOAuth.REDIRECT`.
- Each attempt has a random state and verifier, kept on disk since Android
  may kill the app while the browser is open. An answer without the state
  is ignored; the code is useless without the verifier.
- The new token then passes the same check as a pasted one.
- Lichess lists the authorized app under account/security, by its return
  address, not among the API access tokens (those created by hand).
  Revoking it there revokes every token of that app and user; "Revoke
  token" in Aio64 only its own.
- Lichess tokens last about a year, and Lichess has no refresh. The exact
  date is kept in Settings and shown; afterwards the section says "Expired"
  and offers a new token, which takes the old one's place. Accounts and
  games do not depend on the token.

## Storage

Encrypted (AES-GCM) with a key in the Android Keystore, which never leaves
it; the encrypted file is in the app's private folder. Settings holds only
the owner's name. A file that cannot be decrypted counts as no token, and
startup puts owner and token back in step, as on the desktop. The token is
never logged or shown.

## Network

`HttpTokenApi` (behind the new `TokenApi`, split from `LichessApi`) and
`LichessOAuth`, shared, on `HttpURLConnection`. The rest of
`HttpLichessApi` moves with playing.

## Checks (developer)

- [ ] `./gradlew :shared:jvmTest`, `./gradlew :desktopApp:compileKotlin`
- [ ] Get token, authorize: back in Aio64, the user shown, the account
  labelled in Accounts.
- [ ] Get token, cancel on Lichess: "Not authorized on Lichess: no token.".
- [ ] Get token, leave the browser, try again: works.
- [ ] Open "Authorized apps on Lichess", come back: still in the section,
  even if Android closed the app meanwhile (it did once; whether Settings
  was open is now saved).
- [ ] Force stop, reopen: the token is still there.
- [ ] Revoke: asks first; Aio64 is gone from "Authorized apps on
  Lichess" too.
- [ ] Deleting the owner's account removes the token.
