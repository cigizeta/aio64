# Aio64

**Aio64** is a chess database application for the Windows desktop, written in Kotlin with
Compose Multiplatform.

## Features

- **Analysis board** with move trees and variations, PGN import and export, and the session
  restored on the next start.
- **Live engine:** Stockfish, embedded in the app, ready right after install, offline too. Lines,
  depth (or infinite), threads and memory are set in Settings.
- **Explain:** asks a language model about the current position through any OpenAI-compatible
  endpoint, local (such as Ollama) or remote, with streamed Markdown answers.
- **Your games:** syncs your Lichess and Chess.com games into a local database, listed in
  All Games with filters.
- **Explorer:** move statistics for the current position, from your own games (Personal) or from
  a master database (Master).
- **Master database:** built locally from a PGN collection by a Gradle task; it is not
  distributed with Aio64.

## Requirements

- Windows, with Git Bash as the shell for the commands below.
- Java 17 or later on the path, only to start the Gradle wrapper. The build itself runs on
  JDK 25, downloaded automatically when missing.
- Optionally, an OpenAI-compatible endpoint for Explain.

The build downloads the official Stockfish release it embeds (see below), about 80 MB, once.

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

## Stockfish

Aio64 embeds the official Stockfish 19 binary for Windows, unchanged, with its neural network
inside. Stockfish is free software under the GNU General Public License version 3; its source is
at <https://github.com/official-stockfish/Stockfish/tree/sf_19>. The build downloads the release
file from Stockfish's GitHub releases and checks it against a pinned SHA-256.

## Credentials

Tokens and API keys are stored in the Windows Credential Manager, never in files.

## Version

Aio64 uses calendar versioning, `YY.MM.N`.
