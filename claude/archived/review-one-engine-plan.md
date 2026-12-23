# Game review: one Stockfish at a time -- Plan

Superseded, see review-queue-plan.md: the review now borrows the one
Stockfish from a background queue instead of closing and restarting it.

Status: implemented (developer, 2026-12-23), then superseded. Settled the
parked "reviews are slow on the phone" item in TODO.md and replaces the
review's one-thread choice in game-review-plan.md.

## The wish (developer, 2026-12-23)

On both platforms, only one Stockfish process at any moment. When a game
review runs, the board's engine is recycled: closed for the review, started
again after it. The review searches one position at a time with four
threads and one 16 MB hash, never reset.

## Design

- **Close and restart**, chosen over borrowing the board's process: that
  needs a second, blocking way of searching inside EngineProcess, its
  trickiest class (developer: "if code is tricky with borrowing, just close
  and restart").
- **The review's process** (ReviewProcess): Threads `min(4, cores)`, Hash 16,
  MultiPV 1, UCI_ShowWDL; `ucinewgame` once at start, never again. Multi-
  thread searches are not exactly reproducible: accepted.
- **AnalysisState**:
  - `runReview` closes the board's engine before starting the review's, with
    the status "Paused during the game review."; after the review (done,
    cancelled or failed) it calls `restartEngine`, set by the app, which
    starts the board's engine with the current settings.
  - `attachEngine` while a review runs closes the engine it was given: an
    engine start already under way, or an options change in Settings, can
    never make a second process. The restart after the review uses the
    latest settings anyway.
- **Apps** (desktop and Android): set `state.restartEngine` to their
  `startEngine` with the current settings.
- The node budgets stay as they are: a level means the same everywhere.

## Progress

- Steps 1 to 4 written (2026-12-23), not yet built. The review's status
  on the Engine tab: "Paused during the game review." Closing the app
  during a review restarts nothing.

## Steps

1. ReviewProcess: four threads (`min(4, cores)`).
2. AnalysisState: close before, restart after, the guard in `attachEngine`.
3. Desktop and Android: `restartEngine`.
4. Tests: ReviewStateTest (the board's engine closed during a review and
   restarted after; an engine attached meanwhile is closed).
