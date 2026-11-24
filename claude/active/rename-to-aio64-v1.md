# Rename: Mentes becomes Aio64, old Aio64 becomes Mcp64

Status (2026-11-24): step B partly done by the developer: the local
folder is `aio64` and the GitHub remote is `cigizeta/aio64`. Step B in
code and docs not applied yet. Step A (old Aio64 to Mcp64) lives in
the other repository; check its state there.

Addition to step B: the Zobrist seed in Zobrist.kt spells "MentesZb".
It stays, because changing it changes every position hash and
invalidates the master and account databases; its comment says why.

## Decision

- The chess analysis app (this repository, today "Mentes") takes the name
  **Aio64**: "aio" is Italian for tutor, and 64 the squares. Mentes
  teaches chess, with Stockfish and with AI when available. Readers
  without Italian may read "all in one", which also fits.
- The existing MCP server (today "Aio64") becomes **Mcp64**.
- Why now: nothing is published. Once the Android `applicationId` reaches
  the Play Store it can never change.

Display name: `Aio64`. Lowercase identifiers: `aio64`, `mcp64`.

## Order

1. Rename the old Aio64 to Mcp64 completely (step A), so the name
   `aio64` is free everywhere: local folder, remote repository, connector.
2. Then rename Mentes to Aio64 (step B).

## Step A: Aio64 (MCP server) to Mcp64

About 100 occurrences in 29 files, `node_modules` excluded.

- Code: `src/server.ts`, `src/lichess.ts`, `src/cache.ts`,
  `src/explorer.ts`, `widget/board.ts`, `widget/board.html`,
  `widget/engine.ts`. This includes the server name reported over MCP and
  any User-Agent string.
- Package: `package.json` `name`; regenerate `package-lock.json` with
  `npm install` (do not hand-edit).
- Config: `.env.example`. The developer also checks the gitignored `.env`
  and any local tunnel or startup script for the old name.
- Living docs: `CLAUDE.md`, `README.md`, `claude/TODO.md`, and the text
  of active docs. Historical doc filenames stay unchanged
  (`aio64-design-v1.md` keeps its name; its title gets a line
  "Aio64 was renamed Mcp64").
- claude.ai: remove the Aio64 connector and add it again as Mcp64, since
  claude.ai caches the tool list and widget URIs by connector.
- Developer only: rename the folder `aio64` to `mcp64`, and the remote
  repository if there is one, then update the local remote URL.

## Step B: Mentes to Aio64

About 400 occurrences in 77 files.

### Code

- Package `io.github.cigizeta.mentes` becomes `io.github.cigizeta.aio64`:
  every `package` and `import` line, and the directory
  `.../io/github/cigizeta/mentes/` in `shared/src/commonMain`,
  `jvmMain`, `jvmTest` and `desktopApp/src/main`. The directory moves are
  for the developer (or the IDE's package refactor), since Claude has no
  shell.
- `settings.gradle.kts`: `rootProject.name`.
- `desktopApp/build.gradle.kts`: `group`, `mainClass` values,
  `packageName` of the distribution, the `mentes.dataDir` property.
- `DataDir.kt`: property `aio64.dataDir`, folder `%LOCALAPPDATA%\Aio64`.
- `CredentialStore.kt`: target `Aio64/ExplainKey`, user name `Aio64`.
- User-visible strings: window title in `Main.kt`, `SettingsScreen.kt`,
  UI tabs, and any User-Agent sent to Lichess or Chess.com.
- Comments mentioning Mentes.

### Existing local data (no migration code)

The developer is the only user, so a manual move is enough:

- Dev runs read the repository's `data/` folder: unaffected.
- An installed copy: move `%LOCALAPPDATA%\Mentes` to
  `%LOCALAPPDATA%\Aio64`.
- The explain key in Windows Credential Manager: enter it again in
  Settings; the old `Mentes/ExplainKey` entry can then be deleted.

### Docs

- `CLAUDE.md`, `README.md`, `claude/TODO.md`: rename throughout.
- Active docs: rename in the text. Filenames stay (`mentes-desiderata.md`,
  `mentes-v1-design.md`, ...) because other docs cite them by bare
  filename; each gets a line "Mentes was renamed Aio64".
- Archived and done docs: unchanged; they are history.
- The two mentions of Aio64 in this repository (`TODO.md`,
  `mentes-v1-plan.md`) mean the MCP server: they become Mcp64.

### Developer only

- Rename the folder `mentes` to `aio64`, and the remote repository if
  there is one; update the local remote URL.
- Reopen the IDE workspace at the new path. The Gradle build folders can
  be deleted to avoid stale class names.

## Verification

- Mcp64: server starts, the connector reconnects in claude.ai under the
  new name, a board widget renders.
- Aio64: `./gradlew :shared:jvmTest` passes, `./gradlew :desktopApp:run`
  shows the new title and reads the existing dev data, the explain key
  works after re-entry.
- A search for `mentes` (case-insensitive) in Aio64 matches only historical
  docs and doc filenames; a search for `aio64` in Mcp64 matches only
  historical docs.

## Out of scope

Logo and icon: a separate design, once the name is settled.
