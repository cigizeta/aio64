# Lichess correspondence -- Design

Status (2026-12-01): done on Windows, used for real play; plan in
correspondence-plan-v1.md, all steps done. The phone part waits for
the Android milestone. Requirements: R6 in mentes-desiderata.md
(R10, phone notifications, waits for the phone).

## Scope

- Windows only for now; the phone is postponed (R18). Code goes in
  `commonMain` as usual, so the rules below carry over; only the layout
  will be redone.
- Distribution does not change it (TODO.md, 2026-12-01).
- **Correspondence games only (developer, 2026-12-01):** no other time
  control is supported. Real-time games that Lichess reports (the
  Ongoing list, the event stream) are ignored; seeks are posted with
  days per move only. Standard chess only (R6).
- No Refresh button in Ongoing (developer, 2026-12-01).
- Lichess only: ongoing Chess.com games are not supported, not even
  listed (developer, 2026-12-01). To check in the plan: Chess.com sync
  must never bring an unfinished game into All Games.

## Token

- At most one Lichess API token in the app, to prevent abuse (rating
  farming with several accounts, for instance).
- It is owned by exactly one synced Lichess account and is set in its
  own Settings section, "Lichess Token" (developer, 2026-12-01: apart
  from Accounts, which syncs games; Aio64 never logs in, the token is
  pasted), after Accounts; the owner's row in Accounts is marked. If the token's account is not synced yet,
  Aio64 adds it, counting toward the 10-account cap; with the cap
  reached, the token is refused. Removing the account deletes the
  token.
- Stored in the Windows Credential Manager. It costs nothing, so the
  no-API-keys rule (R7) does not apply to it.
- One per version (developer, 2026-12-01), like the data folder:
  `Aio64/LichessToken` installed, `Aio64-dev/LichessToken` in
  development. Shared, the installed copy's first start (empty
  settings, so no owner) would have deleted the development token.

## Layout

- **A fifth tab, Ongoing,** right after All Games: PGN, Explorer, All
  Games, Ongoing, Explain (Explain stays last).
- **No sixth tab** (developer, 2026-12-01). A Players tab was tried on
  paper and dropped for lack of room: profiles open in a popup (see
  "Player profiles"), and a "Find player" menu item is still to be
  designed.
- **Ongoing content (developer, 2026-12-01):** the list of ongoing
  games; open challenges and your open seeks, when there are any, are
  shown above it.
- **Rows:** the two-line game rows of All Games (game-rows-v1.md). The
  result square becomes a "your turn" marker, and each row shows the
  time left on your clock. Games where it is your turn come first.
- **Header (developer, 2026-12-01):** "34 ongoing games", then the
  number of games on your turn in a filled circle, only when above 0;
  only there (not on the tab's label). The tree menu's circled tree
  count is gone (ambiguous next to a live game; the limit is said when
  reached).
- **Time left (developer, 2026-12-01):** in words, never seconds, always
  rounded down (to be judged by use): from 36 hours, days and hours
  ("2 days 4 hours"); from 90 minutes, hours and minutes; below that,
  minutes; under a minute, "less than a minute". Never "1 day" or "1
  hour" alone. It counts down between reads, on your turn only (the
  list redraws every 15 s). Line 2 reads "Your turn" or "Waiting for
  opponent", then the time left.
- **Open and profiles (developer, 2026-12-01):** in every game row
  (All Games, Explorer, Ongoing) → on line 1 opens the game; names
  with their ratings open the profile popup. Live games come first in
  the tree menu.
- **Seeks:** a "New seek" button in the Ongoing header opens a small
  dialog (days per move, rated or casual, color; standard chess only).
  Your open correspondence seeks, posted from any device, show as rows
  above the games (this replaces the earlier count). No Cancel.
- **Where your seeks come from (checked 2026-12-01):** `GET
  /lobby/seeks`, the endpoint the official mobile app uses, lists every
  correspondence seek in the lobby (id, username, rating, days, color,
  rated or casual); Aio64 shows those whose username is the token's
  account. It is not in the public API spec, so it may change without
  notice: if the call fails, the seek rows are hidden, nothing else
  breaks. It is read with the Ongoing list (startup, events, every 5
  minutes).
  The list may be cached, so a new or joined seek can show late. A
  list kept by Aio64 itself was rejected: it would be wrong as soon as
  seeks are posted from another device.
