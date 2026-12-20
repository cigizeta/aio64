# The engine's depth when returning to a position, v1

Approved by the developer on 2026-12-20. Status: implemented, to be
checked (below).

## Problem

Going to another position and back, the engine starts again from depth 1
(UCI cannot resume a search), but the depth shown stayed at the old
search's until the new one passed it: not the depth the engine was at.
A position already at the depth limit was also searched all over again.

## Design

One result per position, always the latest search's, used by the screen,
Explain and sharing alike: what is seen is what is sent. The new search is
also the stronger one at the same depth, since it starts from what is
already in the transposition table.

- **Unfinished position:** the depth and the lines follow the new search
  from its start.
- **Finished position (at the depth limit):** no new search; its depth and
  lines stay.
- **Paused:** the last known depth and lines stay until resumed; then they
  follow the new search.
- **Explain and sharing:** on an unfinished position returned to, they wait
  for the new search to reach depth 20, even if the old one had passed it.
- Changing the engine's options still forgets everything.

## Steps

1. `AnalysisState.onEngineLines` stores what arrives, without keeping the
   deeper result.
2. `EngineProcess` remembers every finished position, not only the last.
3. Tests: a new search's lower depth replaces the old one, for sharing too
   (ShareQuestionTest); returning to a finished position starts no search
   (EngineProcessTest, with the real Stockfish).

## To check

- `./gradlew :shared:jvmTest`
- On the phone: leave a position before its limit and come back, the depth
  restarts and climbs; do the same after the limit, the depth stays there
  and the lines do not change.
