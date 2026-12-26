# Games database: setup once, on the first open

## The problem

A fresh install showed "Error code: 5, message: database is locked" on its
first launch only; the second launch was fine. `GamesDb` is opened per
operation, and every open runs the whole setup: WAL mode, the old reviews
migration, the CREATE TABLEs. At the first launch the file is new, and
several connections run that setup at once. Switching to WAL needs the file
alone, and SQLite can answer SQLITE_BUSY at once there instead of waiting
the busy timeout. Once the file exists in WAL mode, the race is gone.

## Design

- Setup (WAL, the reviews migration, the tables) runs once per file per
  process, under a lock: a companion map of prepared files, the first open
  of a file doing it inside `synchronized`.
- The setup's writes in one `BEGIN IMMEDIATE` transaction (the migration
  and the tables), so another process (the `--check` task) waits on the
  busy timeout instead of meeting half a schema. WAL is set before it,
  outside a transaction, as SQLite requires.
- Every open still sets `busy_timeout` (first) and `foreign_keys`: both are
  per connection.
- No change to who opens the database or when.

## Steps

1. `GamesDb`: split `init` into the per-connection pragmas and a
   `prepare()` run once per absolute path.
2. Test: many threads opening a new file at once, none failing.

## Verify

`./gradlew :shared:jvmTest`; then delete the installed data folder's games
database (or install on a clean user) and launch: no error at the first
launch.
