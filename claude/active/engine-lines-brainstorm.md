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

## Rejected along the way

- A review strip with the selected move's score before and after (from
  the position store): the real gap is the engine itself, not the review.
- One variation wrapped on two lines: no room for MultiPV.
- Lines 2 to N behind a tap on the chip: a bad experience (developer).
- N rows, one per MultiPV line, uncapped: no room on the phone.

## Open

1. Always three rows, or the MultiPV setting capped at three on the phone
   (proposed: capped, default 3).
2. What the chip button in the bottom bar does: pause and the depth, the
   engine settings, or both. The full Engine tab may go.
3. Seven buttons in the bottom bar (Flip, |<, <, chip, >, >|, ☰): about
   55 dp each on a phone, still above 48 dp.
4. Live games: no engine (fair play); the rows' space could hold the
   clocks, which the play board shows in its own tab today.
5. While the review queue holds the engine: the rows show the chip
   tab's message, "The engine is reviewing games: N waiting."
6. The desktop's exact layout: the same rows above the board, or below
   it (agreed earlier: below the board, before the phone idea).
