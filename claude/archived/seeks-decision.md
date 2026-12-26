# Seeks -- dropped (2026-12-23)

Superseded (2026-12-24), see seeks-plan.md: Aio64 posts and lists seeks.

Decision: Aio64 does not offer Lichess seeks. Challenges were already out of scope.

## Correction (2026-12-23, later the same day)

This note was written without looking at the code. The desktop Ongoing tab already has a
"New seek" button (`GameRequestDialog`, `Correspondence.postSeek`) and lists your open seeks,
read from the undocumented `/lobby/seeks` (what the official mobile app reads, filtered to
yours; `LichessPlay.seeks`). The phone has neither (developer, 2026-12-22). So "none lists
the lobby" below is wrong for the undocumented API, and "only local seeks" was never needed.
What stays true: no cancel for correspondence seeks, and no link from a seek to its game.
Whether to keep, extend or remove the desktop seek is the developer's to decide; nothing was
removed.

## What was wanted

A "Seek" item in More: correspondence only, days per turn 1, 2, 3, 5, 7, 10 or 14
(default 1), casual or rated (default rated), rating filter up to -500 / +500, all
remembered; a page listing the seeks posted from this instance, to track them.

## What the Lichess API offers

Sources: the lichess-org/api OpenAPI spec (`api-board-seek.yaml`) and the lila server
source (`app/controllers/Setup.scala`, `modules/setup/.../HookConfig.scala`). The
lichess.org/api page refused automated reads.

- `POST /api/board/seek`, scope `board:play` (Aio64's token already has it).
- Correspondence seek: `days` in 1, 2, 3, 5, 7, 10, 14; `rated`; `variant`;
  `ratingRange` as an absolute "min-max". No colour. Returns the seek id at once; "the
  seek remains active on the server until it is joined by someone".
- No endpoint cancels a correspondence seek, none lists one's own seeks, none lists
  the lobby.
- Nothing links a seek id to the game it becomes.
- The API path takes `ratingRange` as sent: no widening (the web lobby widens it to
  include the player's rating +/- 500) and no special case for provisional ratings in
  the files read. Whether lobby matching honours it for provisional players was not
  checked; the official apps seem to hide the filter then.
- Real-time seeks need the connection held open; the server refuses clocks that are not
  Board-compatible ("Invalid time control") unless the client is the official mobile
  app.

## Why it was dropped

- A seek can never be known to be joined: a seek posted from the website or the
  official app turns into a lobby game just like one posted from Aio64, so any "joined"
  mark is a guess.
- A seek cannot be withdrawn, and seeks made elsewhere are invisible.
- The tracking page would be incomplete and confusing, and would not remove the need
  for the official app. A post-only form without a list was judged not worth the code:
  new games already appear in Ongoing with a notification.
