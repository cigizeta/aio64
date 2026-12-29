# The Explorer's lines: a table in ECO's style -- Plan

Status: approved (developer, 2026-12-29), written; tests to be run, to be tried
on the phone and on Windows.

## What it is

- The Explorer's list shows one move ahead. The table shows where the moves
  lead: the main lines from the board's position, laid out as in Chess
  Informant's encyclopedia. An addition to the list, not a replacement.
- Made from the book the app already has, for the position on the board, and
  again after every move. Nothing typed, nothing stored, the book unchanged.
- **Only lines:** no games, no percentages; there is no room, and the list has
  them (developer).
- What people played, not what is best: never called "theory".
- Read-only, and there in ongoing games too, as the list.

## The table

- A column for each move number, six of them, the numbers on top. A row is a
  line: White's move above Black's.
- With a larger font in Android's settings, fewer columns, never less than three:
  as many as fit, measured on `Nbxd5+` (developer). Never a move cut short, nor
  text smaller than the user chose. The lines are chosen for that length.
- What a row shares with the row above is not repeated: "…" stands at the last
  move shared, blank before it. With Black to move, the first cell has "…" in
  White's place.
- Ten rows at most, as SCID's default.

## Which lines

Inspired by SCID's theory table, which merges the least played lines of a set of
games until few are left. Our book has positions and counts, not games, so the
other way round:

1. The first row is the most played move, again and again, to the last column or
   the book's end.
2. The most played alternative not shown yet, anywhere along the rows there are,
   opens a new row, which goes on in the same way.
3. Until there are ten rows, or nothing is left.
4. A line that reaches a position already in the table is left out, and the next
   most played takes its place (developer): it would go on with the very same
   moves. Seen with 1. d4 Nf6 2. c4 e6 3. Nf3 and 2. Nf3 e6 3. c4. SCID does not
   notice: it compares the written moves, but its rows come from real games, and
   have footnotes. The replies on the way that lead elsewhere can still open rows.

An alternative counts at most the games of the move that leads to it: the book
pools transpositions, so a rare move can lead to a very popular position.

## The switch

Two icons at the right end of the opening's name, a list and a table, the current
one underlined. The choice is remembered (`Settings.explorerLines`), the list at
first.

The rule for icons (developer, 2026-12-29, after a single icon was unclear):

- **An action** (sound, copy, delete): the icon shows what a tap does, with a
  text wherever it could be misread.
- **A choice between views** (the tabs, list or table): all are shown, the current
  one marked.

## Scrolling

Nothing is fixed (developer, as in the other tabs): the opening's name, the two
icons and the move numbers scroll away with the rows, in the list too.

## Postponed: the evaluation

ECO ends each line with one. Stockfish could compute it with the book
(developer); postponed, see TODO.md.

## Steps

1. `book/BookLines.kt`, a pure function, with its test.
2. `AnalysisState`, `Settings` and both apps: the choice.
3. `ExplorerTab.kt`: the lines read with the rest, the table, the switch;
   `TableIcon` and `ListIcon`.
4. README.md, TODO.md.

## To check

- `./gradlew :shared:jvmTest`.
- On the phone: six columns fit at the usual font size (yes, developer); with the
  font at its largest in Android's settings, fewer, and no move cut.
- With White to move and with Black; deep in an opening, where the book ends.
- Moving on the board with the table shown: no flash, no wait.
- The choice survives a restart.
- An ongoing game and Calculation have the table too.
