# Unreadable games -- plan

From dog fooding (developer, 2026-12-23): the first Chess.com sync said
four games were unreadable, with no way to find them.

## Decision

Only find them now; what to change is decided once their reasons are
known. No table, no links, no retry.

## Change

- The parser already gives each rejected game's ID and reason; the sync
  only counted them. `SyncCounts.unreadable` keeps the reasons, and the
  Sync games summary lists them under the count, one line each.
- To see the four already lost (their months are complete, never fetched
  again): delete the Chess.com account in Settings, add it again, sync.

## Found (2026-12-23)

All four were aborted games: Chess.com gives `aborted` as both players'
result, which the parser took for an unknown result. Decided: skipped,
not reported, as Lichess's aborted games. The summary's lines stay, for
any real unreadable game later.
