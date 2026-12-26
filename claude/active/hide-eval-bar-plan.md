# No evaluation bar while the engine is off or paused

Approved by the developer, 2026-12-25. Written; the tests pass, being dog-fooded.

## Why

Without a result for the board's position, the bar kept its last value. With
the engine paused, stepping through the moves left it showing another
position's evaluation, and nothing said so.

## The rule

The bar is shown only while the engine works for the board. It is hidden:

- while the user has paused the engine;
- while there is no engine: missing, starting, or given up;
- while the queued reviews have the engine.

On every board that has the bar: Post-game analysis, Analysis, and TV
between two bots.

Checkmate and stalemate are the exception (developer): the bar is always
shown there, its value needing no engine.

- The bar's place stays empty, as on the play board: the board does not move.
- With the engine on, a position without a result yet keeps the last value,
  as before, or the bar would blink at every move.
- The engine lines do not change: paused, they show the known lines greyed
  out, always those of the board's position.

## The chip

Approved by the developer, 2026-12-25. Three states, the same on every board:

- **Working:** the depth, 0 at checkmate and stalemate, empty for the moment
  before the first result.
- **Paused by the user:** the pause bars.
- **Off**, for any reason (not allowed, missing, starting, given up,
  reviewing games): the empty box, greyed out, not tappable. A pause is
  remembered: its bars come back when the engine does. At checkmate and
  stalemate too: the chip is about the engine, the bar about the position.

`AnalysisState.engineOff` says it, for the chip and the bar.

## Steps

1. `AnalysisState.evalBarShown`: the rule.
2. `PortraitScreen`: the bar, or its empty place, by it.
3. `EvalBar`: `dimWhenPaused` removed, no longer used.
4. `ReviewStateTest`: paused and resumed, no engine, reviews waiting;
   checkmate and stalemate.

## To check

- Pause and resume on a finished game: the bar goes and comes back, the
  board stays where it is.
- Queue a review, then open an analysis: no bar and a greyed, empty chip
  until the queue is empty. The same with the engine paused first: the pause
  bars come back at the end.
