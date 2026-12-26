# Accuracy in Aio64

Specification for Claude Code. Implement accuracy from the definition below.
Do not copy or adapt the Lichess or Chess.com formulas: the definition comes
first, and the code follows from it.

## 1. Definition

### Value of a position

`V(p)` is the expected score of the **side to move** in position `p`:
win = 1, draw = 0.5, loss = 0. So `0 <= V(p) <= 1`.

### Loss of a move

The player to move in `p` plays `m`:

```
before = V(p)
after  = 1 - V(apply(p, m))
loss   = 0 if m is the engine's first choice in p, else max(0, before - after)
```

The first choice is free because the position after it is searched with one ply
of advantage: a drop found there is the engine correcting itself. The exception
is a move that ends the game in a draw by rule, always charged: the engine does
not know of the repetition.

`1 - V` is needed because after the move the side to move is the opponent.

**Loss is the expected points the move gave away.** 0 is a perfect move,
1 is a win thrown to a loss. Always `0 <= loss <= 1`: the clamp gives the lower
bound, and `V` being in 0..1 gives the upper one.

### Why the clamp

With perfect values the clamp would do nothing. A position is worth exactly what
its best move is worth:

```
V(p) = max over all legal m of (1 - V(apply(p, m)))
```

so no move can be worth more than `V(p)`, and `before - after >= 0`.

Our `V` is an estimate and does not guarantee this. `before` and `after` come
from two separate searches, and the second one starts one move later, so it can
see further. When it finds that the move was better than expected, `before -
after` is negative.

A negative loss has no meaning: a move cannot give away less than nothing, and
playing well cannot create expected points that were not already there. It means
that `before` was too low. The clamp corrects exactly that, because

```
max(0, before - after) = max(before, after) - after
```

In words: if the played move turns out better than the estimate of the position,
the position was worth at least that much, so the played move becomes the best
one known and its loss is 0.

### Accuracy of one move

```
accuracy(loss) = (1 - loss) / (1 + K * loss)

HALF_LOSS = 0.1
K         = (1 - 2 * HALF_LOSS) / HALF_LOSS     // = 8
```

This is the hyperbola through three points:

| loss      | accuracy | meaning                    |
|-----------|----------|----------------------------|
| 0         | 100%     | nothing given away         |
| HALF_LOSS | 50%      | the only tunable choice    |
| 1         | 0%       | a win thrown to a loss     |

### Accuracy over n moves

Take the moves of **one player**, leaving out forced moves (positions with only
one legal move). For the `n` moves that remain, with `S` = sum of their losses:

```
avgLoss  = S / n
Accuracy = accuracy(avgLoss) = (n - S) / (n + K * S)
```

**The accuracy of a game is the accuracy of its average move.**
For `n = 1` it is the one-move formula. For `n = 0` it is undefined.

Average the losses first and apply the function once. Do **not** average the
accuracies of the moves.

## 2. Why it is this way

- **Expected points, not centipawns.** Losing 300 centipawns matters in an
  equal position and hardly at all in a won one.
- **Difference, not ratio (`after / before`).** With the ratio, win -> loss and
  draw -> loss both score 0%, and it is undefined when `before = 0`.
- **A curve, not the straight line `1 - loss`.** On the line, losing 0.05 in a
  single move still reads 95%, so small slips are invisible.
- **This hyperbola.** It reaches 0 and 1 exactly, always decreases, and its one
  constant answers one question: which loss reads as 50%?
- **f(average loss), not the average of accuracies.** The same points lost in
  the same number of moves must give the same accuracy. The average of
  accuracies rewards concentrating the damage in one blunder.
- **Forced moves are left out.** With one legal move there is no decision to
  measure, and counting it would only dilute the mistakes.
- **Not the plain harmonic mean.** A single move with accuracy 0 would give 0%
  for the whole game.

The loss decides what is better or worse. `HALF_LOSS` decides only how the
number reads: changing it never changes the ranking of two moves or two games.

## 3. Implementation

### Computing V

Use the conversion from centipawns to expected score that **Aio64 already has**.
Do not add a second one, and do not switch to Stockfish's WDL output.

