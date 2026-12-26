# Accuracy -- Implementation plan

Status: approved and written (developer, 2026-12-26); being dog-fooded. The
definition is in accuracy.md; this is how it goes into the code.

## Decided (developer, 2026-12-26)

- **`HALF_LOSS` = 0.10**: harsh on purpose. It is where a move starts to count
  as a mistake (10 points), so such a move reads 50%.
- **The engine's first choice loses nothing.** The next position is searched
  with one ply of advantage: a drop it finds is the judge correcting itself.
- **The same losses as the move classes**, from the review's final scores:
  depth 20 where there is one, which has more authority, else depth 16.
- **A draw by rule is worth 0.5.** When the game ended by repetition, the
  fifty-move rule or insufficient material, so is its final position, for the
  accuracy and the classes. Not a draw by agreement, nor a repetition in a game
  that went on. The move that ends the game so is charged even if it is the
  engine's first choice: the engine does not know of the repetition.
- **Old reviews are tolerated:** no accuracy ("--") until the game is reviewed
  again. Nothing is converted.

## What is stored

The loss of each ply, not the positions' scores as first proposed: with the
first choice free, scores alone no longer give the loss. A new `HALF_LOSS`
applies at once to every review. A new conversion from centipawns needs Review
again, which takes seconds, the searches being kept.

## Steps

1. **`Accuracy.kt`:** `dummyAccuracy` goes. Pure functions instead:
   `HALF_LOSS`, `K` derived from it, `accuracy(loss)`, and for each side the sum
   of its losses `S` and the number `n` of its moves that were not forced.
   Losses are on 0..1 here; the classes' 0..100 is divided by 100.
2. **`Classification.kt`, `ReviewRunner.kt`:** `review` takes whether the game
   was drawn by rule, and returns the classes and the losses together. Drawn by
   rule, the final position is worth `EVEN` and is not searched, and the last
   move does not count as the engine's first choice. In an equal position that
   move is then Excellent, not Best; neither shows a symbol.
   `ReviewRules.VERSION` becomes 2.
3. **`AnalysisState.reviewGame`:** tells `review` how the game ended, from the
   record's termination ("repetition", "fifty-move", "insufficient"), and saves
   the losses. `BoardReview` holds them too.
4. **The database:** a column `losses` in `reviews`, added with `ALTER TABLE`,
   null for older reviews: one entry per ply, separated by spaces, in
   ten-thousandths of a point, "-" for a forced move. `StoredReview` and
   `GameSummary` carry it.
5. **Finished games:** the two real accuracies where the dummy ones were, in
   the same format (87.4). "--" for an older review, or a side with only forced
   moves.
6. **The Review tab:** one row above the classes, Accuracy (87.4), for White and
   Black. Not shown for an older review. Considered and dropped (developer,
   2026-12-26): the total points lost. The counts of blunders and mistakes tell
   more, and it would be read as centipawns.
7. **Tests:** the table in accuracy.md; the first choice free; a draw by
   repetition from a winning position is a blunder, first choice or not, and
   the same position without the draw is not; forced moves left out; Black
   moving first; the losses saved and read, old rows without them;
   `expectedScore` symmetric, and 0.5 at 0. The test that holds the rules'
   version, updated.
8. TODO.md: the postponed accuracy entry replaced.

## To check

- `./gradlew :shared:jvmTest`.
- A game reviewed before: "--" in the list, Review again in its Review tab;
  pressed, the accuracies appear in both.
- The Accuracy row in the Review tab fits the phone's width.
- By experience: whether 0.10 reads right.
