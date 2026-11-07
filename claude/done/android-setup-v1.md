# Android setup -- v1

Status: implemented (2026-10-29). `:shared:jvmTest`, `:desktopApp:run`
and `:androidApp:assembleDebug` pass; `:androidApp:installDebug` runs the
hello screen on a physical phone. The emulator step was skipped.

Notes from the first run:
- The default Gradle heap was too small for the Android build; raised in
  `gradle.properties` (`org.gradle.jvmargs=-Xmx4g`).
- A phone security feature may block USB debugging until it is switched
  off.
- `INSTALL_FAILED_UPDATE_INCOMPATIBLE` means an older install signed with
  another debug key; `adb uninstall io.github.cigizeta.mentes` first.

Goal: a "Hello Mentes" screen, rendered by one shared `App()` composable,
running on desktop, on an Android emulator, and on a physical Android phone
over USB. No features, no platform seams yet.

Decided: restructure modules first; minSdk 26; emulator first, physical
phone later. Fits lichess-client-design-v1.md (Android and Windows
together).

## 1. Facts verified (2026-10-05)

- With AGP 9+, the Kotlin Multiplatform plugin is incompatible with
  `com.android.application` and `com.android.library` in the same module.
  The app module must be separate and depend on a KMP module that uses
  `com.android.kotlin.multiplatform.library`.
  Source: kotlinlang.org "Updating multiplatform projects with Android apps
  to use AGP 9"; JetBrains blog, January 2026.
- Latest stable AGP: 9.5.0 (rechecked 2026-10-29 on Google's Maven;
  9.4.0 when first written).
- Gradle wrapper: 9.8.0. To check on the first build: AGP 9.5's minimum
  Gradle version (expected to be satisfied).
- Latest stable `androidx.activity:activity-compose`: 1.13.0 (2026-10-29).
- Compose Multiplatform 1.12.1 kept (1.12.2 exists; upgrade separately).
- In the shared module the Android target is configured with
  `kotlin { androidLibrary { ... } }`, with `minSdk` inside it (kotlinlang
  "Recommended project structure", 2026-10-29).
- AGP 9 has built-in Kotlin: the app module does not apply
  `org.jetbrains.kotlin.android`.

## 2. Module layout

```
mentes/
  shared/       KMP library: jvm() + android; all code and UI (App())
  desktopApp/   JVM app: main(), Window, compose.desktop packaging
  androidApp/   com.android.application: MainActivity, manifest, icons
```

`acpSpike/`, if still present, is removed: AI is dropped from Mentes.

`composeApp/` is removed: its `Main.kt` splits into `shared`'s `App()` and
`desktopApp`'s `main()`.

Package: `io.github.cigizeta.mentes` everywhere; Android `applicationId`
and `namespace` the same (`shared` uses `io.github.cigizeta.mentes.shared`
as its namespace, since namespaces must be unique).

## 3. Gradle changes

`gradle/libs.versions.toml`:
- `agp = "9.5.0"`
- plugins `androidApplication` (`com.android.application`) and
  `androidKmpLibrary` (`com.android.kotlin.multiplatform.library`)
- library `androidx-activity-compose` (latest stable, checked at
  implementation time)

Root `build.gradle.kts`: add both Android plugins with `apply false`.

`settings.gradle.kts`: include `:shared`, `:desktopApp`, `:androidApp`;
drop `:composeApp`. `google()` is already in both repository blocks.

`shared/build.gradle.kts`:
- plugins: kotlinMultiplatform, androidKmpLibrary, composeMultiplatform,
  composeCompiler
- `jvmToolchain(25)` kept
- `jvm()`
- `kotlin { androidLibrary { namespace; compileSdk; minSdk = 26 } }` with
  `compilerOptions.jvmTarget = JVM_17`: D8 and Android runtimes do not
  accept Java 25 class files
- `commonMain`: compose runtime, foundation, material3
- `jvmTest`: `kotlin("test")` (the existing test setup moves here)

`desktopApp/build.gradle.kts`: kotlinMultiplatform (`jvm()` only) or
kotlinJvm -- pick the one the current JetBrains template uses; depends on
`:shared` and `compose.desktop.currentOs`; holds the existing
`compose.desktop { application { ... } }` block unchanged, with
`mainClass` updated.

`androidApp/build.gradle.kts`:
- plugins: androidApplication, composeCompiler
- `android { namespace; applicationId; compileSdk; minSdk = 26;
  targetSdk }`, Java/Kotlin target 17
- depends on `:shared` and `androidx-activity-compose`

compileSdk/targetSdk: 37 (decided 2026-10-10: Android 17.0, API 37.0, is
the platform the Android Studio wizard installed, and AGP 9.4's maximum).

## 4. Source files

- `shared/src/commonMain/.../App.kt`: `@Composable fun App()` -- the
  current MaterialTheme/Surface/Text("Mentes") tree.
- `desktopApp/src/jvmMain/.../Main.kt` (or `src/main/kotlin` if kotlinJvm):
  `application { Window(...) { App() } }`.
- `androidApp/src/main/AndroidManifest.xml`: one launcher activity, label
  "Mentes", default icon for now.
- `androidApp/src/main/kotlin/.../MainActivity.kt`:
  `ComponentActivity` + `setContent { App() }`.

## 5. Developer setup (manual, Windows)

1. Install Android Studio for Windows. In the SDK Manager: the
   compileSdk platform, Platform-Tools, Build-Tools, Emulator, and one
   x86_64 Google APIs system image.
2. Open the repo once in Android Studio, or create `local.properties`
   with `sdk.dir=C:\\Users\\<user>\\AppData\\Local\\Android\\Sdk`.
   Already gitignored.
3. Add `<sdk>/platform-tools` to PATH so `adb` works in Git Bash.
4. Device Manager: create an AVD (Pixel-sized phone, same API as
   targetSdk).
5. Galaxy A16 over USB (the PC the phone is connected to only):
   - Install Samsung's "Android USB Driver for Windows" (not Google's).
   - Phone: turn off Auto Blocker (Settings > Security and privacy), which
     otherwise blocks USB debugging. Keep its 30-minute automatic turn-on
     active (developer, 2026-10-10): phone sessions are short, and the
     phone leaves home. When it turns back on, USB debugging goes off;
     re-enable both at the start of each session.
   - Phone: Settings > About phone > Software information > tap Build
     number 7 times; then Developer options > USB debugging on.
   - Plug in, accept the RSA fingerprint prompt ("Always allow"), check
     `adb devices`.

Gradle keeps using the pinned JDK 25, not Android Studio's bundled JDK.
In Android Studio, set Gradle JDK to the daemon JVM criteria.

## 6. Verification

- `./gradlew :shared:jvmTest` passes.
- `./gradlew :desktopApp:run` shows the window as before.
- `./gradlew :androidApp:assembleDebug` builds an APK.
- With the emulator running: `./gradlew :androidApp:installDebug`, then
  launch "Mentes" from the app drawer.
- Later, the same `installDebug` with the physical phone connected.

## 7. Follow-ups after implementation

- Update CLAUDE.md "Build and run" commands (`:desktopApp:run`,
  `:shared:jvmTest`, `:desktopApp:packageDistributionForCurrentOS`, plus
  `:androidApp:installDebug`).
- Update TODO.md.

## Out of scope

Platform seams (storage, app data, process launching), window size class
layouts, Stockfish bundling, release signing, app icon.
