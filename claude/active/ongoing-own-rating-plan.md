# Your rating in the Ongoing list -- Plan

Status: implemented, awaiting the developer's check (2026-12-24).

## Why it was missing

`/api/account/playing` gives the opponent's name and rating only, so your
row showed the name alone.

## What changes for the user

Your row reads "name (rating)", still bold, like the opponent's. The rating
is the one Lichess records in that game, not your current one: it may
differ from row to row.

## No more traffic

Every read of the list already exports all its games, in one request
without moves or PGN, for the time left. That answer has both players'
ratings; they were thrown away. Same requests, same size.

## Code

1. **LichessPlay:** `deadlines` becomes `exportInfo`: per game, the
   deadline (null without a clock) and both ratings. `LichessApi` and
   `HttpLichessApi` follow; the request is unchanged.
2. **OngoingGame:** `myRating`, null when unknown.
3. **Correspondence.readAll:** fills it by your color; when the export
   fails or has no rating, the last one stored is kept.
4. **GamesDb:** column `my_rating` in `ongoing`, so it shows at startup
   before Lichess answers. An existing table gets it with ALTER TABLE, not
   dropped: its rows are how a game that ended while the app was closed is
   noticed.
5. **OngoingTab:** `toLine` shows it.

## Tests

- LichessPlayTest: deadlines and ratings from the export; no clock, no
  rating.
- CorrespondenceTest: the rating by color; kept when the export fails.
- OngoingTest: saved and read back; an old table gains the column and
  keeps its rows.
- By hand: the ratings in the list, the same as on each game's board; still
  there at once after a restart.
