# Game notes -- plan

One note per game replaces one note per position. Position notes end up
lost and undiscoverable: a note sits on one position among hundreds, and is
found again only by reaching that exact position.

## Decisions

- **One note per game**, for finished and ongoing games alike.
- **Key: the game's `GameRef(site, id)`.** A Lichess game keeps its id
  from ongoing to finished, so a note written during play is still there
  once the game ends. A live tree's key is `GameRef("lichess", gameId)`.
- **Old position notes are dropped**, with their files: they cannot be
  mapped to a game reliably.
- **No note on an analysis board** (a paste, anything without a
  `GameRef`): the Notes tab's place in the tab row is left blank, so that
  the other tabs do not move.
- **No marker in the Finished and Ongoing lists**: the note is seen on the
  board only.
- **Editing stays as it is**: an editing session from Edit to its end,
  drafts kept a second after the last keystroke, one version per session,
  empty means deleted, stale saves become a conflict. Only the key
  changes, from a position to a game.
- The note's title is the game ("vs opponent", or the players), not a move.

## Steps

1. **Store.** `Note`, `NoteEntry`, `NoteIndex` and `Notes` keyed by a game
   (a string `site/id`) instead of `key` + `fen`. `NoteStore` writes to a
   new folder, with file names made safe from the key; at start it deletes
   the old position-notes folder. Tests in NoteStoreTest adapted (the
   "another FEN" test goes).
2. **State.** `NotesState` works on a `GameRef`: `has(ref)`, `text(ref)`,
   `startEditing(ref, title)`. A move no longer ends the session (the note
   is the same across moves); another board, another tab or leaving the
   app still does.
3. **UI.** The Notes tab reads the current tree's `GameRef`; without one,
   its slot in the tab row is blank and not selectable (a board opened on
   Notes falls back to the first tab). Position-note leftovers in the move
   list and elsewhere (a mark on positions with a note) are removed.
4. **Desktop** only has to compile, as with the navigation.

## Progress (2026-12-22)

Steps 1 to 3 written, not yet compiled: notes keyed by `noteKey(ref)`
("site/id"), files named by the key in hex under `game-notes`, the old
`notes` folder deleted at start; `AnalysisState.noteGame`, `hasNote()`,
`editNote()`; the Notes slot blank without a game, Notes falling back to
Moves there; the note mark in the move list removed. `Position.noteFen`
stays (its test too): it is a position identity, not only the notes'.

## Risks

- A Chess.com game and a Lichess game cannot share a key, since the site
  is part of it.
- Whatever else used `Position.noteFen` goes with the old notes; checked
  when the code is read for step 1.
