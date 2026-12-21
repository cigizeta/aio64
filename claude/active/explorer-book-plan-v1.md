# The Explorer's book: implementation plan, v1

Status (2026-12-19): **both parts done; the Explorer works on the phone.**
Left: the Polyglot book tried with lichess-bot. Design:
explorer-book-desiderata-v1.md.

Measured (minimum 10): 863,790 games, none skipped or cut, the same number
as Fattorini's; 131,621 positions, 177,274 moves; 123 s. At 20: 63,370
positions, 85,387 moves.

Compared with Fattorini at 9: 147,625 positions and 198,802 moves here,
145,189 and 196,306 there, about 1.5% fewer. Its rules (read in its code)
leave out more: positions not reachable from the start through positions
that all have 9 games, plies after the 60th, games without a result, moves
that repeat a position, moves that lost every game. How much each accounts
for was not measured. The tests compare the counting with a plain count.

**No ratings since 2026-12-20 (developer):** the Explorer does not show
them, so the book no longer has them, nor does `bookGen` read them. Format
version 3, 26 bytes per entry instead of 32: about 4.6 MB instead of 5.7.
Where the steps below mention ratings, this replaces them. A book of
version 2 is refused ("No book in this build"): it must be built again.

Two parts. Part A builds the books and touches nothing in the app. Part B
puts Aio64's own book in the app and shows it in the Explorer. Each part is
tried by the developer before going on.

## Proposals, approved with this plan unless the developer objects

1. **Games without a result** (`*`) count as games, but not in the
   percentages. **Players without a rating** count, but not in the average.
2. **Both books use Polyglot's key.** One key, one count, and the two books
   always agree.
3. **Aio64's book is chosen in `local.properties`** (`aio64.book=<file name>`,
   in the folder `aio64.bookDir`), not pinned with a version and a checksum
   in the repository: everyone builds a different one. Without it the app
   builds and runs, packaging included, and the Explorer says that this
   build has no book.
4. **The book is embedded in the app**, on Windows and on Android. About
   6 MB, estimated from Fattorini's 196,306 moves at N = 9.
5. **The engine book is removed**: its generator in part A, its format, its
   evaluations in the Explorer and its pinned checksum in part B.
6. **A build starts again if interrupted**: no resuming. Expected to take
   minutes, not hours; measured in step A5.

## Part A: building the books

### A1. Polyglot

`shared`, commonMain, package `book`, `Polyglot.kt`:

- `polyglotKey(position)`: the specification's 781 numbers; en passant only
  when a pawn of the side to move stands beside the pawn that just made the
  double step, pinned or not. `Position` gets read access to its castling
  rights and en passant square for this; its own key does not change.
- A move's 16 bits, castling as the king onto its own rook.
- The writer: 16-byte big-endian entries, sorted by key, then heaviest
  first; counts beyond 65,535 scaled down together in their position, never
  to 0; `learn` is 0.

Tests: the specification's published positions and keys (they include the
en passant cases); a pinned pawn beside the double step still enters the
key; the four castlings; promotions; scaling; sorting.

### A2. Aio64's own format

`shared`, commonMain, package `book`, `GameBook.kt`, beside the engine
book's format until part B removes that:

- Header: magic "A64B", format version 2 (the engine book is 1), minimum of
  games, games counted, number of entries.
- Entry, 32 bytes, in the Polyglot book's order and with its encoding of
  the move: key (8), move (2), average
  rating of those who played it (2, 0 if unknown), games (4), White's wins
  (4), draws (4), Black's wins (4), games with a rating (4).
- The results are stored as counts; the percentages are computed when
  shown, over the games that have a result. The number of rated games lets
  the bottom row average the moves' ratings correctly.
- The reader: a binary search over the file's bytes, as today.

Tests: written then read; a damaged or different file is refused; lookups
of present and absent positions.

### A3. Reading the PGN file

`bookGen`, `PgnStream.kt` and `Inputs.kt`:

- One game at a time, never the whole file in memory. Only the tags needed
  (Result, WhiteElo, BlackElo, FEN, SetUp, Variant) and the main line:
  comments, variations and glyphs are skipped.
