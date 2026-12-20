# Portrait layout -- v1

Status: decisions 1-3 approved as proposed (2026-12-02); first version
implemented, waiting for the developer's look on the phone. One label
differs from decision 1: the board's copy button copies the FEN (the PGN
is copied from the Moves tab's own button), so the ☰ item says "Copy FEN".

## Which layout where

- **Desktop:** always the current layout, never portrait. At most a
  minimum window size, derived from the layout's own constants.
- **Android, for now:** portrait when the window is taller than wide;
  otherwise the current (desktop) layout. Phones are locked to portrait;
  tablets rotate.

## Experiment first: landscape on the phone (developer, 2026-12-02)

Before the decisions below: the phone's portrait lock is removed, and the
current (desktop) layout is tried on the physical phone held sideways. If
it is acceptable there, it is acceptable on a tablet too, and the tablet
needs no debugging of its own; phones then rotate like tablets.

(Ended 2026-12-19: the phone is locked to portrait again, see below.)

## Order of work (developer, 2026-12-02; settled)

**Confirmed and made precise (developer, 2026-12-19), three steps:**
1. Portrait only: landscape is disabled on the phone, and everything is
   designed for portrait.
2. Later, landscape is allowed again and tested on the phone, one feature
   at a time.
3. The Windows pass.

1. **Portrait first,** the harder layout: phones and tablets held
   upright. The landscape layout is left as it is meanwhile.
2. **Then landscape,** on Android (phones and tablets held sideways).
3. **Windows follows for free:** there is **one landscape layout**,
   shared by Windows and Android in landscape, never two that drift
   apart.

Rules for the one landscape layout:
- **Differences come from size, not from the platform:** a short window
  (a phone sideways, or a small Windows window) gets the short-window
  adjustments, whatever the platform. This also answers the desktop's
  minimum window size.
- **Touch versus mouse is the only platform difference kept:** drag,
  target sizes (48dp for touch), hover hints. Small switches, not a
  different layout.
- **Portrait's decisions are ported one by one,** with the developer's
  approval (see "For the desktop pass"); some need thought there, e.g.
  icon-only tabs (room for labels on a wide screen) and the Engine tab
  (engine lines always visible under the board may be better when there
  is room).

Within portrait: **first be satisfied with the look, then tidy the
implementation.** So `PortraitScreen` is a separate composable reusing the
existing pieces (approach (a)); duplication between the two screens is
accepted until the consistency pass.

## Starting point

The analysis screen of Lichess's mobile app, improved where Aio64 needs
more: board full width, a horizontal evaluation bar above it, content
below it, navigation at the bottom.

## Portrait, top to bottom

1. **Slim top bar:** the analysis selector (Analysis 1, 2, ...) only.
2. **Evaluation bar, vertical, left of the board** (changed after the
   first look: the horizontal bar above the board, with its score badge,
   was dropped), exactly as on the desktop (eval-bar-v1.md). Hidden on
   ongoing games, its room kept.
