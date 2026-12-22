# Landscape layout -- plan (design in progress)

The layout for tablets held sideways, and later for the Windows app.

## Decisions (developer, 2026-12-22)

- **Phones:** portrait only, as now (the manifest's lock; Android 16 and
  later ignore it only on large screens).
- **Tablets upright:** the phone layout, unchanged.
- **Tablets sideways:** the new landscape layout, designed here.
- **Windows:** the same landscape layout, always, never the portrait one;
  the window gets a minimum size (to be decided) so that it fits. The
  Windows code is not touched until the Windows pass.
- **Where:** in the shared code, like the portrait screens.
- **Emulator:** the `Medium_Tablet` AVD (1280 x 800 dp, Android 16), the
  default of `./gradlew emulator`.
- **Way of working:** the developer looks at the app on the tablet first,
  then gives the design a bit at a time.

## Step 1: the main screen, tabs on the left

The main screen (Ongoing, Finished, More) as in portrait, but with the
tabs in a rail down the left side instead of the bar at the bottom.

- `landscapeLayouts`, a platform flag beside `portraitLayouts`: true on
  Android, false on the desktop. App: portrait when taller than wide (as
  now), else `LandscapeScreen` with the flag, else the old AnalysisScreen
  (the desktop, untouched).
- `LandscapeScreen` (new, shared ui): with no board shown, a Row: a
  NavigationRail with Ongoing, Finished and More (same icons, same red
  badge on Ongoing, same highlight of the active tab as the portrait bar),
  then the same title bar and list as in portrait, filling the rest.
- The title bar and list are taken out of PortraitScreen into one
  function used by both, so the two never drift apart.
- No title bar in landscape (developer, 2026-12-22): the rail already
  shows the tab, and height is short. Instead, a header (developer,
  2026-12-22): the bar's text ("2 ongoing games" with the red count of
  games on your turn, "No ongoing games", "Finished games", "More") in a
  larger font, on the page's own background, no tint, no icon (the rail
  has it), aligned with the list below. It also tells "No ongoing games",
  which the landscape screen lacked without the bar.
- A board shown: the portrait board screen as it is, for now (a later
  step designs it).
- Rotating keeps the tab, the board and the lists' positions (the same
  state; the same saveable key for both screens).

Implemented (2026-12-22), the header included: LandscapeScreen.kt, HomeContent and HomeTabIcon
taken out of PortraitScreen, `landscapeLayouts` in Platform. Not yet
built nor seen on the tablet.

## Step 2: the board screen

In portrait the room below the board is used; in landscape, the room to
its right (developer, 2026-12-22). The same parts, turned: the top bar
and the bottom bar across the full width, as in portrait; between them
the evaluation bar and the board on the left, as tall as the bars allow
(about 650 dp on the medium tablet); the symbols line and its panel on
the right, at least 360 dp wide. Ask AI's field and the note editor
stand over the panel as in portrait.

Seen (developer, 2026-12-22): the bottom bar's buttons belong to the
board, so the bar sits under the board only; the symbols line and panel
run from the top bar down to the screen's bottom.

The note editor (developer, 2026-12-22): in landscape it covers only the
symbols line and panel, the board stays in sight; portrait keeps it over
everything.

Implemented (2026-12-22): PortraitScreen takes `landscape`; the board,
the symbols line's handling and the panel are shared by both
arrangements, so portrait renders as before. Not yet built nor seen.

## Status (2026-12-22)

Steps 1 and 2 seen on the tablet emulator and approved by the developer
after a sweep over all features. Still to check on a real tablet if one
is ever used; Ask AI's landscape layout untried (no AI app on the
emulator, and no sign-in there by choice).

## Open

- The Windows minimum size (the Windows pass).
- Settings and About stretch across the full width: not designed for it.