- Skipped games: those starting from another position, and variants.
- An unreadable move ends that game's count there, not the build.
- `.pgn`, `.gz`, `.zip`, `.zst`, `.7z`, `.bz2`, `.xz` by the file's ending,
  anything else refused with the list. In `.zip` and `.7z`, every `.pgn`
  inside is read, in order.
- New libraries in `bookGen` only: zstd-jni, Commons Compress, XZ for Java.
  Versions and licenses checked when adding them.

Tests: comments, nested variations, a `[` inside a comment, a bad move, two
games without a blank line between them; the same small PGN in every format
gives the same games.

### A4. Counting

`bookGen`, `Counter.kt`. The file is read twice:

1. Every (position, move) increments a small counter, in a fixed table
   chosen by hash (256 MB, whatever the file's size). Two moves may share a
   counter, so it may say too much, never too little.
2. Only moves whose counter reached the minimum are counted exactly, with
   results and ratings. Then those below the minimum are dropped.

In both passes a game counts once per position and move. One thread reads,
the processor's cores follow the games.

Tests: the result equals a plain count in a map on a small collection, with
a deliberately tiny table so that counters collide; repetitions;
transpositions; minimums of 1 and above 255 (the counters' limit).

### A5. The command

`bookGen`, `Main.kt` rewritten; the Stockfish code (`OpeningTree.kt`,
`UciEngine.kt`) and its tests deleted, and the task no longer fetches
Stockfish.

```bash
./gradlew :bookGen:run --args="<file> --min-games 10"
```

- `--min-games` is optional, 10 by default.
- Writes `<file>-n10.bin` (Polyglot) and `<file>-n10.a64` (Aio64) in the
  book folder, each under a temporary name until complete.
- A line every 50,000 games, and one when each of the two passes is
  finished; at the end: games read, games skipped and why, games cut
  at an unreadable move, positions, moves, time.
- README: the "Engine book" section becomes "Opening books".

**Check (developer):** the tests; a build from the full collection, with its
time; the Polyglot book opened by lichess-bot.

## Part B: the book in the app

### B1. Embedding

- The build copies the file named by `aio64.book` into the resources of
  both apps. A name that does not exist fails the build.
- The openings' names (files and code) move to what both apps share: today
  only the desktop has them.
- `gradle.properties` loses the pinned version and checksum, the desktop
  its `requireBook` task.

As done: whether the shared module's resources reach the APK was not clear,
so the Android module packs the files itself (`gatherAssets`), as assets: a
generated resources folder was silently ignored (first try on the phone:
"No book in this build"). `AppFiles` hides the difference. The book
is embedded by the two apps, not by the shared module: the book tool uses
that one, and must work before its book exists.

The openings' names by position are worked out by the Android build
(`:bookGen:openingNames`), not by the phone: there they left the name blank
for a moment at every start.

### B2. The Explorer

- Opening name and moves only. It does not know about your own games
  (developer): finding those that reached a position becomes a filter in
  Finished games.
- One row per move, the most played first: move, games, a bar white, gray
  and black (White, draws, Black, always in this order) with the
  percentages inside where they fit (measured, with their "%"; a number
  that does not fit is left out, developer). A tap plays the move. The
  average rating, first a last column, was dropped (developer,
  2026-12-20): not needed, and the bar gets its room.
- The opening's name takes two lines when it needs them, never cropped
  (developer).
- No column names above the rows: they take room (developer).
- The last row is the sum of the rows above it: games and bar. Moves
  below the minimum are not in the book, so they are not in the sum.
- Read from the app's start and after every move, whichever tab is open,
  and never forgotten on leaving the tab (developer).
- Still off during live games.
- Considered and dropped (developer, 2026-12-20), as neither fits with
  variations: marking the row of the move played next (a position may have
  several next moves); saying where the book ended, "Last book move: ..."
  (each line leaves the book at its own point).
- The engine book's code and tests deleted.

The look is a first attempt, to be refined on the phone.

**Check (developer):** `./gradlew :shared:jvmTest`,
`./gradlew :desktopApp:compileKotlin`, then the Explorer on the phone.
