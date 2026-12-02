# Android restore -- v1

Status: approved (2026-12-02), implemented, waiting for the developer's
build and run.

Goal: Aio64 starts on the Android emulator, from Gradle, without Android
Studio, showing the current UI (the desktop layout) on an empty analysis
board. No engine, no games, no Lichess, no persistence yet. This is the
base for the portrait layout (portrait-layout-v1.md, to write), which can
only be seen on Android: the desktop never uses it.

Built from scratch: this repository's history holds no Android module.
The model is alfiere's Android module (same author, same structure, working
today); android-setup-v1.md and emulate-script-v1.md give the reasons
behind it.

## 1. What the inventory found

- **commonMain is clean:** no `java.*`, `System`, `Thread` or `format` in
  it. All JVM code is in `jvmMain`.
- **Every service in `AnalysisState` is optional:** `games`,
  `correspondence`, `profiles`, `explainer`, `openings` are nullable,
  `book` defaults to `NoBook`. A bare `AnalysisState(freshTrees())` is a
  valid app.
- **All wiring is in `desktopApp`'s `main()`:** stores, engine, Lichess,
  window. Android gets its own, much smaller, wiring in `MainActivity`.
- **jvmMain is desktop-only and stays so:** Stockfish for Windows
  (`EngineProcess`), Credential Manager (JNA), sqlite-jdbc, the Ktor Java
  engine, `DataDir`. None of it compiles into Android; each comes back
  later, one at a time, with an Android counterpart.
- **The `expect`s to implement for Android** (`Platform.kt`), 12 in all:

| expect | Android actual |
|---|---|
| `supportsDrag` | `false`: Platform.kt already says "the phone is tap only" |
| `cpuCores` | `Runtime.availableProcessors()` |
| `defaultEngineOptions()` | the desktop defaults for now (no engine yet) |
| `todayUtcMillis`, `localDate`, `localDayOf`, `localDayStart` | the same `java.time` code as on the JVM (available from API 26) |
| `pickerLocale()` | `Locale.UK`, as on the desktop |
| `appVersion` | the app's `versionName`, read once at startup |
| `copyToClipboard` | Android's `ClipboardManager`, via the application context |
| `VerticalScrollbarFor` (two) | nothing: Android shows no scrollbars |

  The application context and the version come from a small `androidMain`
  holder that `MainActivity` fills at startup.

## 2. Modules and Gradle

```
aio64/
  shared/       KMP: jvm() + android; all UI and logic (unchanged layout)
  desktopApp/   unchanged
  androidApp/   new: com.android.application, MainActivity, manifest
```

`gradle/libs.versions.toml` (versions as alfiere, checked again at
implementation time):
- `agp = "9.5.0"`, `androidx-activity = "1.13.0"`,
  `android-compileSdk = "37"`, `android-targetSdk = "37"`,
  `android-minSdk = "31"` (as alfiere; Android 12, 2021).
- library `androidx-activity-compose`; plugins `androidApplication`,
  `androidKmpLibrary`.
- Kotlin and Compose Multiplatform stay as they are; upgrades separately.

Root `build.gradle.kts`: both Android plugins `apply false`; the
`emulator` and `androidRun` tasks (section 4).

`settings.gradle.kts`: `include(":androidApp")`.

`gradle.properties`: `android.useAndroidX=true`.

`shared/build.gradle.kts`: plugin `androidKmpLibrary`;
`kotlin { android { namespace = "io.github.cigizeta.aio64.shared";
compileSdk; minSdk; compilerOptions.jvmTarget = JVM_17 } }` (Android's
dexer does not accept Java 25 class files). No `androidMain` dependencies
yet. The `CopyBook` resources stay JVM-only.

`androidApp/build.gradle.kts`, as alfiere's: `namespace` and
`applicationId` `io.github.cigizeta.aio64`; `versionName` the project
version, `versionCode` from the CalVer (YY * 10000 + MM * 100 + N); Java
and Kotlin target 17; depends on `:shared` and `activity-compose`. The
optional personal signing key (local.properties) is left for later: one
machine only for now.

## 3. Android sources

- `androidApp/src/main/AndroidManifest.xml`: one launcher activity, label
  "Aio64", `Theme.DeviceDefault.NoActionBar`, no permissions yet (no
  network until Lichess comes back). Default system icon for now: the
  prepared adaptive icon layers come with their own step.
