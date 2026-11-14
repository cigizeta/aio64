# Mentes

**Mentes** is a chess database application for the Windows desktop, written in Kotlin with
Compose Multiplatform.

## Features

- **Analysis board** with move trees and variations, PGN import and export, and the session
  restored on the next start.
- **Live engine:** any UCI engine such as Stockfish, found automatically or chosen in Settings,
  with a configurable depth.
- **Explain:** asks a language model about the current position through any OpenAI-compatible
  endpoint, local (such as Ollama) or remote, with streamed Markdown answers.
- **Your games:** syncs your Lichess and Chess.com games into a local database, listed in
  All Games with filters.
- **Explorer:** move statistics for the current position, from your own games (Personal) or from
  a master database (Master).
- **Master database:** built locally from a PGN collection by a Gradle task; it is not
  distributed with Mentes.

## Requirements

- Windows, with Git Bash as the shell for the commands below.
- Java 17 or later on the path, only to start the Gradle wrapper. The build itself runs on
  JDK 25, downloaded automatically when missing.
- Optionally, a UCI engine (Stockfish) and an OpenAI-compatible endpoint for Explain.

## Build and run

Run every command from the repository root, always through the Gradle wrapper.

```bash
./gradlew :desktopApp:run
```

```bash
./gradlew :shared:jvmTest
```

## Master database

Build it from a PGN file (the build can be stopped with Ctrl+C and resumed by running the same
command again):

```bash
./gradlew :desktopApp:buildMaster --args="games.pgn.zst"
```

Add further games to an existing master database:

```bash
./gradlew :desktopApp:appendMaster --args="more-games.pgn.zst"
```

## Credentials

Tokens and API keys are stored in the Windows Credential Manager, never in files.

## Version

Mentes uses calendar versioning, `YY.MM.N`.
