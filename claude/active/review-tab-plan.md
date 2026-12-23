# Game review as a tab -- plan

From dog fooding (developer, 2026-12-23). The review itself is not
designed yet (game-review-brainstorm.md); this moves its entry point.

## Decisions

- Game review leaves the analysis ☰ and becomes a seventh symbol, to the
  right of Ask AI.
- Blank on the playing board, as Engine and Ask AI: the symbols never move.
- Shown on every other board, the Analysis board included: a pasted PGN
  is a game too, and a pasted PGN replaces the Analysis board's content
  (one board, not two kinds). What a bare position shows is for the
  review's own design.
- Until then the tab shows "Game review is not implemented yet.", as ☰'s
  item said.

## Changes (PortraitScreen)

- `PortraitTab.Review`, last; title "Game review"; not `inPlay`.
- Its symbol in TabIcon: the lightbulb of ReviewIcon, at the tabs' 24 dp
  and stroke.
- Its content: the one line above.
- ☰: Game review and the rule after it go; Copy PGN and Copy FEN head it.
- Width: seven slots on a phone are about 54 dp; the widest symbol (the
  engine's chip) is 32 dp, the underline 32 dp: they fit.
