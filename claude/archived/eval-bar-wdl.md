# Eval bar from Stockfish's WDL

Superseded, see review-service-plan.md, Part E: back to the Elo formula, WDL
being too steep (developer, 2026-12-25).

Supersedes the Elo-only formula of eval-bar-v1.md for the bar's fill.

## Design

- The bar shows White's expected score W + D/2, from Stockfish's own
  win/draw/loss figures (`UCI_ShowWDL`, already on for the live engine).
  Same figure as the game review's `Wdl.expected`.
- WDL comes from the side to move's point of view: flipped when Black is
  to move.
- Mates stay 1 or 0.
- A line without WDL (the fake analyzer, an engine that sends none) falls
  back to the Elo formula, so the bar never goes blank.

## Steps

1. `Uci.whiteExpected`: mate first, then WDL, then the Elo fallback.
2. `EvalBar` KDoc: say WDL, with the Elo fallback.
3. `UciTest`: WDL as White, as Black, and the fallback.

## Verify

`./gradlew :shared:jvmTest`, then the desktop app: the bar sits nearer the
middle in level positions than before.