It is a logistic curve, where `c` is the constant already in the code,
ln(10) / 400 = 0.00576 (Elo's formula, `Uci.expectedScore`):

```
V(cp) = 1 / (1 + exp(-c * cp))
```

Find it in the code and check:

- **Range:** the result is on 0..1. If it is a percentage, divide by 100.
- **Point of view:** `V` is for the side to move. If the stored score or the
  conversion is from White's side, use `1 - x` when Black is to move.
- **Symmetry:** `V(-cp) = 1 - V(cp)`. The logistic has it by construction;
  cover it with a unit test, because the loss depends on it.
- **Mate scores:** exactly 1 or 0, as the code already has it. Missing a mate
  but staying at +10 has a small loss, about 0.003, or 97%.

Do not ask the engine about finished games:

| Position                               | V   |
|----------------------------------------|-----|
| side to move is checkmated             | 0   |
| stalemate, or any other draw by rule   | 0.5 |

Repetition, the fifty-move rule and insufficient material count only when they
ended the game, for its final position. A draw by agreement does not.

### One evaluation per position

`after` for one move and `before` for the next come from the same position, so
a game of N plies needs N + 1 evaluations. Use the review's final scores, the
deepest it has for each position: the losses are the ones behind the move
classes, so the two never contradict each other.

### Search noise

The clamp is part of the definition (see "Why the clamp"). Apply it to each
move, before summing. Never clamp only the total: a negative difference would
then cancel a real loss.

Known limit: the clamp corrects only one direction. If the second search finds
the move worse than expected, the difference is counted as a loss, unless the
move was the engine's first choice. Average losses are therefore slightly too
high (see "Noise floor").

### Forced moves

If `p` has exactly one legal move, leave that move out of both `S` and `n`.
Its loss is 0 in theory, but search noise could make it positive. The position
itself still needs its evaluation, because the previous move uses it.

### What to store

Store the **loss** of each move and whether the move was forced, never only the
accuracy. Then `HALF_LOSS` can change without analysing any game again. Reviews
made before this have no losses, and no accuracy until made again.

To combine moves (a phase, a game, many games), add up `S` and `n` and apply
the formula at the end. Never average percentages.

### Pseudocode

```
HALF_LOSS = 0.1                                 // provisional; must be in (0, 0.5]
K = (1 - 2 * HALF_LOSS) / HALF_LOSS             // derived, never hard-coded

moveLoss(vBefore, vNext)  = max(0, vBefore - (1 - vNext))   // 0 for the first choice
accuracy(loss)            = (1 - loss) / (1 + K * loss)
gameAccuracy(moves):
    losses = [m.loss for m in moves if m.legalMoveCount > 1]
    return none if losses is empty, else accuracy(sum(losses) / size(losses))
```

Keep these as pure functions, separate from the engine and the UI.

### Display

- Show the percentage alone, not the total points lost: it would be read as
  centipawns. Easy moves dilute mistakes in long games (a single 0.5 blunder
  gives 81% in 20 moves and 93% in 60); the Review tab's counts of blunders and
  mistakes reveal them.
- If `n = 0` (no moves, or all of them forced), show a dash, not 100%.

## 4. Tests

With `HALF_LOSS = 0.1`. Moves are neither forced nor the engine's first choice
unless stated:

| Input                                 | Expected     |
|---------------------------------------|--------------|
| loss 0                                | 1            |
| loss 0.05                             | 0.6786       |
| loss 0.10                             | 0.5          |
| loss 0.20                             | 0.3077       |
| loss 0.50                             | 0.1          |
| loss 1                                | 0            |
| 20 moves, one loss of 0.5             | 0.8125       |
| 20 moves, ten losses of 0.05          | 0.8125       |
| 20 moves, one loss of 1               | 0.6786       |
| 60 moves, one loss of 0.5             | 0.9297       |
| 20 moves, one loss of 0.5, plus 10 forced moves | 0.8125 |
| only forced moves                     | none         |
| no moves                              | none         |
| before 0.70, V after the move 0.45    | loss 0.15    |
| the same, the engine's first choice   | loss 0       |
| before 0.50, V after the move 0.48    | loss 0 (clamped from -0.02) |

Also check that:

- accuracy strictly decreases as loss grows from 0 to 1;
- `accuracy(HALF_LOSS) = 0.5` for other values, such as 0.2 and 0.25;
- White's and Black's moves are kept apart, with the right point of view;
- a move that gives checkmate has loss 0;
- the existing conversion satisfies `V(-cp) = 1 - V(cp)` and `V(0) = 0.5`.

## 5. Still open: HALF_LOSS

0.1 is the starting value (2026-12-26): harsh on purpose, and where a move
starts to count as a mistake in the review. The author will confirm or change
it by experience, using the app on real games. So:

- keep it as one named constant, in one place;
- compute accuracies from the stored losses when they are displayed, so that a
  new value applies at once to every game already reviewed;
- do not tune it. The Lichess value below is a reference point, not a target.

### Reading HALF_LOSS in centipawns

From an equal position, the drop that reads as 50% is:

```
cp = ln((0.5 + HALF_LOSS) / (0.5 - HALF_LOSS)) / c      // for HALF_LOSS < 0.5
```

With c = 0.00576, the constant in the code:

| HALF_LOSS | Drop from 0.00 that reads as 50% |
|-----------|----------------------------------|
| 0.20      | about 1.5 pawns                  |
| 0.15      | about 1.1 pawns                  |
| 0.10      | about 0.7 pawns                  |

So the question to answer by experience is: from an equal position, how many
pawns must a move throw away to deserve 50%?

### Reference point: Lichess

Lichess's one-move formula (with its +1 bonus) reads 50% at a loss of about
0.157 on its own scale, whose constant is 0.00368: a drop of about 1.8 pawns
from an equal position. Losses on the two scales cannot be compared directly.
On Aio64's steeper one the same drop is a loss of about **0.23**, so from an
equal position any `HALF_LOSS` below that is harsher than Lichess.

This holds for single moves only. Game accuracies will differ from Lichess with
any `HALF_LOSS`, because Lichess averages the accuracies of the moves in its own
way, while here the losses are averaged first. Do not use Lichess's game scores
as expected values in tests.

## 6. Trying the model on real games

These are experiments for the author, not features to build. The code only has
to make `S`, `n` and `S / n` easy to read for a group of games.

### Test: does the loss measure strength?

Compute the average loss per move, `S / n`, for four groups of games. The
expected order is:

```
Stockfish < Fattorini < top humans < the author
```

If the order holds with clear gaps, the loss is measuring strength.
`HALF_LOSS` plays no part in this test, because it never changes a ranking.

A second test: old and new versions of Fattorini with a known Elo difference,
against the same opponents, from the same openings, at the same time control.
The average loss should fall as the Elo rises.

### Noise floor

Reviewing Stockfish's own games does not give 0: at another depth it does not
always play the review's first choice. For the other moves `max(0, before - after)` keeps
the noise that looks like a loss and drops the noise that looks like a gain. The
value measured there is the smallest average loss the review can distinguish.

The judge must also be stronger than the player. The author expects Fattorini to
be far weaker than Stockfish even at unequal depth, so its average loss should
be clearly above the floor. If it is not, review its games at a higher depth
before drawing conclusions.

### Choosing HALF_LOSS from the results

There is one constant, so one group fixes it and the others are a check. If a
typical game of the author has average loss `x` and should read accuracy `A`:

```
K         = ((1 - x) / A - 1) / x
HALF_LOSS = 1 / (K + 2)
```

Example with invented numbers: x = 0.04 and A = 75% give K = 7 and
HALF_LOSS = 0.11. A top player with average loss 0.01 then reads 93%.

### Keeping the comparison fair

- Use the same search settings for every group.
- Among humans, compare the same time control.
- Take about 20 games or more per group, and add up `S` and `n`.
- For top players, use their games reviewed in Aio64, not the accuracy that
  Chess.com shows, which has a different and unpublished definition.
- Opening preparation (humans) and opening books (engines) lower the average
  loss without measuring play.

### What to watch

- **Bunching:** if most games read between 90% and 97%, lower `HALF_LOSS`.
- **One blunder against many slips:** the model gives them the same accuracy
  when the total loss and the number of moves are equal. This is its strongest
  assumption. If it feels wrong, the averaging must change, not `HALF_LOSS`.
- **Long won endgames:** many easy moves raise the number. The Review tab's
  counts of blunders and mistakes should reveal it.

## 7. Remarks on the definition

Not tasks. These are consequences of the definition, to be reasoned about. Do
not "fix" them in the code.

### Accuracy is relative to V

Under perfect play, accuracy is well defined. `V` is the true value of the
position, the clamp never acts, and the losses explain the result exactly:

```
result - V(start) = sum of the opponent's losses - sum of own losses
```

But the true value is only 0, 0.5 or 1, so a loss can only be 0, 0.5 or 1. Every
move that keeps the result is perfect, and in a lost position every move is
perfect. It is also not computable, except in positions simple enough to solve.

With an estimated `V`, accuracy says more, but it depends on who estimates. It
is well defined only **relative to a given V**: this conversion, this engine,
these search settings. "The accuracy of a game" has no absolute meaning, and two
accuracies can be compared only if they come from the same `V`.

### The losing side pays for losing its last chances

A player has expected score 0.1, plays moves as good as the engine's first
choice but not that very one, and ends at 0.0. He can still be charged for that
0.1. (Only the first choice itself is free.)

This is not necessarily a bad property. The 0.1 was his remaining chance to save
the game. The opponent converted correctly and the chance is gone. The loss
records it, although "points that slipped away" describes it better than "points
he gave away".

The cost is limited. In a steady decline the total cannot exceed the initial 0.1,
however long he resists. With HALF_LOSS = 0.1:

| How the 0.1 is lost                          | Accuracy         |
|----------------------------------------------|------------------|
| all in one move                              | 50% for the move |
| over a 20-move game, other moves perfect     | 96%              |
| over a 40-move game, other moves perfect     | 98%              |

To excuse him, one would have to decide which drops are his fault. That needs
the perfect `V`, which we do not have.

The same happens to the side with a small advantage that dissolves with best
play.

### Who pays depends on when the engine notices

A drop is charged to a player only if it appears between the positions before
and after **his own** move. If it appears across the opponent's move, it is a
negative loss for the opponent, the clamp makes it 0, and nobody pays.

So with an estimated `V` the losses do not explain the result exactly, as they
do under perfect play.

### Drift is bounded, zigzag is not

If the evaluation drifts in one direction, the total loss is at most the total
change. If it oscillates (0.55, 0.50, 0.55, 0.50...), drops can be charged to one
side and rises to the other, and the clamp prevents them from cancelling. The
total then grows with the length of the game. That is noise, and the noise floor
in section 6 measures it.
