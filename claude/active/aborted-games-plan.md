# Aborted games

Approved and written 2026-12-25; the tests pass, not yet seen happen. The causes were
found by reading Aio64's code and Lichess's published source, not reproduced.

## What was wrong

- **TV, aborted before any move:** the end of a game was accepted only after a
  position, and such a game may have none: its stream was opened again and
  again, the game seeming to run forever.
- **TV, an abort the stream did not tell:** noticed only after the longest
  clock and a minute more.
- **Your own game, its board open:** the game is not stored, so the game over
  dialog, which waits for its record, never came.
- **Your own game, aborted days ago:** Lichess deletes games in which not both
  have moved, about 3 days after they were made. Asked for, such a game was
  "not found" at every read, and stayed among the ongoing ones in the database.

## What was done

- The end is accepted from the second description of a game on, position or
  not. The first description still never ends a game.
- Until both have moved, a stream silent for a minute is opened again.
- "Game aborted" dialog on the playing board. OK closes the board and shows
  the Analysis board as it was left, empty if there was none.
- A stored ongoing game that Lichess no longer has is forgotten.

- An aborted ongoing game is notified, "Bob (1900)": "Game aborted.", on the
  phone and the desktop, unless its board is in sight. Whoever aborted it:
  Aio64 cannot, and the developer does not elsewhere. Tapped, the app says
  "This game is no longer being played."

Unchanged: aborted games are never stored; sync skips those of both sites.

## To try

- TV: a game aborted before a move, and after one: "Game aborted" shows.
- Abort a correspondence game from Lichess with its board open in Aio64: the
  dialog.
- The same with another screen shown, and with the app closed: the
  notification.
