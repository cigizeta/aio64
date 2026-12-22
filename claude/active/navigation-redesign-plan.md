# Aio64: navigation redesign, implementation plan

Implements navigation-redesign.md on the phone (portrait) layout. Desktop is out of scope: it only
has to keep compiling, and will be redesigned in the Windows pass.

## Decisions

Agreed with the developer, overriding the design doc where they differ.

1. **One board.** The board screen shows either a finished game for analysis or an ongoing game to
   play. There are no empty analyses and no set of open boards.
2. **Paste PGN or FEN** stays in the board's ☰ and replaces the content of the current analysis
   board.
3. **Work is discarded.** Going back to a list discards variations and pasted content; reopening a
   game shows it fresh from the database.
4. **Pages stay.** The Finished list keeps its pages of 20 and its Pager rows. Restoring the place
   means restoring the page and the scroll offset within it.
5. **More** holds Sync games, Settings and About. The list screens lose their ☰.
6. **Challenges are dropped** from the phone; the Ongoing tab lists games only. Seeks are not
   implemented on Android.
7. **Live game:** Ongoing, tap a game, play board, back to Ongoing (as today).
8. **No navigation library.** Keep the flags-based navigation, made explicit as one screen state.

## Answers to the design doc's checks

1. **New** opens an empty "Analysis N" board. It is the only way to an empty analysis on the
   phone; per decision 1 that feature is removed by agreement. Paste is not affected.
2. **Open-game state** (variations, current move, headers, flip, origin) lives in `Trees` and is
   saved to `session.json`. Per decision 3 it is no longer kept on back; the one board is still
   saved, so rotation and process death keep the user on the same board.
3. **Other entry points:** none open a game. The only VIEW intent is the Lichess login redirect,
   which opens Settings; there are no share intents, deep links or notifications.

## Screen model

A single saved value replaces the `finishedShown` / `ongoingShown` / `boardsOpen` flags on the
phone:

- `tab`: Finished, Ongoing or More.
- `board`: whether the board screen is shown over the current tab (the analysis board over
  Finished, the play board over Ongoing).
- Per list: Finished page, account filter and first visible row with its offset; Ongoing first
  visible row with its offset.

It is saved in `session.json` with the rest of the session, so rotation and process death restore
both the screen and the list position. Back: board to its tab; on a tab, the system default (the
app exits). The on-screen back button in the title row and the system back call the same function.

## Steps

Each step builds, passes `./gradlew :shared:jvmTest`, and is tried on the emulator before the next.

1. **Screen state.** Add the screen model to `AnalysisState` and `Session`; map the old flags onto
   it so behaviour is unchanged. Tests for back order and for save and restore.
2. **Bottom tabs.** In `PortraitScreen`, a Material 3 `NavigationBar` with Finished, Ongoing and
   More, shown on the list screens only. Finished reuses `FinishedGames`, Ongoing reuses
   `OngoingTab(gamesOnly = true)`. Each tab keeps its state through `rememberSaveableStateHolder`
   and the saved list positions. The app opens on Finished.
3. **More.** A simple list: Sync games (`SyncGamesDialog`), Settings, About. Remove
   `ListBottomBar` and its ☰.
4. **List to board.** Tapping a finished game replaces the one analysis tree with the game, at its
   end, and shows the board. Tapping an ongoing game opens the play board as today. Back returns to
   the tab at the saved position. The title row gains the back button and loses the drop arrow.
   Paste replaces the analysis tree.
5. **List states.** Finished: add an error state next to the existing empty and loading ones.
   Ongoing: add a loading state. Long player names truncate with an ellipsis in both lists.
6. **Remove the old UI.** Delete `BoardsDialog`, New and Close on the phone, `CloseBoardDialog` if
   unused, the portrait `boardsOpen` and the old flags. Desktop keeps `Trees` with several boards
   and must still compile.
7. **Check the acceptance criteria** of navigation-redesign.md on the emulator, then update
   TODO.md.

## Progress (2026-12-22)

Steps 1 to 6 are implemented and were tried on the emulator by the
developer; step 7 is under way. Changes to the plan along the way:

- The one board became one board of each kind, with an Analysis bottom
  tab: see analysis-tab-plan.md.

- Step 3 (More) was done together with step 2, and Back reached its final
  behaviour in step 2 (board to its tab; on a tab, the system's).
- About on the phone is a screen in place of the app, as Settings, from
  More, the board's ☰ and the play card (developer); the desktop keeps
  its dialog.
- The title row: "Analysis" on the analysis board, whatever it holds;
  "vs opponent (rating)" with the playing icon on the play board, seen from
  every tab (developer).
- Games on your turn: red in both the Ongoing title and its bottom tab, one
  color for one count, red for urgency (developer); the desktop's count
  too.
- Long names were already cut with "…" in the rows; step 5 added only
  Finished's error state (with Try again) and Ongoing's "Reading...".
- Not in the original plan: the More tab's icon is drawn, so its label
  lines up with the others.

## Risks

- Several hundred finished games: paging already bounds each page, so smoothness depends on the row
  cost, not the count. Check with a synced account that has many games.
- `Trees` is shared with desktop. Phone code must use it as one analysis tree plus the live tree,
  without changing desktop behaviour.
