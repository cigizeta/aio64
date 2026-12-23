# Start on Ongoing -- plan

From dog fooding (developer, 2026-12-23).

## Decisions

- Coming back to the app (minimized, out of sight) keeps where you were.
- A real start opens on Ongoing, with or without a Lichess token: an empty
  Ongoing tells a new user that a token is what makes the app useful.
- Android: the system killing the app out of sight is not a start; coming
  back then restores the place, as before.
- Desktop: minimizing keeps the process, so nothing changes there; closing
  the window and starting again is a start.
- A start from a notification (or a toast's click) opens its game, as
  before.
- Only the place resets: the open boards, the Finished games page and
  filter, and the scroll positions stay. (The finished game's board is
  reached again only by opening a game, which rebuilds it: its variations
  are lost, accepted as temporary.)

## Changes

- Android, MainActivity.onCreate: an activity created from the launcher
  (`ACTION_MAIN`) without saved instance state shows Ongoing. Excluded by
  that test: a rotation or a resume after the system's kill (saved state),
  a notification's tap (`ACTION_OPEN`), the browser's token answer (a VIEW
  intent). Coming back from Home calls no onCreate.
- Desktop, main: after the session's place is restored, Ongoing is shown;
  a clicked toast's game is opened later, so it still wins.
