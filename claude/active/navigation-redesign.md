# Aio64: navigation redesign

## Goal

Replace the game-switcher dialog with bottom tabs and a list → board flow.

The current dialog opens from the title row of the board screen. It mixes actions (New, Close), links (Finished games, ongoing games) and the open games in a single menu, and it breaks when the number of items grows large.

## New design

### Bottom tabs

| Tab | Content |
|---|---|
| **Finished** | Scrollable list of finished games |
| **Ongoing** | Scrollable list of games in progress |
| **More** | Settings and anything that does not belong in the other tabs |

### Flow

```
Finished ──tap a game──▶ Board ──back──▶ Finished
Ongoing  ──tap a game──▶ Board ──back──▶ Ongoing
More     ──▶ Settings, ...
```

- Tapping a game opens it on the board screen.
- The board screen has a back button that returns to the list it was opened from. The Android system back button and gesture do the same.

### Removed

- The game-switcher dialog, and the dropdown arrow in the title row that opens it. The title row still shows the players and gains the back button.
- **New** and **Close**. There is no longer a set of "open games" for the user to manage.

## Requirements

1. Lists must work with any number of games. Load and render rows lazily.
2. Long player names are truncated with an ellipsis and never break the row layout.
3. The bottom tabs are visible on the list screens and hidden on the board screen, which already has its own bottom toolbar (flip, first, previous, next, last, menu).
4. Going back restores the list's scroll position.
5. Switching between bottom tabs keeps each tab's state.
6. The board screen's existing content tabs, move list, evaluation bar and toolbar stay as they are.
7. Each list has an empty state, a loading state and an error state.

## Suggested defaults

These are proposals, not firm decisions. Keep them easy to change.

- The app opens on **Finished**.
- Lists are sorted with the most recent game first.
- A Finished row shows both players with ratings, the result and the date.
- An Ongoing row shows both players with ratings and whose turn it is.

## Check before removing the dialog

Report the answers before deleting any code:

1. What does **New** do today? If it is the only way to reach a feature, such as importing a PGN or setting up a position, propose a new place for it, for example an item in More.
2. What state is kept for open games (variations, current move, analysis)? Propose how to avoid losing it when the user goes back to the list.
3. Does anything else, such as a share intent, deep link or notification, open a game through the old open-games state? It must still work, and back from that board should lead to a sensible list.

## Out of scope

- Search and filters
- Accuracy or blunder counts in list rows
- Moving directly between games from the board screen
- Changes to the board screen's content tabs

## Suggested order of work

1. Read the current navigation code and answer the questions above.
2. Add the bottom tabs with the Finished and Ongoing lists, reusing existing screens where possible.
3. Connect the lists to the board screen, with back navigation and state restoration.
4. Add More and move settings there.
5. Remove the dialog and any code left unused.

## Acceptance criteria

- [ ] With several hundred finished games, the list scrolls smoothly and the layout is intact.
- [ ] Opening a game and going back returns to the same list at the same scroll position.
- [ ] The system back gesture and the on-screen back button behave identically.
- [ ] The bottom tabs do not appear on the board screen.
- [ ] Rotating the screen, or returning after the system has killed the process, keeps the user in the same place.
- [ ] No reference to the old dialog, New or Close remains in the UI.
- [ ] Every feature reachable before the change is still reachable, unless its removal was agreed.
