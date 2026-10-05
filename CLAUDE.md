<!-- Do not edit it this file. Humans are supposed to edit it. -->

# CLAUDE.md -- Mentes

**Mentes** is a chess database application written in Kotlin Compose Multiplatform.

A companion book lives in `companion/`, published with Quarto.
Its chapter structure is defined in `companion/_quarto.yml`.

## No autonomous writes allowed

The development of this project assumes that access to NotebookEdit, Bash,
PowerShell, and Monitor is fully denied to Claude.  As a consequence, Git
is also fully denied.

## claude/ organization

Each repository has its own `claude/` directory (prose, distinct from the
`.claude/` harness config), holding `TODO.md` plus `active/`, `done/`, and
`archived/`.

- `active/`: work in progress.
- `done/`: completed, verified work, moved from `active/` as-is, no rename.
- `archived/`: superseded/abandoned/stale docs, moved here as-is with
  a "superseded, see X" note if applicable.

Source code must never reference a `claude/` document (bare filename or
path) -- inline the "why" directly in the code instead. Fix existing
violations opportunistically, not as a sweep.

Within `claude/`, docs may reference each other, but only by bare filename,
because filenames survive moves between the three subdirectories; paths do not.

## Design first, implement later

Do not rush off implementing. First discuss the design thoroughly, then write
the implementation plan as a document in `claude/active/`, and only then apply
it.

## Fenced blocks

When you want the developers to run something themselves, such as shell
commands or a commit, put it inside a fenced block so that they can copy it.
Put each command in its own fenced block: three consecutive commands are
three fenced blocks, never one block holding all three. Commit messages
must be one line only.

## Development platform: Windows with Git Bash

Mentes is developed on native Windows, not WSL. The shell is **Git Bash**,
never PowerShell or cmd: every command in a fenced block uses Bash syntax,
and the `./gradlew` commands below work unchanged.

- Android tools (Android Studio, SDK, emulator) are the Windows-native ones.
- Line endings are governed by `.gitattributes` (`gradlew` LF, `*.bat` CRLF).
- Git Bash rewrites arguments that look like Unix paths when calling native
  Windows programs (e.g. `adb shell ls /sdcard`); prefix the command with
  `MSYS_NO_PATHCONV=1` when that bites.
- Code that launches processes cannot rely on Bash: from Java,
  `ProcessBuilder` needs the real executable name, such as `npx.cmd`.

## Build and run through the Gradle wrapper

When giving the developers a command that builds, runs, or tests Mentes,
always use the Gradle wrapper (`./gradlew ...`) from the repository root,
never a system-wide `gradle` or a bare path into `build/`. The wrapper pins
the Gradle version the project is tested with.

- Run the app: `./gradlew :composeApp:run`
- Run the tests: `./gradlew :composeApp:jvmTest`
- Package for the current OS: `./gradlew :composeApp:packageDistributionForCurrentOS`

The JDK is never the one installed on the machine. The Gradle daemon runs on
the JDK pinned in `gradle/gradle-daemon-jvm.properties` (25), the build
compiles with `jvmToolchain(25)`, and the Foojay resolver downloads that JDK
when missing. Never suggest installing a JDK through apt or similar; the
system `java` only needs to be 17+ to start the `./gradlew` launcher.

## No em dashes

Never write em dashes (—) or en dashes (–) to any file in this repository,
Markdown or otherwise. Write a double hyphen (--) instead.
Ordinary hyphens (-) are fine.
