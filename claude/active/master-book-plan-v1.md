# Master book -- Implementation plan

Status: approved (2026-11-24). Steps 1 to 7 and 9 implemented by
Claude. Step 8: book 1 generated (8,192 entries, 131,102 bytes, 7,982
positions in about 13 minutes of engine time over two resumed runs) and
pinned; the checks in the app are pending. Additions made while implementing: the tool
has its own minimal UCI loop (search to a depth and wait for
`bestmove`) and sends `ucinewgame` before every search, so an
evaluation never depends on the previous searches; a book move that
mates at once is stored as mate in 1 (mate in 0 has no sign). Implements master-book-v1.md (the design);
read it first. Windows first; shared code written as if Android
followed (the book reader is common code).

## Starting point

- v1's master code: MasterBuild.kt (PGN to SQLite, tasks `buildMaster`
  / `appendMaster` in desktopApp/build.gradle.kts), MasterDb.kt
  (jvmMain), MasterService.kt (common: MasterLookup, MasterGame,
  MasterRecord), `MasterGame.toLine()` in GameLine.kt,
  `AnalysisState.master`, `openMaster`, `MASTER_SITE`, the Explorer's
  Master source (ExplorerTab.kt), `state.master = MasterDb()` in
  Main.kt, MasterBuildTest.kt, a master test in GameLineTest.kt, and
  the `zstd-jni` dependency (only MasterBuild reads `.pgn.zst`).
- The openings files and their reader (ResourceOpenings, jvmMain), for
  opening names; unchanged.
- The pinned Stockfish (`fetchStockfish`) and EngineProcess.
- Trees once opened from master games are saved in the session with
  the reference site "master": they keep restoring as ordinary trees
  (their moves are in the saved PGN). No migration.

## Steps

### 1. The book format (shared, common code)

`BookFormat` in commonMain, reading and writing bytes (no file access):

- Header: magic `A64B` (4 bytes), format version (2), book version (2),
  depth (1), reserved (3), Stockfish version as a length-prefixed
  UTF-8 string, entry count (4). Little-endian throughout.
- Entries, 16 bytes each, sorted by key then move: the position's
  Zobrist key (8, Aio64's `Position.zobrist`), the move (2: from 6
  bits, to 6 bits, promotion 3 bits), the evaluation (2, signed, from
  White's side: centipawns within ±30,000, mates as ±(32,000 - N)),
  the depth (1), reserved (3).
- A book move's evaluation is the evaluation of the position it leads
  to, so it reads like the engine panel's scores.

### 2. The book reader (shared)

- commonMain: `interface BookService { fun moves(hash: Long): List<BookMove> }`,
  `BookMove(uci, eval)`, the moves sorted best first for the side to
  move.
- jvmMain: `ResourceBook` loads `/book/aio64-book.bin` from the
  classpath once, on first use, and binary-searches its entries; no
  resource, no book (`moves` returns nothing, and the app knows the
  book is absent).

### 3. The book tool (a separate module, never shipped)

A module `bookGen` (like `iconGen`), depending on `:shared` for the
chess rules, the openings files and EngineProcess:

- Collects the positions: every position along every openings line
  (the line's prefixes), each with the book moves leading out of it,
  without duplicates (transpositions share a position).
- Evaluates every position reached by a book move at depth 20 with the
  pinned Stockfish: one process per core, Threads 1, Hash 64, MultiPV
  1 (identical results on every run). Positions with no legal move are
  scored without the engine (mate or stalemate).
- Resumable: evaluations are appended to a progress file in the book
  folder as they come; a rerun skips those already done.
- Writes `aio64-book-<version>.bin` into the book folder and prints
  its SHA-256 and counts (positions, entries, time).
- Run as `./gradlew :bookGen:run --args="<version>"`; the book folder
  comes from `aio64.bookDir` in `local.properties` (the task fails with
  a clear message when it is missing).

### 4. The build embeds the pinned book

- `gradle.properties`: `aio64.book.version` and `aio64.book.sha256`
  (empty until the first book is made, see step 8).
- A task `bookResource` copies `<bookDir>/aio64-book-<version>.bin` into
  a generated resources folder of `:shared` as `book/aio64-book.bin`,
  after checking its SHA-256.
- Without `aio64.bookDir` (someone building from source): no book is
  copied, a warning says so, and the app runs without the Book source.
- `createDistributable` and the `package*` tasks require the book: they
  fail if it is missing or its checksum differs, so no release ships
  without it.

### 5. The Explorer

- Sources "Book" and "Personal" (Master goes).
- Book: for the board's position, its book moves, best first for the
  side to move: SAN, the evaluation (as the engine panel writes it,
  e.g. "+0.31", "#-3"). A click plays the move. (Revised after trying
  it: the opening name each move reaches was dropped, too hard to
  follow; only the board's opening name, in the title, stays.)
- Revised after trying it (developer, 2026-11-24): no sources and no
  move statistics. The Explorer is one screen: the opening name, the
  book moves with their evaluations, then your games reaching the
  position. Personal's move counts and results bars are gone. No counts, no bars, no game list.
- Messages: "Not in the book." for a position the book does not
  cover; "No book in this build." when the build has none.
- Personal unchanged.

### 6. Remove v1's master code

All of "Starting point"'s master pieces: MasterBuild.kt, MasterDb.kt,
MasterService.kt, `MasterGame.toLine()`, `AnalysisState.master`,
`openMaster`, `MASTER_SITE`, the Master source, the `buildMaster` /
`appendMaster` tasks, MasterBuildTest.kt, the master test in
GameLineTest.kt, `zstd-jni` (dependency and version entry). Files are
deleted by the developer (`git rm`, listed at the time).

### 7. Tests

- Format: a written book reads back identically; mate and centipawn
  encoding; a header with a wrong magic or version is refused.
- Reader: lookup by key on a small book; best-first order for each
  side to move; no book gives no moves.
- Tool: the position collection on a few hand-made lines (prefixes,
  transpositions merged); the evaluation of one position at a low
  depth with the fetched Stockfish (Windows only, as EngineProcessTest).

### 8. First book and verification (developer)

1. Set `aio64.bookDir` in `local.properties` (the book folder).
2. `./gradlew :bookGen:run --args="1"` and note the printed SHA-256
   (expected: well under 1 MB, roughly 30 to 60 minutes on 8 cores).
3. Claude pins `aio64.book.version=1` and its SHA-256.
4. `./gradlew :shared:jvmTest` passes.
5. `./gradlew :desktopApp:run`: the Explorer shows Book and Personal;
   Book lists evaluated moves from the start position and along known
   openings, with names; "Not in the book." beyond them.
6. Delete `data/master.sqlite` (and its `-wal`, `-shm`).

### 9. Docs

- README: the Explorer's Book source (engine evaluations of named
  openings), the book tool, and the master database section removed.
- TODO.md and mentes-v1-design.md: the master database marked
  superseded.

## Out of scope

- Expanding the book beyond the openings files.
- The review's use of the book (item 3).
- Android packaging of the book (same resource, at the Android
  milestone).
