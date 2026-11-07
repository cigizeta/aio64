# Lichess correspondence client -- implementation plan v1

**Archived (2026-11-07): superseded, see roadmap-v1.md.** M1 and M2
were done; M3 to M7 were never started.

Status: draft (2026-10-29), awaiting approval.

Implements lichess-client-design-v1.md. Builds on the module layout of
android-setup-v1.md: `shared/` (all code and UI), `desktopApp/`,
`androidApp/`.

Every milestone is verified **on Windows** and committed before the next
one starts. Android code is written alongside and must keep building
(`:androidApp:assembleDebug`), but is only tested on the phone once the
whole flow works on Windows (developer, 2026-10-29). Each milestone gets its own short
design note in `claude/active/` before its code, when it has choices left.

**Two layouts per screen, chosen by window width** (developer,
2026-10-29): compact (below 600 dp, the phone) and expanded (wide
windows). State and building blocks (board, move list, rows) are shared;
only the arrangement differs. Every screen's code has both layouts from
the start. A narrow Windows window is the proxy for the phone until the
phone is tested. Input is the only thing chosen by platform: tap only on
Android, click or drag on Windows.

## Decisions to settle before M1

Recommendations; each is checked (current version, KMP support, license)
before use.

1. **HTTP**: Ktor client in `commonMain`, with kotlinx.serialization for
   JSON and line-by-line reading for NDJSON streams. Engines: OkHttp on
   Android, Java or CIO on desktop.
2. **Chess rules** (legal moves, SAN, FEN, check/mate): a KMP chess library
   if a maintained, license-compatible one exists; otherwise our own small
   move generator in `commonMain`, tested with perft. Needed before the
   board can validate taps, so it is settled in M2's design note.
3. **Piece images**: a set whose license is compatible with AGPLv3 and
   whose attribution goes in the About screen.
4. **Token storage**: Android Keystore-backed storage (the old
   `security-crypto` library is deprecated; check the current
   recommendation); on Windows, a file in the user's app data directory,
   never in the repo.

## M1 -- Token and ongoing games (read-only)

- Settings screen: paste a token. `POST /api/token/test` checks it:
  exactly `board:play`, otherwise refused with the reason. `/api/account`
  gives the username. Token stored per decision 4.
- Games screen: `GET /api/account/playing`, correspondence and standard
  only, your-turn games first, `nbMyTurn` shown. Each row: opponent,
  rating, your color, last move. Refresh on open and by a button.
- Errors: no network, 401 (token revoked), 429 (rate limit) shown plainly.

Verify: on both platforms, a real token lists your real games in the
right order; a token with an extra scope is refused.

## M2 -- Chess core and board

- Chess rules per decision 2, in `commonMain`, with unit tests (perft on
  reference positions, SAN round trips, FEN round trips).
- Board composable: position from a FEN, orientation by your color, last
  move highlight. **No material balance anywhere.**
- Move input: tap-tap on Android; click-click and drag on Windows.
  Promotion picker.
- A read-only game view from the Games screen: the current position and
  move list of an ongoing game (from the stream, see M3, or from the
  game's FEN for now).

Verify: `:shared:jvmTest` passes the rules tests; the board shows a real
ongoing game correctly on both platforms; input works per platform.

## M3 -- Playing

- Game stream: `GET /api/board/game/stream/{gameId}` (NDJSON:
  `gameFull`, then `gameState` updates, `chatLine`, `opponentGone`).
- Making a move: input, then **always a confirm step**, then
  `POST /api/board/game/{gameId}/move/{uci}`. A cancelled confirm leaves
  the position unchanged.
- Actions: resign, offer/accept/decline draw, takeback, abort (when
  allowed), each with a confirm.
- Chat: read and write the player chat.
- The stream is open only while the game screen is shown; no background
  work.

Verify: play real moves in any of the developer's ongoing correspondence
games, from each platform (no second account: Lichess forbids multiple
accounts); confirm and cancel both work.

## M4 -- Seeks

- "New seek" on the Games screen: days per turn (1, 2, 3, 5, 7, 10, 14),
  rated or casual, optional rating range. `POST /api/board/seek`
  (standard only). Show the returned seek id as "seek created".

Verify: a seek created from the app appears on Lichess; when someone
joins, the game shows up on the next refresh.

## M5 -- Archive

- Room in `shared` (KMP Room with the bundled SQLite driver; check the
  current setup for KMP), the `ArchivedGame` table.
- Sync as in the design: full export on first sync; then games gone from
  the ongoing list fetched by id, plus an export since the newest stored
  start time. Statuses `aborted` and `noStart` skipped; standard only.
- Confirm the units of `createdAt` / `lastMoveAt` on the first response.
- Archive screen: finished games, sorted by `lastMoveAt` descending,
  readable offline.

Verify: the archive matches your Lichess history; a correspondence game
that started long ago and just ended appears at the top after a refresh.

## M6 -- Engine and analysis

- `Engine` interface in `commonMain`: UCI over a process's stdin/stdout,
  `isready`, `position`, `go`, `info` parsing (depth, score, PV), `stop`.
- Windows: Settings browses for an installed engine, validated by
  `uci` / `uciok`.
- Android: Stockfish built for each ABI and packaged as `libstockfish.so`
  under `jniLibs`, run from the app's native library directory. Its exact
  source version recorded for the AGPL/GPL source offer.
- Analysis screen, reachable from the Archive (finished games) and as a
  free board from the initial position: move list, free variations, live
  engine lines, whole-game evaluation saved in `GameAnalysis` (finished
  games only). Test the promotion picker here.
- **Fair-play lock tests**: no code path from the Games or Game screens to
  the engine; the analysis screen refuses a game whose stored status is
  not finished; the free board always starts at the initial position.

Verify: analysis runs on both platforms on a finished game; the lock
tests pass.

## M7 -- Book in analysis

- `GET https://explorer.lichess.org/masters` with `fen`, `moves`,
  `topGames`, in the analysis screen only. Moves with W/D/L and top
  master games.
- Never called from the Game screen (part of the lock tests).

Verify: the book follows the analysis board on both platforms; it is
absent from ongoing games.

## After v1

OAuth PKCE sign-in; the book for ongoing games (an analysis mode for
them); the Lichess and player explorer databases.
