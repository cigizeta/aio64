# Last synced, one line per site -- Plan

Status: both steps (the lines, the desktop's daily sync) implemented,
awaiting the developer's check (2026-12-24).

## Why

The Finished list has one "Last synced" time for everything. It moves at
the end of every sync, even when a site, or both, could not be reached. And
one time cannot say that one site succeeded and the other did not.

A Lichess correspondence game that ends reaches the list by itself, without
a sync, and leaves the time alone. That is right: such reads do not cover
real-time games, games from a custom position, games started and ended while
the app was closed, or other followed accounts. Only a sync covers a site.

## What the lines mean

"Every game the site had by then has been read." Not that nothing newer is
in the list: a game that came by itself may be newer.

## What the user sees

Above the Finished list, always both lines, Chess.com first (developer),
whatever the account filter and the accounts followed:

    Chess.com last synced at 2026-12-23 17:43:50
    Lichess last synced at 2026-12-22 09:10:12

- An account of the site never synced to the end:
  "Lichess: not fully synced yet".
- No account on the site: "Lichess: no account".
- Several accounts on a site: the oldest of their times.

The Ongoing list keeps its "Last updated at" line.

## When a time moves

Kept per account, set only when its sync runs to the end:

- Failed or stopped midway: that account keeps its old time; the accounts
  already done keep their new one. The games stored so far stay, and the
  next sync goes on.
- Unreadable games do not hold it back: syncing again does not mend them,
  and the sync dialog lists them.
- The time is when the account's sync started, not ended: a game finished
  meanwhile may have been missed.

The manual sync and the phone's daily one both go through `syncAll`, so
both follow these rules.

## Code

1. **GamesDb:** a meta key per account, `synced:<site>:<username>`
   (lowercase, as `listedKey`), read and written through `AccountGames`.
   `deleteAccount` deletes it: an account added again starts unsynced. No
   change to the tables.
2. **LocalGames.syncAll:** takes the time before `Sync.sync`, writes it
   after it returns, not in the `SyncException` branch. A Stop throws past
   it. The shared `last_sync` is no longer written; its old value is
   deleted, not carried over, since it also moved on failures.
3. **GamesService:** `lastSync()` becomes `lastSyncs(): List<SiteSync>`,
   one per site in alphabetical order: the site, whether it has accounts,
   the oldest time or null.
4. **PortraitScreen:** the Finished header shows the two lines, their text
   from `SiteSync.line`, so that it can be tested.
5. **ReviewStateTest's** fake service follows the interface.

## Tests

- Two accounts on a site: the oldest time; one never synced: null.
- A site without accounts is still listed.
- A deleted account's time is gone.
- The three texts.
- By hand: a sync with the network off moves neither time; Stop midway
  keeps the time of the account being read; both lines stay with the
  filter on one account.

## Step 2: the desktop syncs once a day too

The sync dialog says "It also does so once a day by itself", but only the
phone did. Now the desktop does as well, and the sentence stays.

- **Where:** in the running app, which stays in the tray when its window is
  closed. Not in the 15-minute `--check` task: Windows stops it after 5
  minutes, and a sync in it would hold back the move notifications. After
  Quit nothing syncs until the next start, which catches up.
- **When:** a minute after the start, then every hour, the accounts whose
  last complete sync is a day old or more (or that never had one) are
  synced. A manual sync counts. A failed account is tried again an hour
  later; nothing pops up.
- **One at a time:** a lock in `LocalGames`. Sync games pressed meanwhile
  waits, then runs. Deleting an account waits too, or the sync would go on
  writing its games.
- **Code:** `LocalGames.syncDue`, `isSyncDue` (tested), a loop in the
  desktop's `Main`; the list and its lines are read again afterwards.
- **By hand:** with an account never fully synced, start the app and wait a
  minute: its site's line gets a time without pressing anything.
