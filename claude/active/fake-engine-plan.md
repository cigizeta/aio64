# Fake engine on the emulator -- plan

The emulator cannot run the bundled ARM Stockfish, so it shows "No engine
on this device" and the engine's screens cannot be tried there. A fake
engine, behind the same `Analyzer` interface, lets the evaluation bar,
the lines, the depth chip and the stop / restart / freeze paths be
checked on the emulator. It does not need to play well: it needs output
shaped like an engine's, that changes as the depth rises.

## Decisions (developer, 2026-12-22)

- **No search.** No alpha-beta, no minimax, no UCB1 or PUCT.
- **Candidates:** N root moves, N the lines asked for in Settings (3, 4
  or 5); all legal moves when there are fewer. Picked pseudo-randomly,
  seeded by the position, so the same position gets the same candidates.
  They stay the same for the whole search.
- **Each depth step** (a tick of about 250 ms): every candidate gets one
  more random playout of a few plies. Round-robin, no arm favoured.
- **Evaluation of a playout's end: material only** (P 100, N 300, B 300,
  R 500, Q 900 cp), from the root's side to move, as UCI scores are. A
  checkmate or a stalemate, when the playout ends in one, is scored as
  such (checkmate a large win or loss, stalemate 0). No other special
  case.
- **A candidate's score:** the average of its playouts' rewards. Its
  line: the candidate plus its best playout so far. Lines are ranked by
  score and reported as `InfoLine`s at the step's depth.
- **A candidate that mates at once** is reported as mate in 1.
- **The search ends at depth 99**, the most the depth chip shows (at
  250 ms a step, about 25 s); the same FEN again is a no-op, `stop` stops, `freeze` / `thaw`
  pause and continue the ticks (the `Analyzer` contract).

- **Only in debug builds, on the emulator** (a device that cannot run
  the ARM Stockfish). A release build there keeps "No engine on this
  device".
- **Its name:** "Fake Stockfish", shown where the engine's name is.

## Progress (2026-12-22)

Steps 1 to 3 written, not yet compiled. Split in two: `FakeSearch`
(commonMain, pure, one `step(depth)` at a time) and `FakeAnalyzer`
(jvmAndAndroidMain, a daemon thread ticking every 250 ms; `autoTick =
false` and `tick()` for the tests, as there is no coroutines test
library). A debug build is told by `ApplicationInfo.FLAG_DEBUGGABLE`.
Tests: FakeAnalyzerTest.

## Steps

1. **`FakeAnalyzer`** in commonMain `engine/`, implementing `Analyzer`:
   the candidates, the playouts, the material count, the ticks on a
   coroutine scope with an injectable clock, `onLines` as the launcher's.
2. **Tests** (jvmTest, a controlled clock): the same position gives the
   same lines; the number of lines follows the option; the moves are
   legal; the depth rises one per tick and stops at 99; mate in 1
   is reported; stop, freeze and thaw behave.
3. **Android:** `MainActivity.startEngine` starts the fake where the ARM
   check fails in a debug build, instead of "No engine on this device".
