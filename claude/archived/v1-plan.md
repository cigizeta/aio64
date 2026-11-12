# v1 -- implementation plan

**Superseded (2026-11-12), see mentes-v1-design.md.**

Status: draft (2026-11-07), awaiting approval. Not started: no
implementation until the developer says so.

Implements analysis-screen-v1.md (the design) within roadmap-v1.md
("v1"). Windows only; `androidApp` stays dormant (not built or tested in
v1), and `shared`'s Android target is left as it is.

Each step ends with a check on Windows (`./gradlew :shared:jvmTest`, and
`./gradlew :desktopApp:run` where there is something to see) and a
commit by the developer, before the next step starts.

## Where code goes

- `shared/commonMain`: chess rules, the move tree, PGN writing, engine
  output parsing, the AI request and stream parsing, all UI.
- `shared/jvmMain`: what needs the JVM or Windows: starting the engine
  process, finding engines on disk, the file dialog, the settings and
  session files, the HTTP engine for the AI client.
- `desktopApp`: the window, its size and position, `Ctrl+N` and other
  window-level keys.

## Step 0 -- Clean up the old direction

- Remove the Lichess client and its token: `lichess/` (client, models,
  rules), `settings/TokenStore.kt`, `FileTokenStore.kt`,
  `KeystoreTokenStore.kt`, `ui/GamesScreen.kt`, the token part of
  `ui/SettingsScreen.kt`, `lichess/LichessTest.kt`, and their
  dependencies if nothing else uses them.
- Keep the chess rules (`chess/`), their perft tests and the board
  (`ui/board/`). `App.kt` shows the board alone for now.
- Check: `./gradlew :shared:jvmTest` passes; the app starts with an
  empty board.

## Step 1 -- The move tree

- `chess/GameTree.kt`, replacing `Line.kt`: nodes with a move (SAN and
  UCI), the position after it, children in order (the first is the main
  continuation), a comment, move and position symbols (NAG numbers),
  arrows and coloured squares, and a map of explanations per model.
- Operations: play a move (existing child, or a new variation, never a
  dialog), go to a node, delete a variation, promote one level, promote
  to main line, delete all moves after a node, set comment, set
  symbols, set arrows and squares.
- Undo and redo: every operation is a command with its inverse, on an
  undo stack; a new edit clears the redo stack.
- PGN writing (`chess/Pgn.kt`): main line, nested variations in
  parentheses, comments in braces, NAGs as `$n`, arrows and squares as
  Lichess-style `[%cal ...]` / `[%csl ...]` comment commands.
- Tests: each operation and its undo; promoting and deleting in nested
  variations; PGN output on hand-written trees.

## Step 2 -- Board and Moves panel

- Board: legal moves of the selected piece shown as dots, rings on
  captures; arrows and coloured squares drawn (right-drag for an arrow,
  right-click for a square, as on Lichess); the rest as in M2.
- Navigation bar (`|<  <  >  >|`, flip) and arrow keys.
- Moves panel: the tree as inline text with variations in parentheses,
  comments and symbols in place, wrapping; click to jump; current move
  highlighted; right-click menu with the tree operations, comment and
  symbols.
- New game (button and `Ctrl+N`), asking "Discard the current game?"
  unless the game is empty. Copy as PGN. Undo and redo (`Ctrl+Z`,
  `Ctrl+Y`).
- Check: play and edit a game with variations, comments, symbols and
  arrows; undo everything; copy the PGN and open it in Lichess's
  analysis board to confirm it reads back correctly.

## Step 3 -- The engine

- `engine/Uci.kt` (commonMain): building commands, parsing `info` lines
  (depth, MultiPV index, score in cp or mate, PV in UCI) and
  `bestmove`. Score converted to White's point of view; PV converted to
  SAN with our rules.
- `engine/EngineProcess.kt` (jvmMain): start the `.exe` with
  `ProcessBuilder` (the real path, no shell), `uci`/`uciok`,
  `setoption` for threads (half the cores) and a moderate hash,
  `isready`, `ucinewgame`; on each position change `stop`, then
  `position ... moves ...` and `go infinite` with `MultiPV 3`. Stale
  `info` lines from the previous position are discarded.
