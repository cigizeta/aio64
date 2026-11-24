# App menu and About -- Design

Status: approved (2026-11-24); menu and About implemented by Claude
(small enough to need no separate plan), built and checked by the
developer. Paste is a
disabled menu item until designed. The README has a License section
with the same notice.

## The menu

- A three-dots menu (⋮, drawn like the other glyphs) replaces the gear,
  top right in the tree row.
- Items, in order: **Paste PGN or FEN**, **Settings**, **About**, each
  with its own drawn glyph: a clipboard, the gear, an "i" in a ring.
- About shows one paragraph per subject, with 16 dp gaps between them.
- Candidates for later, each designed on its own before it enters the
  menu: new analysis from here; keyboard shortcuts; open the data
  folder (Windows only); Help (a link to the README, once the repository
  is public). Game review stays in the controls row.

## About

A dialog (Close button), plain text, links clickable:

```
Aio64 26.11.0
Copyright (C) 2026 Calogero Zarba
Free software under the GNU Affero General Public License, version 3.

Stockfish 19, under the GNU General Public License, version 3.
Opening names: lichess-org/chess-openings, public domain (CC0).
Pieces: cburnett set by Colin M.L. Burnett, GPLv2 or later.
Built in Kotlin with Compose Multiplatform.
```

- The version comes from the build (`version` in gradle.properties),
  passed to the app, never typed twice.
- The author's name is written at the developer's explicit request
  (2026-11-24).
- The book's data is Aio64's own (Stockfish's evaluations of the CC0
  positions); no further notice.

## Paste FEN or PGN

Needs its own small design before implementation: what counts as a FEN
or a PGN, the message for invalid text, several games in one PGN, and
whether a pasted game opens as a played game (its main line protected)
or as an analysis tree.

## Open questions

- Paste, as above.
