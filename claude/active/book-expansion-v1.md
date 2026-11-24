# Book expansion -- Design

Status: in discussion (2026-11-24); decisions below agreed with the
developer, open questions at the end. No plan yet. Extends
master-book-v1.md (the first book: Lichess's openings only, depth 20,
evaluations only). Implementation waits until the first book is pinned
(master-book-plan-v1.md, step 8).

## Goal

Grow the engine book beyond the Lichess openings with Stockfish's own
good moves, in calibrated steps, stopping when the book is big enough.

## Decisions

- **Trunk:** the Lichess openings are always in the book, whatever the
  cost of their lines. The budget below only decides what the expansion
  adds beyond them.
- **Search:** MultiPV 5 at depth 20, one thread per engine, as the first
  book (same engine and settings, so the evaluations stay comparable). A
  position contributes at most 5 moves.
- **Unit:** expected score, from the mover's side, in points from 0 to
  100. A move's loss is the drop in expected score against the best move
  of its MultiPV.
- **Conversion (Lc0's formula, for now):**

  ```
  Q     = atan(cp / 90) / 1.5637541897
  score = (Q + 1) / 2
  ```

  Mates count as 100 or 0. The constants were fitted to make Lc0's
  centipawns read like Stockfish's, before Stockfish 15.1 rescaled its
  scores; they will be calibrated against Stockfish 19 later. One common
  function, shared with the game review, so a calibration changes both.
  To verify the constants against the Lc0 source before implementing.
- **Admission:** a move whose loss reaches the ?! threshold (a 10-point
  drop) is not added. The threshold is the game review's (R8), so a book
  move is never flagged ?! by the review.
- **Line cost:** counted from the initial position, each ply costs a
  fixed charge plus its loss; a line is expanded while its total stays
  within a budget of 100. The fixed charge bounds the length of
  error-free lines (without it, best-move lines would never end): a line
  of best moves gets 100 / charge plies.
- **Descent:** the charge starts at 10 (10 plies) and is multiplied by
  2^(-1/4), about 0.84, at each step, so it halves every four steps:
  10, 8.4, 7.1, 5.9, 5, 4.2, 3.5, 3.0, 2.5. The floor is 2.5 (40 plies,
  20 moves): beyond that the book is already huge. Small steps, so the
  growth factor of the first steps predicts the later ones, and the
  descent can stop at any step.
- **Steps nest:** a lower charge only lowers each line's cost, so each
  step's book contains the previous one. The evaluations cache (the
  progress file, keyed by position) is reused: a step only searches the
  positions the previous steps did not reach. Its header records engine,
  depth and MultiPV; the charge is not in it, since it decides which
  positions are visited, not how they are evaluated.
- **Steps and versions:** each step writes a complete book file with its
  counts and timing; only a step the developer chooses to ship becomes a
  pinned book version. Calibration does not use up versions.

## Rough size

The size depends on how many moves per position are close to the best,
unknown until measured: a simple model gives anywhere from tens of
thousands to about a million positions at 40 plies. At 16 bytes per
entry, a million positions is about 50 MB; at MultiPV 5 and depth 20,
roughly 4 to 5 positions per second on the development machine, so about
2 to 3 days. The first steps measure the real growth.

## Open questions

- Opponent mistakes: should the book also cover the opponent's plausible
  inaccuracies (to learn how to punish them), with errors charged
  differently for the two sides?
- Whether a cutoff for decided positions (e.g. beyond 2.00) is still
  needed, since losses in expected score are small there.
- The game review's exact ?! threshold and curve (R8, item 3).
- The book format: whether entries record the step that added them.
