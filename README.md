# Aio64

<div align="center">

<br>

<img src="assets/aio64-icon.svg" alt="Aio64's icon: a 2x2 chessboard with a slanted 6 and an accented 4" width="160">

<br>
<br>

</div>

**Aio64** is a chess app that helps you analyze your completed games from Lichess and Chess.com, and
lets you play correspondence games on Lichess. It is a native app for Windows and Android, written
in Kotlin with Compose Multiplatform. "Aio" is Italian for tutor.

**Status:** a personal app, written by its author for an intended audience of one. It works on
Windows and Android. There are no releases and no support: if you want it, build it yourself.

## Features

- **Analysis board** with move trees and variations, Paste PGN or FEN (one game at a time),
  Copy PGN and Copy FEN, and the session restored on the next start.
- **Live engine:** Stockfish, embedded in the app, ready right after install, offline too. Lines,
  depth (or infinite), threads and memory are set in Settings.
- **Ask AI:** a question about the current position, yours or simply "Explain this position.", with
  the moves and Stockfish's analysis added, handed to the AI app on your phone, such as ChatGPT, Claude or Gemini (copied, on
  Windows). No API keys, no paid services.
- **Your games:** syncs your Lichess and Chess.com games into a local database, listed in
  Finished games with filters.
- **Lichess correspondence play:** with a Lichess API token (Settings, Lichess token), the
  Ongoing games tab lists your correspondence games; play them on the board,
  every move confirmed, with no engine or other help while a game runs. Lichess seeks, under More,
  posts new seeks and lists your open ones.
- **Move sounds:** a knock on wood for every move, and when you go to another position; off at
  first, turned on and off in the ☰ of any board.
- **Explorer:** for the current position, the moves people played, from a book you make out of any
  PGN collection (see Opening books): each with its games and results; or the main lines from there,
  as a table.
- **Wikibook** (Android): what Wikibooks' "Chess Opening Theory" says about the current position,
  read online and kept on the device.
- **Notes:** one for each position, in plain text, found again however the position is reached; saved, if
  you like, in a GitHub repository of yours (see Notes on GitHub).

## Requirements

- Windows, with Git Bash as the shell for the commands below.
- Java 17 or later on the path, only to start the Gradle wrapper. The build itself runs on
  JDK 25, downloaded automatically when missing.

The build downloads the official Stockfish release it embeds (see below), about 80 MB, once.

For Android, also:

- The Android SDK, named by `sdk.dir` in `local.properties` or by the `ANDROID_HOME` variable.
- A 64-bit ARM phone or tablet with Android 12 or later and USB debugging turned on, or an emulator.

## Build and run

Run every command from the repository root, always through the Gradle wrapper.

The desktop app:

```bash
./gradlew :desktopApp:run
```

The tests:

```bash
./gradlew :shared:jvmTest
```

### Android

Install the app on every connected device, then open it by hand:

```bash
./gradlew :androidApp:installDebug
```

Start an emulator, without Android Studio:

```bash
./gradlew emulator
```

With more than one virtual device, choose it with `aio64.avd=<name>` in `local.properties`, or with
`-Pavd=<name>` for once. The engine runs only on ARM devices, so most emulators have none.

## Opening books

A separate tool makes opening books from any PGN collection of yours. Neither the collection nor
the books are part of the repository.

```bash
./gradlew :bookGen:run --args="'<PGN file>' --min-games 10"
```

The file can be a `.pgn`, or compressed: `.gz`, `.zip`, `.zst`, `.7z`, `.bz2`, `.xz`. A move enters
the books when at least 10 games played it from that position; `--min-games` changes the number.
Two files are written into the folder named by `aio64.bookDir` in `local.properties`:

- `<name>-n10.bin`, in Polyglot format, for chess engines and bots. A move's weight is the number
  of games that played it.
- `<name>-n10.a64`, in Aio64's own format, with each move's games and results.

The Explorer shows the second one. Name it in `local.properties`, beside the folder, and the next
build embeds it in the app:

```properties
aio64.bookDir=<folder>
aio64.book=<name>-n10.a64
```

Without it, Aio64 still builds and runs, without the book's moves. When the book's format changes,
the app ignores a book made before, and the Explorer says "No book in this build": make the book
again, then build the app again.

## Notes on GitHub

Notes, one for each position, are kept on the device. They can also be saved in a private GitHub
repository of yours, and so be the same on all your devices, with a GitHub token that gives access to
that repository alone. Settings, Notes on GitHub, has the steps. The token is stored encrypted, on
the device only. Aio64 writes only to the repository's branch
`notes`, which it makes when missing; merge it into your main branch when you like.

## Stockfish

Aio64 embeds the official Stockfish 19 binary for Windows, unchanged, with its neural network
inside. Stockfish is free software under the GNU General Public License version 3; its source is
at <https://github.com/official-stockfish/Stockfish/tree/sf_19>. The build downloads the release
file from Stockfish's GitHub releases and checks it against a pinned SHA-256.

## No API keys

Aio64 never accepts or sends an API key: no setting can run up a bill. It talks to no AI service
itself. Ask AI hands your question to an app you already have, where the answer stays.
What it adds to the question is the position, the moves that led to it and the engine's lines, never the
players' names.

## Version

Aio64 is version 3.1.4, after Greek pi, and always will be: there are no releases to count.

## License

Copyright (C) 2026-2027 Calogero Zarba

This program is free software: you can redistribute it and/or modify it
under the terms of the GNU Affero General Public License as published by
the Free Software Foundation, version 3.

This program is distributed in the hope that it will be useful, but
WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY
or FITNESS FOR A PARTICULAR PURPOSE. See the GNU Affero General Public
License for more details: the full text is in `LICENSE`.

As an additional term under section 7(e) of the license, no right is granted to use the name
"Aio64" or its icon (the `aio64-icon*.svg` files in `assets/` and the `ic_launcher*` files in
`androidApp/`) for a modified version. Forks are welcome, under another name and without the icon:
the window title, the installer's icon and the Android app's name and icon included.
Unmodified copies of this repository and of its releases may of course keep both.

Stockfish, embedded as a separate program, is under the GNU General Public License, version 3. The
opening names come from [lichess-org/chess-openings](https://github.com/lichess-org/chess-openings)
(public domain), and the pieces are the cburnett set by Colin M.L. Burnett (GPLv2 or later). The
Wikibook's texts, downloaded by the app and shown shortened, come from
[Chess Opening Theory](https://en.wikibooks.org/wiki/Chess_Opening_Theory) on Wikibooks, under
[CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/).
