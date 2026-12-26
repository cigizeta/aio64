# Watched bots: live games of Lichess bots -- Plan

Status: every step written (2026-12-24), step 5 dropped; steps 1 and 3 run
on the phone. Left: trying step 4.
Takes the place of the brief aio64-watch-bot-games.md, which it changes
after discussion.

Widened on 2026-12-25 by tv-plan.md: the feature is now TV and any Lichess
account can be watched. Read "bot" below as "watched account", but for the
rule on Stockfish, which still asks that both players be bots.

## Decisions (developer, 2026-12-24)

1. **Watched bots** are a list of their own, Lichess bots only, independent
   of the accounts. Being watched stores nothing in the database.
2. **At most 100**, what Lichess answers for in one status request, so
   that a read is always one request. (First: no limit but Lichess's own.)
3. **Under More**, one page: "Bots" (first "Bot games", as this plan
   still calls it), with the games alone. The bots
   are added and removed in Settings, "Watched bots". Ongoing is not
   touched.
4. **Both players bots:** the moves (the PGN) and Stockfish while they play;
   ☰ has Copy PGN and Copy FEN. No Explorer, Wikibook or Ask AI: the
   position changes before anything can be read or asked, and the Wikibook
   would download a page every few seconds.
5. **A human playing:** the game can be watched, but "you see the moves and
   nothing else" until it ends: no Stockfish and no copying either. The
   human could be the user, playing the bot elsewhere. A missing or unknown
   title counts as human. No setting turns this off.
6. **Real-time games only**, bullet to classical. Correspondence games are
   neither listed nor opened.
7. **After the end:** no analysis, for simplicity (changed by the developer
   after trying step 3): the board stays as it was, the moves end with the
   result, and the game can be copied, a human's too, to be pasted on the
   Analysis board. No download and no review from here: an account's game
   comes with its next sync, as any other.
8. **Stockfish goes to the watched game**, before the review queue.
9. **No pieces can be moved**, whoever plays, during the game and after it:
   we just watch. So no variations either, also not by tapping an engine
   line. Stepping through the game's own moves is free.
10. **No notes** on a watched game's board, whoever plays, during the game
    and after it. An account's game takes notes as any other, once synced
    and opened from Finished games.
11. **Later, not now:** notifications, and with them the
    `aio64://game/{id}` link, which nothing would use yet.
12. **Icons:** the robot moves to Bot games; Ask AI gets Material's sparkle
    (`auto_awesome`: one large star, two small). Both drawn by hand, as the
    others.

## Proposed details (stand unless the developer objects)

- A new move does not move a board that shows an earlier move: it is added
  to the game, and a "Live" button goes to the latest position. At the
  latest position, the board follows.
- The watched bot is at the bottom; White when both players are watched.
- The symbols other than Moves keep their places, greyed out, during the
  game and after it.
- Both clocks.
- When the game ends, its board stays; the bot's next game only appears on
  the page.
- A board of its own: the Analysis board is untouched. Back returns to Bot
  games. Not restored after a restart.
- Variants are listed, not opened.
- Phone and desktop alike.

## The page, and the list in Settings

- **Settings, "Watched bots":** the list, each with a trash button, and
  "Add bot": a Lichess username, looked up (`GET /api/user/{username}`)
  and accepted only with the title BOT; otherwise "Only bot accounts can be
  watched."
- (Tried 2026-12-24: the rows are now those of the other two lists, the
  time control on line 1, the watched bots in bold, and no "analysis when
  it ends". Sorted by watched bot, alphabetically, ignoring case.)
- **The page:** a row per game being played: both players with titles and ratings,
  the time control, and "analysis when it ends" when a human plays. A tap
  opens it.
- Without bots, it says to add them in Settings.
- Lichess is asked only while the page is in sight.

## Lichess

Checked on 2026-12-24 in the OpenAPI spec and, where said, in the server's
source.

- **Who plays:** `GET /api/users/status?ids=...&withGameMetas=true`, no
  token needed. Up to 100 IDs a request. Lichess allows a call about every 5 seconds; Aio64
  asks every 10.
  - Per bot: the game's ID, its clock, and its variant when not standard
    (source). No clock: correspondence, dropped.
  - **One game per bot** (source): a bot playing several games at once
    shows only one, the last it played in. A limit of ours too.
  - Not with `withGameIds`: the server then leaves the clock out.
- **Against whom:** not in the status. The new game IDs are read together
  through the games export Aio64 already uses for the ongoing games
  (`POST /api/games/export/_ids`), once per game.
- **The game:** `GET /api/stream/game/{id}`, no token needed. A first line
  describing the game (with its speed and variant), a line per move (`fen`,
  `lm`, `wc`, `bc`), a last description, then the end. 3 moves late. At
  most 8 streams per IP address: Aio64 opens one, for the board in sight.
- After a 429: a minute's wait. After a drop: growing waits, then the game
  rebuilt from the stream.

**The stream, seen** (2026-12-24, one bullet game between bots, read by
hand, and the server's source):

- The first line carries both players' titles and ratings, the speed and
  the variant, but not the time control: that comes from the status. Until
  both titles are known, the game counts as one with a human.
- Then the starting position, without `lm`, and every move from the start,
  each with both clocks in whole seconds. So no export is needed to join,
  and reopening the stream rebuilds the game.
- **A stream can stop before the game ends:** the one read by hand stopped
  at White's 80th move, with no last line, and the game went on to the
  92nd (why, unknown). So the end of a stream is not the end of the game:
  only a line with `status` is. Without it, the stream is opened again.
- At the end: the moves held back, then a last line with `status` (a draw
  seen: `{"id":34,"name":"draw"}`). A decisive game's line also has a
  top-level `winner`, absent in a draw; the first line has no `status`
  (source, not yet seen in a stream).
- Empty keep-alive lines come on this stream too (source).
- A finished game's stream sends all of it, the last line too, and closes.
- From the source, not seen: a game ending just as the stream opens may
  never send its last line, the stream staying open; and a slow reader may
  lose moves. So: a stream with no new move for longer than the side to
  move has on its clock is opened again, and so is one whose next move is
  not legal on the board.

## Step 3, as written

- A strip above the board and one below (developer), in the small font:
  title, name and rating on the left, the clock on the right. At the
  latest move the clock of the side to move counts down each second, as on
  Lichess's own page (developer). An estimate, since the game is 3 moves
  ahead: the next move brings the true value. It stands still at an earlier
  move, without a connection, and after the end. The players' line at the
  head of the moves is left out.
- The strips then went to every board but a pure analysis (developer,
  2026-12-24): your ongoing games, with the time left of the side to move
  (it left the "Your turn" line) and the time control ("3 days") for the
  other, and finished games, without a time. The running clock is in
  inverted colors, on both kinds of board.
- The top bars no longer repeat the names in the strips, but say how the
  game stands (developer, 2026-12-24). An ongoing game: "Your turn" or
  "Waiting for your opponent", in place of the line above its moves. A
  watched one: "Watching", once over too (developer, 2026-12-25; before, the
  title became the result, "0-1 · Checkmate"). A finished
  one: "Post Analysis", always ("Post-game analysis" since 2026-12-25).
- One line above the moves, not scrolling, only when needed: "Connecting to
  Lichess...", or the Live button when an earlier move is shown. No note
  that the game runs 3 moves late (developer).
- The moves never scroll by themselves, on any board (developer). A game's
  end shows in the strips, finished games included: each side's points
  ("1", "0", "½") in the corner above and below the evaluation bar's place
  (developer: not beside the clock, it would confuse). Plain: in inverted
  colors, the winner's looked like a piece of the bar.
- With a human playing, the engine's lines and the evaluation bar are out,
  after the end too. Between bots they stay after the end.
- `followStream` (LichessStream.kt) reads both kinds of stream: your own
  game's and a watched one's. Waits of 5 seconds, doubled up to 5 minutes
  for your own game, 1 minute for a watched one.
- A stream is given up after the longer of the two clocks plus a minute
  without a move (not the clock of the side to move: 3 moves late, it is
  the other side thinking).
- **Greyed, never blank** (developer, after trying it): on every board, a
  symbol that board lacks is greyed out in its place: Notes on the Analysis
  board and on watched games, Ask AI and Game review in your own games.

## Stockfish and the review queue

- The review waits while a watched game between bots is on the board, in
  sight and not over. A review under way stops at once; its game stays
  first in the queue. (Not shown as paused, as first planned: while the
  watched board is in sight, nothing about the queue is.)
- Nothing new is saved for this: each finished search is already stored, so
  the review picks up from there; only the interrupted search is lost.
- It goes on when the board is left, the game ends, or the app goes out of
  sight. Not when the user pauses the engine: Stockfish was told to stop.
- With a human playing, the board needs no Stockfish: the review goes on.
- Many positions arriving at once (joining a game): only the latest is
  searched, once they stop coming.
- "Infinite" depth: a watched game's search stops at depth 30, for the
  battery (proposed at step 4: the desktop's default). A depth set by the
  user stands.

## Code

- **`WatchedGame`** on the tree, beside `LiveGame` and never the same: in
  the code "live" means the user's own game, where help is off. Three
  questions take the place of the scattered `isLive` checks that are about
  help: `engineAllowed` (copying too), `booksAllowed`, `analysisAllowed`.
  One (`helpAllowed`) was not enough: books are fair in your own games and
  off in watched ones, the engine the opposite between bots. The checks
  about playing stay on `isLive`.
- **`Trees.Kind.WATCHED`**, one board at most, not saved in the session.
- **`BotGames`** in the shared code: the status reads, the players, the one
  stream; behind an interface, as `LichessApi`, for the tests. The silence
  watchdog and the waits of `Correspondence.watch` are shared, not copied.
- **`runReviewQueue`** waits while the watched board has the engine.
- **Settings:** the watched bots' usernames.
- **`BotGamesScreen`**, opened from More.

## Steps, each tried on the phone before the next

1. **The page:** add and remove bots, who plays now, against whom. Also the
   stream looked at by hand, for the open points above.
2. **The rule:** what is allowed on a watched game, and its tests, before any board exists.
3. **The board, no engine:** moves, clocks, reconnection, "Live", the end.
4. **Stockfish** for games between bots, and the review queue's pause.
5. Dropped (decision 7).
6. **Icons:** the robot and the sparkle.

## Tests

- The rule: bot-bot, bot-human, human-human, a missing title, a missing
  player; the end unlocks only copying a human's game.
- With a human playing, Stockfish never starts and nothing can be copied or
  asked.
- The status: 100 bots, one request, and no 101st; correspondence dropped;
  a variant listed but not opened.
- The stream: first line, moves, last line, empty lines, unknown fields; a
  reconnection neither repeats nor loses moves.
- A new move leaves the board alone while the user looks elsewhere.
- No move can be made on the board, by a piece or an engine line, during the
  game or after it.
- On a watched board, the Explorer and the Wikibook read nothing, whoever
  plays.
- The queue: paused by a game between bots, not by one with a human;
  resumed after it, from the stored searches; still paused when the user
  pauses the engine.
- No note can be written on a watched board, before or after the end.
