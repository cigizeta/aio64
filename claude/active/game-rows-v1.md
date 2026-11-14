# Game rows -- Plan

Status: done and checked in the app (2026-11-12). A month known
without a day shows as `2024-05`; draws as `½-½`; the draw square is a
hollow grey outline (see mentes-v1-design.md, "Game rows").
Design: mentes-v1-design.md, "Game rows".

## Steps

1. **Common row model** (commonMain, `ui/GameRowView.kt`):
   `GameLine(date, white, whiteElo, black, blackElo, result, where,
   mine: Outcome?, whiteIsYou, blackIsYou)`. `mine` null means "not your
   game": no square. Two builders:
   - from `GameSummary`: date `isoDate(endedAt)`; where "site · speed"
     (+ " · thematic"); your side from the account's username (ignoring
     case); `mine` from the result and your side.
   - from `MasterGame`: date from the PGN date (`2024.05.12` ->
     `2024-05-12`; `2024.??.??` -> `2024`; unknown -> empty); where the
     event; `mine` null, no bold names.
2. **One composable** `GameLineRow(line, modifier)` with fixed widths:
   square 20 dp (12 dp square inside), date 92, White and Black each
   weight 1 with ellipsis, result 36 centered, where 160 with
   ellipsis. Colors: the current WON / LOST green and red, draw grey
   (the muted color).
3. **Use it everywhere:** All Games and Explorer Personal (replacing
   `GameRow` and `ColorDot`), Explorer Master (replacing
   `MasterGameRow`).
4. **Tests** (jvmTest): the PGN date formatting; `mine` for each result
   and color, and null for a game not yours.

## Not changed

Filters (still from the account's side), the click behavior (open at
the final position in All Games, at the reached ply in the Explorer),
the Explorer move list.
