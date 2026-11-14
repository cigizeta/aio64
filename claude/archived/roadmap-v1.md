# Mentes -- Roadmap v1

**Superseded (2026-11-12), see mentes-v1-design.md.**

Status: direction agreed in discussion (2026-11-07); design of step 1
not started.

Supersedes lichess-client-design-v1.md and lichess-client-plan-v1.md:
Mentes is no longer a Lichess correspondence client.

## What Mentes is

A chess database application, in the spirit of ChessBase: databases of
games, search, an analysis screen with engine, opening book and AI
explanations. Lichess and Chess.com are import sources, next to PGN files.

## Ground rules

- **No login anywhere.** Lichess and Chess.com games are imported by
  username only, through their public APIs. No tokens, no live games.
- **Finished games only.** Site imports take finished games only (Lichess
  `status`, Chess.com archives hold only finished games). PGN imports skip
  games with `[Result "*"]` by default and report how many were skipped.
  This protects against accidents, not against a determined cheater.
- **Any AI provider, through any API key.** One client for the
  OpenAI-compatible Chat Completions API, configured by base URL, API key
  (may be empty) and model name, saved as named profiles. Behind an
  interface, so a native adapter (e.g. Anthropic) can be added later. The
  developer uses a local Qwen and the Google AI Studio free tier; others
  may use a paid key.
- **The AI is grounded in the engine.** It receives the FEN, the moves so
  far and Stockfish's lines, and turns them into words; it never
  calculates on its own.
- **API keys** are stored like secrets: never in the repository, never in
  the app package.
- **Plain HTTP only to localhost or private LAN addresses** (192.168.x,
  10.x, 172.16-31.x); anything else must be HTTPS.
- **Free does not mean abusable** (developer, 2026-11-07). Lichess and
  Chess.com are used for importing only, never per move or in the
  background: no Lichess explorer, no cloud evaluation, no polling. One
  request at a time; on HTTP 429, wait (Lichess asks for a full minute)
  before retrying; Refresh fetches only newer games; an honest
  User-Agent (`Mentes/<version>` plus the repository URL).
- **Never a paid service operated by others.** "Cloud" means the
  developer's own server.

## v1 -- Windows, analysis only (developer, 2026-11-07)

The first version has **no database and no tabs**: a single analysis
board starting from the initial position, with live engine, moves with variations, and an
Explain button that explains the current position and stores the
explanation; no chat (analysis-screen-v1.md). No import, no
Explorer, no Games tab, no FEN input (dropped for now).

The rest of step 1 follows after v1.

## Step 1 -- Windows, the full app

Verified on Windows only. Compose Desktop may also run on macOS and Linux;
untested, but no Windows-only code in `shared`.

- **Databases**, each a SQLite file. "My games" is an ordinary database.
- **Import always into a database**, existing or created in the import
  dialog ("New database...").
  - Lichess and Chess.com by username, with filters (time control, time
    period). The database remembers its sources and their last import;
    "Refresh" fetches only newer games. The site's game id prevents
    duplicates.
  - PGN files; duplicates detected by a fingerprint of players, date,
    result and moves.
- **Search** within one database (header search first; position search
  to be decided).
- **Analysis screen**: board, moves, engine lines, opening book, AI
  explanations.
- **Stockfish** installed by the user, talked to over UCI.

Design rules that keep steps 2 and 3 open:

- Shared building blocks (board, moves, engine, book, explain) as
  separate composables; only their arrangement differs per platform.
- The UI reaches the data only through a repository interface, never
  SQLite directly, so a remote source can be plugged in later.
- Importers, PGN, chess rules and the AI client live in `shared`.

`androidApp` stays in the repository, dormant: not built, not tested,
until step 2.

## Step 2 -- Phone, imported games only

- One local database of games imported on the phone (Lichess, Chess.com,
  possibly PGN). Management limited to importing and bulk deleting; games
  are not editable.
- The analysis screen, phone layout:

  ```
  engine: 1-2 lines, tap to expand
  board (full width)
  navigation bar, always visible
  tabs: Explorer | Moves | Chat
  ```

  As the desktop (analysis-screen-v1.md), with the chat as a tab instead
  of a side panel; the Explorer explores the phone's own database. Moves
  is the default tab. Explanations belong to a position, are cached
  per position, and are shown again when stepping back to it.
- The AI from the phone: a cloud profile, or the PC's Qwen over the LAN.
- To decide then: Stockfish bundled per ABI, or engine lines from the PC.

## Step 3 -- Phone as viewer of the developer's own server

- A Mentes server, hosted by the developer: on the LAN, possibly reached
  from outside through a tunnel. Leaning towards a headless `server`
  module (same Kotlin code, no UI) that the desktop app can also start.
- The phone sends searches and requests; the large databases and their
  position index stay on the server. One copy of the data, so no sync.
- Pairing (code or QR shown by the server, token stored by the phone) and
  a versioned API from the start.
- Engine and AI could run on the server too, sparing the phone.

## Open questions (step 1)

1. Scale: are master databases with millions of games a goal?
2. Editing: own comments, variations and annotation symbols, saved in the
   database? (AI game reviews as PGN comments would rely on it.)
3. Position search: needed in step 1 anyway, since the Explorer explores
   our own databases only (analysis-screen-v1.md); still to decide
   whether it is also offered as a search.
4. `[Result "*"]` games: never, or allowed per import (opening and study
   files)?
5. Position editor and free board: allowed, given finished games only?
6. Variants (Chess960, ...) or standard chess only? All time controls?

## What carries over

From M1 and M2: the module layout, the chess rules with perft tests, the
cburnett board, the game screen's move input. To add: PGN parsing.
Dropped: the Lichess token and its `board:play` check, playing (M3),
seeks (M4).
