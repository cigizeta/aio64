# Game review, version 1 -- Plan

Status: plan (2026-12-23), not implemented. The design and its reasons
are in game-review-brainstorm.md, "Decided (2026-12-23)"; this plan only
orders the work. Every constant is a working value (see Constants).
Superseded in part by review-service-plan.md (2026-12-25): the measure is
Elo's formula, not WDL, and there are two passes.

## What version 1 does

Tapping the light bulb (the seventh portrait tab, review-tab-plan.md) on
a board not reviewed opens a dialog: choose Fast, Standard or Deep,
then Review. The same dialog shows the progress and a Cancel button.
When it ends, every move of the main line has a class; the six marked
ones show their symbol next to the move in the Moves tab, and the
Review tab shows a count per side for all nine classes. A finished game
from the database keeps its review; an anonymous analysis does not.

Not in version 1: engine lines as variations, explanations, accuracy,
ACPL, a game rating, tapping a count to step through moves, batch or
background review, a calibration tool.

## Classes

| Code | Class | Symbol | Working definition |
|---|---|---|---|
| `B` | brilliant | `!!` | best or excellent; a real sacrifice along the engine's line; the mover is not losing after it; the best non-sacrifice alternative is not winning |
| `G` | great | `!` | the mover's band after the move is better than two plies before; the second best would not reach it |
| `b` | best | none | the engine's first choice |
| `e` | excellent | none | loss under 2 |
| `g` | good | none | loss under 5 |
| `i` | inaccuracy | `?!` | loss under 10 |
| `m` | mistake | `?` | loss under 15 |
| `x` | blunder | `??` | loss 15 or more |
| `s` | miss | `*` | the best move would have put the mover in a better band than two plies before; after the move the mover is in the old band or worse |
| `-` | forced | none | one legal move: no search, no class, not counted |

Precedence, one class per move: `*` over the loss classes, `!!` over
`!`, `!` and `!!` over best and excellent.

- **Expected score:** W + D/2 from Stockfish's WDL (`UCI_ShowWDL`), 0 to
  100, for the side to move. Loss = expected score of the best move minus
  that of the played move, never below zero. A mate is 1000/0/0.
- **Bands** (W and L only): winning when W is at least 50%, losing when L
  is at least 50%, balanced otherwise.
- **Sacrifice:** along the best line after the move, for the next plies
  (working value 6), the mover stays behind in material by at least a
  minor piece (3 pawns, by the usual 1/3/3/5/9) against the position
  before the move.

## Engine scheme

- A dedicated engine process for the review, started for it and closed
  after: Threads 1, Hash 16 MB, MultiPV 1, `UCI_ShowWDL` true. It starts
  empty; no hash reset between positions; positions in game order.
- The board's Stockfish is paused while the review runs (stopped, or
  frozen where the platform can), and resumes after with its own
  settings.
- **Pass 1:** every position of the main line, `go nodes N1`. A position
  with one legal move is skipped. A mate or a decisive evaluation
  (expected score above 99 or below 1) settles the position.
- **Flagged for pass 2:** a provisional loss within the margin of a
  cutoff (2, 5, 10, 15); the played move is the best; a sacrifice; a move
  right after the opponent's `?` or `??`.
- **Pass 2:** the positions before and after each flagged move, `go nodes
  N2`. Each position keeps its deepest result.
- **Second best:** where the played move is the best (after pass 2) and
  there is more than one legal move: `go nodes N2 searchmoves` with every
  other legal move. Its result feeds `!` and `!!`.
- Then every class is computed from the final numbers.

## Constants

| Constant | Working value | Source |
|---|---|---|
| Cutoffs `?!`, `?`, `??` | 5, 10, 15 | Lichess (0.1, 0.2, 0.3 of its winning chances) |
| Excellent, good | under 2, under 5 | ours |
| Pass 2 margin m | 2 | ours |
| Bands | W or L at least 50% | Stockfish's +1.00 |
| Decisive | above 99, below 1 | ours |
| Sacrifice | 6 plies, 3 pawns | ours |
| Fast | N1 0.5M, N2 1M | developer |
| Standard | N1 1M, N2 2M | developer |
| Deep | N1 2M, N2 4M | developer |

All in one place in the code, as named constants, so dog-fooding can
change them.

## Storage

A new table in `games.sqlite`, created like the others (`CREATE TABLE IF
NOT EXISTS`); `games` untouched:

```sql
CREATE TABLE IF NOT EXISTS reviews (
  game_id INTEGER PRIMARY KEY REFERENCES games (id) ON DELETE CASCADE,
  level TEXT NOT NULL,
  reviewed_at INTEGER NOT NULL,
  classes TEXT NOT NULL
)
```

`level` is `fast`, `standard` or `deep`; `classes` one code per ply. A
deeper level replaces the row; an equal or lower one is never offered.

## Steps

Each step ends with tests passing (`./gradlew :shared:jvmTest`) and is
committed on its own.

1. **Classification, pure code** (commonMain, a `review` package). From
   per-position numbers (W, D, L of the best move, the played move's
   result, the second best's, the material along the best line) to the
   class string, with the constants above. Unit tests with hand-made
   numbers for every class, the precedence, forced moves, mates.
2. **WDL in the UCI parser.** `Uci.parseInfo` reads `wdl W D L` into
   `InfoLine` (null when absent). Tests on real Stockfish lines.
3. **The review engine** (jvmAndAndroidMain, next to `EngineProcess`):
   a blocking session over the same launcher, with the review options;
   `search(fen, nodes, searchmoves)` returns the final line with its WDL.
   Cancellable between searches and during one (`stop`). A jvmTest
   against the bundled Stockfish, as `EngineProcessTest` does.
4. **The review runner** (commonMain): pass 1, flagging, pass 2, the
   second-best searches, then step 1's classification. Reports progress
   (positions done of positions planned). Tested with a fake engine.
5. **Storage:** the `reviews` table, `saveReview`, `review(gameId)`.
   Tests: save, replace with deeper, cascade on account removal.
6. **State:** `AnalysisState` holds the board's classes (from the
   database for a stored game, from the runner otherwise), the running
   review, and pauses and resumes the board's engine around it.
