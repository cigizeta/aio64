# Aio64 v1 -- Implementation plan

Mentes was renamed Aio64 (2026-11-24); the filename keeps the old name.

Status: draft (2026-11-12), awaiting the developer's approval. No
implementation until then.

Implements mentes-v1-design.md. Windows only, desktop JVM only.

Each step ends with a check (`./gradlew :shared:jvmTest`, and
`./gradlew :desktopApp:run` where there is something to see) and a
commit by the developer before the next step starts.

## Where code goes

- `shared/commonMain`: chess rules, trees, PGN reading and writing, UCI
  parsing, the Explain prompt and stream parsing, the site clients'
  parsing, all UI.
- `shared/jvmMain`: what needs the JVM or Windows: the engine process,
  SQLite, files and the data folder, Credential Manager, HTTP.
- `desktopApp`: the window and its keys; the Gradle tasks for the master
  database (a `JavaExec` running a `main` in `shared/jvmMain`, or a small
  `masterTool` module: decided in step 9).

## Dependencies (each checked for current version and license when added)

Proposed, to confirm at the step that needs them:

- **Ktor client** (already present) and kotlinx.serialization: the site
  clients and Explain.
- **SQLite:** `org.xerial:sqlite-jdbc` (Apache-2.0), plain JDBC, no ORM.
  Alternative: SQLDelight. To decide in step 7.
- **zstd:** `com.github.luben:zstd-jni` (BSD-2), streaming decompression
  of `.pgn.zst`.
- **Credential Manager:** JNA (`net.java.dev.jna:jna-platform`,
  Apache-2.0/LGPL) calling `CredWrite`/`CredRead`/`CredDelete`.
- **Markdown** for the Explain pane: a Compose Multiplatform renderer if
  one fits, else a minimal own one (paragraphs, bold, italics, lists).

## Step 0 -- Clean up

- Remove the old Lichess correspondence client: `lichess/` (client,
  models, rules), `settings/TokenStore.kt`, `FileTokenStore.kt`,
  `ui/GamesScreen.kt`, the token part of `ui/SettingsScreen.kt`,
  `LichessTest.kt`.
- Keep `chess/` with its perft tests and `ui/board/`. `App.kt` shows the
  board alone.
- Remove or rewrite `MENTES.md` (the developer decides which).
- Check: tests pass; the app starts with a board.

## Step 1 -- Data folder and settings file

- `DataDir` (jvmMain): `System.getProperty("aio64.dataDir")`, else
  `%LOCALAPPDATA%\Aio64`; created on first use.
- Gradle: `:desktopApp:run` passes `-Daio64.dataDir=<repo>/data`;
  `data/` added to `.gitignore`.
- `settings.json` in the data folder: engine path, Explain base URL and
  model, accounts. Atomic write (temp file, then move).
- `SecretStore` (jvmMain): the Explain key in Windows Credential Manager
  under a fixed target name.
- Tests: settings round trip; a missing or corrupt file gives defaults
  (the bad file kept aside as `settings.json.bad`).

## Step 2 -- Trees

- `chess/GameTree.kt`, replacing `Line.kt`: nodes with a move (SAN and
  UCI), the position after it, children in order (the first is the main
  continuation). Played-game trees carry headers (players, ratings,
  result, site, game ID).
- Operations: play a move (existing child, or a new variation), go to a
  node, promote to main line.
- `chess/Pgn.kt`: reading (headers, main line, variations, comments
  skipped) and writing.
