# A Chess Zibaldone: the exporter -- Design

Status: settled (developer, 2026-12-30). Superseded by design.md in the exporter's
repository, `chess-scriptorium`, where the work goes on; this is the record of the
discussion.

It starts from three specs written in Claude.ai chats, not kept in this
repository (zibaldone-proof-of-concept.md, chess-book-exporter.md,
move-numbering.md), and replaces them wherever they differ. What Aio64 writes is
in notes-by-position-plan.md, move-lines-plan.md and note-variations-plan.md.

## What it is

The notes on positions written in Aio64, published as they are: a proof of
concept of a method, a note before every move, not a treatise. HTML, PDF and EPUB
with Quarto. Prepared now, published only when the developer says so.

## Decided (developer, 2026-12-30)

- **Which notes:** those whose position occurs in at least one finished game of
  the developer's. Once published, a note stays so. Ongoing games play no part:
  they are never fetched, and nothing is held back because of them. This
  replaces the proof of concept's rule.
- **The table of contents is the hard part,** and needs Lumbra's games as well as
  the developer's.
- **One main path to each position,** found step by step: from a position, back
  to the one most games came from, until the start. Not the most common whole
  sequence of moves: that would not give a tree, and would need the games
  themselves.
- **Lumbra first;** the developer's own games only where Lumbra has nothing. A
  position only in the developer's games is followed back through them to the
  first one Lumbra has, and from there by Lumbra.
- **The names are Lichess's openings,** as labels: the structure comes from the
  main paths. A position takes the name of the last position on its path that has
  one, itself included.
- **Lichess's names are used exactly as they are.** The same thing spelled in two
  ways ("Symmetrical", "Symmetrical Variation") is accepted: no corrections, no
  file for them, nothing to curate.
- **A position never has two names.** If two lines of Lichess's list lead to the
  same one, the first wins, as in Aio64. A test looks for such lines. The tool
  has its own copy of the list, the same as Aio64's.
- **Up to three levels,** from the name's own parts, "Opening: Variation,
  Subvariation, more": the opening (before the colon, cut at a comma if there is
  one), then the first and the second part after the colon. The rest is only in
  the note's title. A note goes as deep as its name does, and stands before the
  headings of the next level.
- **The levels are called chapter, section and subsection.** "Part" is left free,
  for groups of chapters if ever wanted.
- **One note is enough for a heading,** at every level: no thresholds, and no
  "Other openings".
- **Chapters, sections and subsections come in ECO order,** the one of Lichess's
  files: made by experts, nothing to curate, and it does not change as notes are
  added. A heading with several codes takes the one of its shortest line; equal
  codes, the shorter line first, then alphabetically. The starting position comes
  before everything.
- **Under one heading, the notes come depth-first,** in preorder, along the tree of
  the main paths: a line to its end, then the alternatives. At a branch, the move
  most played in Lumbra first, then those only in the developer's games, by how
  often they were played; ties alphabetically. The whole tree is walked once from
  the start, numbering the notes as they are met, and each heading sorts its own
  by that number: they need not be next to each other in the tree.
- **Each note is printed as:** the title, generated; the board, from the FEN; the
  text. Notes have no title of their own: the FEN is what tells them apart.
- **The title is the opening's name and "after" the last move of the main path:**
  "Italian Game, after 3. Bc4", "French Defense: Exchange Variation, after
  3...exd5". If two are equal, both show their last two moves, "after 4. c3 d6",
  or more, until they differ. Never recorded: always made from the path.
- **The introduction has a disclaimer:** titles and move numbers follow the most
  common path to each position, and there may be others.
- **Three repositories:**
  - `chess-notes`, private: the notes and the book's settings. Each user sets one
    up by hand, as for Aio64; the tool asks for it.
  - `chess-scriptorium`, new and public: the tool that makes the book, never any
    note, not even in finished pages.
  - `chess-zibaldone`, new and public: the developer's finished book, only the
    pages, on GitHub Pages, at `cigizeta.github.io/chess-zibaldone/`. Other users
    publish theirs wherever they like.
