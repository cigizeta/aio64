# Evaluation bar -- v1

Status: approved, implementing on the desktop first.

## Goal

A vertical bar to the left of the board shows who is better, from the
engine's first line. No numbers on the bar.

## Formula

Elo's expected score with the centipawn score in place of the rating
difference, in base e:

    E = 1 / (1 + 10^(-cp / 400)) = 1 / (1 + e^(-cp / S)),   S = 400 / ln 10 = 173.72 cp

The same scale as Fattorini's. +400 cp is about 90.9% for White, as a
400-point rating gap. A mate is 1 or 0 for the side that mates (mate 0: the
side to move is mated). No WDL: the formula works with any engine.

`Uci.whiteExpected(line, sideToMove)`, tested in `UciTest`.

## Look

- Full board height, 12dp wide, 6dp from the board, rounded corners.
- Two colors, the badges' ones: light grey #DDDDDD for White, black for
  Black. White's part at the bottom; at the top when the board is flipped.
- Slides (300 ms) when the evaluation changes.
- Faded while the engine is paused, like the badges.
- No engine result yet for the position: keeps its last value (starts at
  50%), so it does not jump to the middle on every move.
- Not shown on a live (ongoing) game, which gets no engine help; its room
  stays empty, so the board keeps the same size and place.
- The player strips are shifted right by the bar's width plus its gap, so
  they stay aligned with the board; the board shrinks by the same amount
  when the width is the limit.

## Verification

- `./gradlew :shared:jvmTest`
- `./gradlew :desktopApp:run`: positive, negative, mate, flipped board,
  paused engine, window narrow and wide.
