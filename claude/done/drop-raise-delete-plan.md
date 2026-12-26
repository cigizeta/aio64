# Drop Raise line and Delete from here -- plan

From dog fooding (developer, 2026-12-23).

## Decision

Both go, from the analysis ☰ and from the code. They only edit a board's
tree, which is temporary: the games database stores the moves played,
never trees; the session keeps the open boards, but opening a game from
the list rebuilds its board from the database. Discussed and accepted as
lost: undoing a slip while exploring (reopen the game instead), and
shaping a tree before Copy PGN.

## Changes

- PortraitScreen: the two items, their group's rule, the delete
  confirmation's state, RaiseIcon.
- Dialogs: DeleteDialog.
- AnalysisState: canDeleteHere, movesFromHere, deleteFromHere,
  canRaiseHere, raiseHere.
- GameTree: canRaise, raise, variationStart; Node.raise.
- Stay: GameTree.delete (taking back a live game's unconfirmed move uses
  it) and TrashIcon (Account settings).
- Tests: TreeTest's raise tests; LiveGameTest's canDeleteHere checks.
