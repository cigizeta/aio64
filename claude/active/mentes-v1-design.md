# Aio64 v1 -- Design

Mentes was renamed Aio64 (2026-11-24); the filename keeps the old name.

Status: decisions agreed in discussion (2026-11-12); awaiting the
developer's review. No implementation plan yet.

Supersedes roadmap-v1.md, analysis-screen-v1.md and v1-plan.md.

## What v1 is

A Windows desktop chess app for analyzing your own games and openings:

- a board holding several **trees** (games and analyses), restored at
  each start;
- **live analysis** by a native Stockfish;
- **Explain**: one prompt per click to an LLM endpoint you configure,
  the answer shown beside the board;
- your **finished Lichess and Chess.com games**, synced by hand into
  local databases, listed in **All Games** and summed up in the
  **Explorer**;
- a **master database** of every game from the PGN collections you
  choose, built and extended by a Gradle task.

Aio64 is self-contained: it reads and writes only its own files.

## Layout

Revised 2026-11-12: a single column did not fit a landscape window at
150% display scaling. The board now takes the window's height, with
everything else beside it (as in En Croissant).

Left, top to bottom:

1. **Tree row:** tree selector, number of open trees, + (new analysis
   tree), close button.
2. **Board,** as tall as fits.
3. **Engine lines:** three lines, every depth shown as it is reached.
4. **Controls** (revised 2026-11-24): game review (a placeholder
   until R8: "not implemented yet"), flip, first, back; the depth square
   in the middle, which also pauses and resumes the engine (as Lichess's
   mobile app); forward, last, delete from here (confirmed; not a played
   game's own moves), copy FEN. Two equal halves keep the square
   centered. (Raise, which made the line through the
   current move the main line, was removed on 2026-11-24 by the
   developer: a played game's main line must always be the moves played.
   Variations stay, in memory and in the session file, never in the
   games database.)

Right: **tabs at full height** (revised 2026-11-12: Explain was a pane
below the tabs, which left too little room for either): PGN, Explorer,
All Games, Explain (always last).

- Explain: the latest answer; its header holds the "Explain this
  position" button (Stop while running). An explanation keeps streaming
  while another tab is shown.
- Explorer: two sources only, Personal and Master; no distinction by
  color (developer, 2026-11-12): personal games count both colors
  together.
- All Games: filter bar (toggle, clear) and Sync, with a confirmation.

## Trees

- A **tree** holds one game and your variations in it. Two kinds:
  **played-game trees** (a synced or master game: its moves are the
  main line, with players and result) and **analysis trees** (from the
  start position, no players).
- At most **10 trees**. Opening an 11th is refused with a message
  ("10 trees open: close one to open another."); nothing is closed
  automatically. The last tree cannot be closed.
- Games are never merged: opening a game opens a new tree, or switches
  to its tree if already open. All Games opens it at its final
  position; the Explorer at the searched position.
- Playing a move on the board adds to the current tree (as a variation
  when off the main line); it never opens a tree.
- The tree selector is a dropdown showing the current tree's label
  (`<white> (1850) vs <black> (1987), 1-0`, or `Analysis 2`) and the
  count.
- **Restored on restart:** the open trees, their variations, flip and
  current move are saved in the data folder and reopened at startup.

## Engine

Superseded (2026-11-24) by stockfish-embedded-v1.md: the official
Stockfish is embedded, with its network; no engine is found, chosen or
downloaded. The text below is v1 history.

- **Native Stockfish, installed by the user** (e.g. with winget); not
  bundled. Aio64 talks UCI to it as a child process, started by its
  full executable path (set in Settings), never through a shell.
- **Engine download** (developer, 2026-11-12, as En Croissant does; to
  be planned after step 9): Aio64 can download Stockfish from its
  official GitHub releases into `engines/` in the data folder, checked
  against a SHA-256 kept in Aio64, choosing the fastest build the CPU
  supports. Offered on first run when no engine is found, and in
  Settings -> Engine. Never bundled (GPLv3: downloading at the user's
  request from the official source is not distribution by us). Other
  engines possibly later. Pinned: each Aio64 release names one
  Stockfish version and its checksums; a newer Stockfish comes with a
  newer Aio64 (for the first version; may be revisited). To check before publication: the Store
  policy on downloading code.
- **One engine** for all trees, analyzing only the current position:
  moving or switching trees stops the search and restarts it there.
- Infinite analysis, MultiPV 3, every depth shown.
- Best results per position are kept in memory, so returning to a
  position shows its earlier lines at once.

## Explain

- **API:** the OpenAI-compatible chat completions API only, configured
  by base URL, model and key. This covers OpenAI, OpenRouter, local
  servers (Ollama, LM Studio), and other providers' compatible
  endpoints.
- **No credit card, ever** (developer, hard rule, 2026-11-12): only
  endpoints usable without one are tested and documented (local Ollama,
  Google AI Studio's free tier, OpenRouter's free models).
- **Rendering:** the answer is Markdown, rendered with
  mikepenz/multiplatform-markdown-renderer (Apache-2.0). The model's
  reasoning, when sent, shows above the answer in a foldable block
  ("Thought for N seconds"), as in DeepSeek's chat.
- **No history:** each click sends one request (system prompt plus one
  user message) and shows the answer in the Explain pane, replacing the
  previous one. Aio64 is not an MCP client.
- **Depth:** Explain waits until the current position has been analyzed
  to depth 20, or uses a deeper result already computed. The button is
  busy meanwhile.
- **User message:**

  ```
  Explain this position (<tree label>, after <move>).
  FEN: <fen>
  Stockfish <version>, depth <n>
  1) +0.42  e4 e5 Nf3 ...
  2) ...
  3) ...
  ```

  When the game is over in the position, the engine block is replaced
  by the outcome (e.g. "Checkmate").
- **System prompt** (agreed 2026-11-12):

  ```
  You are a chess coach. Explain the position in plain English for a
  club player: the plans, the threats, and why the engine's best move
  is best. Ground every claim in the engine lines given; never invent
  variations or evaluations. Be concise.
  ```

## Settings screen

A screen inside the main window, in place of the analysis, not a
separate window; "← Back" returns (developer, 2026-11-12). One tab per
section (Engine, Explain, Accounts). No Save button: every change
applies at once; text fields shortly after typing stops.

- **Engine** (superseded 2026-11-24: four engine options instead, see
  stockfish-embedded-v1.md): chosen from a list of the UCI engines Aio64 finds on this
  PC (PATH, winget's folders, Program Files, Downloads), each shown by
  the name it reports. Only files named like a known engine are
  started, never an arbitrary .exe. "Other..." (the file picker) is a
  last resort; users are never asked to navigate hidden folders such as
  %LOCALAPPDATA% (developer, 2026-11-12).
- **Explain:** base URL, model, API key. The key is stored in **Windows
  Credential Manager**, never in a file; the other two in the data
  folder.
- **Accounts:** add Lichess and Chess.com usernames (checked on the
  site). Each account is listed once, with a red Delete button and a
  confirmation, since deleting it deletes that account's database
  (revised 2026-11-12: no separate danger-zone box, which listed the
  accounts twice).

## Your games

- Public finished games only, by username; no site token or password.
  Nothing is ever written to Lichess or Chess.com.
- **One SQLite file per account** (superseded 2026-11-24 by
  one-games-db-v1.md: one file for all accounts, `games.sqlite`).
  Adding an account adds a file; deleting it deletes the file; a sync
  of one account touches only its file.
- **Manual sync** (the Sync button, with a confirmation), never
  automatic. Incremental: Lichess from the last synced game; Chess.com
  only the monthly archives not yet complete locally.
- **All Games:** every account's games, newest first, in the common
  game row (see "Game rows"). Filters, each narrowing the list: account,
  opponent (part of a name, ignoring case), color played, result for the
  account, termination, speed (bullet, blitz, rapid, classical, daily,
  from the time control), rated or casual, date range, standard or
  thematic (custom start position).
- **Explorer, personal source:** the moves played from the board's
  position across all accounts combined, each with a game count and a
  results bar from White's side (White won, drawn, Black won).

## Game rows

One row for every list of games (All Games, Explorer Personal, Explorer
Master), the same columns at the same widths (developer, 2026-11-12;
replaces the row from the account's side):

1. **Your result:** a small square, no text: filled bright green won,
   filled bright red lost, hollow grey outline drawn (a filled dark
   grey was hard to tell from the green). Only on games one of your accounts played; on any
   other game there is no square, but the column keeps its width.
2. **Date:** `2024-05-12`; for master games as far as the PGN date is
   known (`2024` when month and day are `??`).
3. **White (rating)**, 4. **Black (rating)**: your account's name in
   bold.
5. **Result,** neutral: 1-0, ½-½, 0-1.
6. **Where:** master games, the event; your games, site and speed
   ("Lichess · Blitz", "· thematic" for a custom start). Cut to fit.

Why neutral with a separate square: a result written from White's side
next to a mark of your own result makes you translate between the two
(when you are Black and White won); the square answers "did I win"
alone, the rest of the row says what happened.

Long-term direction (developer, 2026-11-12, not v1 scope): Aio64
becomes a general chess database application; your games will be
imported into a database you choose, like any other games. Hence one
neutral row rather than one per source.

## Master database

Superseded (2026-11-24) by master-book-v1.md: the master database, its
build tasks and master games are removed; the Explorer's Book source
reads an engine book instead. The text below is v1 history.

- **Every game kept, indexed at every ply**: the Explorer works at any
  position, and any game can be listed and opened. Estimated 3-4 GB
  and about an hour to build for a collection of about 864k games.
- **Explorer, Master source:** the same move list as the personal
  source (count, results bar), plus the games reaching the position.
- **Built by a Gradle task** from one or more PGN files, plain or
  zstd-compressed (read without unpacking). The app never writes to it.
- **Append:** a Gradle task adds further PGN files (e.g. a new monthly
  issue) without rebuilding. **Duplicates are skipped**: a game with the
  same players, date, result and moves as one already stored is not
  added; the task reports how many were skipped.
- Both tasks run while the app is closed.

## Data folder

- **Development:** `data/` at the repository root, gitignored. The
  Gradle tasks (`:desktopApp:run`, the master tasks) pass it explicitly
  as a system property (`-Daio64.dataDir=...`).
- **Installed:** with no such property, `%LOCALAPPDATA%\Aio64`
  (revised 2026-11-24 by the developer:
  `%LOCALAPPDATA%\io.github.cigizeta.aio64`, the app's reverse-domain
  identifier; Local, not Roaming). Aio64 never guesses whether it is in
  development.
- Holds: the account databases (now one games database,
  one-games-db-v1.md), the master database (removed), the saved trees,
  and the settings except the API key.

## Distribution

- Possibly the **Microsoft Store**, later. Compose Desktop packages as
  MSI; to verify whether the Store accepts an MSI (believed so), before
  planning packaging. If MSIX is used, Windows redirects writes under
  `%LOCALAPPDATA%` into the package's private folder: no change needed
  in Aio64.

## Version

Frozen at `3.1.4` forever, after Greek pi (developer, 2026-12-18): there
are no releases, so nothing to count. One version everywhere, set in
gradle.properties. Android's `versionCode` is frozen too, at 261200, the
value of the last calendar version (26.12.0), since Android refuses to
install a lower one over it. Supersedes CalVer `YY.MM.N` (2026-11-12).

## Out of v1

- Android: removed from the repository (drop-android-v1.md); a phone
  version would be a separate, lighter design.
- FEN input, PGN import into the app, adding your own games to the
  master database.
- Chat or follow-up questions in Explain.
- Direction after v1 (developer, 2026-11-12): Aio64 becomes a real
  database application in the manner of Scid; in v1 the master
  database is built only by a resumable Gradle task.

## Opening names

The Explorer shows the current position's opening name above its moves,
looked up by position in Lichess's openings list (CC0, about 3,500
entries), bundled with the app. Nothing is stored per game.

## Open

None.