- **No Cancel:** the documented API has none. The mobile app's `DELETE
  /api/board/seek?sri=...` (also undocumented) identifies the seek by
  the posting client, so it could not cancel seeks posted elsewhere.
- **Opening a game:** a click opens it as a live game in the tree
  selector, clearly marked (for example "Lichess: vs opponent", with an
  icon). Clicking the same game again selects its entry; never two
  entries for one game.

## Challenges received (developer, 2026-12-01)

- Shown above the games in Ongoing, each with Accept and Decline.
- Only standard-chess correspondence challenges, unlimited included.
  Others (real-time, variants) are left alone, to be answered on
  lichess.org; Aio64 never declines them by itself.

## Challenges sent (developer, 2026-12-01)

- Your open challenges also show above the games in Ongoing, each
  with Cancel.
- **Challenge dialog** (from Challenge on a Lichess profile): days per
  move (1, 2, 3, 5, 7, 10 or 14), rated or casual, color (white, black
  or random); it remembers your last choices. New seek uses the same
  dialog.
- **Aio64 never sends unlimited challenges or seeks** (developer,
  2026-12-01). Unlimited is only tolerated when it comes from others:
  received challenges and the games they lead to.

## Lichess API facts (checked 2026-12-01, OpenAPI spec and lila source)

- **Token scopes:** `board:play` (moves, resign, draws, seeks),
  `challenge:read` (list challenges), `challenge:write` (create,
  accept, decline, cancel challenges).
- **Challenges:** the event stream sends a `challenge` event for
  challenges received and sent, so no polling is needed for them.
  `GET /api/challenge` lists `in` and `out` at startup. Each has
  `timeControl.type`: `clock`, `correspondence` (with `daysPerTurn`)
  or `unlimited`; unlimited has speed `correspondence`.
  Accept: `POST /api/challenge/{id}/accept` (then a `gameStart`
  event). Decline: `POST /api/challenge/{id}/decline`, optional
  `reason` (generic, later, tooFast, tooSlow, timeControl, rated,
  casual, standard, variant, ...). Cancel your own:
  `POST /api/challenge/{id}/cancel`.
  Create: `POST /api/challenge/{username}` with `days` (1, 2, 3, 5, 7,
  10, 14), or neither days nor clock for unlimited; `rated`, `color`.
  Correspondence challenges expire after two weeks if not answered.
- **Players:** `GET /api/player/autocomplete?term=...&object=true`,
  no token, at least 4 characters typed. `GET /api/user/{username}`:
  title, `profile.flag`, `createdAt`, `url`, and per rating `rating`,
  `games`, `prov`; win, loss and draw only account-wide. Per rating
  records: `GET /api/user/{username}/perf/{perf}`.

## Player profiles (developer, 2026-12-01)

**No Players tab and no search** (developer, 2026-12-01, superseding
the sixth tab: no room left in the right pane). A profile opens in a
popup, from a player's name in a game row; there is no free search, so
only players met in your games (finished or ongoing) can be looked up
or challenged from Aio64.

- **Profile,** the same card for both sites: username, title, country,
  member since, ratings with correspondence (Lichess) or daily
  (Chess.com) first, and a link to the official profile on the site.
  No online status. No win, loss and draw records (developer,
  2026-12-01): with several accounts tracked, they would be ambiguous.
- **Challenge:** a button on Lichess profiles only.
- **From game rows:** clicking a player's name opens their profile
  popup inside Aio64 (never the website), as a Lichess or Chess.com
  profile according to where the game was played. So a Lichess
  opponent can be challenged without leaving Aio64; only the
  profile's own link opens the official site.
- **Game rows (developer, 2026-12-01):** the row itself is no longer
  clickable. The character → (U+2192), right aligned, opens the game
  on the board (no chessboard character exists; ▦ was too vague). Both player names, yours
  included, are clickable (not underlined) and open that player's
  profile, on the site where the game was played. On hover a name
  shows only a hand cursor; its text never changes.
- **Sources:** Lichess `GET /api/user/{username}`;
  Chess.com `GET /pub/player/{username}` and `/stats` (checked: no
  token; one request at a time is never rate limited; data refreshed
  at most every 12 to 24 hours).
- **Chess.com IP:** its API terms ask to respect its board palettes,
  piece designs, sounds and "move classification glyphs". Game review
  must not copy Chess.com's glyphs.

## Live game: no help of any kind

While a live game is selected, every control that could help cheating
is disabled (not hidden, so the layout does not move):

- Stockfish: stopped, engine lines empty, depth square disabled.
- Explain: the "Explain this position" button.
- The whole Explorer: Book (it holds Stockfish evaluations) and
  Personal.
- Copy FEN (controls), Copy PGN (PGN tab), Paste PGN or FEN (the app
  menu).

The board accepts only your legal moves, only on your turn; stepping
through the moves played stays possible. Play actions take the place of
the analysis actions in the controls.

- **Only played, never analysed (developer, 2026-12-01).** An in-game
  analysis mode (tries on the board, switched by a magnifying glass and
  an envelope) was built and then dropped. A live game holds only its
  real moves; the board is always blue (Lichess's blue theme, light
  `#DEE3E6`, dark `#8CA2AD`; brown everywhere else), so a live game is
  never mistaken for an analysis. Arriving moves show at once. The
  review button stays, disabled.
