# Calculation: trying moves in an ongoing game

Status: approved (developer, 2026-12-29). Steps 1 and 2 written; to be tested
and checked by hand (step 3).

## Why

- A click on a move in the Explorer, in an ongoing game, puts that move on the
  board and asks to send it or take it back. Reading a table must not propose
  a move.
- There is no way to try out lines in an ongoing game. The in-game analysis
  was built and dropped on 2026-12-01; this is a smaller thing: no engine, no
  tree, nothing kept.

## What it does

**The game's board**

- The Explorer's rows are only read: a click does nothing, and nothing makes
  them look clickable. Moves are made on the board alone, confirmed as now.
  The same on every other board, Calculation and Analysis included, to avoid
  confusion (developer, 2026-12-29).
- ☰ gets a first item, "Calculate". As the rest of ☰, it is not available
  while a move or a draw offer waits for an answer, nor while something is
  being sent, nor once the game is over.

**Calculation**

- It starts from the position shown, whichever it is, on either side's turn.
  The tab that was open stays open.
- Top bar: back arrow, the ongoing games' postcard, "Calculation".
- The board is brown, as every board where nothing is sent. The players'
  names stay; the clocks go, since they could be out of date.
- Both sides' moves are played, with no confirmation. Nothing can be sent.
- One line, no variations: back and forward along it. A different move
  replaces everything after it, without asking.
- PGN tab: the game up to where it was left, in bold as always, then the
  calculated moves, not bold.
- Explorer and Wikibook: on, to be read.
- Notes: read, never edited or deleted.
- Off: Stockfish (its chip stays, empty and greyed), Ask AI, Game review,
  Proofread, Copy PGN and Copy FEN. ☰ has only the move sounds.
- The opponent's move is not shown until the user goes back.
- The top bar's arrow, Android's Back and Esc return to the game, at the
  position it was left at, or at the new one if the opponent has moved
  meanwhile and the last position was shown. The line is discarded. It is
  not kept in the session either: a restart opens the game.

Fair play: Lichess allows opening books and explorers in correspondence, and
no engine. Everything that could reach an engine is off here, as in the game.

## How

The calculation is a `GameTree` of its own, a copy of the game's moves up to
the position shown. The game's tree is never touched, so no calculated move
can ever be sent or saved.

### Step 1: the state, with tests

`GameTree`:

- `calculatedFrom: Int?`: the number of the game's own moves at the start of
  the line; null on every other board.
- It joins the table of what a board allows: engine no, copying no, books
  yes, AI and own analysis no. The three properties change with it.

`AnalysisState`:

- `calculation: GameTree?`, and `tree` returns it when there is one, else
  `trees.current`. It is never in `trees`, so the session and the boards'
  list do not see it.
- `calculate()`: nothing unless the game is live and not over, with no
  `pendingMove`, `asking` or `outgoing`. Builds the copy (same start, headers,
  `ref` and flip; `live` null) and closes ☰'s card.
- `leaveCalculation()`: back to the game. `portraitBack()` calls it before it
  thinks of the lists. `showTab()` and `showBoard()` drop the calculation too,
  so that a tapped notification or any other board opened ends it.
- `canMoveHere()`: true in a calculation.
- `play()`: in a calculation, the current move's other continuations are
  deleted first. A move played before `calculatedFrom` that is not the
  game's own lowers it, so that bold stays true to the game.
- `reviewKey()`: null in a calculation. The copy keeps the game's `ref`, for
  the players' strips, and must not pass for a finished game (Mark as
  studied, Open on Lichess, reviews).
- `editNote()`: nothing in a calculation.

With `live` null, the game's stream closes by itself, as when another board is
opened, and opens again on return: that brings the opponent's move. Neither
app's code changes.

Tests, in a new `CalculationTest.kt`:

- entering from the last position, from an earlier one, on the opponent's turn;
- refused with a move waiting, while sending, and once the game is over;
- both sides' moves, none becoming `pendingMove`, `onLiveMove` never called;
- a different move replaces the rest; the same one keeps it;
- `calculatedFrom` lowered by a move played earlier in the game;
- the game's tree unchanged on return, by Back and by opening another board;
- the opponent's move and the game's end arriving meanwhile, seen on return;
- engine, copying, AI, paste, review and note editing refused; books allowed;
- the session saved meanwhile holds the game alone.

### Step 2: the screens

- `PortraitScreen.kt`: title and postcard; the playing board's tabs (the same
  ones enabled, the open one kept on entering and leaving); "Calculate" in
  `PlayCard`, above Offer draw and a rule; no rule above the sounds when ☰ has
  nothing else. The board's color and size, the empty evaluation bar and the
  greyed chip follow from step 1.
- `PgnText.kt`: not bold after `calculatedFrom`.
- `ExplorerTab.kt`: no clickable rows, on any board (done before step 2).
- `NotesTab.kt`: no Edit, Delete or Compare in a calculation.
- `PlayerStrip.kt`: nothing to do, there is no clock without `live`.

### Step 3: check by hand, on Windows and on the phone

1. Click a move in the Explorer, in an ongoing game and on the Analysis
   board: nothing happens.
2. ☰, Calculate: brown board, "Calculation", names without clocks.
3. Play both sides on the board; step back and play
   another move: the rest is replaced. The PGN tab shows the moves not bold.
4. Back: the game as it was left, blue, with its clocks.
5. In the game, a move still asks for confirmation, as before.

## Decided

1. **A notification while calculating: yes** (developer, 2026-12-29). If the
   opponent moves meanwhile, Aio64 notifies it, as for any game not on the
   board. The calculation itself does not change.
2. **The symbol beside "Calculate" in ☰: a small tree of moves**, two `/\`
   joined, the second hanging from the first (the developer's idea,
   2026-12-29); to be judged on the screen. The branches point down: upwards
   they would be a devil's horns, as the first TV symbol had. Not the
   magnifying glass, which means the Analysis board; an abacus needs too much
   space.
