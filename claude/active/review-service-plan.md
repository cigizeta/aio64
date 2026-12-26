# Reviews in a foreground service, and simpler Stockfish options -- Plan

Status: approved (developer, 2026-12-25); written and in use on the phone,
some checks still open ("To check" below). Changes two decisions of
review-queue-brainstorm.md: "No foreground service", and "Threads and Hash
are the user's" (for a review, neither is any longer).

## The problem

On the phone, a long review does not end when the app is out of sight.
Android's own record of the app's exits says why: 10 of the 16 it holds are
`LOW_MEMORY`, 3 are other system kills, 3 were asked for by the user, none
is a crash. A hidden app is among the first to go, and Stockfish, its
child, goes with it. The review then waits until the app is opened again.

Reading the code also showed a bug, not the cause here: if Stockfish alone
dies, nothing starts it again. A review's search returns null, as a
cancelled one does, the game stays first in the queue, and the loop tries it
again at once, forever.

## Wishes (developer, 2026-12-25)

- Try a foreground service, so that Stockfish is not killed.
- The hash fixed at 64 MiB, not configurable. Lines, depth and threads stay
  in Settings.

## What a service can promise

It makes a kill much less likely, not impossible: Android may still stop any
app when memory is very short, and the user can stop it from the system's
list of active apps. So there are two defences: the service, and losing
little when it is not enough (every finished search is stored, and the
review resumes when the app is next opened).

## Part A: the hash

- On both platforms: 64 MiB, a constant beside the engine's start
  (`EngineProcess`). The desktop goes from 256 to 64.
- `EngineOptions` loses `hashMb`, `HASH_MB` and the `maxHashMb` parameter of
  `normalized`; `Platform` loses `maxHashMb`. A saved `hashMb` is ignored
  when read (the settings already ignore unknown keys): no migration.
- Settings > Engine: Lines, Depth, Threads, Restore defaults. The summary
  line in the settings' list loses its "64 MB".
- The Threads setting is the analysis board's alone: see below.

### Reviews use two threads, always

Revised after the first reviews on the phone (developer, 2026-12-25): one
thread was too slow. Two, fixed, on both platforms, in the same Stockfish
(Lazy SMP): the threads share the hash, so a depth should come in about two
thirds of the time (an estimate), for little more memory. Many phones have
only two fast cores: a third thread would land on a slow one. To measure: the time, and Stockfish's memory against one thread's. Below, the first decision; "Threads 1" is now 2.

Developer, 2026-12-25: to be kind to the user's device, and because a
review whose thread count varies is one thing too many. On both platforms.

- `EngineProcess` sets Threads 1 with MultiPV 1 before a review's search, and
  both back to the user's values before the board's next one. As for
  MultiPV, options change only between searches, and only when they differ.
  Changing Threads clears the hash: once at each handover, not at each
  search.
- If reviews prove too slow, lowering the limits below comes first.

### Pass 2 on a few moves only, and lower depths

Revised after the first reviews on the phone (developer, 2026-12-25). Depth
16 for pass 1 and 20 for pass 2, and no node budget any more: every position
gets the same depth, and no search is cut in the middle of one, its work
lost. Accepted: a few tangled positions take much longer than the others.
This replaces the next section, the first design.

Pass 2 was meant for the moves in doubt, but its filter let nearly all of
them through: every best move, and every loss within 2 points of 2, 5, 10 or
15, that is almost anything up to 17. Now a move is searched again only when
a symbol is at stake:

- its loss is within 1 point of 5, 10 or 15 (?!, ?, ??);
- it is a sacrifice, and best or nearly (!!);
- the opponent has just let the outcome shift between winning, balanced and
  losing (!, or a miss).

First tried with 2 points, and after any loss of 10 or more by the opponent:
about half of a game's positions were still searched again (32 of 66, from
memory), so both were narrowed the same day: 19 on the same game.

The second best is searched only where a best move may be great or
brilliant. Best, excellent and good, which show no symbol, rest on pass 1
alone. The risk accepted: a symbol missed where depth 16 is well off.

The store keeps results by depth, a deeper one answering a shallower request
(of use to the levels to come, see TODO.md). The results kept by node budget
are dropped; the saved reviews stay.

### A search ends at a node budget or a depth, whichever comes first

Developer, 2026-12-25. `go nodes N depth D`:

| | Nodes | Depth |
|---|---|---|
| Pass 1 | 2M | 20 |
| Pass 2 | 4M | 24 |

- The depth spares work where it climbs fast (simple endgames, forced
  lines); the nodes bound the complicated positions. The depth is a
  ceiling, never a promise: a hard position may stop short of it.
