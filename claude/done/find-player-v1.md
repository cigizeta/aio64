# Find player -- design and plan

Developer, 2026-12-01: "plan and implement a dialog for player search".
Follows the profile popup of correspondence-v1.md ("Player profiles"),
which opens only from names in game rows; this adds a free search.

## Design

- **Where:** "Find player" in the app menu (⋮), below "Paste PGN or
  FEN" and above "Settings" (developer). Available in a live game too:
  looking up a profile is no help with the game.
- **Dialog:** title "Find player"; a Lichess | Chess.com choice (radio
  buttons, Lichess first and preselected, the last choice kept while
  the app runs); a username field, focused on open; Cancel and Open.
- **Lichess:** suggestions as you type, from 4 characters (Lichess's
  public autocomplete, no token), at most 6 in compact 32 dp rows (8
  tall rows did not fit below the field, so the popup covered it),
  after a short pause
  (300 ms) so a request does not go per keystroke. They drop down
  under the field, over the dialog, which keeps its size (developer:
  the dialog must not resize while used; a fixed reserved area was
  tried and made it too tall). The drop-down never takes the focus. A
  click on a suggestion opens that profile.
- **Titles (developer, 2026-12-01):** bold and colored before the name,
  human titles (GM, IM...) in an orange-brown as on Lichess, BOT in a
  color of its own (`#C2185B`), so a bot stands out. In the
  suggestions, the profile popup's heading and Ongoing's challenge
  rows. Game rows carry no titles.
- **Order (developer, 2026-12-01):** deterministic. Lichess's docs say
  nothing; its code (lila, master) returns at most 12, shortest names
  first, equal lengths unordered. Aio64 sorts by length, then
  alphabetically ignoring case, then by exact spelling, and shows the
  first 6.
- **Chess.com:** no search exists in its public API: the exact
  username, opened with Open or Enter; case does not matter.
- **Open** (or Enter) closes the dialog and opens the profile popup,
  which already handles "not found", errors, the official link and
  Challenge (Lichess, with a token, not yourself).
- **Icon:** the drawn magnifying glass (from the dropped analysis mode),
  like the menu's other drawn icons.

## Plan

1. `Profiles` gains `suggest(term)`, Lichess only; `HttpProfiles`
   reads `/api/player/autocomplete?object=true&term=...` without a
   token. Parsing reuses `LichessPlay.autocomplete`.
2. `C/ui/FindPlayerDialog.kt`: the dialog above; suggestions read off
   the UI thread; failures just show no suggestions.
3. `AnalysisScreen.AppMenu`: the menu item, between Paste and Settings.
4. Test: a pure helper deciding when to ask for suggestions (Lichess,
   4 characters or more, trimmed).
