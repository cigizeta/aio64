# Analysis screen -- design v1

**Superseded (2026-11-12), see mentes-v1-design.md.**

Status: v1 design agreed in discussion (2026-11-07); next, the v1
implementation plan.
Part of roadmap-v1.md ("v1", Windows).

## v1 scope (developer, 2026-11-07)

- **A single analysis board**, starting from the initial position. No
  tabs, no FEN input, no database (so no Explorer or Games tab).
- **Moves with variations**: playing a different move keeps both lines
  as a tree.
- **Live engine** on the current position: **3 lines, MultiPV 3**,
  fixed. Evaluations always **from White's point of view** (+ White
  better, mate as #3 / #-3), in the panel and in the crafted message;
  UCI reports them from the side to move, so Mentes flips the sign when
  Black is to move. An **evaluation bar** at the left of the board shows
  the best line's evaluation (White's share from the bottom, following
  the board's orientation when flipped). The engine **always runs**: no
  pause toggle.
- **Board input** as in M2 (click-click and drag, promotion picker,
  last-move highlight, flip), plus **legal moves shown** when a piece is
  selected: dots on target squares, rings on captures.
- **Full editing of the one game** (developer: "almost everything we can
  imagine, for one game"):
  - Variations: delete; promote one level or to main line. Playing a
    move where a continuation exists always creates a variation (as on
    Lichess, no dialog).
  - Delete all moves after a move.
  - Annotations: text comments after a move; move symbols (!, ?, !!,
    ??, !?, ?!); position symbols (+=, ±, =, ∞, ...); board arrows and
    coloured squares.
  - Undo and redo for all of the above.
  - Copy the game as PGN (with variations and annotations).
  - **New game** (top bar, `Ctrl+N`), like the old Notepad's New: it asks
    "Discard the current game?" (Discard / Cancel) before clearing, since
    the session file would otherwise overwrite it. **No saving or opening
    of games in v1**: saving invites opening, and a PGN file can hold
    many games, which is database territory. Copy as PGN is the way out.
  - **Moves panel inline, with parentheses**, as PGN:
    `1. e4 c5 2. Nf3 (2. c3 d5) 2... d6`, comments and symbols in place,
    wrapping like a paragraph. Clicking a move jumps to it; the current
    move is highlighted.
  - Not in v1: deleting the moves before a move, and pasting a PGN, since
    both would bring a start other than the initial position.
- **No chat.** An **Explain** button gives the explanation of the current
  position, which is then stored. Not pretending the impossible: a long
  conversation does not fit a local model's context, and is costly on a
  free tier; a single explanation per position always fits.

## Window structure (VS Code inspired, simplified)

```
+--+--------------------------------+----------------------+
|  | top bar                [panel] | <- toggle            |
+--+--------------------------------+----------------------+
|An| engine lines (1-3)             | Explanation          |
|  +--------------------------------+                      |
|  |                                | 5...a6 is the        |
|  |            board               | Najdorf: Black       |
|  |                                | prepares ...e5 and   |
|  |                                | keeps b5 ...         |
|  +--------------------------------+                      |
|  |  |<   <   >   >|   flip        |                      |
|  +--------------------------------+                      |
|  | Moves                          |                      |
|⚙ | 1. e4 c5 2. Nf3 d6 ...         | [Explain]            |
+--+--------------------------------+----------------------+
```

- **Left row of buttons**: Game analysis; Settings at the bottom. (The
  Database view comes with the database.)
- **Explanation panel** on the right, shown or hidden by a toggle at the
  top right, as in VS Code. Probably a thin top bar inside the window,
  under the normal Windows title bar, rather than a custom title bar;
  decided during implementation.
- Borders between panels draggable.
- **Light theme only** in v1.
- The centre column is the same arrangement as the future phone layout
  (roadmap-v1.md, step 2), so the building blocks are shared.

## Explain

- Acts on the **current position**. Uses the **live engine**, already
  analyzing it: Mentes waits until the live analysis reaches **depth 20**
  (immediately, if it already has), then sends **one request**: system
  prompt plus the crafted message below. No conversation history.
- While waiting for depth 20 and for the answer, the panel says so, and
  **the board is disabled**: board, Moves and navigation (keys
  included) are dimmed under a light overlay and accept no input, so the
  position cannot change under the request. A **Stop** button in the
  panel cancels the request and re-enables everything; nothing is
  stored.
- **Timeouts**, so the board is never locked for good: the request fails
  (shown as a plain message, nothing stored, board re-enabled) if the
  endpoint does not start answering within 60 seconds, or if the stream
  then stays silent for 60 seconds. No overall deadline: a long answer
  that keeps streaming is fine.
- **Checkmate and stalemate can be explained too**: a good model can still
  give insights (how the mate came about, what went wrong). There are no
  engine lines there (Stockfish answers at once with no move, and never
  reaches depth 20), so Mentes does not wait for the engine and the
  crafted message says "Checkmate, White wins" or "Stalemate" in place
  of the engine lines. The engine panel says the same; the evaluation
  bar is full (mate) or at the middle (stalemate).
- No limit on waiting for depth 20 (Stockfish is fast); Stop is the way
  out. If the engine process dies meanwhile, Explain fails with a plain
  message.
- **Streamed**: the explanation appears word by word as the model writes
  it.
- **Stored per position**, kept with the last session (see "Settings
  and last session"; later, in the SQLite database): stepping back to an explained position shows
  its explanation again, without a new request. Attached to the node of
  the move tree (the crafted message includes the path to it).
- Each explanation records the **model** (and endpoint) that wrote it,
  shown with it ("by qwen3:8b").
- **Explain again only with a different model**: when the selected
  model has not explained this node yet, an "Explain with <model>"
  action appears; when it has, it does not. **Every model's explanation is kept**: a node
  holds at most one explanation per model, and the panel lets you switch
  between them ("qwen3:8b | gemini-flash"). A failed or truncated answer
  is never stored, so Explain is simply available again. A position without one
  shows the Explain button only.
- **One engine only, the live one.** The AI never runs its own analysis;
  engine facts reach it only as the live lines at depth 20 or more.
- **The AI never changes the analysis**: it adds no moves or variations
  and never moves the board.
- Failures (endpoint unreachable, bad key, quota exceeded, model not
  found, truncated answer) shown as plain messages in the panel, never a
  crash.

### Crafted message

```
Position (Black to move): <FEN>
Moves: <the path from the start to the current position, SAN>
Engine (<engine name>, depth 20):
+0.31  5...a6 6.Be3 e5 7.Nb3 Be6
+0.38  5...Nc6 6.Bg5 e6 7.Qd2 a6
+0.45  5...g6 6.Be3 Bg7 7.f3 O-O

Explain this position.
```

Explanations, like the whole UI, are in **English only**; no
internationalization. The system prompt explains this format and tells the model to rely only
on the engine lines given, never presenting other lines as calculated.

## About dialog

Reached from next to the Settings button: Mentes's version, its license
(AGPLv3), the attribution the cburnett piece set's license requires
(exact license checked in the plan), and a note that Stockfish is a
separate GPL program installed by the user, not bundled.

## Settings and last session

Remembered between runs, in `%APPDATA%\Mentes\` (owner-only):

- **Settings** (`settings.json`): engine path, AI endpoints, selected
  model.
- **Last session** (`session.json`): **everything**, so Mentes reopens
  where it was left: the move tree with variations and annotations, the
  explanations (with their models), the current move, board flipped or
  not, window size and position, explanation panel open or closed and
  its width. Saved on exit and also shortly after each change, so a
  crash loses almost nothing; written atomically (temporary file, then
  rename). This is one game in a file, replaced each time, not a
  database.

## Settings > AI

As in the developer's `agents` project, simplified:

- A list of endpoints: label, base URL (OpenAI-compatible, up to `/v1`),
  API key (may be empty). One is selected.
- A local Ollama is detected automatically and listed as "(detected)".
- Add / Edit form with validation (`http`/`https`, a host, no
  duplicates); hint when the URL does not end in `/v1`. Test connection:
  reachable with N models, key rejected, unreachable.
- Model: a dropdown from the endpoint's `GET /v1/models`. Any model may
  be chosen (no curated table: a single explanation always fits).
- Stored in `%APPDATA%\Mentes\settings.json`, readable only by the user;
  keys in plain text, protected by the file permissions.

## Settings > Engine

One engine in v1.

- **Current engine**: name (as the engine reports it) and path, or "No
  engine" (then the engine panel and Explain say so and point here).
- **Found on this PC**: suggestions found automatically when the screen
  opens, in a few known places only, never the whole disk: the `PATH`,
  winget's folders (`%LOCALAPPDATA%\Microsoft\WinGet\Links` and its
  packages), `Downloads` and its subfolders one level deep, matching
  `stockfish*.exe`. Each candidate is checked before being listed; one
  click uses it.
- **Browse**: the native Windows file dialog, filtered to `.exe`, opening
  in the most likely folder. No drag and drop.
- **Check** of every chosen file: start it, send `uci`, wait a few
  seconds for `uciok`. Plain messages for: success (engine name), a zip
  archive chosen, a crash at start (build too new for this CPU), not a
  UCI engine, no answer in time.
- Engine options (threads, hash) not shown in v1: sensible defaults.

## Later (not v1)

- Tabs, one per game; the free board as a tab.
- Explanations saved in the SQLite database instead of memory.
- The database: Explorer (our own databases only, never the Lichess
  explorer) and Games tabs at the bottom, both on a position index.
- The Mentes MCP server and its tools, read-only (board state, engine
  lines, database queries); starting with the app on `127.0.0.1`, a
  preferred port or a free one, a token per run; LAN and pairing in
  step 3.

MCP is not in v1 (developer, 2026-11-07): with no chat and no tools, it
would have nothing to do; it comes with the database.