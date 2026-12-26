# Open on Lichess or Chess.com, and no greyed items in ☰ -- Plan

Status: approved and written (2026-12-25); the tests pass, being dog-fooded.

## Rule (developer, 2026-12-25)

In every ☰, an item that is not allowed is left out, never greyed; ☰ itself
is never greyed, hidden or empty. A single item is acceptable.

It fails today on one board only: TV with a person playing, whose two items,
Copy PGN and Copy FEN, are both forbidden until the game ends.

## What ☰ holds

Groups are separated by a line.

| Board | ☰ |
|---|---|
| TV, a person playing | Open on Lichess |
| TV, two bots, or once over | Open on Lichess; Copy PGN, Copy FEN |
| Finished game | Mark as studied; Open on Lichess or Chess.com; Copy PGN, Copy FEN |
| Analysis | as now: Copy PGN, Copy FEN, Paste PGN or FEN; Clear analysis |

The board of an ongoing game of your own has no ☰: unchanged.

**Open on ...** opens the game's page in the browser, or in the site's app
when the phone gives such links to it. Its symbol: a square with an arrow
leaving it at the upper right.

## Considered and dropped

A second item for TV: Copy link or Share link, Stop watching / Watch a
player, Game details, Watched accounts, or a button in place of ☰.

## The addresses

- Lichess: `https://lichess.org/<id>`.
- Chess.com: the stored ID is already "live/123" or "daily/123", so
  `https://www.chess.com/game/<id>`. A game whose address Chess.com did not
  give is stored under another identifier, without a "/": it has no known
  page, and the item is left out.

`AnalysisState.gameUrl` builds these today for the PGN's Site header.

## Steps

1. `gameUrl(site, id)`, null without a known page; the PGN header keeps what
   it has today. `AnalysisState.gamePage()`: the board's site and address,
   for a watched game and a finished one, null on an analysis.
2. `PortraitMenu`: the new item, through Compose's `LocalUriHandler` as in
   the Wikibook tab; Copy PGN and Copy FEN only when `copyAllowed`. A line
   only between two groups that are both there. No browser: a notice, not a
   crash.
3. `OpenIcon` in Icons.kt, at the menu's other symbols' size.
4. Tests: the address on each site; none for an analysis or a Chess.com game
   without a known page; a watched game with a person has one while running.
5. TODO.md.

## Left open

The engine's chip on the same board, TV with a person playing: a disabled,
empty box in the bottom bar. Not a menu; to be settled by itself.

## To check

- `./gradlew :shared:jvmTest`.
- TV with a person playing: one item; once the game is over, three.
- A finished Lichess game, a Chess.com live one and a daily one: each opens
  its own page, on the phone and on Windows.
