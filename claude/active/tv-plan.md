# TV: watching any Lichess account -- Plan

Status: approved and written (2026-12-25); the tests pass, not tried yet. Widens watch-bots-plan.md from
bots to every Lichess account; what is not named here stays as there.

## Wishes (developer, 2026-12-25)

- The Bots feature becomes TV, with a TV icon. As on Lichess, where every
  account, a bot's or a person's, has its own TV.
- Any account can be watched, not only bots.
- Stockfish only when both players are bots.

## Words (developer, 2026-12-25)

An **account** is any player's, on Lichess or Chess.com. Aio64 can do two
things with one, each with its own list in Settings, independent of the
other:

- **Monitored account:** its finished games are synced into the database and
  can be reviewed. Lichess or Chess.com.
- **Watched account:** its games can be watched live on TV. Lichess only.
  Being watched stores nothing in the database.

An account can be in either list, or in both. These replace "account" (only
the synced ones) and "watched bot" in CLAUDE.md. Never "follow".

## What the user sees

| Today | Then |
|---|---|
| More: "Bots", a robot | "TV", a TV set |
| The page's title: "Bots" | "TV", the same symbol |
| The board's title: "Watching", a robot | "TV", the TV set, during the game and after |
| Settings: "Accounts" | "Monitored accounts" |
| Settings: "Watched bots" | "Watched accounts" |
| "Add bot", "No bots yet", "1 bot" | "Add account", "No accounts yet", "1 account" |

- The TV set: a screen with two antennas, at the other symbols' size and
  stroke. The robot has no use left: removed.
- "Add account" accepts any Lichess username that exists.
- The messages that send the user to Settings name the right list: "No
  monitored accounts: add them in Settings.", "No watched accounts yet. Add
  them in Settings, Watched accounts."
- A row whose players are not known yet, for a moment, shows the watched
  account's name without a title: it was "BOT" for all.
- The present list of watched bots is kept.

## The rule on the board: unchanged

- Stockfish, the evaluation bar and copying during the game only when Lichess
  says that both players are bots. A missing or unknown title counts as a
  human.
- With a human playing: the moves and nothing else until the end. It weighs
  more now: the user can watch their own game, or their opponent's.
- After the end the game can be copied, and there is still no analysis on
  that board.

## Limits, as today

Real-time games only, 3 moves late, at most 100 watched accounts, one game
per account (the last it played in: all that Lichess tells). Lichess only:
Chess.com's public interface has no live games, only finished ones and Daily
games (its documentation, read 2026-12-25).

## Steps

1. The words: CLAUDE.md's section, then the app's texts and the comments
   touched on the way (not a sweep).
2. `BotGames` accepts every account, and the code takes the feature's name:
   `BotGames` to `TvGames`, `BotGame` to `TvGame` (its `bot` to `account`),
   `BotGamesScreen` to `TvScreen`, `WatchedBotSettings` to
   `WatchedAccountSettings`. The files that change name are written new; the
   developer removes the old ones.
3. Settings' file keeps the key `watchedBots` under the new name in the
   code, so that the list is not lost.
4. The TV symbol; the robot removed.
5. Tests: a person can be added, a name that does not exist cannot; an old
   settings file keeps its list; a game with a person gives no engine and no
   copying (there already, kept).
6. TODO.md, a pointer in watch-bots-plan.md.

## Not in this plan

- Lichess TV's own channels (the best game of each speed).
- Notifications when a watched account starts a game.

## To check

- `./gradlew :shared:jvmTest`.
- After the update the watched bots are all still there.
- Add a person who is playing: their game is on TV, the board shows no
  engine lines and no evaluation bar, and ☰ cannot copy until the end.
- A game between two bots: Stockfish works as before.
- Settings on the phone: the two lists are told apart at a glance.
