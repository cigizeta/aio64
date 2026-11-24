# Opponent dropdown -- Design and plan

Status: done (2026-11-24), checked in the app. Revised after trying it:
typing only searches, the games list changes only on a pick.
Changed while implementing: the pick is `opponentSite: Site?` next to
the existing `opponent` text (set: exact name on that site), rather
than a separate pair; your own accounts are excluded per site, like
everything else here. Builds on the one games
database (one-games-db-v1.md).

## Behavior

- All Games' Opponent field keeps its "contains" match while you type.
- From the third character, a dropdown under the field lists up to 10
  opponents whose name contains the text (ignoring case), one per pair
  of name and site (developer, 2026-11-24: the same name on two sites is
  usually two people), most-played first, each as "name · Site (N
  games)".
- Picking one filters on exactly that opponent on that site; the field
  shows the name, and a small "x" in the field clears the pick (back to
  an empty filter).
- Editing the field after a pick drops the pick (back to "contains").
- Keyboard: Down and Up move through the list, Enter picks, Escape
  closes it. The list also closes when the field loses focus.
- Your own accounts' names are never suggested.

## Steps

1. **GameFilter:** a new `opponentExact: Pair<Site, String>?` (null:
   none); when set, it replaces the "contains" match: games of that site
   whose opponent is that name (ignoring case).
2. **GamesDb.opponents(text, accounts, limit)**: one query over the
   games of the accounts in Settings, the opponent side of each game
   (the name that is not the game's account), `LIKE '%text%'`, grouped
   by site and name, ordered by count then name, limited. Used through a
   new `GamesService.opponents(text)`.
3. **AllGamesTab:** the field with Material 3's editable dropdown
   (ExposedDropdownMenuBox), suggestions read 250 ms after typing
   pauses, as the list already waits.
4. **Tests:** suggestions match ignoring case, exclude your accounts,
   count per site and name (two sites, same name, two suggestions),
   order and limit; the exact filter lists only that opponent's games on
   that site.

## Developer, after implementation

`./gradlew :shared:jvmTest`, then in the app: type three letters of a
frequent opponent, pick one, check the list; edit the field, check the
"contains" match is back.
