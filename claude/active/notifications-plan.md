# Notifications -- plan

Android only. One notification per ongoing Lichess game when the opponent
moves or ends it; gone when that game is opened on the play board.

## Decisions (developer, 2026-12-22)

- **Delay:** with the app closed, a WorkManager job every 15 minutes (the
  Android minimum) is more than enough for correspondence. No foreground
  service, no permanent notification.
- **App running:** the Correspondence service notifies as soon as it learns
  of a move (its poll or a stream), except for the game on the board.
- **Events:** an opponent's move, and a game ended on the opponent's side
  (resignation, mate, timeout, accepted draw). Challenges: not now.
- **No switch of our own.** The job is scheduled whenever a token exists,
  whatever the permission; the permission is checked at every post, so
  granting it again in Android works from the next run. Settings shows
  "Notifications are off" with a button to Android's page for the app,
  read every time Settings shows.
- **Sound, never vibration:** the channel plays the default sound and
  has vibration disabled.
- **Pop up (developer, 2026-12-23, from dog fooding):** the channel is
  `IMPORTANCE_HIGH`, so a notification shows as a heads-up banner, then
  stays in the shade (as alfiere's "Events" channel). Importance is fixed
  at a channel's creation, so the ID changes to `moves-popup` and the old
  `moves` and `moves-sound` channels are deleted. No `setPriority`:
  ignored from Android 8, and minSdk is 31.
- **A game just started as White (developer, 2026-12-23, from dog
  fooding):** Aio64 has no challenges, so a game accepted elsewhere (the
  official app) first shows up in the list. A listed game not yet stored
  and your turn notifies, moves or not: "New game. Your turn." It used to
  need a last move, so White's new games never notified. The first-read
  guard was "nothing stored", which also silenced a new game that was the
  only one; it is now a per-account marker in the games database's `meta`
  table (`ongoing-listed:<site>:<username>`), set by the save of the list
  and removed with the account.
- **Icon (developer, 2026-12-23, from dog fooding):** the status bar's 64
  was barely visible (the launcher's monochrome layer, with room for the
  launchers' masks). Its own `ic_notification.xml`: the same 6 and 4 and
  outline, 22 of the 24 dp across (1 dp each side, per the guidelines);
  the launcher icons untouched. Thickness unchanged: the developer judges
  on the phone first.
- **No category (developer, 2026-12-23, from dog fooding):** still no
  pop-up on the phone, in Do Not Disturb, while alfiere popped up.
  The one difference left was `CATEGORY_MESSAGE`: Do Not Disturb filters
  messages by sender, and Aio64's come from no known person. Removed, as
  alfiere sets none. No new channel: the category is per notification.
- **While off:** the list is still read and saved, so the moves in between
  count as seen. Nothing catches up when notifications come back.

## Design

1. **Detection, common code.** A pure function in commonMain,
   `moveEvents(stored, listed, ended)`, gives the events of one read:
   - `Moved(game)`: listed, my turn, and either not my turn in `stored` or a
     different `lastMove`;
   - `Ended(record)`: a stored game that left the list and was downloaded as
     finished, when the last move was not mine or the result came without a
     move (resign, timeout, draw).
   Tested in jvmTest, like CorrespondenceTest.
2. **One notifier interface**, `MoveNotifier` in commonMain: `moved(game)`,
   `ended(record)`, `cancel(gameId)`. Desktop: none. Android:
   `AndroidNotifier`, one channel "Moves", notification id from the game id,
   so a newer event replaces the older one. Text: "Bob (1900) played Nf3"
   (SAN from the stored FEN and `lastMove`), "Bob resigned. You won." Tap:
   an intent with the game id that opens the live game (or the finished game
   for an ending) on the board. Before posting:
   `NotificationManagerCompat.areNotificationsEnabled()`.
3. **Correspondence.** The read already compares stored and listed games
   (`end`, `saveOngoing`); it feeds `moveEvents` and calls the notifier,
   skipping the watched game. A game no longer my turn gets `cancel`.
4. **Seen on the board.** Opening a live game on the play board calls
   `cancel(gameId)` and saves that game's current state in the store, so
   the job does not notify a move already seen through the stream.
5. **MovesWorker** (androidApp), periodic 15 minutes, network required,
   scheduled with the token, unscheduled without one. Reads the saved
   token and account, runs the same read as the service (list, deadlines,
   ended games) through LocalGames, then posts through `AndroidNotifier`.
   The service and the job share the store, so one move notifies once.
6. **Permission.** `POST_NOTIFICATIONS` in the manifest; asked once, the
   first time a token is present. Settings line as above.
7. **Intent.** MainActivity reads the game id in onCreate and onNewIntent
   and opens it like a tap in the Ongoing (or Finished) list.

## Progress

- Implemented (2026-12-22): MoveNotifier.kt (rules and texts, with
  `opponentMoved` and `endedByOpponent`), Correspondence's read,
  AndroidNotifier, MovesWorker, MainActivity (permission asked once, tap
  opens the game, board cancels), Settings' "Notifications are off" line.
  Not yet built nor tried on the emulator.
- Moves are written "Ng1-f3": the list gives only the position after the
  move, so a capture cannot be told apart.
- A move seen on the board through the game stream asks for a read at
  once, which stores it: the job cannot notify it later.

## Checks

- Tests: `moveEvents` cases (new move, same move, my move, ended by
  resignation, ended by my mate, game gone but still in progress).
- Emulator: two Lichess accounts, a move from the other account in a
  browser; with the app open on another tab, with the app on the game,
  with the app closed (job forced by `adb shell cmd jobscheduler run`),
  with the permission denied then granted again.
