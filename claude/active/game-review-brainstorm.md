# Game review -- Brainstorm

Status: brainstorm (2026-11-24), resumed 2026-12-23: version 1 is being
designed (see "Decided (2026-12-23)" below), no plan yet. Game review is
R8 of mentes-desiderata.md, the research core: no AI. Its place is the
seventh symbol of the portrait tabs, a placeholder today
(review-tab-plan.md).

## Decided (2026-12-23)

**Scope of version 1 (developer).** Annotations only, all classes from
`!!` to `*`. No engine lines added as variations, no explanations, no
summaries. Only the main line is reviewed.

**Which games, what is saved.**
- Finished games in the database: the review is saved with the game,
  with its level and date (see Storage below).
- Anonymous analyses (a pasted PGN, a new analysis, a board whose game
  just ended and is not synced yet): reviewable, never saved.
- A saved review is replaced only by a deeper one (a higher level); a
  lower or equal level shows the saved one. "Reviewed once" is a
  version 1 limitation, not a principle.

**Engine scheme.**
- MultiPV 1 always. One search per position of the main line: the
  search before a move gives the best evaluation, the search after it
  (sign flipped) gives the played move's. Loss = best minus played,
  never below zero; the played move is best when it is the engine's
  first choice.
- Where the played move was the best and there was more than one legal
  move: a second search excluding the best move (`searchmoves` with the
  other legal moves) gives the second best, the input to `!`.
- Forced moves (one legal move): no search, no annotation.

**Measure** (developer). No formula: Stockfish's own WDL
(`UCI_ShowWDL`), expected score = W + D/2, in points out of 100. Loss =
expected score before the move (best) minus after it (played). A mate is
1000/0/0, no special case. Stockfish's model is steeper than Lichess's
curve (+1.00 is about 50% wins, an expected score near 75%), depends on
the Stockfish version (saved with the review), and accounts for material
and phase. Considered and set aside: Lichess's formula (scale about 272
cp), Fattorini's Elo convention (about 174 cp; it defines Fattorini's
centipawn, not Stockfish's).

**Every constant is a working value** (developer): the cutoffs (`?!`
from 5, `?` from 10, `??` from 15, excellent under 2, good under 5), the
pass 2 margin, the bands' 50%, the decisive cutoff. The first
implementation uses them, starting from Lichess's cutoffs (0.1, 0.2, 0.3
of its winning chances on -1..1, that is 5, 10, 15; from forum quotes of
lila's Advice.scala, an older commit). Calibration (developer): an
optional cross-check against Lichess's own verdicts on the developer's
analysed Lichess games, then dog-fooding by eye. No calibration tool in
version 1.

