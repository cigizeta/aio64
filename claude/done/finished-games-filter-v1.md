# Finished games: filter by account -- plan v1

Status: approved, implemented; tests and phone check pending.

## Decisions (developer)

- Filters live in the Finished games slot (the database symbol), not in the
  ☰ menu: Search games leaves ☰ once this works.
- Minimal: one filter, the followed account. No color, speed, result.
  Opponent maybe later, a date range maybe later still.

## Behaviour

- A filter line at the top of Finished games, above the upper pager:
  "All accounts", or the chosen account's name.
- Tapping it opens a centered card (like the play screen's ☰ card): "All
  accounts", then one line per followed account. One choice, one tap; the
  card closes.
- Shown only with two or more followed accounts; with one, no line.
- The count, the pages and the follow-after-sync anchor all work on the
  filtered list. Changing the filter goes to page 1.
- Remembered across restarts, with the page. An account no longer followed
  falls back to "All accounts".
- Finished games only: the 2x2-board tab (games at this position) is
  unchanged.

## Code

- AnalysisState: `finishedAccount: Account?` (null = all), saved in the
  Session next to `finishedPage`; setting it resets the page and anchor.
- FinishedGames.kt: `GameFilter(accounts = setOfNotNull(account))`; the
  total from that account's summary, or the sum; the filter line and card.
- Session.kt and MainActivity: save and restore the account (site and
  name), dropped when not among the followed accounts.
- PortraitScreen.kt: Search games removed from ☰.
- Tests: the filtered paging (FakeGames or the database test), session
  round trip.
