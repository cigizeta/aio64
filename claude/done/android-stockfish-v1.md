# Stockfish on Android -- v1

Status: approved (2026-12-02) with the developer's decisions: lighter
phone defaults as proposed, no search in the background, **no fake
engine** (section 5 dropped: the emulators say "No engine on this
device."). Implemented, waiting for the developer's build and the
checksum to pin.

Goal: the engine runs on the physical phone (the official ARM binary). Decided earlier (android-restore-v1.md):
the official binaries cannot run on the x86_64 emulators (the ARM one
segfaults under translation, the Linux x86-64 one needs glibc), and no
x86_64 Stockfish is built with the NDK just for them.

## 1. The binary

- **Pinned like the Windows one:** sf_19's
  `stockfish-android-arm64-universal.tar.gz` (verified on the release page,
  2026-12-02), its SHA-256 pinned in the build. A new root task,
  `fetchStockfishAndroid`, downloads it, checks the checksum (empty: fails
  and prints the actual one to pin, as `fetchStockfish` does), and extracts
  the one file `stockfish/stockfish-android-arm64-universal` (the archive
  also holds the sources and `Copying.txt`). Extraction through Gradle's
  injected `ArchiveOperations`, so the configuration cache keeps working.
- **Packaged as a native library:** since Android 10 an app cannot run an
  executable from its own writable storage, but it can from its native
  library folder. So the file goes into the APK as
  `lib/arm64-v8a/libstockfish.so` (a generated `jniLibs` folder fed by the
  task), with legacy packaging on, so Android extracts it to
  `applicationInfo.nativeLibraryDir` at install. The exact AGP 9 DSL for
  the generated folder is checked at implementation time.
- **Size:** about 100 MB (the network is embedded): the APK grows by that.
  Accepted for a sideloaded app.
- **License:** the unmodified official binary, GPLv3, as on Windows. The
  APK also carries the archive's `Copying.txt` as an asset, and About
  already names Stockfish and its source; checked at implementation.

- **Known limit: 16 KB pages.** Android's debug check warns that the
  official binary's LOAD segments are aligned for 4 KB pages, not 16 KB
  (seen on the phone, 2026-12-02). Fine on 4 KB-page devices (nearly all
  today); on a 16 KB-page device it would not start. The fix, when it
  matters: a Stockfish built with 16 KB alignment (a later official
  release, or our own build). The same check flags
  `libandroidx.graphics.path.so` (from Compose, not ours).

## 2. Running it

- **`EngineProcess` moves to a source set shared by the JVM and Android**
  (`jvmAndAndroidMain`, between `commonMain` and both targets): it is
  plain JVM code (`ProcessBuilder`, threads), unchanged. The desktop keeps
  using it as now.
- **The launcher on Android:** `File(nativeLibraryDir, "libstockfish.so")`.
- **Wiring in `MainActivity`,** as `desktopApp`'s `main()` does: one
  background thread starts the engine, `state.attachEngine(...)`, errors
  shown as the engine status.

## 3. Phone defaults

`EngineOptions.phoneDefaults(cores)`, Android's `defaultEngineOptions()`:
- 3 lines, as the desktop.
- **Depth 24** (the desktop's 30 takes long on a phone and heats it).
- **2 threads at most,** half the cores if fewer.
- **64 MB hash.**
No Settings screen on Android yet, so these are fixed for now.

## 4. Battery: background

When the app leaves the screen (`onStop`), the engine stops searching;
when it comes back (`onStart`), it resumes on the board's position. The
engine process stays alive (restarting it costs the handshake); only the
search stops. Not the user's pause: a paused engine stays paused.

## 5. The fake engine: dropped (developer)

Kept below as written, for the record only.

- **When:** the device's first ABI is x86 or x86_64 (an emulator), in a
  debug build. A release build there shows "No engine on this device."
- **What:** a `FakeAnalyzer` (the `Analyzer` interface, in `androidApp`'s
  `debug` source set, so release builds do not contain it). For each
  position it reports lines at growing depth, one depth every 300 ms up to
  the depth limit: legal moves of the position as the lines, scores made
  up from the position (so the same position always gets the same
  numbers), sometimes a mate, sometimes negative. Enough to see the bar
  move, the badges change color and the Engine tab fill.
- **Said so:** its name is "Fake engine (emulator)", and the Engine tab
  shows it, so it is never mistaken for Stockfish.

## 6. Verification

- `./gradlew :shared:jvmTest`: the engine tests still pass on the desktop.
- `./gradlew :desktopApp:run`: Stockfish as before.
- Phone: `./gradlew androidRun`: the bar moves, the Engine tab fills,
  depth grows to 24; leaving the app and coming back stops and resumes.
- Phone emulator and tablet emulator: the fake engine, named as such.

## Decisions for the developer

1. Phone defaults: depth 24, 2 threads, 64 MB. Or the desktop's
   infinite/30?
2. Stop searching in the background: agreed?
3. Fake engine only in debug builds: agreed?
