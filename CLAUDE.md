# CLAUDE.md -- Aio64

**Aio64** is a chess database application written in Kotlin Compose Multiplatform.

## Never leak secrets or sensitive information

Assume everything committed may become public, forever, history included. **Never write**, to any
file, commit message, issue, pull request, published page or external service:

- **Secrets:** passwords, tokens, API keys, Lichess, OpenAI, Anthropic or other credentials of any
  kind, even expired or fake-looking ones.
- **Identifying details beyond what the project already names:** IP addresses, MAC addresses,
  e-mail addresses, share names, serial numbers, paths that reveal more than needed, and
  **machine names** and anything describing the developer's machines, how many there are, their
  hardware or age: a machine is named by its role alone, never by its hostname, in files and in
  conversation alike. Write as generally as the point allows.
- **Personal or household information:** schedules, habits, travel, when the home is empty or a
  machine is off, where the developer works or lives.

Real values live only in gitignored local files, with committed examples holding placeholders.
Before writing a file the developer may commit, check it for any of the above; when in doubt,
leave it out and ask. A leak already committed cannot be fixed by a later commit: say so at once,
so the developer can rewrite history and rotate the secret.

**The same holds in conversation:** neither Claude nor the developer mentions any of the above in
a chat. Claude never brings it up, not even to quote what it found; it names the file and line
instead. When the developer's message or pasted output carries some (a prompt with the user name,
a path, a schedule), Claude says so in one line, without repeating it, so the developer can be
more careful next time.

## No autonomous writes allowed

The development of this project assumes that access to NotebookEdit, Bash,
PowerShell, and Monitor is fully denied to Claude. As a consequence, Git is
also fully denied.

## claude/ organization

Each repository has its own `claude/` directory (prose, distinct from the
`.claude/` harness config), holding `TODO.md` plus `active/`, `done/`, and
`archived/`.

- `TODO.md`: the project's status and next step; start there when asked
  where the project stands.
- `active/`: work in progress.
- `done/`: completed, verified work, moved from `active/` as-is, no rename.
- `archived/`: superseded/abandoned/stale docs, moved here as-is with
  a "superseded, see X" note if applicable.

Source code must never reference a `claude/` document (bare filename or
path) -- inline the "why" directly in the code instead. Fix existing
violations opportunistically, not as a sweep.

Within `claude/`, docs may reference each other, but only by bare filename,
because filenames survive moves between the three subdirectories; paths do not.

## Terminology: monitored and watched accounts

Use these words in conversation, in documents, in code and in the app. An
**account** is any player's, a person's or a bot's, on Lichess or Chess.com;
the adjective says what Aio64 does with it:

- **Monitored account:** on Settings' Monitored accounts list. Its finished
  games are synced into the database and can be reviewed. Lichess or
  Chess.com.
- **Watched account:** on Settings' Watched accounts list, so that its games
  can be watched live on **TV**: analyzed too when both players are bots,
  without any help while one of them is human. Lichess only. Being watched
  stores nothing in the database.

The two lists are independent: an account can be on either, or on both. Never
say "follow" or "followed" for either. In older text, "account" alone or
"followed account" means a monitored account, and "watched bot" a watched
account; fix it opportunistically, not as a sweep.

## Design first, implement later

Do not rush off implementing. First discuss the design thoroughly, then write
the implementation plan as a document in `claude/active/`, and only then apply
it.

## Fenced blocks

When you want the developer to run something themselves, such as shell
commands or a commit, put it inside a fenced block so that they can copy it.
Put each command in its own fenced block: three consecutive commands are
three fenced blocks, never one block holding all three. Commit messages
must be one line only.

## Development platform: Windows with Git Bash

Aio64 is developed on native Windows, not WSL. The shell is **Git Bash**,
never PowerShell or cmd: every command in a fenced block uses Bash syntax,
and the `./gradlew` commands below work unchanged.

- Machines are named by role only, never by hostname or description. Which
  machines exist lives only in gitignored local files.
- Line endings are governed by `.gitattributes` (`gradlew` LF, `*.bat` CRLF).
- Git Bash rewrites arguments that look like Unix paths when calling native
  Windows programs (e.g. a `/flag` argument); prefix the command with
  `MSYS_NO_PATHCONV=1` when that bites. A leading space inside the quoted
  argument (`" /flag ..."`) also works, since only an argument starting
  with `/` is rewritten.
- Code that launches processes cannot rely on Bash: from Java,
  `ProcessBuilder` needs the real executable name, such as `npx.cmd`.

## Build and run through the Gradle wrapper

When giving the developer a command that builds, runs, or tests Aio64,
always use the Gradle wrapper (`./gradlew ...`) from the repository root,
never a system-wide `gradle` or a bare path into `build/`. The wrapper pins
the Gradle version the project is tested with.

- Run the desktop app: `./gradlew :desktopApp:run`
- Run the tests: `./gradlew :shared:jvmTest`
- Package for the current OS: `./gradlew :desktopApp:packageDistributionForCurrentOS`
- Start the Android emulator: `./gradlew emulator` (`aio64.avd` in
  `local.properties` picks it, `-Pavd=<name>` overrides)
- Install on Android: `./gradlew :androidApp:installDebug` (on every
  connected device; open the app by hand)

The JDK is never the one installed on the machine. The Gradle daemon runs on
the JDK pinned in `gradle/gradle-daemon-jvm.properties` (25), the build
compiles with `jvmToolchain(25)`, and the Foojay resolver downloads that JDK
when missing. Never suggest installing a JDK through apt or similar; the
system `java` only needs to be 17+ to start the `./gradlew` launcher.

## No em dashes

Never write em dashes (—) or en dashes (–) to any file in this
repository, Markdown or otherwise. Write a double hyphen (--) instead.
Ordinary hyphens (-) are fine.
