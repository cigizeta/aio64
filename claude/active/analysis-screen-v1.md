# Analysis screen -- design v1

Status: v1 design agreed in discussion (2026-11-07); next, the v1
implementation plan.
Part of roadmap-v1.md ("v1", Windows).

## v1 scope (developer, 2026-11-07)

- **A single analysis board**, starting from the initial position. No
  tabs, no FEN input, no database (so no Explorer or Games tab).
- **Moves with variations**: playing a different move keeps both lines
  as a tree.
- **Live engine** on the current position.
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
- The centre column is the same arrangement as the future phone layout
  (roadmap-v1.md, step 2), so the building blocks are shared.

## Explain

- Acts on the **current position**. Uses the **live engine**, already
  analyzing it: Mentes waits until the live analysis reaches **depth 20**
  (immediately, if it already has), then sends **one request**: system
  prompt plus the crafted message below. No conversation history.
- While waiting for depth 20 and for the answer, the panel says so.
- **Stored per position, in memory** for the session in v1 (later, in
  the SQLite database): stepping back to an explained position shows
  its explanation again, without a new request. Attached to the node of
  the move tree (the crafted message includes the path to it).
- Each explanation records the **model** (and endpoint) that wrote it,
  shown with it ("by qwen3:8b").
- **Explain again only with a different model**: when the selected
  model has not explained this node yet, an "Explain with <model>"
  action appears; when it has, it does not. **Every model's explanation is kept** (in memory in v1): a node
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

The system prompt explains this format and tells the model to rely only
on the engine lines given, never presenting other lines as calculated.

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