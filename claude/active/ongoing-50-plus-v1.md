# Ongoing tab: show "50+" when the list may be cut off -- v1

## Problem

`/api/account/playing` returns at most 50 games (lila `Account.doNowPlaying`:
`take((nb | 9).atMost(50))`, most urgent first), and Aio64 already asks for
`nb=50`. With more than 50 games in progress, the rest never reach the app and
the Ongoing tab's header ("N ongoing games") silently understates the count.

## Decision

Keep it simple: no extra endpoint, no showing of stored-but-unlisted games.
When the list may be cut off, the header gets a "+": "50+ ongoing games".

Rejected for now (see discussion): keeping stored games that fell out of the
50 on screen; finding all ongoing games through `/api/games/user` with
`ongoing=true`; "50 of N" from `count.playing` (undocumented scope).

## Detail

- **"Cut off" is judged on the raw list, before filtering.** `LichessPlay.ongoing`
  keeps only standard correspondence games, but real-time games and variants
  also count toward Lichess's 50. So the test is: the raw `nowPlaying` array
  has 50 entries (`>=` the requested `nb`).
- **The number shown is what we have, plus "+".** If the raw list is full but
  some of the 50 were real-time or variants, fewer than 50 games survive the
  filter. The header then reads e.g. "47+ ongoing games": still honest, never
  claiming 50 games that are not there. With no filtering losses it reads
  "50+ ongoing games".
- **The circled my-turn count is exact, even past 50.** Edge case: if all 50
  listed games are on your move, more may be among the hidden ones. lila's
  `nbMyTurn` counts your-move games over the whole list, not only the 50
  returned (`all.value.count(_.isMyTurn)`), but it includes every speed and
  variant. Real-time games cannot distort it, thanks to lila's sort
  (`Pov.priority` in `modules/game/src/main/Pov.scala`): every game with a
  clock comes before every game without one, so real-time games are always
  among the 50 returned and we can see exactly which of them are on your move.
  So the circle shows
  `nbMyTurn - (listed games on your move that are not standard correspondence)`.
  - Correspondence games have no clock in lila (days per move, not a `Clock`).
    This is the one premise not read in the source (`Game.hasClock`); verify
    it while implementing.
  - Remaining inexactness: a correspondence *variant* game on your move that
    falls among the hidden games is still counted. Only someone with more than
    50 games including correspondence variants sees it, and only as a count
    too high by that many. Accepted.
  - Within unclocked games lila puts your move before the opponent's, so this
    only ever differs from the shown count when every listed correspondence
    game is on your move, which is exactly the edge case.

## Changes

1. `LichessPlay.kt`: `ongoing(text)` returns
   `OngoingList(games, full: Boolean, nbMyTurn: Int)`,
   `full = nowPlaying.size >= ONGOING_MAX`, and
   `nbMyTurn = response nbMyTurn - raw entries with isMyTurn that the filter
   dropped` (falls back to the shown count if the field is missing). `ONGOING_MAX = 50` lives here with
   a comment citing the server cap, and `HttpLichessApi` builds its URL from it
   (`?nb=$ONGOING_MAX`) so the two never drift.
2. `LichessApi.ongoing()` returns `OngoingList`; update `HttpLichessApi` and
   `FakeLichessApi` (fake gets a settable `ongoingFull`, default false).
3. `Correspondence.kt`: new state `listFull: Boolean` and `nbMyTurn: Int`, set in `readAll()` from
   the result, reset to false where `games` is cleared (line ~95). The rest of
   `readAll()` uses `.games` as before.
4. `OngoingTab.kt` header: `"${games.size}${if (service.listFull) "+" else ""} ongoing games"`,
   keeping "1 ongoing game" only when not full. The circle shows
   `service.nbMyTurn` instead of counting the shown games.
5. Tests:
   - `LichessPlayTest`: 50 raw entries (some real-time) gives `full = true`
     and only the correspondence ones in `games`; 49 gives `full = false`.
   - `LichessPlayTest`: `nbMyTurn` from the response minus the dropped
     real-time/variant entries on your move (e.g. response 53, two real-time
     games on your move in the list: 51).
   - `CorrespondenceTest`: `listFull` and `nbMyTurn` follow the fake after a read.

## Not changed

Stored games missing from a full list are still downloaded on every read and
kept (they turn out to be still in progress). Harmless at a handful of games;
revisit if it ever matters.
