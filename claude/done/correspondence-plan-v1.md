# Lichess correspondence -- Plan

Status (2026-12-01): all steps done on Windows.

Design: correspondence-v1.md. Written 2026-12-01 after a survey of the
code; approved by the developer, with its four decisions, on
2026-12-01. Implementation starts only after approval, one
step at a time, each step ending with `./gradlew :shared:jvmTest`
passing and, where there is UI, a check in the running app
(`./gradlew :desktopApp:run`).

Paths below: **C** = `shared/src/commonMain/kotlin/io/github/cigizeta/aio64`,
**J** = `shared/src/jvmMain/...`, **T** = `shared/src/jvmTest/...`,
**D** = `desktopApp/src/main/kotlin/io/github/cigizeta/aio64`.

## Decisions to approve

These are implementation choices the design leaves open.

1. **Ongoing games in their own table, not in `games`.** The design
   says the games database holds ongoing games. The plan keeps them
   in the same database file but in a new `ongoing` table, not as rows
   of `games` with a status. Reason: `games` and `positions` feed All
   Games, its filters, the opponent dropdown and the Explorer's
   Personal source, and `GameRecord` assumes a finished game (result,
   `ended_at` NOT NULL). A separate table means no existing query can
   ever reach an ongoing game, by construction, instead of adding a
   status filter to every query and hoping none is missed. When a game
   ends, its row moves: the final game is stored in `games` (positions
   indexed then), and its `ongoing` row is deleted, in one
   transaction.
2. **Live entries are saved and restored as live** (replaced
   2026-12-01; was: dropped when saving). See step 7b and
   "Restoring live games after a restart" in correspondence-v1.md.
3. **One HTTP seam for Lichess, injectable in tests.** `Sync` is a
   singleton with a hard-coded client and no HTTP tests. The new code
   goes behind an interface (`LichessApi`) with a `java.net.http`
   implementation (as `Sync`, streaming NDJSON with `ofLines()`), so the
   correspondence logic is tested with a fake. `Sync` itself is left as
   it is.
4. **A long-lived background scope** for the event stream, the game
   stream and the 5-minute poll, owned by a new `Correspondence`
   service started in `Main.kt` and cancelled on exit. Nothing like it
   exists yet (only per-screen scopes).

## Step 1: Lichess play API client

Status (2026-12-01): done, tests pass, pushed. Files:
`C/lichess/LichessPlay.kt` (models, parsers), `C/lichess/LichessApi.kt`,
`J/lichess/HttpLichessApi.kt`, `T/lichess/LichessPlayTest.kt`. Token
check: `POST /api/token/test` confirmed in the spec (plain-text body,
scopes as one comma-separated string, no token needed).

- C: models (`OngoingGame`, `Challenge`, `Seek`, `GameEvent`,
  `GameState`, `UserProfile`), parsed with kotlinx-serialization;
  unknown fields ignored, `secondsLeft` optional (unlimited games).
- C: `interface LichessApi`: event stream, game stream, playing list,
  lobby seeks, post seek (always with `days`), move, resign, draw
  yes/no, challenge list, create (always with `days`), accept, decline,
  cancel, export one game, autocomplete, user.
- J: `HttpLichessApi`, bearer token, the existing User-Agent; one
  request at a time except the two streams; 429 waits a minute.
- Filtering in one place: only standard chess, speed `correspondence`;
  everything else is dropped by the parser.
- T: parser tests with inline JSON fixtures, as in `GamesTest`,
  including an unlimited game and real-time games being dropped.

## Step 2: the token

- C `Settings`: the token's owner (one Lichess account, or none).
  `SecretStore` instance with target `Aio64/LichessToken`
  (`CredentialStore` takes the target already).
- D Settings, Accounts: on a Lichess account's row, Set token and
  Remove token; only one row can hold it. Setting it checks the token
  (`GET /api/account` for its owner; the three scopes `board:play`,
  `challenge:read`, `challenge:write`, checked through the token test
  endpoint, to verify first). If the token's account is not synced
  yet, it is added (refused at the 10-account cap). Deleting the
  account deletes the token.