- The first bound reached stops the search (developer's condition). Checked
  in Stockfish 19's `search.cpp`: the depth is tested before each iteration,
  the nodes at short intervals, so their count may go slightly over.
- Depth 20 for pass 1 is the developer's choice. 24 for pass 2 must be
  higher than pass 1's, or searching again a position that stopped at its
  depth would add nothing.
- `ReviewNodes` becomes the limits of a pass, nodes and depth together;
  `ReviewEngine.search` takes both.
- The stored results stay keyed by the node budget. Raising a depth later
  would leave shallower results under the same key: the store would have to
  be emptied then. (Part E empties it once anyway.)
- To watch while dog-fooding: endgames, where a plan can lie deeper than 20.

### Two passes, not three

Developer, 2026-12-25. The searches and their limits stay the same, only
their order changes, so neither the classes nor the time should.

- Pass 1: every position. Pass 2: the positions around each move whose class
  is at stake, each searched again; where the played move is then the best,
  and the position is not decisive, the search without that move (the second
  best) follows at once.
- The progress counts positions, the second best being part of its
  position's step, so the total is known when the pass starts.

Considered, not done: several engines side by side, one thread each. By its
own blog, Chessigma does so, with a light Stockfish and a first pass at
depth 14, too low for us (developer). Stockfish 18 and later share the
network's weights between processes on Windows and Linux, but the source of
Stockfish 19 (`shm.h`) leaves Android out: each process there has its own
copy. On the phone every extra engine would cost its full memory, and memory
is what gets the app killed.

## Part B: Stockfish dying alone

- `EngineProcess` tells apart being closed on purpose and dying: when its
  output ends without `close()`, it calls `onDied`, once.
- `AnalysisState.engineDied`: ignored if that engine was already replaced.
  Otherwise the engine is dropped and the platform starts another with the
  current options (`restartEngine`, set by each app, called on the UI
  thread). The queue's loop waits for it, as at startup, and resumes from
  the stored searches. This also repairs the analysis board, which today
  would stay silent.
- Three deaths with no review search completed in between: no fourth start.
  The engine's status says "Stockfish keeps stopping." and the games stay
  queued. Opening the app again, or changing an engine option, tries anew.
- The loop never reviews with an engine that has died, so it cannot spin.
- A search that ends without a result, neither cancelled nor dead, becomes
  an `EngineException`: the game leaves the queue with a message, instead of
  being tried forever. (Superseded: it stays queued and resumes, see
  review-interruptions-plan.md.)

## Part C: the foreground service (Android)

### The queue's loop leaves the screen

Today `ScreenDialogs` runs `runReviewQueue`, so the loop dies with the
activity, for instance when the app is swiped away. It moves to the scope
that lives as long as the process: `AppState.scope` on Android, `appScope`
on the desktop. Started once, after `games` is set.

### ReviewService

- **Life:** started when the queue is not empty and the app is in front:
  when a game is queued, and on coming back to a queue left over. Android
  refuses a start from the background; the refusal is caught, and the next
  time the app is in front tries again. It stops itself when the queue
  empties, or when no engine can be had.
- **Type:** `specialUse`, with the permissions `FOREGROUND_SERVICE` and
  `FOREGROUND_SERVICE_SPECIAL_USE` and the property that explains the use.
  `dataSync` and `mediaProcessing` do not describe engine analysis, and are
  limited to 6 hours in 24. `specialUse` is reviewed on Google Play: to look
  at again if Aio64 is ever published there.
- **Not exported, `START_NOT_STICKY`:** if Android does kill the process, the
  service is not started again without its app. Resuming by itself after a
  kill is a possible second step, only if kills are still seen.
- **Wake lock:** a service does not by itself keep the processor awake with
  the screen off. A partial wake lock (permission `WAKE_LOCK`) is held only
  while a review is running, renewed at each finished search with a timeout
  of 10 minutes, so that a stuck engine cannot hold it for long. Released
  when the queue waits or empties.

### After the phone was off

Developer, 2026-12-25: the reviews still queued go on by themselves when the
phone is started again.

- `ResumeReceiver`: called by Android after the phone's start (once it is
  unlocked) and after an update of the app, two of the moments when a hidden
  app may start a foreground service (`specialUse` is not among the types
  refused there; checked in Android's documentation).
- The queue is read first: empty, nothing starts. Otherwise the app's state
  starts without a screen, as out of sight, so that the board's own search
  does not run, and then the service.
- Without a screen, Compose does not tell `snapshotFlow` of changes: the app
  does it, or the service would never see the queue empty.
- Not covered: the phone never unlocked; an app that the maker's battery
  settings put to sleep; Android killing the app while the phone stays on.

### Its notification

- Its own channel, "Game reviews", low importance: no sound, no pop-up.
- Title "Reviewing 3 games", the whole queue with the one under review; text
  "35% of Alice - Bob", that game alone, each pass being half of it
  (developer, 2026-12-25). Updated at most once a second.
- Told apart from the moves and results (developer, 2026-12-25, to try) by a
  light bulb instead of the 64 in the status bar. No progress bar: under
  "Reviewing 3 games" it reads as the queue's, which has no fixed end, since
  games can be added at any time.
- A tap opens the game under review on its Review tab, where Cancel is. No
  button in the notification: what Stop would mean (pause, or empty the
  queue?) is one more thing to explain.
- With notifications refused, the service should still run, unseen. To check.

### When the app is hidden

As now, the engine is not frozen while games wait, and is frozen when the
queue empties. The Lichess connections still close.

## Part D: no notification for a completed review

Developer, 2026-12-25: dropped on both platforms. Replaces "Review ready"
of tray-plan.md. A finished review shows in the Finished list and on the
game's Review tab.

- Desktop: the "Review ready" toast goes, with its cancelling when the
  review is seen, and `ClickedReview`, the link its click opened. A toast
  left over from an earlier version only brings Aio64 to the front.
- Shared: `ReviewNotice.kt` and its test, `onReviewDone` and `reviewSeen`
  go. `openReview` stays: a tap on the service's notification uses it.
- Android never posted one: nothing to remove. The service's progress
  notification stays while games are queued, because Android requires one
  of a foreground service, and disappears without a word at the end.
- The opponents' moves and game endings are notified as before.

## Part E: no WDL anywhere

Developer, 2026-12-25: Stockfish's win/draw/loss figures make the evaluation
bar too steep. Out of the whole codebase, the reviews included. Supersedes
eval-bar-wdl.md, and the measure of game-review-plan.md.

- **The bar:** White's expected score by Elo's formula, the centipawns as
  the rating difference: `1 / (1 + 10^(-cp / 400))`. +1.00 is 64%, +2.00
  76%, +4.00 91%. A mate is 1 or 0. The formula is already there, as the
  fallback.
- **The review's measure:** the same formula, in points from 0 to 100, so the
  bar and the review tell the same story. A position's value is its
  centipawns from the side to move's view, a mate being a value beyond any
  other; the other side's view is its negation.
- **Loss cutoffs:** unchanged, 2, 5, 10 and 15 points. From an equal position
  a move is an inaccuracy from about 0.35 pawns lost, a mistake from 0.70, a
  blunder from 1.10. Milder than now near equality; in won positions,
  where WDL saturates sooner, errors count for more than now.
- **Bands (great, miss, brilliant):** winning from +1.00, losing from -1.00.
  Today's rule is an even chance to win, which is what Stockfish calls
  +1.00: the same line, without WDL.
- **Decisive positions:** still beyond 99 or below 1 point, now about 8 pawns.
  Fewer positions are spared pass 2, so reviews search somewhat more.
- **The store:** `evals` holds w, d, l and no centipawns: it is dropped and
  made again with `cp` and `mate`. The saved reviews stay as they are,
  classified by WDL (developer). Review levels, with a "review again", may
  come one day, not now.
- **Removed:** `Wdl`, `InfoLine.wdl`, the parser's `wdl` branch,
  `UCI_ShowWDL`, their tests. An engine that sends `wdl` anyway is still
  parsed: the word is skipped.

## Not in this plan

- Asking for an exemption from battery optimization.

## Steps

1. Part A, with SettingsTest and EngineProcessTest updated, and a test that
   the board has its threads and lines back after a review's search; the
   limits of each pass, with ReviewRunnerTest and CachedEngineTest updated.
2. Part B, with tests: a dead engine is replaced and the review resumes;
   three deaths stop the restarts; closing on purpose restarts nothing; a
   search without a result drops the game.
3. The loop moved out of `ScreenDialogs`, on both platforms.
4. ReviewService, its channel and the manifest.
5. Part D, with the tests of the clicked links updated if they cover
   reviews.
6. Part E and the two passes, with UciTest, ClassificationTest,
   ReviewRunnerTest, CachedEngineTest, ReviewStoreTest and ReviewStateTest
   updated, and a test of the old tables' replacement.
7. TODO.md, and the notes in review-queue-brainstorm.md,
   review-queue-plan.md and tray-plan.md pointing here.

## To check

- `./gradlew :shared:jvmTest`.
- The desktop: a review still runs, in the tray too, and ends without a
  toast; a click on a move's toast still opens its game.
- The phone:
  - queue a game, leave the app, turn the screen off: the review ends;
  - the same after opening several heavy apps;
  - the same after swiping Aio64 away from the recent apps (2026-12-25: after
    "Close all" there, the review went on; its end still to be seen);
  - the notification goes when the queue empties, and Stockfish is then
    frozen;
  - restart the phone with games queued and unlock it: the reviews go on, the
    app not opened (2026-12-25: they did, a few minutes after the start), and
    the notification goes at the end;
  - with notifications refused, the review still ends;
  - time one review.
- If a review is cut short, the exit reasons again:
  `adb shell dumpsys activity exit-info io.github.cigizeta.aio64`.