- **Every move is confirmed (developer, 2026-12-01).** A move made on
  the board shows there but is not sent: the engine lines area says
  "Your move: 12. Nf3" with Cancel and Confirm. Confirm sends it, Cancel
  takes it back. While it waits the board takes no other move; stepping
  through the moves, switching, opening or closing a tree, or the game
  ending takes it back unsent. Moves only at the game's last position:
  trying lines on the board would be analysis.
- **Play actions (developer, 2026-12-01):** resign, offer a draw, and
  accept a draw offered by the opponent.
- **A draw offered by the opponent (developer, 2026-12-01)** shows in
  the engine lines area, empty in a live game: the offer, with Accept
  and Decline buttons (Board API: `POST
  /api/board/game/{id}/draw/yes` or `/no`). Making your move also
  declines it, as on Lichess; the offer then goes away. Ongoing rows
  cannot show offers (see "Updates from Lichess").
- **Resign and Offer draw** sit in the same area. Both wait for Confirm
  on that line, as a move does (see "Fault tolerance"); Offer draw
  shows "Draw offered" (disabled) while Lichess shows the offer. Both are hidden while the opponent's draw
  offer is shown, which leaves only Accept and Decline (developer,
  2026-12-01).
- **The controls row is unchanged:** flip and stepping through moves
  work; game review, the depth square, delete from here and Copy FEN
  are disabled.
- **Not offered:** claiming victory (Lichess already ends a
  correspondence game on time by itself), chat, and takebacks (neither
  asked nor answered; an opponent's request can be answered on
  lichess.org).

## Restoring live games after a restart (developer, 2026-12-01)

Replaces the plan's decision 2 (live trees left out of the session).

- Saved as live games: the real moves as PGN plus a live marker (game
  ID, your color).
- Restored as live games, at the latest known position,
  every analysis feature off from the first moment: never as plain
  trees. Then brought up to date by Lichess; a game that ended while
  Aio64 was closed becomes a finished game (downloaded from Lichess).
- Without a token at startup, live trees are dropped: their state
  cannot be checked.

## Fault tolerance (developer, 2026-12-01)

Lichess is the only truth; anything Aio64 holds (session, `ongoing`
table, an open tree) may be stale: moves made on another device, a
dropped stream, an offer withdrawn. The danger: the Board API's move
names no ply, so a move made on a stale board that is also legal in
the real position would be played.

- Each live tree has a sync status: Connecting (opened or restored,
  waiting for the stream's first full state), Live (stream open,
  tree matching it), Disconnected (stream dropped, reconnecting).