- T: owner rules (one token, cap, delete cascades) without the UI.

Status (2026-12-01): written, tests not run yet. Files:
`C/lichess/LichessToken.kt` (check and owner rules), `Settings`
(`lichessTokenOwner`), `D/Main.kt` (credential target
`Aio64/LichessToken`, startup consistency), `D/SettingsScreen.kt`,
`T/lichess/LichessTokenTest.kt`, `T/lichess/FakeLichessApi.kt`.
Deviation from the design, to confirm: the token is entered in a
"Lichess token" block under the accounts, not on an account's row,
because the token decides its owner (an account not synced yet has no
row); the owner's row is marked "Lichess token".

## Step 3: the `ongoing` table

- J `GamesDb`: table `ongoing` (account_id, site_id, white, black,
  ratings, my color, rated, days per turn or none, initial FEN, moves,
  is my turn, seconds left, last seen). Format change: the developer
  deletes `data/accounts/` and syncs again.
- `finish(siteId, record)`: stores the final game in `games` and
  deletes the `ongoing` row, in one transaction.
- Check, as the design asks: Chess.com sync reads monthly archives,
  which hold finished games only; Lichess sync already keeps ongoing
  games out of `games` (`Parsed.Ongoing`, `pending` table). Both stay.
- T: ongoing rows never appear in `games(...)`, `opponents(...)`,
  `gamesAt(...)` or the counts; `finish` moves a row.

Status (2026-12-01): written, tests not run yet. Files: `J/games/GamesDb.kt`
(table `ongoing`, `AccountGames.saveOngoing`, `ongoing`, `deleteOngoing`,
`finish`), `T/games/OngoingTest.kt`. No format change after all: the
table is created with `IF NOT EXISTS`, so existing files gain it and
`data/accounts/` need not be deleted. The `ongoing` table keeps what
the ongoing list gives (FEN, last move, turn, time left), not the
moves: those come from the game's stream. Also: the Lichess code now
uses the chess package's `Color` (WHITE, BLACK) instead of an enum of
its own.

## Step 4: the Correspondence service

- C `Correspondence`: holds the Ongoing state (games, challenges in
  and out, my seeks) as observable state for the UI.
- Startup: read the playing list, challenges and lobby seeks;
  reconcile with the `ongoing` table: rows no longer listed are
  finished (export the game, `finish`).
- Event stream open while a token is set; reconnect with backoff.
  `gameStart`, `gameFinish` and challenge events trigger a re-read.
- Poll every 5 minutes: playing list and lobby seeks.
- A failing lobby-seeks call hides the seek rows only.
- T: reconcile and end detection with a fake `LichessApi`.

Status (2026-12-01): written, tests not run yet. Files:
`C/lichess/Correspondence.kt` (the service: one worker does every read,
events and the 5-minute timer only ask for one; the event stream
reconnects, waiting 5 s doubling up to 5 min; actions accept, decline,
cancel, seek, challenge), `C/lichess/OngoingStore.kt` (implemented by
`LocalGames`), `D/Main.kt` (started at launch, restarted when the token
changes, stopped on exit; a finished game refreshes All Games),
`T/lichess/CorrespondenceTest.kt`. A game that left the list but whose
download fails stays stored and is tried at the next read; one the
export still shows in progress (the list lagging) is kept; an aborted
one is forgotten. Nothing shows in the window until step 7.

## Step 5: live games in the tree selector

- C `GameTree`: a `live` marker (Lichess game id, my color). `Trees`:
  label "Lichess: vs opponent" with an icon; opening an already open
  live game selects it.
- C `AnalysisState`, one `isLive` check behind every gate:
  - engine stopped and not restarted (`analyzeCurrent`), engine lines
    empty, depth square disabled;
  - Explain button disabled (`canExplainHere`);
  - Explorer: both sources disabled;
  - Copy FEN, Copy PGN, Paste PGN or FEN disabled;
  - game review and delete from here disabled;
  - moves: only my color, only on my turn (`press`, `moveTo`, and the
    drag check in `Board.kt`).