- `Trees`: up to 10 trees, current tree, open (refused at 11 with the
  design's message), close (not the last), find an open played game by
  site and ID.
- Tests: operations; PGN round trip on hand-written games; the cap and
  the last-tree rule.

## Step 3 -- Board column

- Layout: the left column (engine lines placeholder, board, tree row,
  controls, tabs with PGN only for now) and the empty Explain pane on the
  right.
- Tree row: native-looking dropdown with the label and count, close
  button. Controls: flip, first, back, forward, last, main line, Explain
  (disabled until step 6).
- PGN tab: the current tree as text with variations in parentheses;
  click to jump; current move highlighted. Arrow keys navigate.
- Check: play variations in two analysis trees, switch, close.

## Step 4 -- Session restore

- `session.json` in the data folder: every open tree, the current tree
  and node per tree, flip, window size and position. Saved debounced
  after each change and on exit, atomically; restored at start. A
  missing or unreadable file starts one analysis tree (bad file kept
  aside).
- Check: open trees, close the app, reopen: all back; kill the process:
  at most the last moment lost.

## Step 5 -- Engine

- `engine/Uci.kt` (commonMain): commands; `info` parsing (depth, MultiPV,
  cp or mate, PV); scores from White's side; PV to SAN.
- `engine/EngineProcess.kt` (jvmMain): `ProcessBuilder` on the
  configured path, no shell; `uci`, threads (half the cores), hash,
  `isready`; per position `stop`, `position`, `go infinite` with MultiPV
  3; stale `info` lines discarded.
- One engine for all trees; per-position best results kept in memory.
- Engine lines above the board, every depth; game-over text at mate or
  stalemate; "No engine" with a link to Settings.
- Settings: engine path with a file picker and a check (starts, answers
  `uciok`), with plain messages on failure.
- Tests: `info` parsing (cp, mate, negative mate, bounds), the sign flip,
  PV to SAN.

## Step 6 -- Explain

- `explain/ChatCompletions.kt`: `POST {base}/chat/completions`, streamed;
  SSE parsing into text deltas; reasoning fields ignored, a leading
  `<think>...</think>` stripped; `finish_reason: length` shown as
  truncated. Timeouts: 60 s to first byte, 60 s of silence.
- Errors as plain messages: unreachable, key rejected (401/403), rate
  limit (429), model not found (404), others with the server's message.
- The message and system prompt exactly as in the design; waits for
  depth 20 (or uses a deeper known result); the button busy meanwhile.
  The answer streams into the Explain pane, replacing the previous one.
- Settings: base URL, model, key (stored by `SecretStore`), Test
  connection.
- Tests: SSE parsing, `<think>` stripping, the message for a normal
  position, Black to move, mate, stalemate.

## Step 7 -- Account databases and sync

- One SQLite file per account in `data/accounts/` (e.g.
  `lichess-<username>.sqlite`). Schema: `meta` (schema version, site,
  username, sync cursor), `games` (site ID, players, ratings, result,
  termination, speed, time control, rated, start and end time, initial
  FEN, moves as UCI, source PGN), `pending` (Lichess games in progress
  at the last sync).
- Lichess: `GET /api/games/user/{name}` as NDJSON, finished games only,
  `since` the last synced game. Chess.com: monthly archives, only the
  months not yet complete locally, with `If-Modified-Since`/ETag.
- Sync button (with confirmation) syncs every account; progress and
  counts shown. Never automatic.
- Settings: add an account (checked to exist on its site); delete in the
  danger zone, with confirmation, deleting its file.
- Tests: parsing of sample NDJSON and archive JSON; speed from time
  control; the cursor logic.

## Step 8 -- All Games and Explorer (personal)

- All Games tab: every account's games newest first, with the account
  column; the design's filters; paging. Click opens the game in a tree
  at its final position (or switches to it).
- Explorer tab, personal source: moves from the board's position across
  accounts, each with count and a White-side results bar; side toggle;
  click a game to open it at the searched position. Position lookup
  through a per-ply position hash (Zobrist) table in each account file,
  filled at sync.
- Opening name above the moves, looked up by position. Source: the five
  TSV files of lichess-org/chess-openings (CC0-1.0), copied unchanged at
  a pinned commit into `shared/src/jvmMain/resources/openings/`, with
  `SOURCE.md` (URL, commit, license, how to update). Positions are
  computed from the `pgn` column at startup with our own rules.
- Tests: Zobrist hashing against known values; filters; aggregation.

## Step 9 -- Master database

In two parts: 9a the build tasks (so the long build can run), 9b the
Explorer's Master source.

- `data/master.sqlite`: games (headers, moves) and a position index at
  every ply (Zobrist hash, game ID, next move), with indexes built after
  bulk load.
- Built offline from the command line by Gradle tasks (developer,
  2026-11-12), run while the app is closed: `buildMaster` (from one or
  more `.pgn` or `.pgn.zst` files) and `appendMaster` (further files on
  an existing database). Both are **resumable**: running the same
  command again continues where it stopped; Ctrl+C loses at most the
  batch in progress.
- Phases, recorded in the database:
  1. Load games in batches (e.g. 10,000), each batch committed in one
     transaction with its progress row (file, games done). A resumed
     `.zst` file is decompressed from its start, skipping done games.
  2. Index positions in batches by game ID, recording the last done.
  3. Build the position indexes, one at a time; built ones are skipped.
     The index is covering, ordered by position then the stronger
     player's rating, so the top games are its first entries.
  4. Move totals (as Mcp64 keeps them) for positions reached by at
     least 50 games, by one pass over the index; rebuilt when games
     were added, resumable by the last position done.
  A finished database says so and the task stops. There is no option
  to start over: the developer deletes `data/master.sqlite` by hand.
- Progress: one line per committed batch (phase, file, games done,
  duplicates skipped, elapsed time, games per second), so the last line
  shown is where a resumed run continues.
- Duplicates: a key per game (hash of players, date, result and
  moves) under a unique index from the start; skipped games are
  counted and reported. Append reuses the same phases.
- Explorer: Master source toggle; moves with counts and results bar; the
  games reaching the position, the 50 whose stronger player is rated
  highest first (developer, 2026-11-12), click to open at that position.
  Row: year, White (rating) - Black (rating), result 1-0 / ½ / 0-1,
  event (shortened). A master game's tree reference is its duplicate
  key, so restored trees survive a rebuild. The app opens the database
  read-only; missing or unfinished shows the centered message.
- Check: build from a monthly collection; time and size recorded here;
  append the same file: everything skipped.

## Step 10 -- Packaging

Deferred (developer, 2026-11-12): packaging makes no sense while the
master database cannot be shipped (the Lumbra collection is not ours to
redistribute). Decisions already proposed, for when it resumes: MSI
only (needs the WiX Toolset) plus `createDistributable` for smoke
tests; per-user install with a fixed `upgradeUuid`; the master database
copied by hand into the installed data folder; About as the last
Settings tab, version passed as a system property; jlink modules
`java.sql` and `java.net.http` listed explicitly; the Stockfish download
as its own step.

- `./gradlew :desktopApp:packageDistributionForCurrentOS` produces a
  working installer; installed copy uses `%LOCALAPPDATA%\Aio64`.
  Publication is not in v1: only a compelling, good product is
  published, as a Store-signed MSIX, free (see TODO.md).
- About dialog: version, AGPLv3, cburnett attribution, Stockfish as a
  separate GPL program, opening names from lichess-org/chess-openings
  (CC0-1.0). The README credits it too.

## Out of v1

FEN input, PGN import into the app, comments and annotations, chat or
follow-up questions, Android.
