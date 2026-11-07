# Lichess correspondence client -- design v1

**Archived (2026-11-07): superseded, see roadmap-v1.md.** Mentes is no
longer a correspondence client.

Supersedes the direction in mentes-design-summary.md, chip-wishlist-v4.md,
chip-workbench-ui-architecture-v3.md, acp-hello-spike-v1.md and
bip-artifact-library-v1.md.

## Goal

Mentes is a client for playing **Lichess correspondence games**, fixing the
annoyances of the official mobile app without forking its code, plus
analysis of **finished** games with a local native Stockfish. AGPLv3.

Standard chess only: seeks are created as standard, and the game list
and archive skip other variants.

Out of scope: chess variants, AI chat, MCP, LLM backends, the CHIP roadmap, a bundled
master-games book, position search, PGN import pipelines, notifications,
real-time games.

## Platforms

Android and Windows, built together from one Compose Multiplatform
codebase. Everything except the engine launcher and the token storage
lives in `commonMain`.

## Features

### Play

- **Game list** from `GET /api/account/playing`, filtered to
  correspondence. Games where `isMyTurn` is true come first and stand out
  visually; `nbMyTurn` is shown as a count. This is the "turn overview"
  fix.
- **Game screen**: board, move list, chat, draw / takeback / resign /
  abort. Game state streams from `GET /api/board/game/stream/{gameId}`;
  moves go to `POST /api/board/game/{gameId}/move/{move}`.
- **Move input**: on Android, tap only (tap the piece, then the target
  square); on Windows, both click-click and drag. Every move **always
  needs confirmation** before it is sent, on both platforms; no setting.
- **Material balance is never shown**: no captured pieces, no +N. A
  setting is not needed.
- **New seek**: `POST /api/board/seek` with `days` (1, 2, 3, 5, 7, 10,
  14), `rated`, optional `ratingRange`. The call returns the seek ID at
  once and the seek stays on the server until someone joins; the new game
  appears in the list on the next refresh. No color choice (the API
  allows it only for real-time seeks).
- **Refresh** on app open and on demand. No notifications, no background
  work.

### Book

The Lichess Opening Explorer (`explorer.lichess.org`), **Masters database
only**. The Lichess and player databases may come later, not now. No local
Polyglot book. Online only. `GET /masters` takes any valid token, no
scope (spec: `OAuth2: []`). Parameters used: `fen`, `moves`, `topGames`.

**First version: the book is never queried for an ongoing game**, and the
game screen has no book. It appears only in the analysis of finished
games. Lichess fair play would allow the explorer during Board API
correspondence games, but that needs an analysis mode for ongoing games
(exploring moves without playing them), which the first version does not
have. If added later: moves and W/D/L only, `topGames=0`, no engine
evaluations, matching Lichess's own in-game explorer.

### Archive

Finished correspondence games, synced from
`GET /api/games/user/{username}?perfType=correspondence` as NDJSON, and
cached in Room.

- **Sync**: the export filters and orders by **start** date only (`since`
  and `until` are creation times), and a long correspondence game can end
  after many games started later. So `since` cannot track completion.
  Instead: a full export on the first sync; afterwards, any game that was
  in the ongoing list last time and is no longer there is fetched by id
  (`/game/export/{id}`, or `/api/games/export/_ids` for several), plus an
  export with `since` = the newest `createdAt` stored, for games that
  started and ended between two refreshes. (Lesson from the developer's
  MCP server, which hit this ordering problem.)
- **Statuses**: `created` and `started` are unfinished; `aborted` and
  `noStart` were never played and are skipped. Variant `standard` only.
- **Sorted by `lastMoveAt` descending** (completion time for a finished
  game), not by `createdAt`. This is the "ordering" fix.
- Readable offline.

### Analysis

Native Stockfish over UCI on **finished games**, plus a **free analysis
board** starting from the standard initial position (developer,
2026-10-29): full-game evaluation and free exploration of variations. The
free board is also where promotion and other rare inputs get tested.

The free board could in principle receive an ongoing game's moves typed
in by hand. Accepted, as on the Lichess website's own analysis board:
replaying a game move by move is tedious enough, and Mentes never helps
with it (see the fair-play lock).

## Fair-play lock

Lichess fair play for Board API correspondence games: engine NO, opening
explorer YES, opening book YES, **endgame tablebase NO**, outside advice
NO, programmatic moves YES. The lock is enforced in code, not by policy:

- The engine and any tablebase are reachable only through the analysis
  screen, which opens either for a game whose status in the Room cache
  says finished, or empty, at the standard initial position.
- The game screen has no code path to the engine at all.
- An ongoing game's position cannot be copied into analysis (no "analyze
  this position" from the game screen, no FEN/PGN export of ongoing games
  inside the app).
- **No position input of any kind** (developer, 2026-10-29): no pasting
  or importing FEN or PGN, no position editor. The free analysis board
  only ever starts from the standard initial position.

## Engine per platform

A common `Engine` interface in `commonMain` (UCI over a process's
stdin/stdout); the launcher is per platform.

- **Windows**: the user points Settings at an installed UCI engine. Mentes
  validates it by sending `uci` and waiting for `uciok`.
- **Android**: Stockfish ships in the APK, packaged as `libstockfish.so`
  per ABI so that Android allows executing it. Bundling GPLv3 Stockfish in
  an AGPLv3 app is compatible; the release must also provide Stockfish's
  source for the exact version shipped.

## Authentication

Token scope: **`board:play`** only. Everything else used here (ongoing
games list, game export, explorer) needs a valid token but no scope.

When a token is entered, `POST /api/token/test` returns its owner and
scopes. Mentes requires `board:play` and refuses a token with any other
scope (least privilege); `/api/account` then gives the username as
written, for display.

- First: a personal access token, pasted once in Settings.
- Later: OAuth PKCE sign-in, for other users once the app is public.

The token is stored only on the device: Android encrypted storage, or a
gitignored local settings file on Windows. Never in the repo.

## Data model (Room)

- `ArchivedGame`: Lichess game id, players and ratings, result, status,
  `createdAt`, `lastMoveAt`, `daysPerTurn`, rated, opening, PGN.
- `GameAnalysis`: per-ply evaluation of an archived game, so analysis
  runs once.
- `Settings` (or platform preferences): username, engine path (Windows),
  engine options.

Ongoing games are not stored: they come live from the API.

## Screens

1. **Games**: ongoing correspondence games, your-turn first; "New seek"
   button.
2. **Game**: board, moves, chat, actions. No book, no engine.
3. **Archive**: finished games by completion time.
4. **Analysis**: a finished game, or a free board from the initial
   position; engine, variations, book.
5. **Settings**: token, username, engine (Windows), about/licenses.

Layout adapts between phone and desktop window sizes.

## Known limitations

- The Board API cannot cancel a seek; that is done on the website.
- No notifications: you see whose turn it is when you open the app.
- The book needs a network connection, and covers master games only.

## Open questions

- Units of `createdAt` / `lastMoveAt` (expected epoch milliseconds, like
  `since`); confirm on the first real response.

## References

The developer's existing Lichess MCP server is a source of ideas for the
Lichess client and the analysis flow; no code is shared.

- Lichess fair play: https://lichess.org/page/fair-play
- Lichess API spec: https://github.com/lichess-org/api (doc/specs)
