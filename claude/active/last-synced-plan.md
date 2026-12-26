# "Last synced" in Ongoing and Finished -- Plan

Status: plan (2026-12-23), not implemented.

## Request (developer, 2026-12-23)

The Ongoing tab shows "Last synced at ..." below its title; the Finished
list too. Simple: an absolute timestamp in the local time zone.

## Found

- Finished: the time of the last sync is already saved (`meta`
  `LAST_SYNC`, set at the end of `LocalGames.syncAll`) and formatted by
  `GamesService.lastSync()` ("2026-12-23 15:42:07 CET"), but nothing
  shows it any more.
- Ongoing: no read time is saved. `Correspondence.readAt` lives in memory
  only, and `restart()` sets it to now when it shows the stored list, which
  may be hours old; its time-left figures then count down from the wrong
  moment until Lichess answers. The phone's background job reads the list
  without recording when.

## Design

- **One format for both:** `Last synced at 2026-12-23 15:42:07`, local
  time, the zone left unsaid (developer); `lastSync()` now uses the same
  `localDateTime`.
  Below the tab's title, small and muted. Nothing when never synced.
- **Finished:** read `lastSync()` when the list opens and after each sync.
- **Ongoing:** a new `meta` entry per Lichess account (as `listedKey`),
  set whenever the ongoing list is saved after a successful read, by the
  app and by the background job alike (both go through `readAll` and
  `saveOngoing`). `restart()` takes `readAt` from it instead of now, which
  fixes the time-left countdown of the stored list.
- **A failed read** keeps the last successful time; the problem shows as
  today.

## Steps

1. `GamesDb`/`AccountGames`: the ongoing read time, saved with the list.
2. `Correspondence`: exposes `lastRead` (epoch ms, observable); `restart`
   uses the saved time for `readAt`.
3. A shared formatter (commonMain expect, or the existing JVM one moved
   where both tabs reach it).
4. Ongoing tab and Finished list: the line below the title.
5. Tests: the read time is saved and survives a restart; the countdown
   starts from it.

**Wording** (developer, 2026-12-23): finished games are synced, ongoing
games are updated. Finished reads "Last synced at ...", Ongoing "Last
updated at ...".

## Progress

Written (2026-12-23), to test:
- `localDateTime` (expect in Platform.kt, JVM and Android actuals).
- `AccountGames.ongoingReadAt`: the read time in the same `meta` entry as
  the "listed" mark (an old "1" reads as listed, time unknown);
  `LocalGames.saveOngoing` writes it, `readAt(owner)` reads it
  (`OngoingStore.readAt`, null by default).
- `Correspondence.lastRead`: set at each read, taken from the store at
  restart, where it also sets `readAt` back to the real read.
- `HomeContent` (PortraitScreen.kt): `LastSynced` below the title of
  Finished (`lastSync()`, re-read when `gamesRevision` changes) and
  Ongoing, in portrait and landscape.
- Test: `OngoingTest.theReadTimeIsKeptWithTheListedMark`.
