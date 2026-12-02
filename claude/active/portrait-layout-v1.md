# Portrait layout -- v1

Status: design agreed in conversation (2026-12-02); to turn into an
implementation plan after android-restore-v1.md runs on the emulator.

## Which layout where

- **Desktop:** always the current layout, never portrait. At most a
  minimum window size, derived from the layout's own constants.
- **Android:** a window wide enough and in landscape (about 840dp or more,
  e.g. a tablet held sideways) gets the desktop layout; everything else
  (phones, tablets in portrait, split screen) gets the portrait layout.
  Phones are locked to portrait (smallest width under 600dp); tablets
  rotate.

## Starting point

The analysis screen of Lichess's mobile app, improved where Aio64 needs
more: board full width, a horizontal evaluation bar above it, content
below it, navigation at the bottom.

## Portrait, top to bottom

1. **Slim top bar:** the analysis selector (Analysis 1, 2, ...) only.
2. **Evaluation bar, horizontal,** above the board, with the best line's
   score badge at its end. Same formula and colors as the desktop's
   vertical bar (eval-bar-v1.md). Hidden on ongoing games, its room kept.
3. Player strips and the board, full width.
4. **A tab row, scrollable sideways:** Moves, Engine, Explorer, All Games,
   Ongoing, Explain. Below it, the selected tab fills the rest of the
   screen.
   - **Engine has its own tab** (the developer's change to Lichess's
     layout): all lines up to the Settings maximum, each wrapped over as
     many rows as needed, plus the depth/pause square. The engine keeps
     running whatever tab is open, since the bar needs it. No Engine tab
     on ongoing games.
5. **Bottom bar, exactly five buttons:** ☰ on the left, then |<, <, >, >|.
   - ☰ holds everything else: flip, game review (the lightbulb), copy,
     delete, new analysis, close analysis.

## Open

- Tablet in portrait: the same layout with more room (more of each tab
  visible), unless trying it says otherwise.
- The ☰ menu's order and labels.
- Touch details: no hover; targets of at least 48dp.