**Two passes** (inspired by Chess PGN Master's blunder check).
- Pass 1: every position, `go nodes N1`. Provisional classes.
- Pass 2: the positions before and after each flagged move, `go nodes
  N2`. Each position keeps its deepest evaluation; all classes are then
  recomputed (a position is shared by two consecutive moves).
- Flagged: a provisional loss within a margin of a cutoff (the margin is
  open); the played move is the best (the `!` search runs here, at N2);
  a sacrifice (`!!` candidate); a move after the opponent's `?` or `??`
  (`*` candidate). A clear mistake far past its cutoff is not flagged.
- Nodes only: no depth limits (developer: D1 and D2 dropped for
  simplicity). Depth alone is no measure in endgames.

**Levels** (developer), nodes per position, pass 1 / pass 2:

| Level | N1 | N2 |
|---|---|---|
| Fast | 0.5M | 1M |
| Standard | 1M | 2M |
| Deep | 2M | 4M |

For scale: Lichess's normal server analysis is 1M nodes per position,
one pass, MultiPV 1 (lila Work.scala, `manualRequest`). Waits are to be
measured; rough desktop guesses for 80 positions: 40 s, 80 s, 2.5 min.

**Engine conditions.**
- One thread, on the phone and on the desktop: the machine stays free.
- 16 MB of hash for the review, whatever the board's engine uses.
- No hash reset between positions: positions run in game order on one
  engine, pass 2 reuses pass 1's table. The review's engine starts each
  review empty. Reproducibility is not required.
- No waste: a mate found or a decisive evaluation settles the position
  (working value: expected score beyond 99 or below 1); a forced move
  gets no search.
- The board's Stockfish is paused during a review and resumes after,
  with its own settings.

**The dialog.** A review runs inside a modal dialog: progress and a
Cancel button. Clicking outside and Back do nothing (as every dialog,
TODO.md). Cancel discards the partial review. When it ends, the dialog
closes and the annotations show on the moves. Closing the app loses the
review, nothing saved.

**Pass 2 margin.** m = 2 win-probability points around each cutoff (2,
5, 10, 15) as the working value. The final m comes from calibration: run
both passes at full width on sample games, see how far losses move from
N1 to N2, and pick the m that covers about 90% of the moves whose class
changed.

**Best, excellent, good** (developer). Best: the engine's first choice.
Excellent: not the first choice, loss under 2. Good: loss from 2 to under
5. None shows a symbol.

**`!` changes the outcome** (developer: Chess.com gives too many great
moves; recaptures as a filter are a heuristic that may fail). A best
move cannot change the outcome against the position just before it: it
only can after the opponent's mistake. So `!` is: the mover's band
(losing, balanced, winning, by win probability) after the move is better
than two plies before, the second best (from the second search) would not
reach that band, and the move is not forced. "The opponent erred and you
found the only punishment": the mirror of `*`. An even recapture is not
`!` (the band did not change). The only move that merely holds the band
is best, not `!`. Bands (developer: avoid D): from Stockfish's W and L,
not the expected score. Winning: W at least 50%. Losing: L at least 50%.
Balanced: neither. This matches Stockfish's own +1.00 (50% to win) and
adapts to the phase. Considered: 35/65, 30/70, 1/3-2/3 of the expected
score (35/65 calls a slight edge winning).
Peers: Chesskit (open source) excludes simple recaptures, lost positions
and alternatives already over 97, and takes "only good move" (second best
10 worse) or "changes the outcome" (gain over 10 crossing 50); Chess.com
publishes no thresholds; Lichess has no `!`.

**`!!` stands on its own** (developer: not bound to `!`). Working
definition: the move is best or excellent (loss under 2); it is a real
sacrifice; the mover is not worse after it (expected score at least the
lower band); the mover was not winning anyway (the best non-sacrifice
alternative stays below the upper band; uses the second search); not
forced. A real sacrifice is judged along the engine's line (developer):
following the best line after the move for a few plies (working value 4
to 6), the mover stays behind in material by at least a minor piece
against the position before. Static exchange alone was set aside (it
misses delayed payoffs and flags trades that come straight back).

**`*` mirrors `!`.** The opponent erred (the best move now would put
the mover in a better band than two plies before) and the move did not
take it (after it, the mover is back in the old band or worse). A gain
missed within the same band is an ordinary inaccuracy or mistake.

**Overlaps.** `*` wins over the loss classes (developer): a miss shows
`*`, its size is in the loss. `!!` wins over `!` (proposed). One symbol
per move.

**The Review tab** (the seventh symbol). Annotations show next to the
moves in the Moves tab; the Review tab's space holds the stats, as the
panel beside Chess.com's board (developer). For now only a count per
side for every class, with a symbol or not: `!!`, `!`, best, excellent,
good, `?!`, `?`, `??`, `*`. Not yet: tapping a count to step through its
moves, accuracy, a game rating. Before a
review: what it does, and the Review button.

**Best, excellent and good** (developer): stored in the database with
every other class; unmarked in the Moves tab in version 1. They show only
as counts in the Review tab.

**Storage** (developer). A new table, `games` untouched, no migration:
`reviews (game_id INTEGER PRIMARY KEY REFERENCES games (id) ON DELETE
CASCADE, level TEXT NOT NULL, reviewed_at INTEGER NOT NULL, classes TEXT
NOT NULL)`. `classes` holds one character per ply of the main line: `B`
brilliant, `G` great, `b` best, `e` excellent, `g` good, `i` inaccuracy,
`m` mistake, `x` blunder, `s` miss, `-` forced. One row per game row (a
game stored under two accounts is reviewed per row). Not stored, by
choice: N1 and N2, the engine version, a rules version, the numbers
behind the classes. This narrows "save the parameters" above to the
level: the level's meaning is the code's, and a recalibration cannot
reclassify saved reviews without reviewing again.

**Where the level is chosen** (developer). Tapping the light bulb on a
board not reviewed opens a dialog: the three levels, each with a rough
wait, the last one chosen preselected (no Settings entry), Review and
Cancel. Review turns the same dialog into the progress view. On a board
already reviewed, the bulb shows the tab: the counts, "Reviewed at
<level>", and "Review deeper" (the same dialog, deeper levels only; none
at Deep).

**Still open:** nothing blocking a plan; the waits per level are
measured by using the app, on the desktop and the phone.

## Starting features (developer, 2026-11-24)