- Every play action (a move, Confirm, Offer draw, Accept, Decline,
  Resign) needs Live; otherwise disabled, and the connection line
  below says why.
- Liveness from the stream's keep-alive lines: Lichess sends an empty
  line every few seconds (interval not verified: the API page refuses
  automated reads). Each line read, empty or not, only refreshes a
  "last heard" timestamp; empty lines are dropped at once, never
  stored or queued, so memory stays constant however long the stream
  runs. Nothing heard for 20 s, or no full state within 20 s of
  opening: the stream counts as dead, the tree goes Disconnected and
  the stream reconnects. Opening a stream gives up after 20 s without
  response headers (it once hung, leaving "Connecting…" for good).
- Reconnecting, as Gmail does (developer, 2026-12-01): two lines. The
  first is "Ongoing Lichess correspondence game" with its buttons, or
  the action waiting for confirmation (normal weight, not bold). Below it, only when not Live: "Not connected to
  Lichess, retrying in 1:30" (a live countdown; "45s" under a minute)
  and a **Try now** link that tries at once; "Connecting to Lichess…"
  while a try runs. Waits double from 5 s to 5 min. Try now is the only
  manual retry. The engine area is at least 3 lines tall for this.
- Sending (developer, 2026-12-01): after Confirm the first line reads
  "Sending e4…". No answer at all (no network, a timeout) is a
  connection problem, never a message (it would go stale): the move
  waits for confirmation again, the game goes Disconnected at once and
  the connection line takes over. An answer from Lichess refusing is a
  message, and the move leaves the board. A timed-out send that reached
  Lichess after all comes back as a real move, silently.
- Draws and resigning go the same way (developer, 2026-12-01). Offer
  draw and Resign wait for Confirm on the first line ("Offer a draw?",
  "Resign?", Cancel, Confirm; the resign dialog is gone); Accept and
  Decline need none. Then "Offering a draw…", "Resigning…",
  "Accepting the draw…", "Declining the draw…". Offline: an offer or a
  resignation waits for Confirm again, Accept or Decline is pressed
  again; no message. Already done on Lichess (a timed-out send that
  arrived): silent. The game changed meanwhile: taken back, with a
  message. One action at a time. "Draw offered" only as Lichess shows it.
- A move waiting for confirmation survives a drop (developer,
  2026-12-01): it stays on the board, Confirm disabled, Cancel works.
  Back Live with the game unchanged, it can be confirmed; if the game
  changed on Lichess meanwhile, it is taken back with "Your move e4
  was taken back: the game changed on Lichess."
- The rule for sending: a move is sent only if the stream is alive
  (heard from in the last 20 s) and the tree matches the stream's
  latest state. In correspondence nothing but you changes the game on
  your turn, so a match means the move is played from the position
  the user sees, or Lichess refuses it. No extra fetch at Confirm.
- On reconnecting, the stream's full state replaces the tree's.
- Refused actions are taken back with a message; finished games are
  always downloaded from Lichess; the `ongoing` table only lists, it is
  never a basis for playing.

## Ongoing games in the games database (developer, 2026-12-01)

- The games database also holds ongoing Lichess games: each game row
  is ongoing or finished. Ongoing rows come from the Ongoing list,
  `gameStart` events and accepted challenges.
- A game becomes finished when any source says so: a `gameFinish`
  event, the open game's stream, a poll or startup read where it is no
  longer listed, or a sync. Aio64 then downloads the final game once
  and stores it. A game that ended while Aio64 was closed is caught at
  the next startup: its row is still ongoing, Lichess no longer lists
  it.
- Ongoing rows are excluded everywhere analysis could reach them: All
  Games (list, filters, opponent dropdown, counts) and the Explorer's
  Personal source. A game's positions are indexed only once it is
  finished.
- Format change: the developer deletes `data/accounts/` and syncs
  again, as with earlier formats.
- Edge cases accepted, not handled (developer, 2026-12-01): a game
  that started and ended while Aio64 was closed (it still arrives in
  All Games through sync), and an ending pushed out by the 5,000-game
  cap after a long absence.

