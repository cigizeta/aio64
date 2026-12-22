# Analysis tab -- plan

Follows navigation-redesign-plan.md, which had one board only. The app
lacked an analysis not linked to a finished game; "New analysis" in More
(added 2026-12-22) is replaced by a bottom tab of its own.

## Decisions (developer, 2026-12-22)

- **Bottom tabs, in order: Ongoing, Finished, Analysis, More.** The app
  still opens on Finished (the saved place wins, as today).
- **The Analysis tab remembers its board**: its moves, variations, current
  move and flip, kept across app restarts (session.json). Empty, from the
  starting position, only the first time.
- **A separate board**: opening a finished game no longer touches the
  Analysis board. A finished game opens on its own board, discarded on
  back as today. The phone so holds at most three boards: the Analysis
  board, the finished game being looked at, the live game.
- **Tapping Analysis opens its board full screen**, as the other boards;
  the back arrow (and the system's Back) returns to the tab it was opened
  from.
- **New analysis and Paste PGN/FEN** are in the Analysis board's ☰ (Paste
  leaves the finished game's ☰, which only views). New analysis empties
  the board to the starting position. "New analysis" leaves More.
- No note on the Analysis board (no game behind it), as decided in
  game-notes-plan.md.

## Steps

1. **Model.** `HomeTab` gains Analysis, entries reordered (a saved tab
   name still reads). `Trees`: on the phone, the analysis tree (no
   `GameRef`, not live) and the viewed game (a `GameRef`, not live) are
   kept apart; `openAlone` replaces only a tree of its own kind.
   `AnalysisState.showAnalysis()` makes the analysis tree current
   (creating it if missing) and shows the board; `portraitBack()` returns
   to the tab the board was opened from (`homeTab`, already so).
   Tests: OneBoardTest and PortraitPlaceTest extended.
2. **Session.** The analysis tree saved and restored with the others; a
   session saved before keeps its current analysis as the Analysis board
   when it has no `GameRef`.
3. **UI.** `HomeTabs` in the new order with an Analysis icon (the board
   symbol); tapping it calls `showAnalysis()`. The board's ☰: New
   analysis and Paste on the Analysis board only. More loses New
   analysis. The title stays "Analysis" for both non-live boards.
4. **Desktop** only compiles.

## Progress (2026-12-22)

Steps 1 to 3 written, not yet compiled. `Trees.Kind` (LIVE, GAME,
ANALYSIS); `openAlone` replaces only the board of its kind, `keepAlone`
keeps one of each; `AnalysisState.showAnalysis()`, `newAnalysis()`,
`onAnalysisBoard`; `HomeTab` reordered with Analysis, which never becomes
`homeTab` (`showTab(Analysis)` opens the board). Step 2 needed no code:
the session already saves every tree, and an older session's analysis
becomes the Analysis board through `keepAlone`. Tests: OneBoardTest.

**Changed after trying it (developer, 2026-12-22):** an Analysis bottom
tab that opened a board over the tabs behaved unlike Ongoing, Finished
and More, which are places. The bottom tabs are places only: Ongoing,
Finished, More. The Analysis board is More's first row, "Analysis
board"; Back returns to More. Everything else above stands (a separate
board, remembered; New analysis and Paste on its ☰).

## Settled after discussion

- **No Paste on a finished game's board.** Each board's ☰ acts on that
  board only; pasting there would either act on a board not in view (the
  Analysis board) or put a game-less analysis in the finished game's slot.
  New content is the Analysis board's.
- **No "Analyze from here" for now** (copying a finished game, or its
  position, into the Analysis board so variations survive back). To be
  reconsidered after dog-fooding, if variations on finished games keep
  getting lost.
