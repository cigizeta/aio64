# Master book -- Design

Status: designed (2026-11-24); plan: master-book-plan-v1.md. Item 2 of the design
order: it replaces v1's master database (MasterDb, MasterBuild,
`buildMaster` / `appendMaster`, master game rows, `openMaster`) and
the Explorer's Master source. Requirements: R3 and its 2026-11-24
revision in mentes-desiderata.md.

## Decided

- **No game data (developer, 2026-11-24).** Lumbra's Gigabase is ruled
  out (non-commercial terms, contradicting each other; trouble if the
  app succeeds). Lichess broadcasts (CC BY-SA) and rated games (CC0,
  terabytes) are not used either.
- **An engine book (developer's idea, 2026-11-24).** The positions come
  from Lichess's chess-openings files (CC0, already shipped for opening
  names: 3,865 named lines, about 10,000 to 15,000 distinct positions
  counting the positions along each line); the evaluations come from
  the pinned Stockfish 19. No game data at all, so no license
  question: CC0 positions plus engine output.
- **v1 has no expansion:** only the positions of the openings files,
  never moves beyond them. Expanding the book with engine moves is for
  later.
- **The book stores evaluations only.** For each book move, the
  evaluation of the position it leads to. No win/draw/loss statistics
  and no frequencies (developer: WDL statistics are useless in
  practice, and frequencies are debunked by engine evaluations).
- **The Explorer's Master source shows evaluations only:** from the
  board's position, the book moves with their evaluations (the opening
  name each move reaches was dropped after trying it, too hard to
  follow; the board's own name stays in the title). No game list, no
  opening of master games.
- **Size:** well under 1 MB (estimate), negligible on the phone.
- **Engine settings (developer, 2026-11-24): depth 20, 1 thread per
  Stockfish process, one process per core.** One thread at a fixed
  depth makes the book identical on every regeneration; parallel
  processes keep the total time short (roughly 30 to 60 minutes on 8
  cores, to be measured). Depth 20 for simplicity: the odd-even effect
  of old engines (an odd depth gives the side to move the last ply) is
  weak in Stockfish 19 (quiescence search, reductions and extensions
  make depth nominal); what matters is one fixed depth for the whole
  book, so all entries are comparable. It is also the depth Explain
  trusts.

- **A precomputation, not a build step (developer, 2026-11-24).**
  Generating the book is research and, once expansion comes, a huge
  computation: it never runs in GitHub Actions or in the normal build,
  and its output is never committed. As in Fattorini:
  - a custom command (a tool whose source is in this repository) runs
    the pinned Stockfish over the openings, on the developer's machine,
    for as long as it takes, and writes a versioned book file into the
    book folder;
  - the book folder is named by a path in the gitignored
    `local.properties` (on the developer's machine, a folder synced by
    Google Drive; no Drive API, no credentials);
  - a release is built on the developer's machine, with the book
    embedded as an app resource, like Stockfish. The repository pins
    the book's version and SHA-256; a missing or different file fails
    a release build.
  - Without the book folder (someone building from source), the app
    still builds and runs, without the engine-book source in the
    Explorer; the tool can regenerate the book from the CC0 openings
    and the pinned Stockfish.
  - This reverses "release builds only in GitHub Actions" in
    stockfish-embedded-v1.md: releases are built locally (to update
    there).

- **Where releases go (developer, 2026-11-24):** the first releases are
  published on this repository's GitHub Releases, as Fattorini's are;
  the stores come later (R16).

- **Not Polyglot (developer, 2026-11-24).** Polyglot's weight is an
  unsigned preference for choosing moves, not a signed evaluation;
  storing evaluations there would mislead every tool that reads
  Polyglot. R3's "custom format extending Polyglot" no longer applies.

- **Format: Aio64's own binary format (developer, 2026-11-24).** A small
  header (format version, Stockfish version, depth, book version),
  then fixed-size entries: Aio64's Zobrist key of the position, the
  move, the evaluation (centipawns, or mate in N), the depth. Compact,
  quick to load on the phone, room for expansion's millions of entries.
  Inspected through Aio64 or a small dump command. Not chosen: plain
  text (readable and diffable, but too big and slow once the book
  grows). The exact byte layout is for the plan.

- **v1's master code goes, all of it (developer, 2026-11-24),** in the
  same change that brings the book reader, so the Explorer goes from
  the master database straight to the book: MasterBuild and the tasks
  `buildMaster` / `appendMaster` (replaced by the book tool), MasterDb
  and MasterService (replaced by a book reader), master game rows,
  `openMaster` and the "master" tree reference, their tests (removed
  or rewritten), and `zstd-jni` if nothing else uses it. The developer
  deletes `data/master.sqlite`. The book tool does not read PGN: its
  input is the openings files.

- **The Explorer source is named "Book" (developer, 2026-11-24),**
  next to "Personal"; "Master" goes (no master games). It matches the
  chess meaning of a book (the known good moves) and a future review's
  "book moves".

- **The review's "book moves" are deferred to item 3 (developer,
  2026-11-24).** The format already stores what the review would need
  (position, move, evaluation, depth); the book's fixed, reproducible
  depth makes it usable as a reference, unlike the live engine.

## Open

None: the design is complete. Next, the implementation plan.
