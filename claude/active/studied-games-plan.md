# Games marked as studied -- Plan

Status: approved (developer, 2026-12-25); written; the tests pass, being dog-fooded. The design was discussed with the
developer the same day; the checkmark's two places and the menu are the
developer's.

## Why

The user studies finished games, with or without a review, and wants to see
which ones are done.

## What the user sees

- **The Finished list:** a checkmark to the right of the bulb or the
  accuracies when the game is marked as studied, a blank of the same width
  otherwise, so that the column stays aligned. A tap on it opens the game,
  as anywhere on the row.
- **The finished game's board, its title:** the same checkmark right after
  "Post-game analysis" (until 2026-12-25 "Post Analysis"), seen from every tab; nothing when not studied. It only shows the
  state: no tap, so nothing changes by mistake.
- **The same board's ☰:** one entry, first, with a line below it,
  that says what it will do: "Mark as studied", or "Mark as not studied". No
  confirmation: the same entry undoes it.
- Only finished games have it: not the Analysis board, not a game being
  played, not a watched one.

## Rules

- Only the user sets the mark: a review or a note never does.
- By site and game ID, not tied to the stored game: when an account is
  removed its games and reviews go, but the mark is the user's own work. It
  is back if the account is added and synced again. A game between two of
  the user's accounts has one mark.
- Each device has its own marks, as the notes today.

## Steps

1. Database: a table `studied (site, site_id, studied_at)`, primary key site
   and ID, no reference to `games`. `GamesDb` and `GamesService`: all the
   marked games, and set or clear one. The time is not shown; it costs
   nothing and cannot be recovered later.
2. `AnalysisState`: the marked games as a set, read at the start, changed
   after the database has been. The list, the title and the menu all read
   it, so they agree at once and the list's page is not read again.
3. A `CheckIcon` drawn by hand as the other icons, with a description for
   screen readers ("Studied"). The Finished list's row, the title, the ☰.
4. Tests: a mark set, read, cleared; kept when its account is deleted; one
   mark for both copies of a game; the state's set follows; no mark for a
   board without a finished game.
5. TODO.md.

## Not in this plan

- A filter of the Finished list by studied or not: a likely next step.
- Marks shared between devices: with the notes, if those ever are.

## To check

- `./gradlew :shared:jvmTest`.
- Mark a game: the title's checkmark at once, then the list's. Mark it as
  not studied: both gone.
- The list on the phone, in portrait: bulbs, people in line and accuracies
  aligned with and without checkmarks, long names still readable.
- The marks are there after the app is closed and opened again.
- The ☰ of the Analysis board and of a watched game: no such entry.
