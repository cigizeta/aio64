# Move notifications in SAN

## Design

- A move notification names the opponent's move in SAN, as in PGNs:
  "Played Nxe5+. Your turn." It was long form ("Ng1-f3"), without
  captures, checks or disambiguation, since only the position after the
  move was known.
- SAN needs the position before the move: the game as stored at the
  previous read (after your own move). `lastMove` is played on it; if the
  result's placement matches Lichess's new FEN, the SAN comes from it.
- Otherwise (game not stored yet, more than one move between reads, an
  unreadable FEN): no move, just "Your turn." No long form fallback, so a
  notification never mixes notations. No extra network call.

## Steps

1. `MoveNotifier.moved(game, before)`: the stored game, or null.
   `Correspondence` passes it; Android and desktop notifiers pass it on.
2. `movedText(game, before)`; `describeMove` replaced by
   `sanOf(beforeFen, uci, afterFen)`.
3. `MoveNotifierTest`: a quiet move, capture, check, mate, castling,
   promotion, the fallbacks.

## Verify

`./gradlew :shared:jvmTest`; then a correspondence move on the phone and
on Windows.
