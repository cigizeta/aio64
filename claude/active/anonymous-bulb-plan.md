# No Game review on the Analysis board, and a tab memory of its own -- Plan

Status: approved and written (2026-12-30); tests to be run, to be tried.

## What it does (developer, 2026-12-30)

- **The lightbulb is grey and cannot be pressed** on a board without a stored
  game: a new analysis, a pasted PGN or FEN. Only stored finished games are
  reviewed, so the tab had nothing to offer but a sentence saying so.
- **Four boards, each with its own rule** for the tab it opens on. The Analysis
  board and the finished games shared one memory, for no recorded reason:

| Board | Opens on |
|---|---|
| Ongoing | always Moves |
| TV | always Moves, its only tab |
| Finished | the last tab used on a finished game |
| Analysis | the last tab used on the Analysis board, never Game review |

- "Finished" is a stored game, by the same test that lets it be reviewed
  (`reviewKey`). A pasted PGN is an analysis, even of a whole game.
- A stored game too short to review keeps its lightbulb: the tab says why.
- A board opened for one of its tabs (a note, a review) still opens there, and
  that board's memory follows.

## Steps

1. **`AnalysisState`:** `finishedTab` beside `analysisTab`; `hasTab(tab)`, which
   tabs the board shown has: one rule, testable, moved from `PortraitTabs`.
2. **`PortraitScreen`:** remembers the two tabs apart; `PortraitTabs` asks
   `hasTab`.
3. **`Session`:** `finishedTab` beside `analysisTab`, kept by the desktop only,
   as before. A session of an earlier version: its tab goes to the Analysis
   board, Game review read as Moves; finished games start on Moves.
4. **Tests:** the tabs of each of the four boards and of a calculation; the
   session's two tabs, and an older session.

The sentence "Reviews are for saved finished games." stays in ReviewViews.kt,
out of reach: its `when` covers every state.

## To check

- `./gradlew :shared:jvmTest`.
- The Analysis board: the lightbulb grey, a tap does nothing, in portrait and
  landscape.
- A finished game left on Game review, then the Analysis board, then a finished
  game: Game review again. Ask AI on the Analysis board does not change it.
- On Windows, both tabs survive a restart.
