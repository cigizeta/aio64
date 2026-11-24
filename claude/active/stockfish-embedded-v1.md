# Stockfish embedded -- Design

Status: Windows part done (2026-11-24), see
stockfish-embedded-plan-v1.md. The phone part below is for the Android
milestone. Item 1 of the design
order (then 2: removing v1 code, 3: game review). Requirements: R4 and
its 2026-11-24 revisions in mentes-desiderata.md. Windows only for now
(R18), but the phone is designed here too, so that nothing surprises
the Android milestone; shared code is written as if Android followed.

The discussion went through several models (an embedded "lite"
network, a network downloaded on demand, building from source) before
the facts in "Verified" settled it. Only the outcome is kept here.

## Decided

- **One engine:** official Stockfish only. No custom engines, on
  Windows either; the found-engines list in Settings goes. No third
  parties (no Lichess builds or patches).
- **Distribution (developer, 2026-11-24):** eventually the Play Store
  and the Microsoft Store (R16); the first releases on this
  repository's GitHub Releases (revised the same day). Both host the
  package for free, so the network can be embedded: nothing is
  downloaded by the app, and nobody's bandwidth quota is used.
- **The official release binaries, as they are (developer,
  2026-11-24):** no build from source, in development or release. A
  Gradle task downloads the pinned Stockfish release file, checks it
  against a SHA-256 checksum written in the build, unpacks it, and
  places the executable. The same task runs locally and in GitHub
  Actions, so development runs exactly what ships. Release files are
  ordinary GitHub release assets (not Git LFS), so these downloads cost
  Stockfish nothing.
  - Windows: `stockfish-windows-x86-64-universal.zip`.
  - Android: `stockfish-android-arm64-universal.tar.gz`.
- **The network is inside the binary** (official universal builds embed
  it): the engine works right after install, offline too. No download
  code, no Settings download button, no "engine off" state.
- **Pinned version:** Stockfish 19, tag `sf_19`, commit
  `edb0d9db6731067ec50ce619ff372b463bc4dd5d`, network
  `nn-1a298aa575a0.nnue` (embedded). Changing the version needs a new
  Aio64 release.
- **License:** Stockfish is GPLv3. Aio64 offers the matching source by
  pointing to the pinned tag on Stockfish's GitHub, in About and in the
  README (compatible with AGPL-3.0-only, R11).
- **Release builds** run on the developer's machine, as in Fattorini
  (revised 2026-11-24, master-book-v1.md; GitHub Actions is not used).
  Pinning keeps them reproducible: the Stockfish release file is
  checked against its SHA-256.

## Engine options (developer, 2026-11-24)

Settings > Engine holds four options, with per-platform defaults
(lower on the phone for heat and battery):

| Option | Meaning | Windows default | Phone default |
|---|---|---|---|
| Lines (MultiPV) | how many best moves are shown | 3 | 3 |
| Depth | when analysis stops: 20 to 40, or infinite | 30 | 22 |
| Threads | CPU cores the engine uses | half the cores | 2 |
| Hash | engine memory | 256 MB | 64 MB |

No other Stockfish options (Skill Level, Move Overhead, ...): they do
not matter for analysis.

## The phone (designed now, built last)

- **Running a binary (decided: a separate process).** Since Android 10
  an app cannot run an executable it wrote itself. The official ARM64
  executable is renamed `libstockfish.so`, placed in
  `jniLibs/arm64-v8a/`, and packaged uncompressed (legacy packaging),
  so the installer (Play Store or `adb`) unpacks it into the app's
  native library folder and marks it executable. Aio64 starts it from
  there as a process and talks UCI over its input and output, as on
  Windows. Not chosen: Stockfish as a library inside the app's process
  (global state, no clean restart, a crash takes the app down).
- **CPU.** 64-bit ARM only (`arm64-v8a`; the Play Store requires
  64-bit, and there is no emulator to serve). The universal binary
  detects CPU features itself.
- **16 KB pages.** The Play Store requires native libraries aligned for
  16 KB memory pages. Only the Play Store checks it, so a debug
  install cannot reveal the problem; see "To verify".
- **Package size.** About 80 MB compressed with the network; within the
  Play Store's 200 MB limit for the base download.
- **Backup (R12).** Android's automatic backup has a 25 MB quota per
  app. The account databases may exceed it (to be decided with R12);
  the engine is part of the app, not of its data, so it is not backed
  up.
- **Long work.** Android stops background apps. A long review (R8)
  either runs only while the app is in front, or in a foreground
  service with a visible notification. To be decided with R8.
- **Resources.** Threads and hash default lower on the phone (see
  "Engine options").
- **Shared code.** The UCI protocol (Uci.kt) is already in
  `commonMain`. Starting and stopping the engine sits behind a small
  platform interface (input and output streams of text lines); Windows
  and Android each implement it.
- **Debug on the phone:** `./gradlew :androidApp:installDebug` (or
  `adb install`) over the cable; Android's package installer unpacks
  `libstockfish.so` as a Play Store install does.

## Verified (2026-11-24)

From the sf_19 sources and release (GitHub API), Stockfish's networks
repository and documentation, GitHub's documentation, and third-party
pages:

- **Stockfish 19 has one network**, `nn-1a298aa575a0.nnue`, 98,511,183
  bytes; the secondary (small) network of 16.1 was retired.
- **No official lite.** Every "lite" or small-network build found is
  third-party (Stockfish.js lite, Lichess's patched builds).
- **Release assets (sf_19):** universal builds, about 80 MB each,
  network embedded, no separate `.nnue` asset; among them
  `stockfish-windows-x86-64-universal.zip` and
  `stockfish-android-arm64-universal.tar.gz`. URL pattern:
  `https://github.com/official-stockfish/Stockfish/releases/download/sf_19/<name>`.
- **Git LFS is billed to the repository owner:** the networks
  repository stores networks with LFS, so downloading them from there
  would spend the Stockfish organisation's bandwidth quota. Not used.

## To verify

- Whether the official Android ARM64 binary is aligned for 16 KB pages
  (checkable on the downloaded file, without a phone). If not, that
  one binary is built with the NDK at the Android milestone.
- The SHA-256 checksums of the two release files, to pin in the build
  (taken when the download task is written).