7. **The dialog:** level choice with rough waits, the last level
   remembered (settings), Review, Cancel; then the progress view with
   Cancel. Modal: clicking outside and Back do nothing.
8. **The Moves tab:** the symbol after each marked move.
9. **The Review tab:** the counts per side, "Reviewed at <level>",
   "Review deeper" (the dialog with the deeper levels only).
10. **Landscape layout** (EngineParts.kt): the same tab content.

Optional, after step 9: compare our marks with Lichess's own verdicts on
the developer's analysed Lichess games (the export with evals), to see
how much stricter Stockfish's WDL scale makes the cutoffs.

## Testing by the developer

- Desktop: `./gradlew :desktopApp:run`; review a finished game at each
  level, time it, check the symbols and the counts, cancel one midway,
  reopen the game (the review is there), review deeper.
- Phone: `./gradlew :androidApp:installDebug`; the same, with the waits.
- A pasted PGN: reviewable, nothing saved.

## Progress

- Step 1 done (2026-12-23), tests pass: `review/Classification.kt`
  (`band`, `MoveClass`, `ReviewRules`, `ReviewInput`, `classify`,
  `isSacrifice`). Simplification: for `!!`, "the best non-sacrifice
  alternative" is the second best (or the best move, when the played one
  is excellent), without checking whether it is a sacrifice itself.
- Step 2 done, pushed: `Wdl` in `engine/Uci.kt` (engine output; `band`
  stays in review), `InfoLine.wdl`, parsed from `wdl W D L`.
- Step 3 written: `review/ReviewEngine.kt` (interface and launcher,
  commonMain), `engine/ReviewProcess.kt` (the process: Threads 1, Hash 16,
  MultiPV 1, UCI_ShowWDL; `go nodes N [searchmoves ...]`; cancel ends the
  search under way and every later one). Started directly, without
  Android's shell: a review's engine is never frozen. Pushed.
- Step 4 written: `review/ReviewRunner.kt` (`ReviewLevel` with N1 and N2,
  `ReviewProgress`, `review(start, moves, level, engine, onProgress)`).
  Forced positions are not searched: they take the value of the position
  after their one move. A main line with an unreadable move is reviewed up
  to it. Pushed.
- Step 5 written: the `reviews` table in `GamesDb`, `review(account,
  siteId)` and `saveReview(account, siteId, StoredReview)` (games are
  found by account and site ID, as `game` does); `StoredReview` in
  `review/ReviewRunner.kt`. Replacing only with a deeper level is the
  caller's rule. Additive: an existing `games.sqlite` gets the table on
  open. Pushed.
- Step 6 written:
  - Storage changed to site and game ID (`review(site, siteId)`,
    `saveReview(site, siteId, review)`): an open board knows its game's
    site and ID, not its account; a game between two followed accounts
    gets the review on both copies. `GamesService.review`/`saveReview`.
  - `AnalysisState`: `reviewLauncher`, `reviewLevel` and
    `onReviewLevelChosen` (Settings' `reviewLevel`), the boards' reviews,
    `classOf(node)`, `reviewLevels()` (deeper only after a review),
    `canReview()`, the dialog's open and close, `startReview`,
    `cancelReview`, `runReview` (suspend; its own engine off the UI thread;
    saved for a stored game), `loadReview`. The board's engine waits while
    a review runs (`analyzeCurrent`).
  - `ScreenDialogs`: the effects that load a board's review and run a
    started one.
  - Desktop and Android: the review launcher (the same Stockfish; none on
    the x86 emulators), the level remembered.
  - Test: `ReviewStateTest`.
- Steps 7 to 10 written together (`ui/ReviewViews.kt`):
  - `ReviewDialog`: modal (outside clicks and Back do nothing). Choosing:
    the levels as radio buttons, Review and Cancel. Running: progress bar,
    positions done of planned, Cancel. Deviation: relative costs ("the
    quickest", "about twice as long as Fast", ...) instead of minute
    estimates, which depend on the device.
  - `PgnText`: the symbol after the move (none for best, excellent, good).
  - `ReviewTab`: the counts per class and side, "Reviewed at", "Review
    deeper"; the reason when a board cannot be reviewed; blank when live.
  - The light bulb on a board not reviewed opens the dialog; the tab shows
    once a review starts. Landscape shares the same panel, so step 10 needs
    nothing of its own.
- Dog-fooding refinements (2026-12-23): the dialog shows only the levels'
  radio buttons; while running, "<Level> review", "Pass i" (1 to 3, the
  third being the second bests) and the bar. The tab: "<Level> review"
  with Review deeper (filled) on its right, then a table of symbol, class,
  White, Black (counts right-aligned). Table symbols: the move list's
  ASCII ones, plus ✓✓✓ best, ✓✓ excellent, ✓ good (table only, never in
  the PGN). Tricky (!?) stays out. Each table row in its class's color,
  in Chess.com's column order (class, White, symbol, Black). Standard is
  always preselected (the remembered level and its setting removed); with
  a single deeper level left, Review deeper starts it without the dialog.