- Session: live entries dropped when saving (decision 2).
- When the game ends: the entry becomes an ordinary played game
  (`GameRef`), analysis enabled.
- T: every gate off for a live tree and on again after the end; a
  live tree is not saved.

Status (2026-12-01): written, tests not run yet. Files: `C/chess/GameTree.kt`
(`LiveGame`, `live`, `headers` now replaceable, `extendMainLine`),
`C/chess/Trees.kt` (label "Lichess: vs opponent", live games grouped
before played games, `liveIndex`, `replace`), `C/Session.kt`
(`toSession` leaves live trees out), `C/ui/AnalysisState.kt` (`isLive`
behind every gate, `canMoveHere`, `onLiveMove`, `openLive`,
`liveEnded`), `C/ui/AnalysisScreen.kt` and `C/ui/ExplorerTab.kt` (the
disabled controls), `D/Main.kt` (a finished game ends its live tree),
`T/ui/LiveGameTest.kt`, `T/SessionTest.kt`. Choices: in a live game the
board takes moves only at the game's last position (trying lines on
the board would be analysis); a live tree opened from the listed
position (moves unknown until step 6) is rebuilt from the whole game
when it ends. Nothing opens a live game yet: that is the Ongoing tab,
step 7.

## Step 6: playing a live game

- The selected live game's stream (one at most), opened on select,
  closed on switching away; its full state on connect updates the tree.
- A move on the board is sent; the stream confirms it. A refused move
  is taken back on the board with a message.
- The engine lines area of a live game: Resign (with confirmation) and
  Offer draw ("Draw offered" until answered); an opponent's draw offer
  replaces both with the offer, Accept and Decline. Moving declines.
- Manual check in the app against a real correspondence game.

