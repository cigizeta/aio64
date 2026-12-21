# Finished games on Android: desiderata, v1

Discussion with the developer, started 2026-12-21. Design only: no code
until a plan is approved. What exists (the desktop's): one-games-db-v1.md
and the Finished games tab (`AllGamesTab`): totals, Sync, status, filters
(checkbox menus, dates, opponent), the list of every game, 100 at a time.

## Decided

- **The tab is about the board's position**, as the Explorer, the
  Wikibook and Notes: it lists **your games that reached the board's
  position, the top 10**, in an order still to discuss. Nothing more:
  no filters, no totals, no Sync in the tab. (The developer never found
  the full list really useful; the most useful thing is the games at
  this position. It is what the Explorer once showed, and what
  `GamesService.gamesAt` already searches.)
- **Searching all your games** (the full list with its filters) is not
  a tab: an item in the ☰ menu, opening a dialog or a screen of its own.
  Its details come after the tab.
- **Order: most recent first** (as `gamesAt` already does): what you did
  here lately. The rows show the result and the opponent's rating, so
  losses and strong opponents stand out without reordering.

- **Sync: an item of the ☰ menu**, its own, reachable from anywhere;
  progress and problems in a small dialog.

- **When:** one automatic sync of both sites a day, and a manual one of
  both from the ☰ menu at any time. Both are already cheap when nothing
  changed (Lichess: games since the last sync; Chess.com: finished months
  never again, the current one with ETag and Last-Modified); the costly
  case is a Chess.com month with new games, downloaded whole again.

- **The daily sync runs in the background** (Android's WorkManager),
  from midnight UTC, once a day, with a network. Android picks the moment
  after midnight when its conditions hold: not an exact time.

- **No battery condition:** it runs whenever the phone is on (any
  battery level, charging or not), with a network. A phone off at
  midnight syncs once it is on again (WorkManager keeps its work across
  restarts). Android's power saving (Doze) may still delay it.

- **The row: as Ongoing games' (`GameLineRow`)**, chosen from two
  mockups: your result as a colored square, both players with ratings
  (you in bold), the result from White's side; then the date, the site
  and the speed. No "move N" (developer). Rejected: a row centered on
  you ("Won vs ..." and a dot for your color).

- **Accounts are followed, not "mine"** (developer): they need not be
  the user's own, and Settings does not tell them apart. So:
  - **No "you":** the followed players' names are in bold, a highlight,
    not ownership.
  - **The colored square follows the bold player** when exactly one of
    the two is followed (green won, red lost, gray drawn); **no square**
    when both are (rare: the bold names and "1-0" say it).
  - **Each game listed once:** a game between two followed accounts of
    the same site, stored under each, is listed once (same site and
    game id). This revises one-games-db-v1.md, which accepted it twice
    ("playing your own accounts is not a use to support").
  - Words: "Games at this position", not "your games"; the opponent
    suggestions leave out followed accounts, not "your own accounts".
  - The desktop's rows follow in its Windows pass.

- **A tap opens the game on a new board**, when there is room for one;
  at the limit of boards, a message says so (as the limit is said
  elsewhere), and nothing opens. The new board shows the game **at its
  end**, as the desktop's list does.

- **The desktop's limits on the phone too** (developer): at most 10
  accounts, each keeping its 5,000 most recent games; under 200 MB at
  worst, large, but less than many apps.
- **Its place:** behind the ⋯ slot with Ongoing games, as now: two taps
  for both (developer).

## Open

5. Live games: off, as every position tab is (fair play)? **Postponed**
   (developer): settled with live games, the next item after this one.
6. **Approved (developer), as shared code:** storage on Android. AndroidX
   SQLite's `BundledSQLiteDriver` (`androidx.sqlite:sqlite-bundled`),
   Google's recommendation for multiplatform, Android and desktop JVM
   alike, its own SQLite inside. `GamesDb`, `LocalGames` and `Sync` move
   from `jvmMain` to `jvmAndAndroidMain`, from JDBC to its connection
   API; schema, queries and file format unchanged. Also: `Sync` seems to
   use `java.net.http`, absent on Android: it moves to the HTTP code the
   Wikibook and the account check already share (to confirm). The daily
   sync's WorkManager in `androidApp`. Latest stable seemingly 2.7.1, to
   confirm before pinning.
7. **Postponed** (developer): the ☰ menu's "Search games" screen, what
   it keeps of the desktop's tab (filters, totals, the full list), and
   how it looks on the phone.
