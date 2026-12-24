# Engine lines always in sight -- Plan

Status: implemented, awaiting the developer's check on desktop and phone (2026-12-23). The design and its reasons are
in engine-lines-brainstorm.md; this plan only orders the work.

## What changes for the user

- **Analysis board, phone and desktop alike:** above the board, the
  engine's lines, one row each (score badge, then the moves cut with
  "..."), as many as the Lines setting. Every tab, every move: the
  feedback is always in sight.
- **Lines: 1 to 3** in Settings, Engine (was 1 to 5); default 3. A saved
  4 or 5 reads as 3.
- **No chip tab.** Its slot leaves the analysis board's tab row: six tabs
  (e4, book, W, notes, robot, bulb).
- **The chip moves to the bottom bar, between < and >:** Flip, |<, <,
  chip, >, >|, ☰. It shows the depth, pause bars when paused; a tap
  pauses or resumes.
- **Messages** that replaced the lines in the chip tab ("The engine is
  reviewing games: 2 waiting.", "Engine failed to start: ...",
  checkmate, stalemate, "Analyzing...", "Engine paused") show in the rows
  above the board, in their place.
- **Play board (a live game):** nothing above the board, the rows
  collapse; the symbols line has the analysis board's six places, the
  robot's and the bulb's blank (2026-12-24: the Play tab, the triangle,
  was already gone, but its blank place had stayed after e4); the bottom
  bar is the play board's own, as today.

## Code

1. **EngineOptions:** `LINES = 1..3`; `lines.coerceIn(LINES)` already
   clamps a saved 4 or 5. Default 3 if it is not already.
2. **EngineLines:** the compact mode (one row per line, no tap to play)
   becomes the rows above the board; the `full` mode, two rows per line,
   goes with the chip tab. The paused message no longer tells to "tap the
   chip" or "click the depth square": "Engine paused." A fixed height
   while the engine thinks (as many rows as the setting), so the board
   does not move up and down between "Analyzing..." and the lines.
3. **Portrait layout:** `EngineLines` above the board on an analysis
   board, nothing on a live one.
4. **Landscape layout** (desktop and tablets): the same, above the board
   in the board's column.
5. **Tab row:** `PortraitTab.Engine` is removed, with its `EngineTab`
   (2026-12-24): the same six places on both boards. A saved session
   naming Engine opens Moves, as any unknown tab name does.
6. **Bottom bar:** `EngineTabIcon` (depth, pause bars) moves into
   `BottomBar` between < and >, as a button calling
   `toggleEnginePause`. On a live board it is only its box, blank, with
   no action (the play board's own bottom bar, if it has none, gets the
   blank box for the same layout).
7. **Ask AI's message** "resume it, and wait for depth" stays: the chip
   is still where the engine is resumed.

## Tests

- EngineOptions: 4 and 5 read as 3; 1 to 3 kept.
- By hand: the symbols are at the same places on the Finished and the
  Ongoing board, no gap after e4.
- By hand, phone and desktop: the rows above the board on every tab;
  the count follows the setting; the chip pauses and resumes; the play
  board shows no rows and a blank chip; the review queue's message shows
  in the rows.
