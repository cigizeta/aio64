# Drop Android -- Plan v1

Status: approved by the developer (2026-11-12); edits applied by Claude,
deletions left to the developer.

## Why

Mentes v1 is Windows only (mentes-v1-design.md): its layout, master
database (3-4 GB), user-installed Stockfish and Windows Credential
Manager do not fit a phone. Dormant Android code still costs build time
and upkeep. Restoring it later is cheap: it lives in Git history, the
last commit holding it being the one before this change.

## Changes

Edited by Claude:

- `settings.gradle.kts`: no `:androidApp`.
- `build.gradle.kts`: no Android plugins.
- `shared/build.gradle.kts`: no Android plugin, no `androidLibrary`
  target, no `androidMain` dependencies.
- `gradle/libs.versions.toml`: no AGP, androidx-activity, Android SDK
  versions, OkHttp client, Android plugins.
- `gradle.properties`: no `android.useAndroidX`; heap comment no longer
  about Android.
- `LichessClient.kt`: comment no longer names Android.
- `CLAUDE.md`: no Android tools, commands or emulator script.
- TODO.md and mentes-v1-design.md: Android dropped, not dormant.

Deleted by the developer (`git rm`):

- `androidApp/` (and its untracked `build/` output).
- `shared/src/androidMain/`.
- `bin/emulate.sh`.

Kept: `google()` in the repositories, since Compose Multiplatform
desktop also resolves AndroidX artifacts from it. `expect val
supportsDrag` stays, with its single JVM `actual`, so a second target
can come back without touching common code.

Docs: android-setup-v1.md and emulate-script-v1.md stay in `done/` as
history. MENTES.md is the old Lichess-client brief, out of date beyond
Android: to rewrite or remove separately.

## Check

`./gradlew :shared:jvmTest` and `./gradlew :desktopApp:run` work.
