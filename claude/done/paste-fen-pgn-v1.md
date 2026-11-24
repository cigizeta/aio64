# Paste PGN or FEN -- Design

Status: approved (2026-11-24), implemented, built and checked by the
developer.
Castling and en passant are sanitized for a pasted FEN only; a PGN's
`FEN` header gets the legality check, not the sanitizing (its moves were
already read with those rights). Follows the menu item
reserved in app-menu-about-v1.md.

## What it does

The ⋮ menu's **Paste PGN or FEN** opens a box with a text area (focused,
monospace, 10 to 20 lines), Open and Cancel. The user pastes or types;
Open reads the text and opens it as a new tree, the current one. The
current analysis is never overwritten. On a problem the box stays open
with the reason under the text, kept for correcting. (The developer
chose a text area over reading the clipboard directly.)

## Order of checks

1. **Trees full:** with `Trees.MAX` (10) trees open, show the existing
   message "10 trees open: close one to open another." and do not open
   the box. The item stays enabled, like "+" and opening a game from All
   Games: a message says what to do, a greyed item does not.
2. **Blank text:** Open is disabled.
3. **FEN:** the trimmed text is one line and `Position.fromFen` parses it.
   Then the legality check (below); on failure its message, e.g.
   "Not a legal position: White has no king."
4. **PGN:** otherwise the PGN parser. On failure: "Not a PGN or a FEN."
   (The parser's own message is not shown: it speaks of PGN details that
   mean nothing when the text was meant as a FEN.)

## The new tree

- **FEN:** a tree whose root is that position, no moves, no headers. The
  engine starts at once, as for any tree.
- **PGN:** its one game, with its headers and variations, current at its
  root. A custom start (`SetUp`/`FEN`) is already supported, and custom
  starts are numbered from the position (Black first: "1... c5").
- **Not a played game:** a pasted tree has no `ref`, so its main line is
  not protected and the trash works everywhere. Protection belongs to
  games synced from the user's accounts.
- **Names**, marked at the front (a long name is cut off at the end):
  "FEN N" for a pasted FEN, "PGN N" for a pasted PGN without both player
  names, "PGN: White vs Black, Result" with them. "Analysis N" (from "+")
  and played games are unchanged. N counts trees of the same kind. A name
  starting with FEN or PGN has no protected main line. The name also
  shows that a paste happened when the position looks the same. The
  origin is a field of the tree, saved in the session (`origin`), never a
  PGN header (Copy PGN would export it).
- **Pasting twice** opens two trees: only synced games are matched to an
  open tree.

## The tree menu's order

Sorted for display only (the stored order, the session and the current
tree are untouched), in groups: Analysis, then PGN, then FEN (each by
number), then played games, the most recent first by Date and UTCTime
(ties as opened; trees saved before UTCTime existed sort by day). The
current tree stays bold in place.

Numbers always run from 1 to N within each kind, without gaps: N counts
the trees of the same name in the order opened, so a new tree is last in
its group, and closing a tree renumbers the later ones (the developer's
choice, 2026-11-24). Rejected: fixed numbers with gaps (N may grow in a
long run) and the lowest free number (a new tree would appear in the
middle of its group). Accepted cost: an Explain title may name a tree by
its number before a close. The close confirmation lists the renames
("Renamed: Analysis 3 becomes Analysis 2."), or the renamed tree on the
board would look as if nothing was closed. A pasted PGN with both player names has no
number.

## Several games in one PGN

Refused, with "This PGN holds N games: paste one only." (The developer
rejected opening the first: which game opens would be ambiguous.) Several
games belong to a picker, a feature of its own (later, with PGN files).

## Legality check

`Position.fromFen` checks only the structure. A pasted FEN is the first
that comes from the user rather than a site or our own trees, and the
engine may crash or misbehave on an impossible position. New:
`Position.problem(): String?`, null when legal, else the first problem in
plain words. It rejects:

- a side without exactly one king;
- a pawn on the first or eighth rank;
- the side not to move in check;
- more than 16 pieces, or more than 8 pawns, of one side.

It does not reject, but silently drops (as Lichess does):

- castling rights whose king or rook is not on its square;
- an en passant square with no pawn that could just have moved there.

The same check applies to a PGN's `FEN` header.

## Tests

- `problem()` on each rejected case and each dropped case.
- Detection: a FEN, a PGN, a PGN with a custom start, two games, text
  that is neither, empty text.

Bad FENs for the tests (never to be pasted into the app before the check
exists):

- no kings: `8/8/8/8/8/8/8/8 w - - 0 1`
- two white kings: `4k3/8/8/8/8/8/8/K3K3 w - - 0 1`
- pawn on the eighth rank: `P3k3/8/8/8/8/8/8/4K3 w - - 0 1`
- side not to move in check: `4k3/8/8/8/8/8/8/4K2r b - - 0 1`
  (Black to move, White's king attacked by the rook)
- castling right without its rook (dropped, still legal):
  `4k3/8/8/8/8/8/8/4K3 w K - 0 1`

## Manual test

FEN (after 1. e4, Black to move; the first move is numbered "1..."):

```
rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1
```

PGN (custom start plus a second game; expect "This PGN holds 2 games:
paste one only."; without the second game it opens):

```
[Event "Paste test"]
[SetUp "1"]
[FEN "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1"]

1... c5 2. Nf3 d6 3. d4 cxd4 4. Nxd4 Nf6 5. Nc3 a6 *

[Event "Second game"]

1. d4 d5 2. c4 e6 *
```

Then with ten trees open: Paste shows the trees-full message.

## Open questions

- None.
