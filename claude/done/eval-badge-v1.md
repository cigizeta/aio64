# Engine score badge, inverted colors -- v1

Status: approved, implementing on the desktop first.

## Goal

The engine score in the analysis panel's lines becomes a small badge whose
colors tell at a glance who is better:

- score >= 0.00 (White's view): light grey background (#DDDDDD, as
  Lichess does, so it shows on a light theme), black text;
- score < 0.00: black background, white text.

## Design

1. **Badge.** The score is drawn in a box with slightly rounded corners,
   all badges the same width, measured from the font metrics (the widest
   score text "-00.00" plus padding, via TextMeasurer), followed by a 6dp
   gap; monospace text, right-aligned so the decimal points line up, so the
   PV texts stay aligned. No outline: a grey border looked bad. Each line
   gets 2dp of vertical padding, so adjacent badges do not touch.
2. **Mate scores.** Same rule: `#3` (White mates) white, `#-3` black.
   `#0` (side to move is mated) takes the color of the side that mated.
3. **Paused engine.** The badge keeps its colors and fades as a whole
   (reduced alpha), matching the greyed-out lines.
4. **Code.** `Uci.whiteAhead(line, sideToMove)`, a pure function next to
   `whiteScore`, decides the color; tested in `UciTest`. The composable in
   `AnalysisScreen.kt` only maps it to colors.

## Out of scope

The Explain prompt text keeps the plain score string.

## Verification

- `./gradlew :shared:jvmTest`
- `./gradlew :desktopApp:run`: check positive, zero, negative and mate
  scores, light and dark theme, and the paused state.
