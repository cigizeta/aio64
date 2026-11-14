# M2 -- Chess core and board -- v1

Status: done on Windows (2026-10-29), at a fixed wide window. Not yet
seen in a real game: the promotion picker (the rules side is covered by
tests); it gets checked on the free analysis board in M6. Narrow widths and
resizing: see TODO.md.

Second milestone of lichess-client-plan-v1.md: tapping a game in the list
opens it on a real board with its move list; move input works locally
(nothing is sent to Lichess until M3). Verified on Windows, in both a wide
and a narrow window.

## Decisions settled (checked 2026-10-29)

1. **Chess rules: our own, in `commonMain`.** No dependency: the
   developer rejects libraries not updated recently (kchesslib's last
   release is about nine months old; chess-core-kmp was archived in July
   2026). Mentes needs only standard chess, legal moves, SAN, FEN and game
   status, with no speed requirement (no engine search runs on it), so a
   plain implementation is enough:
   - 8x8 mailbox board; pseudo-legal moves per piece, then a move is
     legal if, once played, its own king is not attacked.
   - Castling rights and paths (not through or out of check), en
     passant, promotion.
   - SAN out (disambiguation, `x`, `=Q`, `+`, `#`, `O-O`) and FEN in/out.
   - Status: check, mate, stalemate, fifty-move rule, insufficient
     material. Threefold repetition needs the history and is left to
     Lichess, which reports the game result anyway.
   - Correctness is proved by **perft** against the standard published
     node counts on several reference positions (start position, and the
     usual "Kiwipete" and other positions that stress castling, en
     passant, pins and promotion).
2. **Piece images: the cburnett set** used by Lichess, by Colin M.L.
   Burnett, **GPLv2+** (confirmed in lila's COPYING.md, 2026-10-29),
   compatible with AGPLv3. The SVG path data is copied into Kotlin
   `ImageVector` code (`ui/board/PieceIcons.kt`), so no resource system or
   SVG file is involved; attribution in the code and in Settings > About.

## Chess facade (`shared/.../chess/`)

- `Position`: from FEN or the start; `fen`, `sideToMove`, `legalMoves()`,
  `play(uci)` returning a new `Position`, `san(uci)`, `status` (playing,
  check, mate, stalemate, draw by rule).
- `Line`: a starting position plus UCI moves (as the Lichess stream sends
  them), giving the SAN list and the position after any ply.

Tests (`:shared:jvmTest`): perft on the reference positions, to depths
that keep the test run under a few seconds, against the published counts;
SAN for castling, promotion, disambiguation, check and mate marks; FEN
round trips; a full real-looking game replayed from UCI to SAN.

## Board (`shared/.../ui/board/`)

- Square, sized from the available space; orientation from the user's
  color; no coordinates (developer, 2026-10-29).
- Highlights: last move, selected piece, legal targets (dots), king in
  check.
- **No material balance, no captured pieces, anywhere.**
- Input:
  - **Tap-tap** (tap a piece, then a target) on both platforms; a mouse
    click is a tap.
  - **Drag**, desktop only: `expect val supportsDrag: Boolean` (true in
    `jvmMain`, false in `androidMain`).
  - **Promotion**: a picker with the four pieces.
  - Input only on your turn, only at the latest position.
- The input yields a **pending move**, shown on the board, with a bar:
  Confirm (disabled in M2, "sending comes next") and Cancel. M3 enables
  Confirm.

## Game screen

Opened by tapping a row on the Games screen; Back returns to the list.

- Data: `GET /api/board/game/stream/{gameId}`, reading only the first
  line (`gameFull`: players, initial FEN, moves in UCI, state), then
  closing. M3 keeps the same stream open, so nothing here is thrown away.
- Move list in SAN; tapping a move shows that position (browsing). Input
  is allowed only when the latest position is shown.
- Player bars: name, title, rating. No clocks yet (M3).

Layouts by width:

- **Expanded** (600 dp and wider): board on the left, as large as the
  height allows; on the right, opponent bar, move list (numbered rows,
  two moves per row), your bar, then the pending-move bar.
- **Compact** (narrower): opponent bar, board at full width, your bar,
  pending-move bar, then the move list as a horizontally scrolling strip,
  kept scrolled to the latest move.

## Games list

Unchanged, except rows are now tappable. The last move stays in UCI: the
list gives the position after the move, so its SAN cannot be computed
without the game's moves.

## Verify (Windows)

- `./gradlew :shared:jvmTest` passes, including perft.
- `./gradlew :androidApp:assembleDebug` still passes.
- Opening each of your games shows the right position and orientation,
  with the moves in SAN.
- Tap-tap and drag both make a pending move; illegal targets are
  refused; promotion offers four pieces; Cancel restores the position.
- A narrow window shows the compact layout, a wide one the expanded.
- No material count anywhere.

## Out of scope

Sending moves, live updates, clocks, chat, actions (all M3).
