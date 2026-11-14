# Emulate script -- v1

Status: done, verified on the development PC (2026-10-10).

Goal: `bin/emulate.sh` starts the Android emulator without Android Studio
(which costs RAM on the development PC, 16 GB; the tight memory seen there was mostly
the rotor engine running alongside) and returns only once Android
has finished booting, so it can be chained with Gradle:

```
bin/emulate.sh && ./gradlew :androidApp:installDebug
```

## Behavior

1. SDK location: `ANDROID_HOME`, else `ANDROID_SDK_ROOT`, else the Windows
   default `~/AppData/Local/Android/Sdk`. Tools are called by full path
   (`emulator/emulator`, `platform-tools/adb`), not through PATH.
2. AVD choice: an argument names the AVD; with none, use the only AVD from
   `emulator -list-avds`; if there are zero or several, print the list and
   exit 1. No AVD name is hard-coded (it is per machine). Checked first,
   so a wrong name fails even while an emulator runs.
3. Already running: if `adb devices` lists an `emulator-*` in state
   `device`, say so and exit 0 (idempotent).
4. Launch in the background with `-port 5554`, so the serial is known
   (`emulator-5554`); log to `build/emulator.log` under the repo root
   (`build/` is gitignored). Further arguments (after the AVD name) pass
   through, e.g. `-no-snapshot-load`.
5. Wait: poll `adb -s emulator-5554 shell getprop sys.boot_completed`
   every 2 s until `1`, with a 180 s timeout (no `wait-for-device`: it
   has no timeout of its own).
   If the emulator process dies first, or on timeout, print the tail of the
   log and exit 1.
6. Exit 0 with "emulator-5554 ready". Stopping the emulator: close its
   window, or `adb -s emulator-5554 emu kill`.

Foreground mode with a live log is dropped: the script must return to be
chainable. `tail -f build/emulator.log` gives the log when wanted.

## Files

- `bin/emulate.sh` (new; `*.sh` is already LF in `.gitattributes`).
- CLAUDE.md: one line under "Build and run" for `bin/emulate.sh`.

## Verification (developer, Git Bash)

- `bin/emulate.sh` with no emulator running: window appears, script
  prints "ready" and returns; `adb devices` shows `emulator-5554 device`.
- Run it again: reports already running, exits 0.
- Close the Git Bash window that launched it: the emulator must survive.
  If it does not, launch through `cmd //c start` instead of `&`.
- `bin/emulate.sh NoSuchAvd`: lists AVDs, exits 1.
