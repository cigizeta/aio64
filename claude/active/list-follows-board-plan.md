# The Ongoing list follows the game on the board -- Plan

Status: approved and written (2026-12-30); tests to be run, to be tried.

Seen by the developer: a game with the hourglass was opened, the opponent had
already moved, and the list kept the hourglass until its next read, up to 5
minutes later. A game's stream begins with the whole game (`Full`), then tells
each move (`State`); only a `State` asked for a read of the list.

## What it does (developer, 2026-12-30)

1. **The row changes at once, from the stream:** last move, position, whose turn
   and time left, and the list is sorted again. No request to Lichess. For a
   move made before the game was opened, one arriving while it is watched, and
   your own once Lichess has it.
2. **Then a read in the background,** which corrects the time left and stores the
   move. After a `Full` only when something differed from the row: opening a
   game with nothing new costs no request.
3. **A move seen on the board is never notified.** Before, leaving the game ahead
   of the next read had that read notify it, the game being no longer on the
   board.

## Limits

- The other games wait for the regular read: Lichess tells of no moves in a game
  whose stream is closed, and one is open at most.
- The time left may shift a little when the read arrives.

## Steps

All in `Correspondence.kt`:

1. `heard(gameId, initialFen, state)`, called for every update of the stream:
   changes the row, and tells whether a read is needed. The first full state's
   `initialFen` is kept for the later ones. A game over is left to the read,
   which moves it to the finished games.
2. `seen`: the last move shown by the stream for each game on the board in
   front of the user. `readAll` does not notify that move. Forgotten once a read
   finds another last move, or a later move spelled the same (a piece going back
   and forth) would be silenced; but not by a read that began before the move
   was seen, whose list may be older.
3. Tests: the four cases below, and a move heard with the board out of sight,
   which is still notified.

## To check

- `./gradlew :shared:jvmTest`.
- Open a game with the hourglass in which the opponent has just moved, then Back
  at once: no hourglass, the game among those where it is your turn, and no
  notification.
- Play a move, then Back: the hourglass at once.
