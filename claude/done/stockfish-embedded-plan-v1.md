# Stockfish embedded -- Implementation plan (Windows)

Status: done (2026-11-24). Steps 0 to 7 implemented by Claude
(checksum pinned from the developer's first run); step 8 checked by
the developer: tests pass (the Stockfish test reaches depth 20), the
app analyses with no engine configured, the installer builds.
Settings > Engine was simplified after review (no grey defaults, no
source link; the GPL source offer goes into the future About dialog).

Additions made while implementing: known results are dropped when the
engine restarts (they had the old options, e.g. fewer lines); a search
that reached the depth limit is not run again until the board moves;
engine options are applied after a short pause, so several clicks
restart the engine once. Implements stockfish-embedded-v1.md (the
design); read it first. Windows only; the phone part of the design is
for the Android milestone (R18). Shared code is written as if Android
followed.

## Starting point

- `EngineProcess` (shared, jvmMain): starts a UCI engine from a path,
  handshake, then `go infinite` with hard-coded Threads (half the
  cores), Hash (64 MB) and MultiPV (3). Plain JVM code: Android runs it
  too, so it stays.
- `EngineFinder` (desktopApp): scans PATH, winget folders, Program
  Files and Downloads for known engines. Goes.
- `SettingsScreen` (desktopApp), Engine tab: the found-engines list and
  "Other..." (file picker). Replaced.
- `Settings.enginePath`: the chosen executable. Goes. `settings.json`
  is read with unknown keys ignored, so old files need no migration.
- `Main.kt`: starts the saved engine at launch, if any.
- The engine panel (AnalysisScreen) is drawn for three lines.
- Explain waits for depth 20 (`Explain.MIN_DEPTH`).

## Steps

### 0. Pin the release file (developer)

- The download task (step 1) checks a SHA-256 written in the build. To
  get it, the task's first run without a checksum fails and prints the
  file's actual SHA-256; Claude pins it. Trust on first use, over
  GitHub's HTTPS, from Stockfish's own release.

### 1. Gradle: fetch the engine

In `desktopApp/build.gradle.kts`, a task `fetchStockfish`:

- Pinned: tag `sf_19`, file `stockfish-windows-x86-64-universal.zip`,
  URL `https://github.com/official-stockfish/Stockfish/releases/download/sf_19/<file>`,
  and its SHA-256.
- Downloads into `build/stockfish/` (only when missing or the checksum
  differs), verifies the SHA-256 (fails with expected and actual
  values otherwise), extracts the `.exe` from the archive, and writes it
  as `build/generated/appResources/windows/stockfish.exe`.
- Plain Java (`java.net.URI`, `java.util.zip`, `MessageDigest`) in the
  task: no new Gradle plugin. Configuration-cache safe (plain strings,
  as `generateIcons`).
- `compose.desktop.application.nativeDistributions.appResourcesRootDir`
  points at `build/generated/appResources`, so jpackage puts
  `stockfish.exe` in the installed app, and `run` sees the same folder
  through the system property `compose.application.resources.dir`.
- `run`, `createDistributable` and the `package*` tasks depend on it;
  `:shared:jvmTest` too, for step 7's engine test.

### 2. Shared: where the engine comes from

- commonMain: `interface EngineLauncher { fun start(options: EngineOptions,
  onLines: ...): Analyzer }`, the platform interface of the design.
- desktop: `BundledEngine : EngineLauncher` resolves
  `<compose.application.resources.dir>/stockfish.exe` and calls
  `EngineProcess.start`. A missing file gives a plain message
  ("Stockfish is missing from this installation; reinstall Aio64.").
- `EngineProcess.start` takes `EngineOptions` instead of hard-coded
  values, and `go` uses `depth N` or `infinite` (step 3). The checks
  for zip archives and non-UCI programs go (the engine is ours).
- Android later adds its own `EngineLauncher` (the `libstockfish.so`
  path); moving `EngineProcess` into a source set shared by desktop and
  Android is part of that milestone.

### 3. Settings: engine options

- commonMain: `@Serializable data class EngineOptions(lines: Int,
  depth: Int?, threads: Int, hashMb: Int)`; `depth = null` means
  infinite.
- `Settings.enginePath` is replaced by `engine: EngineOptions?`; null
  means "the platform defaults".
- Defaults per platform (`expect`/`actual`, as `supportsDrag`):
  Windows lines 3, depth 30, threads half the cores (at least 1), hash
  256 MB. The phone's (3, 22, 2, 64) are written down for the Android
  milestone.
- Ranges: lines 1 to 5; depth 20 to 40 or infinite (see "Decisions");
  threads 1 to the number of cores; hash 16, 32, 64, 128, 256, 512 or
  1024 MB.

### 4. Settings screen: the Engine tab

- Replace the found-engines list and "Other..." with the four options
  (lines, depth with an "infinite" choice, threads, hash), each with
  its default shown, plus "Restore defaults".
- Changes apply at once, without Save, as the rest of Settings: the
  engine restarts with the new options (a restart takes well under a
  second, simpler than changing Threads and Hash on a running engine).
- Below the options: "Stockfish 19, embedded. Source: <link to the
  sf_19 tag>" (the GPL source offer, see step 6).
- Delete `EngineFinder.kt`, the file picker (`chooseExe`) and the
  `startEngine` / `onEngineChosen` plumbing.

### 5. App wiring and the engine panel

- `Main.kt`: at launch the bundled engine always starts in the
  background (no saved path any more); options changes restart it.
- `AnalysisState`: the "no engine" status now only covers a failed
  start (the message from step 2).
- The engine panel shows as many lines as `lines` (1 to 5), not a fixed
  three.

### 6. License and docs

- README: a "Stockfish" section: Aio64 embeds the official Stockfish 19
  Windows binary, GPLv3, source at the `sf_19` tag (link).
- Settings > Engine says only "Stockfish 19, embedded." (developer,
  2026-11-24: no source link there, no grey defaults, no explanatory
  line). The source offer that GPLv3 asks for must ship with the app,
  so it goes into the About dialog, still to be made (before
  publication, with the checklist in TODO.md, "Later").
- `mentes-v1-design.md` "Engine" and the TODO entries about winget and
  the found-engines list are updated or marked superseded.

### 7. Tests

- `EngineOptions`: defaults, ranges, serialization (an old
  `settings.json` with `enginePath` loads with default options).
- UCI: the `go` command for a depth and for infinite.
- An engine test in `:shared:jvmTest` (Windows): starts the fetched
  `stockfish.exe`, completes the handshake, and gets `bestmove` from
  `go depth 10` on the start position. It finds the file through a
  system property set by the Gradle test task.

### 8. Verification (developer)

- `./gradlew :shared:jvmTest` passes.
- `./gradlew :desktopApp:run`: the engine panel shows lines at once,
  with no engine configured; Settings > Engine shows the four options;
  changing lines and depth takes effect; depth "infinite" keeps going.
- `./gradlew :desktopApp:packageDistributionForCurrentOS`: the
  installed app analyses with no Stockfish on the PC (e.g. with the
  winget Stockfish uninstalled or renamed for the test).

## Decisions to confirm

1. **Depth versus Explain: confirmed (developer, 2026-11-24).** Depth
   is at least 20 (or infinite), Explain's minimum, so Explain always
   fires; Explain's rule is unchanged.
2. **Restart on change: confirmed (developer, 2026-11-24)** (step 4):
   the engine restarts with the new options; the current analysis
   starts again.
3. **The ranges: confirmed (developer, 2026-11-24)** (step 3). The
   stop rule is depth, as Chessable does (its analysis board lets the
   user set Stockfish's depth and lines), plus "infinite". Not chosen:
   a time limit, as Lichess does (search time in seconds or infinite,
   no depth setting). Depth 20 to 40: 40 is already generous, and
   anything deeper is what "infinite" is for.

## Out of scope

- Android (its `EngineLauncher`, packaging, 16 KB check): Android
  milestone.
- The Microsoft Store package (MSIX): a separate plan, before
  publication.
- Removing the master database (item 2) and the review (item 3).
