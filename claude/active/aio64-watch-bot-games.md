# Aio64: watch live bot games

Superseded (2026-12-24), see watch-bots-plan.md: discussed and changed.

Task brief for Claude Code. Read the existing code first and reuse what is there (board, Stockfish wrapper, analysis tabs, Ongoing games tab). If the code contradicts this brief, say so before changing the design.

## Goal

Let the user watch Lichess games **between two bots** in real time, on a live board with Stockfish analysis. The main use case is following `fattorini-bot`, but any Lichess bot account can be followed.

## Why bots only

Live engine analysis of a game with a human in it could be used to cheat. When both players are engines, nobody can be cheated, so Stockfish can run freely and the feature needs no locks, delays or hidden evaluations.

A game can be watched live only if **both White and Black have the Lichess title `BOT`**:

```
canWatchLive = white.title == "BOT" && black.title == "BOT"
```

- Check this for every game, before opening the board or starting Stockfish.
- If a title is missing or unknown, treat that player as human.
- There is no setting to bypass the rule.

| Game | While it is running | After it ends |
|---|---|---|
| Bot vs bot | Live board, everything enabled | Everything enabled |
| Bot vs human | Plain row, no board: "Playing a human, available when finished" | Normal finished game |

In a bot vs bot game, everything works as in normal analysis: evaluation, best lines, Copy FEN, Explain and Share.

## Icons

Material Icons, outlined style.

| Use | Icon | Compose name |
|---|---|---|
| LLM / Explain tab (now a robot) | `auto_awesome` (sparkle) | `Icons.Outlined.AutoAwesome` |
| Live bot games | `smart_toy` (robot) | `Icons.Outlined.SmartToy` |

- The robot moves from the LLM tab to bot games, because on Lichess "bot" means an engine account. Do not use it for LLM features any more.
- Show the robot as a small badge in Ongoing games, only on games that can be watched live. It always means "you can watch this now", so bot vs human rows do not get it.
- Update the `contentDescription` of both icons.
- If the project does not already use `material-icons-extended`, import the two icons as vector drawables instead of adding the library.

## User interface

**Following a bot**

- The user adds a bot by its Lichess username.
- Look it up with `GET /api/user/{username}` and accept it only if `title` is `BOT`. Otherwise show: "Live games are available for bot accounts only".

**Ongoing games tab**

- Live games of followed bots appear here, with the robot badge.
- Tapping one opens the live board. Back returns to the list.

**Live board**

- It is the normal analysis board, fed by the stream, with both clocks.
- If a move arrives while the user is looking at an earlier move or a variation, do not move the board. Add the move to the game and show a "Live" button that jumps to the latest position.
- When the game ends, show the result and keep the board open as a normal analysis board, with the existing review available.

## Lichess API

Checked against the official OpenAPI spec (`lichess-org/api`) on 24 December 2026. The spec lists the two endpoints below as needing no authentication.

### Detecting games

`GET /api/users/status?ids={id1,id2}&withGameIds=true`

- Accepts up to 100 IDs per request, so use one request for all followed bots.
- Returns `playing`, and `playingId` when a game is in progress.
- The spec says that calling it about every 5 seconds is fine.
- Poll **only while the Ongoing games tab is visible**. No WorkManager and no foreground service.

### Following a game

`GET /api/stream/game/{id}` returns ndjson, one JSON object per line:

1. First, a description of the game, with `players.white.user.title` and `players.black.user.title`. Apply the bot check here.
2. Then one line per position: `fen`, `lm` (last move in UCI, absent on the first position), `wc` and `bc` (clocks, in seconds).
3. Finally, a description of the finished game. Then the stream closes.

Limits in the spec:

- **Ongoing games are delayed by 3 moves.** The clocks are delayed too, so do not present them as exact.
- **At most 8 open streams per IP address**, otherwise HTTP 429. Open a stream only for the game on screen, and close it when the user leaves.

### Network rules

- Reconnect with increasing delays when the connection drops. After reconnecting, rebuild the game from the stream without duplicating moves.
- On HTTP 429, wait at least one minute before trying again.
- Ignore blank lines and unknown fields.

## Stockfish

- Joining a running game can deliver many positions at once. Wait until they stop arriving, then analyse only the latest one.
- On each new move, stop the current search and start on the new position. Discard late output from the old search.
- Limit each search by time or depth, to save battery.
- Stop the engine when the screen is not visible.
- Support standard chess only at first. Show other variants as a plain row without analysis.

## Deep link

Support `aio64://game/{id}`, which opens the live board for that Lichess game. Apply the same bot check. If the game is already over, open it as a finished game.

This lets a notification open a game directly. The notification itself is a separate task, outside this repository: when `fattorini-bot` starts a game against another bot, lichess-bot can send a push (for example through ntfy) containing this link. Check whether lichess-bot's `extra_game_handlers.py` is enough before forking it.

## Build order

Stop after each step so it can be tested on a real phone.

1. **Icons:** change the LLM tab to `auto_awesome`.
2. **Stream:** show one hardcoded bot game on a read-only board, with clocks and reconnection.
3. **Bot check:** add the rule, with unit tests.
4. **Ongoing games:** add followed bots, polling, the robot badge and the bot vs human row.
5. **Stockfish:** add live analysis and the "Live" button.
6. **End of game:** show the result and offer the review.
7. **Deep link:** add `aio64://game/{id}`.

## Tests

- Bot check: bot vs bot, bot vs human, human vs human, missing title, missing user.
- Stream parser: first line, positions, final line, blank lines, unknown fields.
- Reconnection does not duplicate or lose moves.
- A new move does not move the board while the user is exploring.
- Stockfish never starts on a running game that fails the bot check.

## Out of scope

- Live games with a human player
- Background polling or notifications inside Aio64
- Changes to lichess-bot
- Showing Fattorini's own evaluation next to Stockfish's
