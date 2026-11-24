# Game review -- Brainstorm

Status: brainstorm (2026-11-24), no design yet. Game review is R8 of
mentes-desiderata.md, the research core: no AI. Its button is the bulb
in the controls row, a placeholder today.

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
