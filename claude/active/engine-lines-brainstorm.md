# Engine lines always in sight -- Brainstorm

Status: discussion (developer, 2026-12-23), no plan yet.

## The gap

The move list's colors (reviewed moves in their class's color) made it
evident: tapping a move shows no engine feedback. The moves are on the e4
tab, the engine on the chip tab, so one switches back and forth. On
Chess.com the moves and two Stockfish lines are on screen together, which
is why the developer never had this problem there.

## Decided so far

- **The desktop:** no space problem; the engine lines can always be shown
  near the board.
- **The phone, starting idea** (developer, after looking at Lichess's
  app): three Stockfish variations **above the board**, each on **one
  line only** (a fixed-width score, then the moves up to the row's end,
  cut with "..."). About 60 dp, taken from the tab area: the board,
  sized by the screen's width, does not shrink.
- **The chip** leaves the tab row and becomes a button in the bottom bar,
  between < and > (developer's proposal): stepping through moves and
  watching the engine are one activity.
- **No more chip tab** (developer): the rows above the board replace it.
  The tab row keeps e4, the book, W, notes, the robot and the bulb.

- **Lines: 1 to 3** (developer), on both platforms: the Engine setting's
  range drops from 1-5 to 1-3, and the rows above the board are as many as
  the setting. A saved 4 or 5 reads as 3.

- **The chip button pauses and resumes** the engine, showing the depth as
  the chip does today. When playing (a live game), the chip is only its
  box, blank: no depth, no action (developer).

## Rejected along the way

- A review strip with the selected move's score before and after (from
  the position store): the real gap is the engine itself, not the review.
- One variation wrapped on two lines: no room for MultiPV.
- Lines 2 to N behind a tap on the chip: a bad experience (developer).
- N rows, one per MultiPV line, uncapped: no room on the phone.

## Open

2. What the chip tab showed besides the lines (messages such as
   "reviewing games", "Engine failed to start") goes into the rows above
   the board, where the lines would be (proposed).
3. Seven buttons in the bottom bar (Flip, |<, <, chip, >, >|, ☰): about
   55 dp each on a phone, still above 48 dp.
4. Live games: the play board keeps its Play tab (the triangle) as it is,
   clocks and the game's controls (developer: clocks stay where they
   are). The rows above its board collapse (developer): one more way to
   tell the two board modes apart.
5. While the review queue holds the engine: the rows show the chip
   tab's message, "The engine is reviewing games: N waiting."
6. The desktop: the same as the phone (developer), rows above the board,
   the chip in the bottom bar, no chip tab; it replaces the earlier
   "below the board".
