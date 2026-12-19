# Settings > Accounts on Android, v1

Status (2026-12-19): design approved by the developer; code written, to be
built and checked on the phone. Until the games database arrives on
Android, accounts are saved but nothing uses them.

## Design

- A section of the portrait Settings (android-settings-v1.md): the limits,
  the accounts each with a trash button (confirmed), and "Add account".
  Its row in the list says "2 accounts".
- **Adding is a dialog** (developer): site, username, Add. The site is
  asked whether the player exists; on a problem (no such player, offline)
  the dialog stays, with the message and the text typed. The desktop's
  single row does not fit a phone.
- **Order (developer): site, then name.** Lichess, then Chess.com; within a
  site alphabetical, ignoring case. Everywhere accounts are listed, on both
  platforms: Settings and All Games (its filter included). The Lichess
  token's account is not moved. Not chosen: order added, name then site,
  number of games (changes after a sync), by hand.

## Network (developer: option A)

Android has no `java.net.http`, which the desktop's code uses. One shared
version on `HttpURLConnection`, which both platforms have, in
`jvmAndAndroidMain`; the code moves there one feature at a time: only the
account check now, then sync, profiles and Lichess play. Not chosen: Ktor
(an extra Android engine, and a larger rewrite since it is all suspend
functions), separate code per platform (two versions to keep in step).

The manifest gets the INTERNET permission (granted without asking).
Requests name the app only, never the user.

## Steps

1. `games/AccountCheck.kt` (shared), tested against a local server;
   `Sync.checkAccount` is removed and the desktop uses the shared one.
2. `List<Account>.inOrder()`, used by both Settings screens and by
   `LocalGames.summaries`.
3. `ui/AccountSettings.kt`; the Accounts section in `PortraitSettings`;
   `MainActivity`.

## Checks (developer)

- [ ] `./gradlew :shared:jvmTest`, `./gradlew :desktopApp:compileKotlin`
- [ ] Add a Lichess and a Chess.com account, in any order: Lichess first,
  then by name.
- [ ] A name that does not exist, and one already in the list: a message,
  the text kept.
- [ ] In airplane mode: "Could not reach", no crash.
- [ ] The keyboard does not cover the dialog's buttons.
- [ ] Delete asks first. Force stop, reopen: the accounts are kept.
