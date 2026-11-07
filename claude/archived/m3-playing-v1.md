# M3 -- Playing -- v1

**Archived (2026-11-07): superseded, see roadmap-v1.md.** Never
approved or implemented: Mentes no longer plays games.

Status: draft (2026-10-29), awaiting approval.

Third milestone of lichess-client-plan-v1.md: moves are sent, the game
updates live, the game menu and chat work. Verified on Windows, in a wide
window, on the developer's real ongoing games.

## Live stream

- `GET /api/board/game/stream/{gameId}` stays open **while the game screen
  is shown**, closed on Back. No background work.
- NDJSON lines, dispatched by `type`:
  - `gameFull`: everything (already parsed in M2).
  - `gameState`: `moves` (all, UCI), `wtime` / `btime` (ms left),
    `status`, `winner`, `wdraw` / `bdraw` (draw offers),
    `wtakeback` / `btakeback` (takeback proposals).
  - `chatLine`: `room`, `username`, `text`.
  - `opponentGone`: shown as a note; claiming victory is out of scope.
- Each `gameState` rebuilds the `Line` from its `moves`, so the board
  always matches Lichess; a pending move is dropped if the position
  changed under it.
- A dropped connection is reopened, after 2, 5, then 15 seconds; the
  screen says "Reconnecting".

## Sending a move

- ✓ in the confirm row is enabled: `POST /api/board/game/{id}/move/{uci}`.
- While the request runs, both buttons are off. On success the pending
  move stays shown until the stream's `gameState` contains it. On
  failure the pending move is dropped and Lichess's message is shown.
- Every move still needs the confirm step (no setting).

## Game menu (the ⋯ in the top bar, and ≡ in the toolbar)

Each action asks for confirmation:

- Resign: `POST .../resign`.
- Offer draw / accept: `POST .../draw/yes`; decline: `.../draw/no`.
- Propose takeback / accept: `POST .../takeback/yes`; decline:
  `.../takeback/no`.
- Abort: `POST .../abort`, shown only before both sides have moved.

Opponent offers (draw, takeback) appear in the row under the board, in
place of your bar: "Draw offered" with Accept and Decline, same square
buttons as the confirm row.

## Clocks

Time left per side from `wtime` / `btime`, shown at the right end of each
player bar, as in the official app: "2 days 21 hours", "5 hours",
"12 minutes". Counted down locally between updates, for the side to move
only.

## Chat

- A chat button in the toolbar opens the player chat: in a side sheet on
  wide windows, full screen on narrow ones.
- History: `GET /api/board/game/{id}/chat`; new lines from the stream.
- Sending: `POST /api/board/game/{id}/chat`, `room=player`, `text`.
- Spectator chat is not shown.

## Game end

When `status` is no longer `started`: input off, the result in the row
under the board ("You won by resignation", "Draw by agreement", ...), the
game menu off. Back returns to the list, refreshed.

## Code

- `lichess/GameStream.kt`: opens the stream, parses lines into a sealed
  `GameEvent`, reconnects; exposed as a Kotlin `Flow`.
- `LichessClient`: `move`, `resign`, `draw`, `takeback`, `abort`,
  `chat`, `chatHistory`. Each is a `POST` with the bearer token; errors as
  in M1.
- `ui/GameScreen.kt`: state from the flow; the menu, the offer row, the
  clocks, the chat sheet.

## Tests (`:shared:jvmTest`)

- Parsing each event type, with invented samples.
- Applying a `gameState`: the line rebuilt, a pending move kept or
  dropped correctly.
- Time formatting.

## Verify (Windows, wide window)

- A confirmed move appears on Lichess (website or official app) within
  seconds; Cancel sends nothing.
- A move made by the opponent shows up while the game is open.
- Draw offer and takeback proposal both ways, when a game allows it
  without harm (or left unverified until one comes up naturally).
- Chat both ways.
- Pulling the network cable (or turning Wi-Fi off) shows "Reconnecting",
  then recovers.

## Out of scope

Seeks (M4), claiming victory when the opponent is gone, spectator chat,
notifications.