Status (2026-12-01): written, tests not run yet. Files:
`C/lichess/Correspondence.kt` (`watch`: one game stream, reconnecting;
`move`, `resign`, `draw`), `C/ui/AnalysisState.kt` (`applyLive`: the
stream's moves are the truth, the tree extended or rebuilt from the
game's start; `moveRefused`; draw offers; `onResign`, `onDraw`),
`C/ui/AnalysisScreen.kt` (`LivePlay`: one row where the engine lines
are; the engine area is now at least two lines high, so the board keeps
its size whichever tree is on it), `D/Main.kt` (wiring; the stream
follows the board's live tree), `T/ui/LiveGameTest.kt`. Moves are
confirmed first (step 5, added on the developer's request). The manual
check needs the Ongoing tab (step 7) to open a game.

## Step 7: the Ongoing tab

- C `AnalysisTab`: Ongoing after All Games.
- Above the games: challenges received (Accept, Decline), challenges
  sent (Cancel), my seeks (no Cancel).
- Games: `GameLineRow` with a "your turn" marker in place of the result
  square and the time left (∞ for unlimited); my turn first.
- Header: New seek, opening the shared dialog (days per move, rated or
  casual, color; remembers the last choices).
- Click on a game: opens or selects its live entry.
- Without a token: a line pointing to Settings, Accounts.

Status (2026-12-01): written, not run yet. Files: `C/ui/OngoingTab.kt`
(header "N games, M your turn" and New seek; rows for challenges
received (Decline, Accept), sent (Cancel), your seeks (no Cancel), then
the games with a filled dot on your turn and the time left, ∞ for
unlimited), `C/ui/GameRequestDialog.kt` (shared with step 8; the last
choices are kept while the app runs, not across restarts),
`C/ui/GameLineRow.kt` (a marker slot), `AnalysisTab.Ongoing`,
`D/Main.kt`. This is the first step that talks to the real Lichess:
the manual check covers steps 1 to 7.

## Step 7b: restoring live games, fault tolerance

Per "Restoring live games after a restart" and "Fault tolerance" in
correspondence-v1.md.

- C `Session.kt`: `SavedTree` gains an optional `live` (game ID, your
  color); a live tree saves its real moves only (tries never). On
  load, a live entry comes back as a live tree in play mode; without a
  token (no `lichessOwner`) it is dropped. `liveGamesAreNeverSaved`
  becomes `liveGamesComeBackLive` plus a no-token test.
- C `LichessApi.kt`: `LineStream` gains `lastHeardMillis` (volatile).
  J `InputLineStream` sets it on every line read, empty or not; empty
  lines are still discarded on the spot, nothing is buffered.
  `FakeLichessApi`'s stream gets a settable value.
- C `Correspondence.watch`: a watchdog checks every 5 s; nothing heard
  for 20 s closes the stream, which reconnects through the existing
  backoff. A `sync` state per watched game: Connecting until the first
  full state, Live while heard from, Disconnected after a drop or a
  timeout. On reconnect the full state replaces the tree's (existing
  `applyLive`). The restored current tree is watched like an opened
  one; a game missing from the ongoing list is finished as today.
- C `AnalysisState`: `canPlay` = Live and tree matching the stream's
  latest state; it gates moves, Confirm, Offer draw, Accept, Decline,
  Resign. A waiting move survives a drop (Confirm disabled); taken back,
  with a message, only if the game changed on Lichess.
- C `AnalysisScreen` `LivePlay`: the mode line adds "· connecting" or
  "· disconnected" when not Live; play buttons disabled.
- Tests: watchdog timeout (fake clock), status transitions, `canPlay`
  gating, restore with and without token, restored game that ended.
- To verify first: the keep-alive interval of the Board API streams
  (sets the 20 s), and that the move endpoint takes no ply.

Status (2026-12-01): implemented, not yet built or tested by the
developer. The enum is `LiveSync` (`Sync` is the account sync). Keep-
alive lines reach the caller as "" and are dropped there; liveness is
one timestamp. Neither point above could be verified (the API page
refused automated reads; lila's helper was not found); 20 s stays.
Added: the Gmail-like countdown and Try now (`Correspondence.retryAt`,
`retryInMillis`, `tryNow`; `countdown` in the screen).

## Step 8: player profiles (revised 2026-12-01: a popup, no tab, no search)

- C `GameLineRow`: the row is no longer clickable. The character →,
  right aligned, opens the game. Both
  names are clickable, hand cursor on hover only, no underline, no
  color change; a callback gives the site and the username.
- C `ProfileDialog`: a modal popup. Loading, then the card: username,
  title, country, member since, ratings (correspondence or daily
  first), a link to the official profile (opens the browser); "not
  found" or the error otherwise. On a Lichess profile other than your
  own, with a token: Challenge, which closes the popup and opens the
  shared request dialog for that username. Close.
- Wiring: All Games and Ongoing rows; `AnalysisState` holds which
  profile is open; profiles are read through a `Profiles` seam
  (Lichess `LichessApi.user`, Chess.com client), off the UI thread.
- J: a small Chess.com profile client (`/pub/player/{u}` and `/stats`,
  no token, one request at a time).
- T: profile parsers for both sites (Lichess's exists); the dialog's
  state (loading, found, not found, failed), and Challenge shown only
  where allowed.
- Status (2026-12-01): implemented, not yet built or run. Files:
  `C/players/PlayerProfile.kt` (model, parsers, `canChallenge`),
  `J/players/HttpProfiles.kt` (both sites, no token),
  `C/ui/ProfileDialog.kt` (popup and the challenge dialog),
  `GameLineRow` (→, name links), All Games, Explorer and Ongoing rows.
  Profiles are read on `Dispatchers.Default` (no IO dispatcher in
  common code). Explorer's game rows got the same treatment.
- Not built: search (to come as a "Find player" menu item, below Paste
  and above Settings, after its own design), recent profiles, a
  Players tab (no room).

## Step 9: wrap up

- Update correspondence-v1.md with anything learned; README if it
  lists features; TODO.md. Notifications stay for a later step.

Status (2026-12-01): done, except moving both documents to done/,
which waits until the developer is satisfied with playing in
practice. Built beyond the original plan, all in correspondence-v1.md:
step 7b (restore and fault tolerance), the Gmail-like reconnect,
confirm-send-retry for moves, draws and resigning, the time-left rules
and count-down, profiles as a popup. Dropped after being built: the
in-game analysis mode. Decided against: end-of-game notifications.
Left for later: Find player.
