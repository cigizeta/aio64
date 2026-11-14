# Opening names

`a.tsv` to `e.tsv` are copied unchanged from the Lichess chess-openings
data set:

- Repository: <https://github.com/lichess-org/chess-openings>
- Commit: `3ba6b20d31b2e6125cb0e6a2e792f400717d9d39`
- License: CC0-1.0 (public domain dedication). No attribution is
  required; Mentes credits the source anyway, here, in the README and
  in the About dialog.

Columns: `eco` (ECO code), `name` (English opening name), `pgn` (the
moves reaching the position). Mentes computes each position from `pgn`
with its own chess rules at startup.

## Updating

1. Get the newest commit:
   `git ls-remote https://github.com/lichess-org/chess-openings HEAD`
2. Download the five files at that commit from
   `https://raw.githubusercontent.com/lichess-org/chess-openings/<commit>/<x>.tsv`
   for `<x>` in `a` to `e`.
3. Update the commit above.