## When a game ends

- It is no longer ongoing: it moves at once from Ongoing to All Games,
  without waiting for the next sync.
- An open entry stays, as an ordinary finished game: analysis enabled.
- **No notifications** (developer, 2026-12-01, replacing the planned
  one). Toasts suit server push, which Aio64 does not have: it learns
  of changes only while running, a move up to 5 minutes late. The app's
  state is the feedback: opponents' moves show in the "N your turn"
  count; an ended game leaves Ongoing and appears at the top of All
  Games, which is sorted by end date (unlike Lichess's app, where a
  finished game is buried). Also considered and dropped: a "Recently
  ended" section in Ongoing, and flashing the taskbar button.

## Dates in PGN (developer, 2026-12-01)

For every played game, not only correspondence; done 2026-12-01.

- Start: the standard `Date` and Lichess's `UTCTime`. Unknown start:
  `Date "????.??.??"` and no `UTCTime`, never the end in its place.
- End: Chess.com's `EndDate` and `EndTime` (no standard tag exists).
- All in UTC. Games are listed by their end: All Games already was;
  the tree menu now sorts played games by `EndDate` and `EndTime` too,
  trees without them (saved earlier) last.
- A live game has no end tags; they are added when it ends.

## Updates from Lichess: streaming (developer, 2026-12-01)

- The event stream (`/api/stream/event`) stays open while a token is
  set: games starting and finishing.
- At most one game stream (`/api/board/game/stream/{id}`): the live
  game selected in the tree selector, opened when selected, closed when
  another entry is selected. It starts with the full game state, so a
  selected game is always current; other open live entries may be
  stale until selected.
- The Ongoing list (`/api/account/playing`: `isMyTurn`, `secondsLeft`,
  up to 50 games) is read at startup, on every event-stream change, and
  every 5 minutes (developer, 2026-12-01). It has no draw offers, so
  Ongoing rows do not show them; a draw offer is seen on selecting the
  game.
- Why polling (checked 2026-12-01): the documented API reports no
  opponent move in a game without an open stream. The official mobile
  app gets Firebase pushes from Lichess (`gameMove`, `gameDrawOffer`,
  `gameFinish`, ...), which only the official app can receive; the
  site's WebSocket is undocumented. One stream per game was rejected:
  too many connections.

## Desiderata

Updated 2026-12-01 to match this design: R1, R4, R6, R16, the
Non-goals, Q11 and Q12 in mentes-desiderata.md.

## Unlimited games (developer, 2026-12-01)

- Shown and playable like any correspondence game: Lichess classifies
  a game with no clock as speed `correspondence` (scalachess
  `Speed.scala`; checked 2026-12-01).
- Their Ongoing row shows the infinity symbol (∞) where the time left
  would be; `secondsLeft` is probably absent for them (the official
  mobile app treats it as optional), so Aio64 must not require it.
- Aio64 cannot post unlimited seeks: `POST /api/board/seek` without
  `days` creates a real-time 10+5 seek, never an unlimited one
  (lila `SetupForm.scala`, `boardApiHookBase`). So New seek always
  sends `days`. Unlimited games come from the website (casual only
  there) or from challenges received; Aio64 never creates one.

## Settled (developer, 2026-12-01)

- **In-game analysis is dropped** (developer, 2026-12-01; supersedes
  the two/three modes described above). A live game is only played:
  the board is always blue, it holds only the real moves (plus the
  move waiting or on its way), no tries, nothing deletable; arriving
  moves show at once. The magnifying glass and envelope are gone; the
  review slot shows the review icon, disabled. The line reads
  "Ongoing Lichess correspondence game". When it ends, no status line:
  the finished game shows the Stockfish lines (the short wait until it
  is downloaded shows nothing).

## Open

- **Find player** (developer, 2026-12-01): a menu item below Paste and
  above Settings, to search for a player and open the profile popup.
  Needs its own design (search field, the Lichess | Chess.com switch,
  Lichess autocomplete, Chess.com exact name); not part of step 8.

