# Reviews are interrupted, they never fail -- Plan

Status: approved (developer, 2026-12-25) and written; the tests pass, being dog-fooded.
Replaces, in review-service-plan.md, the rule that a
search without a result makes the game leave the queue.

## Decisions (developer, 2026-12-25)

- No notification for a completed review: tapping ten bulbs must not bring
  ten notifications. Part D of review-service-plan.md stands.
- A review has no "failed" state. A queued game is waiting, under review, or
  interrupted; an interrupted review resumes where it was. A review that can
  never end is a bug of ours, to be fixed.
- A game leaves the queue only when it is reviewed or the user cancels it. As
  now, a game no longer stored or too short to review is dropped.

## Today

| Interruption | What happens |
|---|---|
| Stockfish dies | Started again, the review resumes; given up after 3 deaths with no completed search in between |
| No result for a position | The game leaves the queue at once |
| Stockfish does not start | Not tried again until the app restarts or an engine option changes |
| Stockfish goes silent | The review, and the queue, wait forever |

One position that always kills Stockfish also stops the whole queue.

## The rule

Each of the four counts as one interruption: Stockfish is closed, a fresh one
starts, and the queue goes on. The searches already made are in the store, so
the review comes back quickly to the position it was at. A search really
completed (not one answered by the store) sets the count back to 0.

At the third interruption in a row:

- **All three during the same search** (game, position, depth and moves; this
  is counted apart, so it does not rely on the store): the game is **set
  aside**: the others go on, and the problem is written down (below). The
  count starts again from 0.
- **Otherwise, or when a second game would be set aside with no search
  completed since the first:** Stockfish itself is at fault. No more starts;
  the engine's status says why, as now; no game is set aside.

Coming back to the app clears the games set aside and starts a Stockfish given
up. So does an engine option changed.

## Set aside, in memory only

The queue in the database keeps its order, with no new column: the loop just
skips the games set aside. After a restart of the app such a game is tried
again in its turn, three times at most, then skipped again.

- It still shows as queued, in the Finished list and on its Review tab, and
  can be cancelled there.
- It does not count as waiting for anything else. With only such games left:
  the board has its engine back, Android's service and its notification end,
  the engine is frozen when the app is hidden.

## Changes

1. `EngineProcess.kt`
   - `reviewSearch` waits for each line at most `SILENCE_MS`, 2 minutes, then
     fails with an `EngineException`. The same limit for the wait before it,
     for the board's search to end. It limits the silence, not the search: a
     deep search on a slow phone may rightly be long.
   - It keeps the last 20 lines received, `lastLines`, in `Analyzer` (empty
     by default).
2. `AnalysisState.kt`
   - `engineDied` becomes the one place for all interruptions, with the count
     and the rule above. The search under way (game, FEN, depth, moves) is
     noted when it starts and cleared when it completes.
   - `reviewGame`: on an `EngineException`, no `notice` and no `dequeue`, but
     an interruption.
   - `engineNotStarted(message)`: an interruption too; at the third, the
     status is that message.
   - `reviewsWaiting`, the queue without the games set aside, replaces
     `reviewQueue` in the loop, `reviewsPending`, `reviewOwnsEngine`,
     `reviewBusy`, `askRefusal` and `appHidden`.
3. `MainActivity.kt` and `Main.kt`: a start that fails calls
   `engineNotStarted`, on the UI thread.
4. `ReviewService.kt` and the tray's tooltip count `reviewsWaiting`.

## Writing the problem down

A packaged desktop app has no console, and Android's log is soon overwritten:
a small file, `review-problem.txt`, in the app's own data folder on both
platforms, holding only the latest problem. The game's site and ID, the
position, depth and moves searched, and Stockfish's last lines: enough to
reproduce it. Never sent anywhere.

## Tests

In `ReviewStateTest`, with fake engines:

- a search without a result: a fresh engine, and the review completes;
- a game that always interrupts: set aside after 3, the next one is reviewed,
  the first still queued, the problem reported once;
- only that game left: `reviewsPending` is false and the board's engine works;
- back in the app: tried again, and reviewed if it now works;
- set aside, then cancelled: it leaves the queue;
- an engine that fails on every game: given up at the second game, both still
  queued, none set aside;
- a start that fails once: tried again; three times: given up, with its
  message, until the app is opened again.

The present tests on dead engines must still pass. The silence is tested in
`EngineProcessTest` on the real Stockfish, with a limit of 1 ms.

## To check on the phone

- The longest silence of a normal review's search, depth 20 included, to
  confirm that 2 minutes is far above it.
- Queue games, leave the app for long: all are reviewed.
