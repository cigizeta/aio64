# Game end -- plan

What happens when a Lichess correspondence game ends. From dog fooding
(developer, 2026-12-23). Follows notifications-plan.md.

## Decisions (developer, 2026-12-23)

- **Not on its board:** a notification, as for a move.
- **On its board:** a dialog pops up. Closing it switches the game to
  analysis mode. This replaces the earlier "the playing board stays as it
  is, ended; Analyse copies it".
- **Back:** a game in analysis mode goes back to Finished games, even when
  it came from Ongoing. No choice is asked: the board's mode decides.
- **Defaults taken (not discussed further):** the dialog has one OK
  button; the desktop gets the same dialog (both apps share the screen).

## Findings

- **Ending notifications were silenced.** Correspondence's `acted` set
  (games where you moved, resigned or answered a draw in this app, so
  that an ending of yours is not notified) was never emptied. After one
  move from Aio64, the opponent's later resignation, timeout or mate was
  not notified while the app kept running. The background job starts
  empty, hence "perhaps".
- Both apps set `keepEndedOnPlayingBoard` and `useOneBoard`: one board of
  each kind (live, finished game, analysis).

## Design

1. **`acted` emptied by a read.** After a read saves the list, the listed
   games leave `acted`: the saved state now carries your action, and the
   existing rules tell your ending from theirs (your mate leaves the saved
   game on their turn; your resignation is found by the read right after
   it, before the removal). Test in MoveNotifierTest.
2. **The dialog.** Shown by ScreenDialogs while the board is shown and the
   current tree is an ended playing board (its record in `endedLive`).
   Title "Game over"; text from your side, as the notification's:
   "Bob (1900): You won by resignation." OK, or a tap outside, closes it.
3. **Closing it** (`closeEnded`): the playing board goes; the game opens on
   the finished-game board (`Trees.openAlone`, replacing what it held), at
   the move the playing board showed, same side down; `homeTab` becomes
   Finished, so Back goes to Finished games.
4. **Ended in an earlier run.** A restored playing board whose stream says
   the game is over has no record yet: it is read from the games database
   (as Analyse did) and the board ends as usual, so the dialog shows.
5. **Gone:** the Analyse button and `analyseEnded`. The "Game over" line
   stays, for the moment before the record arrives.

## Progress

- Implemented (2026-12-23): all of the design, with tests in
  MoveNotifierTest and LiveGameTest. Not yet built nor tried on the phone.

## Checks

- Tests: `acted` emptied by a read (opponent's resignation after my move
  notifies); the dialog's state (ended board, close, Back to Finished).
- Phone: a game ended by the opponent with the app on another tab
  (notification), on the board (dialog, OK, analysis, Back to Finished),
  with the app in the background on the board (notification, dialog on
  return).
