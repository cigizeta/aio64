# Finished games: review state on each row -- Plan

Status: approved (developer, 2026-12-23), implemented, not built yet. A
separate `reviewsRevision` (not `gamesRevision`) reloads the page when a
review is saved, so the page does not try to follow its first game. Follows review-queue-plan.md:
the Finished games list is the most useful place to start reviews, and
later to show accuracies.

## What each row shows

At the right end of the two player lines, exactly one thing:

- **Not reviewed:** the Review tab's bulb, without rays. Tapping it queues
  the game (the same as the Review tab's button), without opening it.
- **Queued or being reviewed:** "people in line", three small figures
  getting smaller toward the back, drawn with the tabs' stroke. Not
  tappable: Cancel stays in the Review tab, so a stray tap in a list
  cannot cancel. (The hourglass is taken: in Ongoing it means the
  opponent's turn.)
- **Reviewed:** two accuracies, White's on White's line and Black's on
  Black's, right-aligned, tabular digits, one decimal. Part of the row:
  tapping them opens the game.

A bulb with and without rays is never shown side by side in the list: the
two could not be told apart at a glance (developer). The Review tab keeps
its lit bulb.

Ongoing is unchanged: games in progress are never reviewed.

## Dummy accuracies

Until real accuracy is designed: for each side, the share of its
classified moves (forced ones excluded) that are best, excellent, good,
great or brilliant, times 100. One function, `dummyAccuracy(classes,
whiteFirst)`, so the real formula later replaces only it.

## Data

- `GameSummary` gains `reviewClasses: String?`, read with the page by a
  LEFT JOIN on `reviews` (one indexed lookup per row, cheap).
- Queued: from `state.reviewQueue`, already held by the app; a row is
  queued when its (site, site ID) is in it. A review finishing bumps
  `gamesRevision`, so the page is read again and the row shows its
  accuracies.

## Code

- `GameLineRow` gains an optional `trailing` slot, drawn right of the two
  player lines; Finished passes it, Ongoing does not.
- The bulb and the people-in-line icons: small composables next to the
  tab icons, the bulb shared with the Review tab's.
- Tapping the bulb: `state.queueReview(site, siteId)`, a variant of
  `queueReview()` taking the game instead of the current board.

## Tests

- GamesDb: a page's summaries carry the review's classes, null when none.
- dummyAccuracy: counts per side, forced moves excluded, Black first.
- AnalysisState: queueing a game by key, not the current board.
