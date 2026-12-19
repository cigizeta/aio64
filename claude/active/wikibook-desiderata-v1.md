# The Wikibook in Aio64: desiderata, v1

Status (2026-12-19): **desiderata being discussed; nothing designed.** Only
an empty seventh tab exists, in portrait (`PortraitScreen.kt`). Next: confirm
or change the proposals below, one at a time.

The book is taken to be Wikibooks' "Chess Opening Theory": one page per
position reached by moves. The Explorer says what people played; this book
says why.

## Decided (developer)

- Read online and cached; the cache is updated every now and then.
- A tab of its own, after the Explorer: seven symbols fit, tried on the
  phone. Its symbol is a W (drawn, not a font, and not Wikipedia's own W,
  a trademark); the Explorer keeps the open book.

## Proposed, not yet confirmed

- A cached page appears at once, even if old, and is refreshed behind it;
  the old one is kept when there is no connection.
- "No page for this position" is cached too.
- A page is fetched only when the tab is open.
- Refresh after about a month.
- Off during live games, like the Explorer: it is help.

## To check or settle

- Pages follow the moves, not the position: transpositions may find none.
- The wiki's markup has to become readable text on a phone.
- The license (Creative Commons, share-alike, from memory): attribution, a
  link to the page and the license named.
- How Wikibooks wants apps to identify themselves and how often they may ask.

## Width of a tab

| Screen | Six tabs | Seven | Eight |
|---|---|---|---|
| 320 dp (old, small phones) | 53 | 46 | 40 |
| 360 dp | 60 | 51 | 45 |
| 412 dp | 69 | 59 | 52 |

Android recommends at least 48 dp for what is tapped. Seven is the limit.