1. **Move classification**, every move. The classes (developer,
   2026-11-24), symbol first:
   - `!!` brilliant
   - `!` great, or only move
   - best (no symbol)
   - excellent (no symbol)
   - good (no symbol)
   - `?!` inaccuracy
   - `?` error
   - `??` blunder
   - `*` miss (the opponent's mistake not punished, as Chess.com's
     Miss; "missed win" folds into it)

   `*` is the developer's own symbol for miss, filling a gap in the PGN
   annotation set (shown in the app only; Copy PGN strips annotations,
   so it never clashes with the result `*`). Forced moves (a single
   legal move) get no annotation. Moves of both sides are classified. No "book" class: Aio64's book is
   its own (Stockfish over Lichess's opening names), not a standard
   reference, so it has no authority to call a move book or not
   (developer). Each class still needs its exact definition.
2. **Move explanation**, every move: a motif, ambitiously a sentence in
   natural language, as Chess.com tries ("Nf3?? leaves the bishop on e5
   undefended; Qd4 forks it and the king"). Built by rules and templates
   from the position and the engine's lines, never by AI.
3. **Average centipawn loss**, both players.
4. **Accuracy**, both players, **strict**: not inflated the way
   Chess.com's is for commercial reasons. One idea: from win-probability
   loss (the Lc0-style formula of book-expansion-v1.md), averaged so that
   one blunder cannot hide among thirty easy moves.
5. **The best move when it was not played**: its line added as a
   variation in the tree. Needs its own design: line length (a cap, or
   where the evaluation settles), which classes get a variation (all, or
   inaccuracy and worse), existing variations and re-reviews (extend or
   leave, never duplicate), marking (review variations greyed?), and
   Copy PGN (variations are moves, not annotations: kept or stripped?).

## Review effort (setting)

Developer (2026-11-24): a setting for how much effort a review puts in,
in the spirit of Chess.com but redesigned. Ideas proposed by Claude, not
yet discussed:

- Levels named for the effort (Quick, Standard, Thorough), each showing
  its expected cost for this game ("about 1 min"); depth or nodes
  hidden behind the level.
- Adaptive effort: a quick pass over every move, then more only where
  it matters (moves near a class boundary, candidates for `!` and `!!`,
  critical moments). The level sets how much the second pass digs.
- Nodes instead of depth or time, one thread per game: the same game
  gets exactly the same review every time, on any PC (reproducible,
  research-grade); several games may run in parallel in batch review.
- Review again, deeper: a stored review records its level; a higher
  level replaces it, a lower one never overwrites a deeper one.
- A review setting, separate from the live engine's (perhaps a Review
  section in Settings).

Open: adaptive or flat; reproducibility worth one thread per game; how
many levels, and whether one is "no limit" (overnight).

## Decided

- Annotations come from game review only, never from the user; they are
  shown in the app, and Copy PGN always strips them (TODO.md, scope).
- Aio64 is not a PGN editor and not a database (TODO.md, scope).

## Later (listed, not in the starting set)

- Counts per class, for each side.
- Evaluation graph: win probability over the moves, clickable, mistakes
  marked.
- Critical moments: the 3 to 5 deciding moves, with next and previous
  mistake navigation.
- Phases: accuracy for opening, middlegame, endgame. (Not "where the
  game left book": the book is no authority on that.)
- The clock: mistakes against time left ("4 of 5 mistakes with under 30
  seconds"), from the clock data the sites record.
- Retry your mistakes as puzzles (R13).
- Profile across games: accuracy over time, by phase, opening, time
  control; recurring motifs (Q18).
- Reviews stored with the game, with their depth; batch review in the
  background.

## Research notes

- **A test set for motifs:** the Lichess puzzle database (CC0, millions
  of puzzles), each puzzle tagged with themes (fork, pin, skewer,
  discoveredAttack, backRankMate, hangingPiece, trappedPiece, ...). A
  motif detector can be measured on it: precision and recall per theme.
- Classification by win-probability loss is known technique (Lichess
  uses fixed thresholds; Chess.com's expected points adjust for rating).
  Open: rating-aware or absolute thresholds.
- Only move needs MultiPV (the gap between the best and the second
  best).

## Open questions

- Rating-aware or absolute classification?
- The strict accuracy formula: which, and how to validate "strict".
  Whether forced moves count in accuracy and ACPL (they get no
  annotation; counting them as perfect would inflate accuracy).
- How deep the explanation goes: the motif's name, or the squares,
  targets and line shown on the board.
- Engine depth or time per move for a review (desktop first; the phone
  later, Q20).