- `MainActivity`: fills the platform holder, then
  `setContent { App(state, settings = { }) }`.
  - **State survives rotation:** the `AnalysisState` lives in a
    process-wide holder, not in the activity, so a tablet rotation
    (which recreates the activity) keeps the board.
  - **Phones locked to portrait:** when the smallest screen width is under
    600dp, `requestedOrientation = PORTRAIT`; tablets rotate freely.
  - The engine is attached as absent with a message ("No engine on
    Android yet."), so the engine area says so instead of "Analyzing...".
  - Settings: an empty screen for now (nothing on Android to set).
  - **Edge to edge** (added after the first run): targeting Android 15+,
    the app is drawn under the system bars, so `App` pads its content by
    the safe drawing insets (zero on the desktop), with the surface color
    behind the bars.

## 4. Emulator from Gradle

Root tasks, ported from emulate-script-v1.md's behavior:

- `./gradlew emulator`:
  1. SDK from `sdk.dir` in `local.properties`, else `ANDROID_HOME` (the
     same order as the Android Gradle plugin; the development machine has
     `ANDROID_HOME` set and no `sdk.dir`); tools by full path.
  2. AVD: `aio64.avd` in `local.properties` if set; else the only one from
     `emulator -list-avds`; zero or several: list them, say which line to
     add, fail.
  3. Already running (`adb devices` shows an `emulator-*` device): say so,
     succeed.
  4. Start it detached on port 5554, log to `build/emulator.log`.
  5. Wait for `sys.boot_completed` = 1 (every 2 s, 180 s at most); on
     timeout or early exit, print the log's tail and fail.
- `./gradlew androidRun`: `emulator`, then `:androidApp:installDebug`, then
  launches the app with `adb shell am start`. A connected phone instead of
  the emulator is a later concern.

To verify: the emulator outlives the Gradle build and the Git Bash window
(the old script's open question).

## 5. Docs

- CLAUDE.md, "Build and run": `./gradlew emulator` and
  `./gradlew androidRun`.
- TODO.md: Android restored to the hello stage; next, the portrait layout.

## 6. Verification

- `./gradlew :shared:jvmTest` passes; `./gradlew :desktopApp:run` as
  before.
- `./gradlew :androidApp:assembleDebug` builds.
- `./gradlew androidRun`: emulator boots, Aio64 opens with the board; moves
  can be played by tap; Copy PGN reaches the clipboard.
- Run `./gradlew androidRun` again with the emulator up: no second
  emulator, the app reinstalls and opens.

## Devices

- **Physical phone** (ARM): the reference for everything, the engine
  included. Installed over USB, as in android-setup-v1.md section 5.
- **Phone emulator** (the existing x86_64 AVD): quick UI loops.
- **Tablet emulator** (Medium Tablet, x86_64, Android 36): the only tablet
  available; checks rotation and the landscape rule. With two AVDs,
  `aio64.avd` in `local.properties` picks the default, and
  `./gradlew emulator -Pavd=<name>` overrides it.
- Both emulators use Google Play images (no Google APIs image is offered
  for these versions): `adb` needs a one-time "Allow USB debugging" with
  "Always allow" on each, like a phone. Started from the command line with
  `-no-window`, the prompt cannot be answered, so the `emulator` task
  always opens the window.
- `androidRun` installs on the connected physical phone when there is
  one, else starts the emulator.

## Out of scope

Portrait layout, games database, Lichess and network, persistence
(session, settings), app icon, signing key.

**Stockfish on Android** gets its own plan, right after this one: the
official ARM binary (to verify on the release page) packaged as
`libstockfish.so` so Android allows running it, the shared `EngineProcess`,
phone defaults (threads, hash, stopping in the background). Tested on the
physical phone.

**Emulators get a fake engine** (decided 2026-12-02, after testing sf_19
on the x86_64 phone emulator): the official `android-arm64-universal`
binary segfaults at startup under the emulator's ARM translation (even
on `quit` alone), and the official `linux-x86-64-universal` binary cannot
start (dynamically linked against glibc, which Android lacks). No x86_64
Stockfish is built with the NDK just for emulators. Instead, a debug-only
`Analyzer` produces plausible lines and scores (mates, negative scores,
paused), so the tablet layout can be checked; the real engine is tested on
the phone. The official binaries are about 100 MB each, so the APK will be
at least that large.
