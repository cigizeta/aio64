# Stockfish frozen while the app is hidden, v1

Approved by the developer on 2026-12-21. Status: done, checked on the
phone by the developer the same day.

## Problem

On Android, leaving the app (to Ask AI's app, for example) sent `stop` to
Stockfish, and coming back started a new search from depth 1: UCI cannot
resume a search. Leaving the app should pause the search, and coming back
should continue it from where it was.

## Design

- The operating system pauses what UCI cannot: Stockfish runs as its own
  Linux process, which `SIGSTOP` freezes and `SIGCONT` continues, with its
  depth, lines and hash table as they were. It never notices the gap: the
  search has a depth limit, not a time limit. A frozen process uses no
  processor time, so no battery.
- **Leaving the app (`onStop`):** the engine is frozen instead of stopped.
- **Coming back (`onStart`):** it is thawed, then the usual `analyze` of the
  board's position: the same position is a no-op, so the search goes on.
  Whatever was sent meanwhile (a live game's move moving the board) waits
  in the pipe and is read once thawed.
- **The process id:** on Android Stockfish is started through
  `/system/bin/sh -c 'echo $$; exec "$0"'`: the shell prints its id, then
  becomes Stockfish with the same id. Without an id (or on the desktop,
  which is never hidden and has no `SIGSTOP`), freezing is refused and the
  old `stop` and new search remain.
- **Closing a frozen engine** (new options, the app ending): thawed first,
  so that `quit` and the end of the process can happen.
- **The depth square** (the user's own pause) is unchanged: it stops the
  search, as before.

## Steps

1. `Analyzer` gets `freeze(): Boolean` (false: not possible here) and
   `thaw()`, both doing nothing by default.
2. `EngineProcess.start` takes an optional `Signals` (the platform's way to
   freeze and thaw a process id); with one, it starts through the shell and
   reads the id first. `close` thaws first.
3. `AnalysisState.appHidden` freezes when hidden, falling back to `stop`;
   thaws when shown.
4. Android: `Signals` with `android.system.Os.kill` and `SIGSTOP`/`SIGCONT`.
5. Test (JVM, fake engine): hidden freezes instead of stopping; shown thaws
   and does not search again; without freezing, the old `stop`.

## To check

- `./gradlew :shared:jvmTest`
- On the phone: start a search, go to another app mid-search for a while,
  come back: the depth continues from where it was, never back to 1.
- Change the engine options after coming back: the engine restarts.
