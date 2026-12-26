# Game review in the background, on a queue -- Plan

Status: plan (2026-12-23), waiting for approval. The design and its reasons
are in review-queue-brainstorm.md ("Decided"). When done, it replaces
review-one-engine-plan.md (the review's own process, closing and restarting
the board's engine) and version 1's dialog and levels (game-review-plan.md).
Superseded in part by review-service-plan.md (2026-12-25): the engine's
options during a review, the search limits, the passes, WDL.

## The review has the engine while the queue is consumed

Decided (developer, 2026-12-23), after weighing a second process (about
220 MB more on the phone, and two engines sharing its cores) and handing
the engine back and forth between tabs: **while the queue has games, the
review owns the one Stockfish**, on every screen. The analysis board's
engine is off meanwhile: the chip tab says why, with just a count of the
games awaiting a review, and the eval bar shows nothing. When
the queue empties, the board's engine resumes. This replaces the earlier
rule "borrow only when no analysis board is on screen", and makes step 3
simpler: no review search is ever interrupted by the board.

## Steps

### 1. The store (GamesDb, GamesService)

- `reviews` dropped and made again: `game_id` (primary key, references
  `games` on delete cascade), `reviewed_at`, `classes`. The few test
  reviews are lost (developer).
- `review_queue`: `game_id` (primary key, same reference, so a deleted
  account's games leave the queue), `queued_at`. FIFO by `queued_at`.
- `positions`: the engine's result per searched position, shared by every
  game. Key: the FEN without its move number (so the same position in two
  games is one row), the node budget, and the restricted moves (empty for a
  full search; sorted, for a second-best search). Values: W, D, L, and the
  first plies of the line (enough for the sacrifice check, 6 plies).
- GamesService (defaults for fakes): `review`, `saveReview` (no level),
  `enqueue`, `dequeue`, `queue()` (in order), `isQueued`, `position`,
  `savePosition`.
- Migration: an existing `reviews` table with a `level` column is dropped
  at open.

### 2. The review runner, one level

- `ReviewLevel` goes: two constants, 2M nodes for pass 1 and 4M for passes
  2 and 3 (developer).
- A caching ReviewEngine wraps the borrowed one: a search first asks the
  position store (a row at the same or a larger budget answers), and saves
  every new result. The runner itself does not change: resuming a review
  after a stop, or reviewing a game that shares an opening, is just a run
  whose searches mostly come from the store.
- `review(...)` returns null when its engine was taken back or cancelled;
  the caller tells which.

### 3. Borrowing in EngineProcess

- `UCI_ShowWDL` on from the start, always (the board ignores it).
- A blocking review search, `reviewSearch(fen, nodes, searchmoves)`: stops a
  board search if one runs (waits for `bestmove`), sets MultiPV 1 if not
  already, sends `position` and `go nodes N [searchmoves ...]`, and returns
  the last main line, or null when interrupted. While it runs, `info` lines
  go to it, not to the board.
- `analyze(fen)` (the board's) is not called while the queue has games;
  afterwards it sets MultiPV back to the user's value before its next `go`.
  A review search is interrupted only by Cancel or closing the app (it
  returns null). Options change only between searches: `stop`,
  `bestmove`, `setoption`, `go`.
- Freezing is refused while a review search runs.
- `Analyzer.reviewEngine(): ReviewEngine?` (null by default: the fake
  engine on the x86 emulators reviews nothing).

### 4. The queue (shared code)

- A `ReviewQueue` loop, off the UI thread: while the queue has a game and
  the engine is free, it reviews the first game, through the caching
  engine; done, it saves the review, takes the game off the queue, and
  shows the result on its board if open.
- **Ownership rule:** while the queue has games, the review owns the
  engine; `analyzeCurrent` asks nothing of it, the chip tab shows only a
  count (developer), for instance "The engine is reviewing games: 3
  waiting.", and the eval bar is empty. When the queue empties, the board
  analyzes its position again. A review stopped by the app's end resumes at
  the next start, its searched positions coming from the store.
- Progress (pass, position X of Y) for the game under review, in memory.
- Cancel: the game leaves the queue; if it is the one under review, its
  search is interrupted and the loop goes to the next.
- At start, the queue saved in the database resumes.
- Removed: `ReviewProcess`, its test, `reviewLauncher`, `restartEngine`,
  closing the board's engine for a review, "Paused during the game review."

### 5. The Review tab

- The light bulb only opens the tab (no dialog any more).
- Title "Game review". The tab shows one of:
  - live game: blank, as now;
  - anonymous board: "Reviews are for saved finished games.";
  - no engine: "No engine on this device.";
  - not reviewed, not queued: "No review yet for this game." and Review
    (filled), which queues it;
  - queued, waiting: "Queued." and Cancel;
  - under review: "Pass i", the bar, "Position X of Y", and Cancel;
  - done: the counts table, as now (no Review deeper).
- Removed: ReviewDialog, the levels, `reviewLevels`, Review deeper.

### 6. The platforms

- Android: when the app leaves the
  screen, the engine is frozen only if the queue is empty, and frozen when
  the queue empties while the app is away. No foreground service: Android
  decides how long it lasts (developer).

### 7. Tests

- Store: reviews, queue order, cascade on a deleted game, positions (a
  larger budget answers a smaller request; restricted moves are part of
  the key).
- Caching engine: a second run searches nothing new.
- EngineProcess (Windows, real Stockfish, like EngineProcessTest): a review
  search returns WDL; Cancel interrupts it; MultiPV is back for the board
  afterwards.
- ReviewQueue with fakes: FIFO, a game resuming after a restart from the
  store, Cancel, the result saved and shown.
- ReviewStateTest: the tab's states; the board's engine idle while the
  queue has games and analyzing again after.

## Progress

- Steps 1 to 6 written; tests written (ReviewRunnerTest, ReviewStoreTest
  with the queue and the evals, ReviewStateTest rewritten for the queue,
  CachedEngineTest). Not built yet.
- Deviation: the queue is keyed by site and site ID, not game_id; a game
  no longer stored when its turn comes is dropped.
- Not yet: an EngineProcess test of the borrowed review search with the
  real Stockfish.

## Second round

- Windows system tray, so the queue goes on after the window closes.
