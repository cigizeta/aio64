# Ongoing games on Android, plan v1

Status: written 2026-12-21 after a discussion with the developer,
approved the same day (steps 6 and 7's desktop choices included);
implemented the same day (all seven steps), to be checked: tests, desktop
compile, phone. The old jvmMain HttpLichessApi is replaced by its
jvmAndAndroidMain version (the developer deletes the old file). Lichess correspondence play on the phone. The desktop keeps its
layout until the Windows pass.

## Decided (developer, 2026-12-21)

- **No notifications, nothing in the background.** The service runs only
  while Aio64 is in front: when it comes back, it reads the games again and
  reopens the board's game stream; when it goes to the back, it stops (as
  Stockfish is frozen).
- **Ongoing leaves the symbols line.** Games takes the ⋯'s place: seven
  symbols, no overflow.
- **The boards list gets two entries outside the 10 boards:**
  - **Ongoing games**, always there: the list screen.
  - **The playing board**, shown once a game has been opened from that
    list (not before): the play screen. One at a time; opening another
    game replaces it, with no question (nothing is lost: a live game is on
    Lichess, a finished one in the games database).
  - The top bar does not change: the name, and the triangle for the list.
- **The Ongoing games screen:** the games only, your turn first, then the
  opponent's. Challenges and seeks go to the ☰ menu later, when it is
  trimmed; until then they stay on the desktop. No "next game" button: the
  sorted list does that job.
- **The play screen:**
  - Top bar: ← back to the Ongoing games list, in the triangle's place;
    Android's back gesture does the same.
  - The opponent's strip above the board, yours below: name, rating, time
    left, whose turn. A draw offer shows in your strip, with Accept and
    Decline.
  - The board: blue and white, flat (no texture), the same size as in
    analysis, no evaluation bar.
  - Its own symbols line: e4, Book, W, Notes. Only chips cheat (the
    developer): the engine and Ask AI are absent; the book, the Wikibook
    and notes are fair in correspondence, as they always were. Notes work
    as in analysis, which reverses position-notes-desiderata-v1.md's "off
    in live games". To verify before release: Lichess's fair-play rules on
    books and notes in correspondence.
  - Bottom bar: |< < > >|; while a move waits, Send and Take back in its
    place. Every move is confirmed.
  - A short ☰ of its own: Offer draw, Resign, Flip board.
- **The end of a game:** the playing board keeps it, ended, not in
  analysis: still blue, the result in the strips ("You won by
  resignation"). An **Analyse** button copies it to an analysis board, if
  one of the 10 is free; otherwise the usual message to close one.

## What exists already

- `Correspondence` (shared): the games, events, a read every 5 minutes,
  game streams, moves, draws, Resign; it stores through `OngoingStore`,
  which `LocalGames` is, on the phone too since the games database moved.
- One live tree at most, never counted (`Trees.open`); the blue board
  (`BoardColors.Play`, `#DEE3E6` and `#8CA2AD`); moves waiting for Confirm
  (`pendingMove`, `confirmMove`, `cancelMove`); draws and Resign asked
  then sent (`asking`, `confirmAction`); the connection line.
- `liveEnded`: today the live tree becomes an ordinary played game in the
  boards list. That changes (step 6).

## Steps

1. **`HttpLichessApi` on `HttpURLConnection`, shared.** It moves from
   `jvmMain` to `jvmAndAndroidMain`, from `java.net.http` (absent on
   Android) to `HttpURLConnection`, as `Sync` did: one ordinary request at
   a time, the same statuses and messages, the token read at each request.
   The streams: a connect timeout and a timeout for the response's
   headers, no timeout on the body (the watchdog in `Correspondence`
   handles silence); `close()` disconnects. The User-Agent names the app
   only: "Aio64 (chess analysis app)".

2. **The service on the phone** (`androidApp`): `Correspondence` created
   in `AppState` with the token from `TokenStore`, the owner from
   Settings, `LocalGames` as its store; set on `AnalysisState` with
   `lichessOwner`, `onLiveMove`, `onResign`, `onDraw`, `onGameUpdate`,
   `onSync`, `onFinished`, as the desktop's `Main.kt` does; restarted when
   the token changes or its account is deleted; the board's live game
   watched (`watch`) as on the desktop.

3. **Front and back.** On the activity's start, `restart()` (everything
   read again, the stream reopened); on its stop, `stop()`. The live tree
   stays; the connection line says "Connecting" until the stream answers.

4. **The boards list.** `BoardsDialog` (portrait): after New and Close,
   "Ongoing games" (always), then the playing board when there is one,
   then the analysis boards and finished games as now. The live tree
   leaves the list's own groups: it is the playing board entry. Close
   board is off on the two fixed entries. The top bar's name: "Ongoing
   games" on the list screen; the game's name on the play screen.

5. **The screens** (`PortraitScreen`): which one shows is a state of the
   portrait UI: analysis (as now), the Ongoing games list, or the play
   screen. The list screen shows `OngoingTab`'s games only (challenges,
   seeks and New seek hidden on the phone); a tap opens the game
   (`openLive`) and shows the play screen. The play screen: ← and the back
   gesture to the list; the two strips; the board without the evaluation
   bar; the four symbols e4, Book, W, Notes; the bottom bar with Send and
   Take back while a move waits; its ☰ (Offer draw, Resign, Flip board),
   each confirmed as today. Analysis: Ongoing leaves the symbols line,
   Games takes the ⋯'s place.

6. **The end of a game.** On the phone, `liveEnded` leaves the game on
   the playing board, ended: the tree holds the final moves and the
   result, stays blue, nothing can be played. The strips show the result.
   **Analyse** opens a copy as a played game on an analysis board
   (`Trees.open`, so at most 10, the usual message when full). The desktop
   keeps today's behavior (the tree becomes a played game in the list)
   until its Windows pass: an option of `AnalysisState` set by the
   Android app.

7. **The tabs during play.** Explorer, Wikibook and Notes work on the live
   tree (today each says it is off in a live game); Notes as in analysis.
   The engine and Ask AI stay off. This is shared code, so the desktop's
   tabs change too, which is the same rule.

## To check

- `./gradlew :shared:jvmTest` (`CorrespondenceTest`, `HttpTokenApiTest`,
  `LichessPlayTest` unchanged and passing)
- `./gradlew :desktopApp:compileKotlin`
- On the phone, with a Lichess token: the boards list shows Ongoing games;
  the list shows the games, your turn first; a tap opens the play screen
  (blue, no bar, strips, e4/Book/W/Notes); a move waits for Send, Take
  back removes it; Send reaches Lichess; ← and the back gesture return to
  the list; the playing board appears in the boards list; Offer draw and
  Resign ask first; an opponent's move arrives while the app is in front;
  leaving the app and coming back updates the list and the board; a game
  that ends stays on the playing board with its result, and Analyse opens
  it as an analysis board (or says to close one when 10 are open).
- On the desktop, later (Windows pass): play still works on the new
  connection code.