3. **No player strips** (developer, after the first look: they had no good
   place). The names (titles, ratings, tap for the profile) are a line at
   the top of the Moves tab, "White (rating) – Black (rating)", only when
   the game names someone, with no turn dot (developer). A live game's
   clocks: at the top of the Play tab, one line per side (name, clock),
   the running one in full color, as in the strips. The board 87.5% of the screen width (as
   in Lichess's mobile analysis, measured on a screenshot), the bar left
   of it, the row centered.
4. **A tab row of symbols, not words** (after the first look: six labels
   do not fit; as in Lichess's app), all six visible: Moves ("e4"
   in calligraphy, since 2026-12-20; rejected before it: lines of text,
   too like ☰; a move tree; a pencil, which suggests writing comments,
   and Aio64 has none; "e4" in plain letters, too like text), Engine (a chip showing the current depth inside it, pause bars while
   paused, as Lichess's app does; tapped again once its tab is shown, it
   pauses or resumes the engine, so the Engine tab has no depth square; Play on live games: a triangle in a circle),
   Explorer (an open book; first a compass), All Games (a database cylinder), Ongoing (the
   back of a postcard, since 2026-12-20; first a clock), Ask AI (a robot's head; first a speech bubble, then sparkles). Drawn by hand; the names stay as
   screen reader descriptions. A line below the symbol, in the symbols' own
   color, marks the shown tab (developer, 2026-12-20; blue tried first). Below the row, the selected tab fills the rest of the
   screen.
   - **Order and names (developer, 2026-12-19), on both platforms:** Moves
     (PGN on the desktop), Engine, Explorer, Explain, Finished games (was
     All Games), Ongoing games (was Ongoing). First what is about the
     position on the board, then the lists of other games. "Database" was
     rejected: it names the storage, not what is found there. Open: hiding
     Explain on the phone until it works there; icons, words or both on the
     desktop (Windows pass).
   - **Engine has its own tab** (the developer's change to Lichess's
     layout): all lines up to the Settings maximum, each wrapped over as
     many rows as needed, plus the depth/pause square. The engine keeps
     running whatever tab is open, since the bar needs it.
5. **Bottom bar, exactly five buttons:** ☰ on the left, then |<, <, >, >|,
   each an equal fifth of the width (at least 48dp high).

Height budget on the phone emulator (about 411 x 870dp inside the system
bars): top bar 40, eval bar 16, strips and gaps about 70, board 411, tab
row 48, bottom bar 56: about 230dp left for the tab's content.

## Implementation

**Switch.** A new `expect val portraitLayouts: Boolean` (false on the JVM,
true on Android). `App` measures its space and shows `PortraitScreen` when
`portraitLayouts` and the height exceeds the width, else `AnalysisScreen`.

**New file `ui/PortraitScreen.kt`:** `PortraitScreen`, its top bar, the
horizontal eval bar, the tab row (its own `PortraitTab` enum), the Engine
tab, the bottom bar and the ☰ menu.

**Changes to existing files, kept minimal** (no behavior change on the
desktop):
- `AnalysisScreen.kt`: the pieces portrait reuses go from `private` to
  `internal`: `PgnText`, `ExplainPane`, `DepthBox`, the icons, the paste,
  close-board and About dialogs. The dialogs shown over the screen
  (promotion, profile, notice) move into one `ScreenDialogs(state)` that
  both screens call.
- The score badge (from `EngineLines`) becomes an internal `ScoreBadge`,
  used by the desktop lines, the Engine tab and the horizontal bar.
- `EvalBar` gets a horizontal mode, sharing the vertical one's value and
  animation.

**Reused unchanged:** `Board`, `PlayerStrip`, `ExplorerTab`,
`AllGamesTab`, `OngoingTab`, `AnalysisState` (all moves and actions).

## Decisions needed before coding

1. **The ☰ menu's content.** The desktop's ⋮ menu (Paste PGN or FEN, Find
   player, Settings, About) has no room in a slim top bar. Proposal: ☰
   holds everything, in groups split by rules:
   - Board: Flip, Game review, Copy PGN, Copy FEN, Delete from here.
     (Copy PGN moved here from the Moves tab's button, developer.)
   - Analyses: New analysis, Close analysis.
   - App: Paste PGN or FEN, Find player, Settings, About.
2. **Horizontal bar direction.** Proposal: White's share grows from the
   left, from the right when the board is flipped (as the vertical bar
   puts White at the bottom, the player's side).
3. **Ongoing games.** On the desktop, the engine area shows the live game's
   controls instead (Confirm/Cancel a move, Resign, Draw, the connection
   line). Proposal: in portrait, those take the Engine tab's place as a
   **Play** tab, selected automatically when a live game is opened.

## ☰ menu, revised (developer, 2026-12-02)

A centered dialog, rounded, tinted, 75% of the screen width (the About
dialog too). Five groups:

1. (New board and Close board, renamed from New/Close analysis since a
   board may hold a played game, were first here; then moved to the
   boards dialog, below.)
2. This board: Flip board, Game review.
3. Line: **Raise line** (back, see below), Delete from here.
4. Clipboard: Copy PGN, Copy FEN, Paste PGN or FEN.
   **Decided (developer, 2026-12-20), not implemented: "Share PGN"
   replaces Copy PGN on the phone,** through the system's share sheet,
   which also offers Copy: one more tap, but better than having both
   items. No share symbol on the Moves tab, where it would eat space.
   Disabled on live games, as Copy PGN is. The desktop keeps Copy PGN.
   Shared as plain text, not as a file; the item still says "Share PGN".
5. App: Find player, Settings, About.

**Boards dialog** (developer, a trial): the top bar's triangle opens a
dialog like ☰'s (same frame, same width), no title: first **New board**
(+) and **Close board** (×, the current board only, confirmed; the list
stays open), as menu lines with their symbols; a rule; then the boards in
the dropdown's groups (live game, analyses, finished games), the shown
one in bold, tap to switch. (First tried: a title, and New/Close as
buttons at the bottom.) They
left ☰: everything about boards where the boards are, as + and × sit by
the selector on the desktop. No per-row close (too easy to hit).

**Editing rules** (developer): ongoing games allow no editing; finished
games allow editing, but their main line (the moves played) never
changes; analyses allow everything. So Raise line moves the variation
through the board's move one place up among its siblings, refused when
it would take a played game's moves' place; Delete keeps its rules. Raise
was removed on 2026-11-24 (mentes-v1-design.md) because it could change
a played game's main line; with this rule it cannot.

## Moves tab, reviewed (developer, 2026-12-19)

- The moves never scroll by themselves when the board's move changes.
- No opening name here: it belongs to the Explorer. The empty line kept for
  it is gone.
- The space between moves and the look of variations (main line semi-bold,
  variations normal, as on Lichess) stay as they are.
- New: a finished game's result (1-0, 0-1, ½-½), centered on its own line
  below all the moves, as on Lichess, since your own moves may follow the
  game's. With how it ended: "1-0 · Black resigned". A played game always
  knows it. **A pasted PGN rules** (developer): its Result and Termination
  are shown as written, and nothing is detected from the moves. New boards,
  boards from a FEN and ongoing games show nothing.

## Engine tab, reviewed (developer, 2026-12-19)

- The font stays small: five lines fill the developer's screen exactly; on
  a smaller one the tab scrolls.
- A tap anywhere on an engine line plays its first move. Not the move
  touched: the text is too small for a finger.
- Each line takes exactly two rows, cut with "..." when longer, so the
  evaluations stay in place (before: wrapped over as many rows as needed,
  which moved them up and down).

## Verification

- `./gradlew :shared:jvmTest`; `./gradlew :desktopApp:run` unchanged.
- `./gradlew :androidApp:installDebug` on the phone emulator, and on the
  tablet held upright: every tab, the ☰ menu, the four arrows, the bar moving (with
  the fake engine later; until then it rests at 50%).

## For the desktop pass, after the phone

Portrait-only changes the developer may want on the desktop too, listed
so none is forgotten (the desktop is left alone until then):

- The PGN tab without the opening's name, and with the result below the
  moves (see "Moves tab, reviewed").
- The selector's drawn triangle (`DropTriangle`), larger than the `▾`
  character, which strained the eye.
- The selector's larger font (`titleMedium`), and the top bar as a
  tinted strip (`surfaceVariant`, 48dp high).
- No dimming of the evaluation bar and the engine lines while paused
  (the pause icon says it): the desktop still fades both.
- The drawn navigation arrows (`ArrowIcon`): the desktop's controls are
  still the characters `|< < > >|`.
- The border around the values in Settings > Engine.
- The drawn flip icon (`FlipIcon`): the desktop's flip button is still
  the `⇅` character, barely visible on the phone.

## Open, after the first look

- Tablet in portrait: the same layout with more room, unless trying it
  says otherwise.
- Touch details: no hover; targets of at least 48dp.
