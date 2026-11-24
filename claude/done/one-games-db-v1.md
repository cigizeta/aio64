# One games database -- Design

Status: agreed (2026-11-24). Plan: one-games-db-plan-v1.md.
Replaces the one-file-per-account storage of mentes-v1-design.md
("Your games"). Comes before the All Games UX work (the opponent
dropdown), which it enables.

## Why

Every view lists games across accounts: All Games, the Explorer's games
at a position, and soon the opponent suggestions. With one SQLite file
per account, each is a query per file plus a merge in Kotlin, with
limit and offset reasoning to stay exact (and for ranked suggestions,
summed counts, not exact without fetching every match). One file makes
each of them a single exact SQL query, and fits the long-term direction
(Aio64 as a general chess database, mentes-v1-design.md).

## Decisions proposed

- **One file:** `games.sqlite` in the data folder, replacing
  `accounts/`. WAL mode, foreign keys on (`PRAGMA foreign_keys = ON` on
  every connection).
- **Tables:**
  - `accounts (id, site, username COLLATE NOCASE, UNIQUE (site,
    username))`, plus the per-account sync state that lived in each
    file's `meta`: the Lichess cursor.
  - `games`: as now, plus `account_id REFERENCES accounts ON DELETE
    CASCADE`; unique on `(account_id, site, site_id)`. Indexes on
    `ended_at` (lists, newest first) and `account_id`.
  - `positions (hash, game_id, ply)`: as now, with `game_id REFERENCES
    games ON DELETE CASCADE`, plus an index on `game_id` (without it, a
    cascade scans the largest table). The `next` column goes: nothing
    reads it since the Explorer lost its move statistics.
  - `pending (account_id, site_id, started_at)` for Lichess and
    `archives (account_id, month, etag, last_modified, complete)` for
    Chess.com, both keyed by account, both cascading.
- **Accounts row:** created on the first sync of an account (or when it
  is added in Settings); an account in Settings with no row simply has
  no games yet.
- **Deleting an account** (Settings, with its confirmation, as now):
  `DELETE FROM accounts WHERE id = ?` removes its games, positions and
  sync state by cascade, in one transaction; then `VACUUM` returns the
  space to the disk.
- **Queries:** All Games is one query with `LIMIT ... OFFSET` (the
  account filter becomes `account_id = ?`); the Explorer's games at a
  position, one query with `LIMIT`; "your side" of a game is decided by
  joining the game's account (its username is White's or Black's name),
  as each file did with its own username.
- **The interface the UI sees** (GamesService) stays as it is; only its
  implementation and the sync's storage change. AccountDb becomes
  GamesDb, opened per operation (revised while implementing: the sync
  and the screens each use their own connection, see the plan).
- **No migration**, per the standing rule: the developer deletes
  `data/accounts/` and syncs again.

- **A game between two of your own accounts** (same site) is stored
  once per account and listed twice (developer, 2026-11-24): an edge
  case not worth a link table, and playing your own accounts is not a
  use to support.

## Open questions

None.
