# Mentes -- project brief

A client for playing **Lichess correspondence games**, fixing the annoyances
of the official Lichess mobile app without forking its code, plus analysis
of **finished** games with a local native Stockfish. Hobby project, AGPLv3.

## Stack

- Kotlin Multiplatform + Compose Multiplatform, targeting **Android and
  Windows together** from one codebase
- Room for the local archive of finished games
- The official Lichess APIs: Board API (play, seeks), game export,
  Opening Explorer

## What it does

- **Play**: your ongoing correspondence games, with games waiting for your
  move first. Tap-only move input on Android, click or drag on Windows;
  every move needs confirmation. Material balance is never shown.
- **New seeks**: correspondence seeks with days per turn, standard chess.
- **Book**: the Lichess Opening Explorer, Masters database only, in the
  analysis of finished games. Never queried for an ongoing game.
- **Archive**: finished games synced from Lichess, sorted by when they
  ended.
- **Analysis**: native Stockfish on finished games only. An installed UCI
  engine on Windows; Stockfish bundled in the APK on Android.

## Fair play

Lichess allows the opening explorer and opening books in Board API
correspondence games, and forbids engines, endgame tablebases and outside
advice. Mentes enforces this in code: the engine and any tablebase are
reachable only from finished games, and an ongoing game's position cannot
be carried into analysis.

## Not in scope

Chess variants, real-time games, notifications, AI or LLM features, a
bundled master-games book, position search, PGN import.

## Authentication

A Lichess token with the `board:play` scope, stored only on the device and
never in the repository.
