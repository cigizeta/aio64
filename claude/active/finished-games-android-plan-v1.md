# Finished games on Android, plan v1

Design: finished-games-android-desiderata-v1.md, "Decided". Status:
approved by the developer on 2026-12-21; implemented the same day (all
nine steps), to be checked: tests, desktop compile, phone. The old
jvmMain GamesDb, LocalGames and Sync are replaced by their
jvmAndAndroidMain versions (the developer deletes the old files).

## Scope

On the phone: the games database (shared with the desktop), Sync in the
☰ menu and once a day in the background, and the Finished games tab
listing the 10 most recent games of followed accounts that reached the
board's position. The ☰ menu gets every planned item, unimplemented ones
saying so. Not in v1: the "Search games" screen (postponed), live games'
rules (settled with live games, next).

## Steps

1. **The database on `androidx.sqlite`, shared** (`jvmAndAndroidMain`).
   `GamesDb` and `LocalGames` move from `jvmMain` and from JDBC to
   `BundledSQLiteDriver` (`androidx.sqlite:sqlite-bundled`, its latest
   stable version confirmed on the English release notes before pinning).
   Schema, queries, WAL and foreign keys unchanged; the desktop's
   `games.sqlite` opens as before. `sqlite-jdbc` goes if nothing else
   uses it. The existing tests (GamesTest, AllGamesTest, ExplorerTest)
   run unchanged on the JVM.

2. **Sync on `HttpURLConnection`, shared.** `Sync` moves to
   `jvmAndAndroidMain`, from `java.net.http` (absent on Android) to
   `HttpURLConnection`, as `AccountCheck` and the Wikibook already do:
   the Lichess cursor, Chess.com's months with ETag and Last-Modified,
   the User-Agent naming the app only, all unchanged.

3. **Followed accounts, not "mine"** (shared). `GameSummary.toLine` gets
   the followed accounts (site and username, all of Settings'): followed
   names bold; the colored square for the one followed player when only
   one of the two is, none when both are. The desktop's rows change with
   it (same code). The opponent suggestions' doc: "never followed
   accounts".

4. **Each game once.** `gamesAt` (and `games`, for the desktop's list)
   return a game stored under two followed accounts once (same site and
   game id). Test: a game between two followed accounts, listed once.

5. **The tab** (`GamesAtTab`, shared composable): below "Games at this
   position", the 10 most recent, newest first, in `GameLineRow`s as
   Ongoing games'; nothing else. Empty: "No games of followed accounts
   at this position." No accounts: "No accounts: add them in Settings."
   A tap opens the game on a new board at its end; at the limit of
   boards, the existing message. A player's name opens the profile.
   `PortraitTab.AllGames` shows it in place of `AllGamesTab` (the
   desktop keeps `AllGamesTab` until its Windows pass). Live games:
   unchanged for now (settled with live games).

6. **Sync in the ☰ menu:** "Sync games", with a confirmation as on the
   desktop; a dialog shows the progress (the totals growing) and, at
   the end, the last sync's time and its problems, if any.

7. **The daily sync** (`androidApp`): WorkManager, one unique periodic
   work, every 24 hours from the next midnight UTC, needing only a
   network (no battery condition; kept across restarts). It opens the
   database and the accounts itself: the app may not be running. The
   last sync's time is shared with the manual one. A failure waits for
   the next day, or for a manual sync.

8. **The ☰ menu's planned items** (developer: every one, even without
   an implementation). Those not implemented say so when tapped, as
   Game review does today:
   - **Sync games**: implemented (step 6).
   - **Search games**: "not implemented yet" (postponed).
   - **Search notes**: "not implemented yet" (position notes' later
     search).
   - **Share PGN**: "not implemented yet" (decided 2026-12-20, to
     replace Copy PGN); Copy PGN stays until it works.
   - Game review, as now.
   The groups: this board (Flip, Game review); line (Raise, Delete);
   clipboard (Copy PGN, Share PGN, Copy FEN, Paste); games and notes
   (Sync games, Search games, Search notes); app (Find player, Settings,
   About).

9. **Android wiring:** the database in `filesDir/games.sqlite`; the
   `GamesService` set on `AnalysisState` at startup (as the desktop
   does); the WorkManager dependency in `androidApp`.

## To check

- `./gradlew :shared:jvmTest`
- `./gradlew :desktopApp:compileKotlin`
- On the phone: add an account, Sync games from ☰ (progress, totals,
  time); the tab at a position played in those games: up to 10, newest
  first; a tap opens a new board at the game's end; two followed
  accounts that played each other: their game once, both bold, no
  square; the unimplemented ☰ items say so; the next day, the games of
  the night are there without a manual sync.
- On the desktop, later (Windows pass): the list and Sync still work on
  the new storage.
