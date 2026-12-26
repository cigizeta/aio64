# No connection line; the sending dialog says it -- plan

## The problem

On the play screen, "Connecting to Lichess…" appeared above the moves
whenever the game's stream reconnected (a silent stream is closed and
reopened; Lichess or the network drops it): the PGN text jumped down and
back, a blink. The developer: no connection message on the Moves tab, ever.

## Design (developer, 2026-12-23)

- `ConnectionLine` goes: from the play screen's status and from the engine
  card. A reconnection shows nothing and moves nothing.
- The connection is told only when the user acts. Playing a move,
  Confirm, Offer draw, Resign, Accept and Decline stay enabled when the
  only thing missing is the connection.
- Acting while not Live sends nothing: the sending dialog opens at once with
  "No connection to Lichess." (as a send that found no connection), and
  Close does as after a failed send (a move leaves the board).
- The rule for sending stays: a move goes to Lichess only on a Live stream
  whose moves are the board's. Game over, a move on its way, the board out
  of step with the stream: still disabled, as today.

## Steps

1. `AnalysisState`: `canPlay()` without the connection test; a new
   `connected()` (stream Live). `confirmMove`, `confirmAction`,
   `answerDraw`: not connected -> start the send and fail it at once with
   the no-connection text, nothing sent.
2. `syncChanged`'s doc: a waiting move stays; Confirm says when not
   connected.
3. Remove `ConnectionLine` and its calls (PortraitScreen's `PlayStatus`,
   EngineParts' engine card), and `retryAt`/Try now if nothing else uses
   them.
4. `LiveGameTest`: playable while Disconnected; Confirm then fails with the
   dialog, nothing sent, Close takes the move back; Live again, it sends.

## Verify

`./gradlew :shared:jvmTest`; on the play screen, a reconnection moves
nothing; with the network off, Confirm shows "No connection to Lichess.".