- Engine panel: three lines (eval, depth, SAN moves), "Checkmate, White
  wins" / "Stalemate" at game end, "No engine" with a link to Settings.
- Evaluation bar left of the board, following the flip; fill on a curve
  (as on Lichess), full at mate, middle at stalemate.
- Tests: `info` parsing (cp, mate, negative mate, bounds), the sign flip
  for Black to move, PV to SAN.
- Check: the lines follow the board while stepping through a game; the
  bar matches the best line.

## Step 4 -- Settings > Engine, settings file

- `settings/SettingsStore.kt` (jvmMain): `%APPDATA%\Mentes\settings.json`,
  atomic write, owner-only ACL (best effort, a warning if it fails).
- Engine screen: current engine; "Found on this PC" (PATH, winget's
  folders, Downloads one level deep, `stockfish*.exe`), each candidate
  checked before listing; Browse with the native file dialog filtered to
  `.exe`; the check with its plain messages (zip chosen, crash at start,
  not UCI, no answer).
- Check: on the development PC, the winget Stockfish is suggested and works; a zip
  and a random `.exe` give their messages.

## Step 5 -- The AI client and Settings > AI

- `ai/ChatCompletions.kt`: one OpenAI-compatible `POST
  {base}/chat/completions` with `stream: true`, parsing the SSE stream
  into text deltas; reasoning hidden (`reasoning_content` ignored, a
  leading `<think>...</think>` stripped); `finish_reason` kept, so
  `length` shows as "truncated". `GET {base}/models` for the model list.
- Ktor client (dependency checked for the current version when added);
  timeouts: 60 s to the first byte, 60 s of stream silence, no overall
  deadline.
- Errors mapped to plain messages: unreachable, key rejected (401/403),
  quota or rate limit (429), model not found (404), other HTTP errors
  with the server's message.
- AI screen as in `agents`: endpoint list (label, base URL, key),
  detected Ollama as "(detected)", Add/Edit with validation and the
  `/v1` hint, Test connection, model dropdown (any model).
- Tests: SSE parsing (deltas, `[DONE]`, reasoning fields, finish
  reasons), `<think>` stripping, endpoint validation.
- Check: the local Qwen through Ollama and Google AI Studio's
  OpenAI-compatible endpoint both list models and pass Test connection.

## Step 6 -- Explain

- The crafted message and the system prompt (English; the format; White's
  point of view; rely only on the given engine lines).
- Explain: lock the board (overlay over board, Moves and navigation,
  keys included), wait for the live engine to reach depth 20 (not at
  checkmate or stalemate), send, stream into the panel, store on the
  node under the model's name. Stop cancels; failures and timeouts show
  a message and store nothing; the board unlocks in every case.
- Panel: the node's explanations with a switch per model ("qwen3:8b |
  gemini-flash"), Markdown rendered; "Explain with <model>" only when
  the selected model has not explained this node.
- Tests: the crafted message for a normal position, Black to move, mate
  and stalemate; the per-model rule.
- Check: Explain with Qwen, then with Gemini, on the same node; Stop in
  the middle; a wrong key; stepping back to an explained node.

## Step 7 -- Window and last session

- Layout: left row (Analysis, Settings, About), top bar with New game
  and the panel toggle, the centre column, the right panel; draggable
  borders; light theme.
- `session.json`: the whole tree with annotations and explanations, the
  current node, flip, window size and position, panel open and width.
  Saved shortly after each change (debounced) and on exit, atomically;
  restored on start. A missing or unreadable session starts a new game
  (and keeps the bad file aside as `session.json.bad`).
- About dialog: version, AGPLv3, the cburnett piece set's attribution
  (its exact license checked against its source), Stockfish as a
  separate GPL program.
- Check: annotate a game, close, reopen: everything is back; kill the
  process mid-session: at most the last moment is lost.

## Dependencies to add (each checked for version, KMP support, license)

Ktor client (with an engine for the JVM) and kotlinx.serialization for
the AI client and the JSON files; a Compose Multiplatform Markdown
renderer for explanations (as in `agents`; a minimal own renderer if
none fits).

## Out of v1

Tabs, FEN input, saving and opening games, the database, Explorer and
Games tabs, MCP, a chat, other themes, other languages, Android.
