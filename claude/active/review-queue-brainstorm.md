# Game review in the background, on a queue -- Brainstorm

Status: discussion (developer, 2026-12-23), no plan yet. Follows
review-one-engine-plan.md (implemented, pushed), which it will replace.
Superseded in part by review-service-plan.md (2026-12-25): a foreground
service on Android, one thread and a fixed hash for reviews, two passes, no
WDL.

## Decided

- **The user never waits on a dialog** (developer). A review runs in the
  background, on a queue; no progress dialog.
- **A game is queued only when the user clicks the light bulb** (developer:
  "(3) beats everything"). Considered and dropped: queueing every finished
  game (1), and every position as it is played, ongoing games included (2).
  Reasons:
  - Fair play by construction: the light bulb is blank on live boards, so
    nothing is ever computed for a game in progress. (2) would have stored
    engine results for games under way in a readable local database: a
    built-in engine-assistance tool in a published app.
  - No battery drain, no backlog of thousands of games, nothing to switch
    off: safe to publish as is.
  - Consequence: Chess.com's API for ongoing games is not needed by review.
- **One level only, Deep, at 2M / 4M nodes** (developer), on both platforms.
  No levels to choose, no Review deeper, no dialog. After the click the
  Review tab says the game is queued, or how far its review is, until the
  result is there. The user can leave the board meanwhile.
- **One Stockfish process, always** (developer: two instances are not
  allowed). The review **borrows** the board's engine, and only when no
  analysis board is on screen (a live game's board does not count: it
  shows no engine). When an analysis board appears, the review stops its
  search at once, drops it, and gives the engine back.
  - EngineProcess gets a blocking search mode for the review (the tricky
    part, now necessary).
- **A position store:** the engine's raw result per position (WDL, best
  move, node budget), keyed by FEN, from which classes are computed. It
  survives restarts (the queue resumes) and shares positions across games
  (an opening reached in many games is searched once).
- **Settings while borrowing** (developer, approved): Threads and Hash are
  the user's (speed only, and no hash resize, which would clear it at each
  handover); **MultiPV is switched to 1** for the review (more lines would
  spread the node budget and weaken it) and back to the user's value when
  the engine is given back; the depth limit does not apply (`go nodes`);
  WDL stays on always. Options change only while not searching: each
  handover is `stop`, wait for `bestmove`, set MultiPV, then `go`.
- **Android in the background** (developer): the queue keeps running
  regardless, charging or not. While it has work, the engine is not
  frozen when the app leaves the screen; with the queue empty, it is
  frozen as before. **No foreground service** (developer: "if Android
  stops us, maybe we should not be arrogant"): Android decides how long it
  lasts. Little is lost: every search is saved, a stopped review resumes at
  the next start, and the queue only holds games the user clicked (no
  backlog). Engine computation fits no foreground service type cleanly,
  which would be a gray area for a store anyway. If reviews are often cut
  short, a WorkManager worker while charging is the sanctioned addition.
- **The queue is FIFO** (developer): games are reviewed in the order their
  light bulbs were clicked; the game on screen does not jump ahead.
- **Reviews stored so far are dropped** (developer): with one level the
  `reviews` table loses its `level` column, so the schema changes anyway.
  Only a few test reviews exist; the table is dropped and made again
  (`game_id`, `reviewed_at`, `classes`), next to the new position store
  and the queue.
- **No reviews on anonymous boards** (developer): a pasted PGN or an
  analysis is bound to disappear, and its review with it. Only finished
  games stored in the database can be queued; on an anonymous board the
  Review tab says so. (Replaces version 1's "anonymous reviews are made but
  not saved".)
- **Cancel** (developer): a queued or running review has a Cancel button in
  the Review tab; the game leaves the queue (positions already searched stay
  in the store). A queued game whose account is deleted leaves the queue
  with its game (the queue points at the game, deleted with it); one under
  review is dropped at the next search.
- **The Review tab's title is "Game review"** (sentence case, as the app's
  other titles), no longer the level's name.
- **Windows, second round:** system tray support (developer), so the queue
  can go on after the window closes.

## Open

None here: the plan is review-queue-plan.md. Its first section changes the
borrowing rule above: while the queue has games, the review owns the
engine on every screen, and the chip tab says why it is off.
