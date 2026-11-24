# One games database -- Implementation plan

Status: approved (2026-11-24); steps 1 to 5 implemented by Claude,
not yet built; the developer's checks pending. Changed while
implementing: GamesDb is opened per operation, not held for the app's
lifetime (the sync writes while the screens read, each on its own
connection, which WAL allows; one shared connection would mix the
sync's transactions with the reads); the sync works through
AccountGames, the account's side of GamesDb, so its logic is untouched;
queries list only the accounts in Settings; deleting an account runs
off the UI thread, since VACUUM can take seconds. Implements
one-games-db-v1.md (the design); read it first.

## Steps

1. **GamesDb** (jvmMain, replacing AccountDb): opens
   `<data folder>/games.sqlite`, WAL, `foreign_keys = ON`; creates the
   tables and indexes of the design. Holds one connection.
   - `account(site, username): Long` returns the account's id, creating
     its row if missing.
   - `storeGame(accountId, record)`, positions without `next`.
   - `games(filter, offset, limit)`: one query; "your side" through a
     join on `accounts` (the game's account username is White's or
     Black's name).
   - `gamesAt(hash, limit)`, `game(accountId, siteId)`, `countGames`
     per account.
   - Sync state by account: Lichess cursor (a column of `accounts`),
     `pending`, `archives`.
   - `deleteAccount(site, username)`: cascade delete in one
     transaction, then `VACUUM`.
2. **Sync** takes a GamesDb and an account id instead of an AccountDb;
   logic unchanged.
3. **LocalGames** holds one GamesDb for the app's lifetime (closed when
   the window closes); each GamesService method becomes one call, no
   merging. Settings' account deletion calls `deleteAccount`.
4. **Tests:** the current AccountDb tests (GamesTest, AllGamesTest,
   ExplorerTest) ported to GamesDb, plus: two accounts in one file,
   listed together newest first with exact paging; the account filter;
   deleting an account removes its games, positions and sync state and
   leaves the other account's; the same game in two accounts is listed
   twice.
5. **Docs:** mentes-v1-design.md ("Your games", "Data folder") marked
   superseded on storage; README if it mentions the files; TODO.md.

## Developer, after implementation

1. `./gradlew :shared:jvmTest` passes.
2. Delete `data/accounts/`, run the app, Sync: both accounts' games in
   All Games, Explorer games at positions, account filter, deleting and
   re-adding an account in Settings.

## Out of scope

- The opponent dropdown (next, on top of this).