- **The tool is for anyone,** with their own notes and their own games: they make
  their book, not the developer's. Nothing of the developer's is in it, and its
  tests use invented notes.
- **The notes come from a local clone** of `chess-notes`: no token, no calls to
  GitHub.
- **What is the user's own is in `chess-notes`, beside the notes,** never in the
  tool: title, subtitle, author, language, cover, accounts, the introduction and
  the book's license. The warning that the author is a club player is the
  developer's alone, in the developer's introduction.
- **The tool adds only its disclaimer** on the main paths.
- **The tool is written in Python,** with python-chess, more mature: it reads PGN
  and Polyglot books and draws the boards. The parser of the lines in brackets is
  written again there, simpler, since Aio64 has already checked them; Aio64's test
  cases are reused.
- **The tool downloads the user's finished games** from Lichess and Chess.com, by
  the accounts in the settings, without a token. It keeps them on the computer
  and then asks only for the new ones. A game in progress is ignored; variants
  and custom starting positions are skipped. If a download fails, the tool stops:
  never a book from an incomplete list. PGN files as another source, perhaps
  later.
- **On the website, a note's address is its FEN in Base32,** in lower case and
  without the final `=`, then `.html`. It never changes. An encoding, not a hash
  (a Zobrist key was considered): two notes can never share one, so there is
  nothing to check. Not Base64, nor the FEN itself: Windows, where the pages are
  written, ignores upper and lower case.
- **Links between notes,** under each: "Reached from" and "Leads to", with the
  moves between. Only by moves played in the user's finished games, to the nearest
  notes: through positions without one, stopping at the first that has it.
- **Lumbra is an aid for the main paths and the table of contents,** nothing else:
  it never adds anything to the book.
- **Algebraic notation only.** A switch to the descriptive one, on the website,
  may come later, or never.
- **Licenses:** AGPL-3.0 for `chess-scriptorium`, as Aio64 (python-chess, under the
  GPL, allows it; to be confirmed when it is set up). For the developer's book, CC
  BY-NC-SA 4.0: no commercial use, and changed versions under the same license.

## What the main path gives

- **The move number** of a position: the length of its path. It replaces the
  algorithm of move-numbering.md.
- **The title:** the last opening name along it (Lichess's names).
- **The place in the book:** the chapter, section and subsection of that name.

The other ways to reach a position are in its "Reached from" links.

## Lumbra's counts

From the book that Aio64's `bookGen` makes, not from the PGN: for each position,
the number of games that played each move, transpositions pooled. So "Lumbra has
it" means a move played in at least 10 games, the book's minimum. A book with a
lower one can be made.

## Proposed, not settled

- The links between notes are in the first version. If several ways join the same
  two notes, the most played is shown.
- The FEN in small type under the board, to be copied.
- Ties: the shorter path, then alphabetical order. Counts can also lead round in
  a circle (a piece that goes and comes back): the path must always end at the
  start.
- The starting position, the only one without a name to go back to, is titled "The
  starting position".
- Without a cover, a plain title page.
- The branch `main` is read, with an option for another one; the date of the
  latest commit is printed, so that an old clone is noticed.
- The book is written to a local folder; publishing it is a separate step, by
  hand.
- Lumbra's book is optional: without one, the main paths come from the user's
  games alone.
- In the clone, the notes are read through Git, not from checked-out files:
  Windows ignores case in file names, and `N` and `n` are different pieces.
- First step: only the table of contents, printed as text from the real notes,
  to be adjusted before any page is made.

## The look

Decided (developer, 2026-12-30): Fattorini's `docs/` as the starting point, a
Quarto book with a website, a PDF by Typst and an EPUB, with the palette of the
Zibaldone's cover.
