# TODO

**Resume here (2027-01-02), branch `geronimo`:** a server of Aio64's own, to
sync the notes in place of GitHub and later to review games. Read
aio64-server-design.md first: it holds every decision.

- **Done:** the edits to a note and their merging (note-edits-plan.md;
  `TextEdit.kt`, `NoteMerge.kt`), tests passing. Nothing uses them yet.
- **Next:** the plan of the server with the notes, the design's step 2, in
  `claude/active/`, and its approval before any code. First, the design's open
  questions, asked to the developer **one at a time**. The one asked and not
  answered yet: how the connection is protected on the local network.
  Recommended: encrypted, with a certificate the server makes for itself, whose
  fingerprint the app learns at pairing.
- **Ready:** the temporary server has Debian under WSL, reached with SSH. Not
  done yet, and needed before the server is tried there: Debian staying up
  without a terminal open, and its being reached from the phone.
- **Until the server replaces it, GitHub stays as it is** in the app, with Save
  and the three lists: no work on them. Export and drafts were planned and
  dropped.

**Before that (2026-12-29):** notes by position, saved on
GitHub (notes-by-position-plan.md, which replaces game-notes-plan.md). Steps 1
to 4 are written and on the phone, being dog-fooded there. The syncing is being
replaced by one look an hour (notes-github-check-plan.md): all written, to be
tried. Next, in this order:

1. Ask the developer for the rest of the list of things to fix, kept on paper;
   the first item (Restore and the trash) is done, the second (Proofread in
   place of Draft and Fair copy, proofread-plan.md) written, being tried; the
   third (plain text notes, moves in brackets checked, move-lines-plan.md)
   done, tried on Windows and Android; the fourth (Calculation, trying moves
   in an ongoing game, and no Explorer clicks there, calculation-plan.md)
   written, to be tested and checked by hand; the fifth (a table of the main
   lines in the Explorer, ECO's style, explorer-lines-plan.md) written, to be
   tested and tried. For the exporter, the other repository:
   notes without `draft`, moves in brackets, plain text to be escaped, line
   breaks kept, `+-` with a hyphen or a true minus.
2. Check on Windows (`./gradlew :desktopApp:run`): connecting with a GitHub
   token (Settings, Notes on GitHub), a note from the phone to Windows and back,
   Delete and Restore, the editor's row (Discard, Save), and
   the engine's lines gone while it is paused, the board staying the same size.
3. The first pull request in `chess-notes`, `notes` into `main`, squash-merged;
   then save another note: Aio64 must make the branch again, and no note may go
   to the trash.
4. Merge `geronimo` into `main`.

**The Chess Zibaldone** (developer, 2026-12-30), the book made from the notes by
the exporter, is being designed. The first step, variations in the notes' lines
of moves in Aio64 (note-variations-plan.md), is done. The exporter's design is
settled (zibaldone-design.md), and its work goes on in a repository of its own,
`chess-scriptorium`: nothing left to do here.

Not confirmed: Settings' repository field no longer selected by itself on
return to the app before a token is there (seen once on the phone, then fixed).
The tests last passed before the engine's lines were hidden (layout only).

**Earlier (2026-12-23), branch `flavio`.** The dog-fooding list of
2026-12-23 is exhausted; everything below is pushed. Done that day, each
with its plan (to move to `done/` once the developer confirms it):

- Game over on the board: a dialog, then the board turns to analysis and
  Back goes to Finished (game-end-plan.md).
- Raise line and Delete from here dropped (drop-raise-delete-plan.md).
- Game review as a seventh symbol, after Ask AI, blank on live boards; not
  implemented yet (review-tab-plan.md).
- Start on Ongoing; coming back keeps the place (start-on-ongoing-plan.md).
- Chess.com aborted games skipped; the sync summary names unreadable games
  (unreadable-games-plan.md).
- Sending: the pressed button reads "Sending…" until Lichess answers; a
  dialog only on failure (timeout 10 s, no connection, refused), Close
  takes the move back (sending-dialog-plan.md).
- Opening a game no longer freezes the desktop for seconds: streams are
  closed off the UI thread, disconnecting first (stream-close-plan.md).
- Lichess seeks: a page under More, on both platforms (2026-12-24,
  seeks-plan.md); the first one posted was accepted. Being dog-fooded.

**Open (2026-12-23):**

- Watched bots, live games of Lichess bots (2026-12-24,
  watch-bots-plan.md): all written, the Bots page and the board tried on
  the phone. To try: step 4, Stockfish on a game between bots while reviews
  wait.
- Signalling that a game has ended: settled for version 1 (developer,
  2026-12-24), the points in the two strips are enough, beside the dialog
  of an ongoing game (game-end-plan.md) and the title of a bots' game. To
  see once: a bots' game ending while watched. An idea for later, not
  decided: a badge on each king's square.
- Game review version 1: implemented and tried on the desktop
  (game-review-plan.md, its Progress section); constants to tune by
  dog-fooding.
- Reviews do not end on the phone when the app is out of sight: Android
  stops the app to free memory. Written and in use on the phone
  (2026-12-25), some checks still open: a foreground service while games are queued, a dead
  Stockfish started again, the hash fixed at 64 MiB, reviews always on two
  threads (one was too slow) and in two passes, depth 16 then 20, the
  second only where a symbol is at stake, WDL gone (the bar and the reviews on Elo's
  formula), no notification for a completed review
  (review-service-plan.md, "To check").
- Reviews are interrupted, they never fail: any trouble with Stockfish means
  a fresh one, and the review resumes. Approved and written (2026-12-25,
  review-interruptions-plan.md); the tests pass, being dog-fooded.
- Review again, when the rules have changed since a game's review, and no
  review without a move by each side: written, first tried by the developer
  (2026-12-25); the plan's checks are still open (review-again-plan.md).
- To do after it (developer, 2026-12-25): review levels, by depth alone.
  Pass 1 / pass 2: 16/20 (today's only level), 18/22, 20/24. Proposed, not
  settled: one button, "Review deeper", going one level up, offered only for
  a review made with today's rules.
- Finished games marked as studied, a checkmark in the list and in the
  board's title: approved and written (2026-12-25); the tests pass, being
  dog-fooded (studied-games-plan.md).
- TV in place of Bots: any Lichess account can be watched, Stockfish only
  between bots; "monitored" and "watched" accounts. Approved and written
  (2026-12-25, tv-plan.md); the tests pass, being tried on the phone.
- Open on Lichess or Chess.com in ☰, and no greyed items there: approved and
  written (2026-12-25, open-on-site-plan.md); the tests pass, being
  dog-fooded. The engine's chip on TV with a person playing: settled, the
  greyed empty box, as wherever the engine is off (hide-eval-bar-plan.md).
- Move sounds: done (2026-12-31, move-sounds-plan.md), the knock steady on both
  platforms (developer).
- The Ongoing list follows the game on the board at once, and a move seen there
  is never notified: approved and written (2026-12-30,
  list-follows-board-plan.md); tests to be run, to be tried.
- A notification for a new game as Black, before White's first move: approved
  and written (2026-12-30, new-game-as-black-plan.md); tests to be run, to be
  seen when a seek is accepted.
- The lightbulb greyed out on the Analysis board, and a last tab of their own
  for the finished games: approved and written (2026-12-30,
  anonymous-bulb-plan.md); tests to be run, to be tried.
- No evaluation bar while the engine is off, paused or reviewing, and its
  chip greyed out and empty whenever it is off: approved and written
  (2026-12-25, hide-eval-bar-plan.md); the tests pass, being dog-fooded.
- Ask AI borrows the engine from the reviews, and has a paused one analyze
  the position: approved and written (2026-12-25,
  ask-borrows-engine-plan.md); the tests pass, being dog-fooded.
- Aborted games noticed on TV and on the playing board, and notified: approved
  and written (2026-12-25, aborted-games-plan.md); the tests pass. To be seen
  when one happens, which cannot be arranged (developer): it holds up nothing.
- When Stockfish is updated (its version, its network, or an option that
  changes how it plays or scores): a second version number, the engine's,
  beside the rules' (developer, 2026-12-25). Stored with each evaluation and
  each review, 1 for all those made so far. A review is outdated when either
  number is older than today's; "Review again" reuses only evaluations of
  today's engine, so it is just slower after an update. Nothing is cleared:
  a new evaluation replaces the old one of its position. Not for depth
  (stored with each result), threads or hash. Not written yet.
- Android notifications pop up: `IMPORTANCE_HIGH`, then no message
  category. The app's settings allow pop-ups. alfiere posts the same way
  (high importance, no category), and under Do Not Disturb it shows in
  the shade without sound or pop-up, as Aio64 did: Android's own Do Not
  Disturb behaviour, no code change (the category stays out). The one
  notification that seemed hidden entirely was probably cancelled by the
  app (no longer your turn, or the game opened). Confirmed (developer,
  2026-12-23): with Do Not Disturb off, a notification popped up
  (notifications-plan.md can move to done/ once the questions below are
  settled).
- Notifying while the app is in front: keep posting, or post nothing (the
  list and the badge already tell)? Asked, not answered.
- The notification icon's thickness: the developer judges on the phone.
- Accuracy, in the Finished list and the Review tab: approved and written
  (2026-12-26, accuracy-plan.md; the definition in accuracy.md); being
  dog-fooded. A game reviewed before shows "--" until it is reviewed again. To be
  settled by experience: `HALF_LOSS`, 0.10 now.
- Windows: quit on session end (found 2026-12-23, upgrading the MSI with
  Aio64 in the tray). The installer's "Files in Use" dialog, and signing
  out, ask the app's windows to close, and the X now only hides to the
  tray. Handle the session-ending message as a real Quit (Stockfish
  stopped, session saved), so "Close the applications" works. Proposed,
  not yet approved (tray-plan.md).

**Earlier (2026-12-22), branch `flavio`.** `ettore` is squash-merged
into `main`: landscape for tablets, the Windows pass (Windows is the tablet
held sideways), the old desktop screen removed, and Windows notifications
mirroring Alfiere (toasts, a scheduled `--check` every 15 minutes, dev and
release channels, the WiX MSI built with
`-Paio64.release :desktopApp:packageWixMsi`).

Now: dog-fooding, on the phone and with the installed Windows release.
Then game review (game-review-brainstorm.md).

**In progress (2026-12-22): the navigation redesign on the phone**
(navigation-redesign.md, plan in navigation-redesign-plan.md, its
"Progress" section for what changed along the way). Steps 1 to 6 done and
tried on the emulator (`Medium_Phone_API_37.0`, set as `aio64.avd`): bottom
tabs Ongoing, Finished, More; one board of each kind, the Analysis board
reached from More (analysis-tab-plan.md); About as a screen; the games
at a position tab dropped. Then, written and not yet tried: notes, one per
game (game-notes-plan.md); "Fake Stockfish" on the emulator's debug builds
(fake-engine-plan.md). Step 7, the
design doc's acceptance criteria, is dog-fooding in daily use, not a
five-minute check (developer). Once they hold, move both documents to
`done/`. The desktop got the same screens in the Windows pass.

**Done (developer, 2026-12-22): a personal developer signing key.** Made
with keytool (PKCS12, RSA 4096, alias `aio64`), kept in the gitignored
`data/keys/` and named in `local.properties`; the developer keeps a
private backup with its password. The phone's app was uninstalled once
and installed signed with it. Every other setup that installs on the
phone needs a copy of the key and the same four `local.properties`
entries. Still open: whether alfiere uses it too.

**Decided (developer, 2026-12-22): the real engine is checked on the
phone only.** The emulator (x86_64) cannot run Stockfish: Stockfish 19
publishes Android builds for ARM only, and its official Linux x86-64
build was tried on the emulator and does not run (dynamically linked:
Android has no Linux program loader). Building Stockfish with the NDK for
the emulator was judged not worth its build machinery. The emulator's
debug builds get "Fake Stockfish" instead (fake-engine-plan.md), for the
engine's screens and lifecycle.

**To check (2026-12-22), on the emulator with Fake Stockfish, then on
the phone: the engine runs only while an analysis board is shown.** A list, More, Settings or About stops it
(stopped, not frozen); back on the board it starts again on the board's
position. The play board never runs it (fair play, as before). Covered by
BoardHiddenTest; the desktop is unchanged.

Postponed, hard and unclear (developer, 2026-12-21): search of notes and
positions, the Chessable-like repertoire slot and its EPUB (below).

Done on 2026-12-02: score badges (eval-badge-v1.md) and the evaluation bar
(eval-bar-v1.md) on the desktop; Android restored (android-restore-v1.md:
`./gradlew :androidApp:installDebug` installs on the connected phone,
`./gradlew emulator` starts the emulator; `androidRun` removed
2026-12-19, unnecessary); Stockfish on the phone
(android-stockfish-v1.md, done: the official ARM binary as
libstockfish.so; the emulators have no engine, by decision); the portrait
layout's first version (portrait-layout-v1.md, still active).

**Order settled** (developer): portrait first, then landscape on Android,
and Windows follows for free: one landscape layout shared by Windows and
Android, differences by size not platform (portrait-layout-v1.md, "Order
of work"). Three steps (2026-12-19): portrait only, with landscape disabled
on the phone; then landscape, tested on the phone one feature at a time;
then the Windows pass.

**Done (2026-12-19): the launcher icon on Android**
(android-icon-v1.md), and no border on the icon, on both platforms.

**Done (2026-12-19): the session on Android**
(android-session-v1.md): the open trees saved and restored.

**Done (2026-12-19): settings on Android** (android-settings-v1.md):
Engine, Accounts (android-accounts-v1.md), Lichess Token
(android-token-v1.md) and Explain.

**Done (2026-12-19): Explain with any OpenAI-compatible URL, never a key**
(explain-any-url-v1.md), the model chosen from the server's list
(explain-models-v1.md). The experience is right; a small local model
(Qwen3) does not understand chess, only a frontier model would.

**Done (2026-12-19): "Share question"** to an AI app on the phone, "Copy
question" on the desktop (share-question-v1.md): the way to a frontier
model without a key.

**In progress (developer, 2026-12-19): Android tab by tab,** then the ☰
menu item by item (portrait-layout-v1.md). Moves, Engine, Explain and
Explorer are done; how a played game ended (Moves tab) is to be checked
once the games database is on the phone.

**Done (2026-12-19): the Explorer and its book of games people played**
(explorer-book-plan-v1.md; design in explorer-book-desiderata-v1.md).
Left: the Polyglot book tried with lichess-bot, when the developer has
time.

**To check (2026-12-20): the depth shown when returning to a position**
(engine-depth-on-return-v1.md): implemented; run the tests and try it on
the phone.

**Done (2026-12-21): Stockfish frozen while the app is hidden**
(engine-freeze-in-background-v1.md): checked on the phone by the
developer. The same on Windows waits for its pass (below).

**In progress (2026-12-20): a second tour of the tabs on the phone**
(portrait-layout-v1.md). The PGN tab is done for this round: its symbol is
"e4" in calligraphy; "Share PGN" in place of Copy PGN in the ☰ menu is
decided, not implemented. User comments were considered again and not
planned: first they would need a place to be kept. Ongoing games' symbol
is now a postcard. The Engine tab: nothing to change. The Explorer: the
average rating dropped, from the book's format too; nothing to add. The
Wikibook: implemented (wikibook-plan-v1.md) and working on the phone.
Explain is replaced by Ask AI, a question handed to an AI app, the local
model removed (ask-ai-v1.md: works on the phone; then simplified, without
placeholders or settings: to be tested).

**To check (2026-12-20): the Wikibook in Aio64, a new feature**
(wikibook-desiderata-v1.md, wikibook-plan-v1.md, "To check on the phone"),
in portrait only.

**To resume:** the Wikibook's checks, if not done yet; then the rest of the tour, up to Finished games, whose first question is
still open: what it is for on the phone, looking over a
game just played, searching the whole history, or both. One question at a
time.

**Next, in this order:**

1. **Finished games: the games database on Android** that uses the
   accounts, design first
   (the desktop's database code does not run there as it is). Suggested
   steps: storage, sync, Finished games, the position filter. To ask the
   developer: what it is for on the phone, how many games, sync by tap only
   or also at start, what a row shows, everything offline.
   **The position filter** (developer): the Explorer does not know about
   your own games. Finding those that reached a position becomes a filter
   in Finished games, "Reached the position on the board", combined with
   the other filters. The database can already search by position
   (`gamesAt`), but no screen uses it until then, on the desktop either.
2. Ongoing games: playing on Lichess. Today the tab says "No Lichess
   token" even when one is set.
3. The ☰ menu. Found: Find player always ends in "Profiles are not
   available"; Game review only says it is not implemented.
4. Copying.txt in the APK (android-stockfish-v1.md).

**Sign in with ChatGPT: after the Windows pass, not before (developer,
2026-12-21).** The wish: the AI remembers every question and every
answer. Settled so far: OpenAI's people have said publicly that ChatGPT
plans may be used from third-party open-source tools (OpenCode, Pi), with
the same sign-in as Codex CLI; not contractual, but the developer expects
it to last. Never an API key. The conversation cannot live in the ChatGPT
app: Aio64 keeps the questions and answers and sends the history with each
question. If OpenAI withdraws, sharing to an AI app stays. Everything
settled and open so far, phone and desktop, a chat history, Aio64's own
MCP client and compacting: ai-chat-desiderata-v1.md.

**Done (2026-12-21): notes on positions, v1, on the phone**
(position-notes-plan-v1.md; design in position-notes-desiderata-v1.md,
written with Claude.ai). Left: the notes server after the Windows pass;
the desktop's Notes tab in the Windows pass (its PGN tab shows no
marks until then); search, tags, similar positions later. It settles two
decisions below: notes are the one exception to "not a database", and
they are not PGN comments (never in the PGN).

**Postponed, to design later (developer, 2026-12-21): a Chessable-like
repertoire slot.**
A fixed slot in the boards list, built from the notes, with an open
design. Settled in the discussion: the worry behind "Search notes" was
text typed once and never found again, since a note shows only at its
position; the repertoire is what lets it be found. It resembles a PGN but
cannot be one: notes belong to positions, so transpositions make a graph
of positions joined by moves, not a tree (exporting to other apps would
repeat the transposed parts). Reading it is the core; drilling, as
Chessable does, is a separate question. Themes for search come from game
review, not from tags typed by hand. The boards list has no room left
(8 boards and three fixed entries fill the phone's screen): a fourth
fixed entry means 7 boards, or a list that scrolls. Search notes was
dropped from ☰ meanwhile.

The problem the other apps do not have: orphans, notes at positions
reached any way at all (a pasted FEN, a deep analysis), with no path from
the start. Ideas, not decided: record the board's moves with each new
note; find a path for old ones in the games database or the book; link
notes one move apart to each other; keep the rest in an "Unlinked"
chapter, never hidden.

**An EPUB, one page per position** (developer, 2026-12-21), a way around
the graph: a diagram, the note, links forward ("after 3...Bb4, see page
57") and back ("reached from pages 12 and 40"); transpositions are two
pages linking to one, an orphan is a page only the index reaches. Pages in
opening and move order; an index by opening, later by theme. An EPUB is a
zip of small XHTML pages with SVG diagrams: shared code, no new library,
the same on phone and desktop, read in any e-book reader without Aio64.
No PDF: never printed (developer).

**No desktop app checks until the Android work is complete (developer,
2026-12-19).** Plans ask only for phone checks, `:shared:jvmTest` and
`:desktopApp:compileKotlin` (compiles, opens nothing). To check on the
desktop afterwards:

- the session is still restored at startup (SessionStore moved to the code
  shared with Android, android-session-v1.md);
- Settings > Engine still works and settings are kept (the panel and
  SettingsStore are now shared, android-settings-v1.md); unticking
  Infinite returns to the previous depth;
- Settings > Accounts: adding still checks the site (shared code now), and
  accounts are ordered by site, then name, there and in All Games
  (android-accounts-v1.md);
- Settings > Lichess Token: the saved token still works; setting one uses
  shared code now, and refuses extra permissions (android-token-v1.md);
- Ask AI (ask-ai-v1.md): Copy, and the arrow
  keys, which are the editor's while typing and the board's otherwise;
- the Explorer: the new book's moves, and no longer your games
  (explorer-book-plan-v1.md);
- the tabs: PGN, Explorer, Explain, Finished games, Ongoing games; the
  longer names must fit in a small window (portrait-layout-v1.md).

**For the Windows pass:** "Get token from Lichess" on the desktop instead
of pasting, with the browser answering to a local address; "Remove token"
becomes "Revoke token" and revokes it on Lichess; the same explanation as on the phone
(android-token-v1.md). Stockfish frozen and continued instead of stopped
and searched again from depth 1, as on Android
(engine-freeze-in-background-v1.md): Windows has no `SIGSTOP`, so
`NtSuspendProcess`/`NtResumeProcess` from `ntdll.dll` through the Foreign
Function API (no new dependency); what triggers it there (a minimized
window?) is to be designed.

Working with the phone: screenshots with
`adb exec-out screencap -p > data/tmp/portrait.png` (`data/` is gitignored), then
ask Claude to read the file. The debug-build "16 KB alignment" dialog on
install is a known warning (android-stockfish-v1.md).
Still open on Windows, not blocking: "50+ ongoing games" when Lichess
cuts the list off (ongoing-50-plus-v1.md: planned, not implemented), the
Explorer during live games (below), game review (postponed), keyboard use, a Board section in
Settings.

**Decided (developer, 2026-12-01): game review is postponed** (the
brainstorm below stays in game-review-brainstorm.md, to resume later).
**Decided (developer, 2026-12-19): Aio64 generates the Explorer's book
itself, from any PGN file**, in Polyglot format and in its own
(explorer-book-desiderata-v1.md), before the Explorer's screen. This reverses the decision of 2026-12-01 (generated by Fattorini,
generation here deprecated).
**Postponed (developer, 2026-12-01): the Explorer during live games.**
Today it is entirely off. Discussed, not decided: show the opening name;
list the legal moves leading to named positions (Lichess's opening list,
human theory, ordered by ECO then name), never the engine book's moves,
since membership alone leaks the engine's choice; your own games only
if Lichess's correspondence rules allow databases (to verify).
**Distribution settled (developer, 2026-12-18): no releases and no
support**, the same philosophy as Alfiere: a personal tool, shared as it
is.

- Whoever wants Aio64 builds it from the source code, on Windows and
  Android alike. No APK and no MSI is published; the MSI task stays, for
  one's own builds.
- WinGet, the Microsoft Store and other app stores are not a goal.
- Development only: work on branches, squash-merged into `main`.

**Done (2026-12-01): Lichess correspondence play**, steps 1 to 9 of
correspondence-plan-v1.md, design in correspondence-v1.md: the Ongoing
tab, live games (only played, every action confirmed, restored after a
restart, fault tolerant with a Gmail-like reconnect), profiles in a
popup from player names; opening names on the PGN tab too. Both
documents moved to done/ (2026-12-01). No end-of-game
notifications (decided 2026-12-01: the app's state says it). Find
player done (find-player-v1.md): the app menu's search, Lichess
suggestions, titles colored (BOT apart).

**Earlier (2026-11-24, postponed since): game review brainstorm, in
game-review-brainstorm.md.** Branch `corrado` (the previous milestone is
squash-merged into main). Settled so far: the starting features (move
classification, move explanation by rules, ACPL, strict accuracy, the
best move's line as a variation, which needs its own design) and the
nine move classes with their symbols (`*` for miss; no book class;
forced moves unannotated; both sides classified). Next, in the
brainstorm: the review effort setting (ideas listed, not yet
discussed), then each class's exact definition. Deferred: forced moves
and accuracy. Other candidates are below (keyboard-only use, Board
section, book expansion, small polish).

**Earlier (2026-11-24): All Games UX first (developer feedback),
done: one games database (one-games-db-v1.md), the opponent dropdown
(opponent-dropdown-v1.md), From and To date pickers (Material 3, local
time zone, weeks from Monday, no typing mode, Today button), and every
other filter as a checkbox menu (draft with OK and Cancel; All, None,
Invert, "only"; filters hold sets, empty meaning any). Next: game review
(R8), design first; its button is a placeholder in the controls row. Done meanwhile (developer, 2026-11-24): two-line game
rows, sync status with totals and last sync time, Raise removed (a
played game's main line is always the moves played), Copy FEN in the
controls and Copy PGN in the PGN tab (Share later, at the Android
milestone), the Seven Tag Roster in written PGN, and limits: at most 10
accounts, each keeping its 5,000 most recent games (about 3 to 4 KB a
game; 50,000 would be up to 2 GB for 10 accounts). After that,
item 3 of the design order, game review (R8), design first. Embedded Stockfish (Windows) and the engine book
are done.**

- Done (2026-11-24): the ⋮ app menu (Paste PGN or FEN, Settings, About;
  app-menu-about-v1.md), Settings sections in a side column, and Paste
  PGN or FEN (paste-fen-pgn-v1.md: one game only, legality check,
  pasted trees named "PGN"/"FEN" at the front, tree menu grouped and
  sorted, numbers without gaps, renames shown on close), and the
  Lichess-style board input. Milestone squash-merged into main
  (2026-11-24); work continues on the branch `corrado`.
- **To do: a Board section in Settings**, design first; a big feature,
  only noted for now (developer, 2026-11-24). Candidates to weigh: board
  colors and piece set, show legal moves on or off, show the last move,
  coordinates, move input (click, drag, or both), animation, sounds.
  The board's behaviour now follows Lichess and Chess.com (press
  selects and shows targets, one gesture for click and drag); the
  section would make parts of it optional, not change the default.
- **To do: keyboard shortcuts**, design first. The goal is the whole app
  usable without a mouse, not a few convenience keys: either very good,
  or nothing (developer, 2026-11-24). So the design covers every
  screen and action: moving pieces from the keyboard, the tree menu,
  the tabs, All Games and its filters, Settings, the dialogs, visible
  focus throughout. Check what already works,
  then a design with the full key list. Candidates: Left and
  Right to step through moves, Home and End for the start and the end,
  Up and Down for variations, Ctrl+V to open the paste box, F to flip;
  where they apply (not while typing in a text field), and whether the
  ⋮ menu lists them.

- Name decided: Mentes became **Aio64** ("aio" is Italian for tutor:
  Aio64 helps you analyze with Stockfish, and AI when available); the old
  MCP server Aio64 became **Mcp64** (done in its repository). Rename
  plan: rename-to-aio64-v1.md.
- **Rename status (2026-11-24):** step B done and verified (tests pass,
  installer built with the generated `.ico`). What changed: package `io.github.cigizeta.aio64`,
  Gradle names, `aio64.dataDir`, `%LOCALAPPDATA%\Aio64`, credential
  target `Aio64/ExplainKey`, window title, User-Agent, README and
  active docs. The Zobrist seed "MentesZb" stays (only its comment
  changed). Directories moved by the developer.
- Icon (2026-11-24): new icon designed with Claude.ai, in `assets/`:
  `aio64-icon.svg`, a single file drawn on a 16-unit grid with declared
  size 512 (the window loads it at that size and Windows only scales it
  down, staying sharp; other sizes are rendered from it). A 2x2 board with a slanted "6" and an
  accented "4", shapes only (Skia drops SVG text): beige board,
  near-black 6, brown 4. No border since 2026-12-19, to match Android,
  where each launcher cuts the icon to its own shape.
- The desktop window uses `aio64-icon.svg` (Main.kt);
  tried by the developer, better than the old logo, which was deleted.
- Platform icons (2026-11-24, rename-to-aio64-v1.md, "Icons"): the
  installer's `aio64.ico` is rendered at build time by the `iconGen`
  module (`generateIcons` task, as in alfiere), never committed; the Android layers `aio64-icon-android-background.svg`
  and `-foreground.svg` are translated by hand into the Android module's
  drawables (android-icon-v1.md).
- Decided (2026-11-24): the light-theme icon (now `aio64-icon`)
  is used everywhere; it reads well on both the light and the dark
  taskbar, so the app does not follow the Windows theme. The dark
  variant was dropped.

**Earlier (2026-11-17): the goal of Aio64 has changed.** Start
from mentes-desiderata.md: a free, phone-first (Android, Windows too)
analysis and game-review app for the developer, AGPL-3.0-only, with
game review without AI as the research core. It supersedes the v1
direction below where they disagree (its "What changes from v1" lists
how). Discussion only so far: no design, no plan yet.

- Done (2026-11-24, first step of the no-API-keys rule): the API key
  field is gone, a saved key is deleted from the Credential Manager at
  startup, and Explain accepts only a base URL on this machine
  (localhost, 127.0.0.1, [::1]); remote URLs are refused in Settings and
  on every request. Sign in with ChatGPT is still to come.
- The Explain plan (mentes_explain_no_api_keys_plan.md) is superseded by
  explain-desiderata-v2.md (2026-12-19), except for Sign in with ChatGPT,
  if it is ever done.
- The SCID brainstorm (item 2 below) is dropped.
- Desiderata settled (R1 to R18, Non-goals); deferred details are in
  its "Open questions" (caps, book format, review details, phone
  depth, legal checks).
- Workflow (R18, revised 2026-11-24): all features on Windows first,
  with code in `commonMain` behind small platform interfaces; Android
  last (layouts, inspired by Chess PGN Master, plus Android-only
  plumbing), run on the phone by cable. Restoring the Android module
  (drop-android-v1.md) is the last milestone, not the first.
- Done (2026-11-24): Explain per position (explain-per-position-v1.md,
  in `done/`): the pane shows only the board's move's answer, one
  request at a time. Also done: drawn tree-row icons and count badge,
  the window icon rendered with Skia (no deprecated API).
- **Design order (developer, 2026-11-24):** 1. embedded Stockfish
  (stockfish-embedded-v1.md and stockfish-embedded-plan-v1.md: Windows
  done 2026-11-24; the phone part waits for the Android milestone), 2.
  the master book replacing v1's master database (master-book-v1.md and
  master-book-plan-v1.md, in `done/`: done 2026-11-24, book 1 pinned,
  8,192 entries; the Explorer is one screen, the book's moves with
  evaluations then your most recent games at the position, no move
  statistics; expansion designed in part, book-expansion-v1.md, open
  questions pending), 3. game review (R8), next. Each:
  design, one question at a time, then a plan in `active/`, then
  implementation after approval.

Former direction (developer, 2026-11-12): v1 is a Windows desktop app with
trees, live native Stockfish, Explain through any OpenAI-compatible
endpoint, your synced Lichess and Chess.com games (All Games,
Explorer), and a master database built from PGN by a Gradle task. To
resume, read this file, then mentes-v1-design.md.

## Status (2026-11-12)

- Design agreed: mentes-v1-design.md (no open points).
- Plan approved (2026-11-12): mentes-v1-plan.md. Step 0 (clean up)
  done (2026-11-12): the app shows the board alone. Step 1 (data
  folder, settings, Credential Manager) done. Step 2 (trees, PGN) done.
  Step 3 (board column) done; layout revised to board left, tabs and
  Explain right (mentes-v1-design.md, "Layout"). Step 4 (session
  restore) done. Step 5 (engine, found-engines list in Settings, depth
  box, Raise, close confirmation) done. Step 6 (Explain: streaming,
  Markdown, DeepSeek-style thinking block) done, tested with local
  Ollama qwen3:8b. Step 7 (account databases,
  Lichess and Chess.com sync, Settings as an in-window tabbed screen
  without Save, Explain as the last tab) done. Step 8 split in two:
  8a (positions by Zobrist hash, All Games list and filters, open a game
  in a tree) done. 8b (Explorer: Master | Personal, no color
  distinction, opening names) done and pushed.
- Version: frozen at 3.1.4 forever (developer, 2026-12-18;
  mentes-v1-design.md, "Version").
- Database formats: only the current one is known to the code. After a
  format change, the developer deletes `data/accounts/` and syncs again
  (no versions, no migration, no stored source records).
- **Step 9 split** (superseded 2026-11-24: the master database is
  removed, replaced by the engine book, master-book-v1.md): 9a (build tasks) done and committed. 9b
  (Explorer's Master source) done.
  - 9a: MasterBuild.kt; tasks `buildMaster` / `appendMaster`, file
    passed with `--args` (Git Bash `/g/...` paths accepted). Resumable
    phases: load, positions, indexes (one covering index ordered by
    position then stronger player's rating), stats (Mcp64-style move
    totals for positions with 50+ games). Ctrl+C safe; re-run the same
    command to resume.
  - Source: the developer's full Lumbra OTB 2400+ collection (.zst),
    outside the repository; its location is never written here.
  - Measured (2026-11-12, full build from scratch): 863,787 games, about
    72 million position rows, 144,455 moves in frequent positions;
    20:41 in total, stats read about 2 million rows/s (about 35 s);
    `data/master.sqlite` is 4.9 GB. Load alone measured earlier at
    1,600-2,200 games/s; resume skip works. Per-phase split of the
    other phases not recorded.
  - 9b done (2026-11-12), tests pass and checked in the app: MasterDb
    (query-only connection, since the file stays in WAL mode), Explorer
    Master source, master game rows, `openMaster` with tree reference
    ("master", duplicate key in hex), slf4j-nop at runtime.
  - Checked: appendMaster with the same file skips everything (by file
    name; a renamed copy would be reloaded, its games skipped as
    duplicates).
- Step 10 (packaging) deferred (developer, 2026-11-12): the master
  database cannot be shipped. Proposed decisions kept in
  mentes-v1-plan.md, step 10. So the v1 plan is complete as far as it
  goes.
- Done (2026-11-12): game-rows-v1.md (in `done/`), one neutral row in
  all game lists, your result as a colored square. Long-term direction
  recorded in mentes-v1-design.md, "Game rows": Aio64 becomes a
  general chess database; your games will be imported like any others.
- **Superseded on 2026-11-17 (see the top of this file):**
  nothing in progress. Next, chosen by the developer (2026-11-14):
  - **1. Explain without API keys** (developer, 2026-11-14, branch
    `barnaba`): Aio64 never accepts an API key, free or metered, since
    an app given to the world must not be able to financially ruin its
    users. Explain uses Sign in with ChatGPT (plan usage) or a model on
    this machine only (127.0.0.1 or localhost, no key). Spec:
    mentes_zero_api_key_authentication_llm_integration_spec.md. Plan
    drafted: mentes_explain_no_api_keys_plan.md, under review.
    **Paused (2026-11-14):** Claude asks the developer the plan's
    pending decisions 4 to 9, one question at a time (decisions 1 to 3
    answered, recorded in the plan). Then update the plan and implement
    after approval. Before step 1: the developer deletes the old
    `Mentes/ExplainKey` credential manually. Dropped: free-key endpoints (Google AI Studio, OpenRouter),
    since such keys can move to paid billing.
  - **2. Then brainstorm the future of Aio64:** how to make it
    competitive with SCID-like apps. Discussion first, no plan yet.
  Other candidates, not chosen:
  - Stockfish download: superseded (2026-11-24), Stockfish is embedded
    (stockfish-embedded-v1.md).
  - Optional: give the "where" column of game rows less width if long
    player names are cut too often.
- Explain pane headings made smaller (2026-11-12): `#` renders as
  titleMedium.

## Earlier status (2026-11-07)

- Done on Windows, committed, and carried over: module split (shared,
  desktopApp, androidApp), chess rules with perft tests, cburnett board,
  game screen with local move input.
- Superseded: the Lichess correspondence client (token, ongoing games,
  playing, seeks).
- **v1 is analysis only, no database** (roadmap-v1.md, "v1"): board from
  the initial position, live engine, moves with variations, an Explain
  button (no chat). No FEN input and no tabs for now. Design in
  analysis-screen-v1.md.
- **Next: review v1-plan.md** (draft, 2026-11-07); implement only after
  approval, step by step.
- Before designing the database: try En Croissant hands-on.

## Housekeeping

- Moved (2026-11-12): m1-token-and-games-v1.md to `archived/`
  (superseded), m2-chess-core-and-board-v1.md and drop-android-v1.md to
  `done/`.

## Later

- **An evaluation at the end of each line of the Explorer's table** (developer,
  2026-12-29; explorer-lines-plan.md), as ECO's last column, computed by
  Stockfish when the book is made from the PGN. Proposed, not settled:
  - never shown in an ongoing game, nor in its Calculation: it would be engine
    help, even computed in advance;
  - Aio64's own book only, not the bot's Polyglot one. It changes "no engine
    judges the book" (explorer-book-desiderata-v1.md, 2026-12-19);
  - one evaluation for each move in the book (177,274 at a minimum of 10
    games): about 6 hours at one second each, eight at once; resumable; about
    350 KB more, and a new format version;
  - symbols from the score, for either side: `=` below 0.3, then slightly
    better, from 0.7 better, from 1.5 winning;
  - "unclear" (`∞`) by an algorithm (developer's idea: a balanced position with
    few draws). First rule to try: the score near zero, and the book's games
    from there drawn clearly less than usual, with enough of them (100?) for the
    share to mean something. Not Stockfish's own draw chance: it comes from the
    score and the material, so in the opening it says nothing more than the
    score. Leela's would, but it is a second engine.
    If that marks the wrong lines, a second signal: a score that changes from
    depth to depth. So the search keeps the scores of its last depths, or it
    would have to be run again. Dearer: only one good move, several in a row.
    To be judged on known lines: the Poisoned Pawn Najdorf (6. Bg5 e6 7. f4 Qb6)
    yes, the Exchange French (3. exd5) no. Before any search, compare their
    draws in the Explorer's list;
  - the room, tried on the phone with `+-` in every row: it fits beside six
    columns, about 12 dp (measured from the font), at the right end, midway
    between White's move and Black's. It gets its space first, the moves share
    the rest: with a larger font, a column fewer rather than no evaluation.
    Hidden, its space goes to the moves;
  - winning is written with a true minus (U+2212), not a hyphen: `+−` and `−+`
    (developer), as the note editor's buttons type it.

- Distribution (decided 2026-12-18, see the top of this file): no
  releases and no support; build it yourself. Aio64 is
  free, with no income of any kind, and no money is spent on it: no
  certificate, no paid signing service (developer, 2026-11-12), so the
  MSI is unsigned.

- **If Aio64 ever went to the Microsoft Store** (remarks of 2026-12-23,
  for a possible future; the Store is not a goal today, see Distribution
  above). It would ship as an MSIX package, not an MSI:
  - no installer dialogs at all (the MSI's banner and Welcome artwork
    exist only for the MSI);
  - updates downloaded in the background and applied when the app exits,
    with no "Files in Use" dialog; an app always in the tray rarely
    exits, so it must close cleanly on Windows' session-end and restart
    messages, and register to be restarted;
  - start at sign-in declared in the manifest as a startup task, the user
    keeping the switch in Settings, Apps, Startup; packaged apps likely
    cannot write the Run key at all (details unverified);
  - the link scheme and the notification identity from the manifest too
    (the package identity is the AUMID): `registerScheme`,
    `registerIdentity` and `registerStartup` would go;
  - a clean uninstall by design: no `--uninstall`;
  - no Windows scheduled task: a manifest background task instead, less
    needed with Aio64 always in the tray;
  - the tray icon works as today (a full-trust desktop app).
  If it becomes real: a plan for an MSIX build beside the MSI.

- Scope (developer, 2026-11-24): Aio64 is **not a PGN editor and not a
  database**. Considered and deliberately not planned, for that reason:
  comments and annotations in PGN (read, written or edited; pasted
  comments are dropped), undo and redo (ambitious for what it gives;
  the confirmations prevent the accidents; Lichess's analysis board has
  none). Annotations come from game review, never from the user: the
  user does not type comments or glyphs; game review writes its own
  (shown in the app only: Copy PGN always strips annotations).
  Still worth doing when publishing becomes real: a first-run welcome
  (accounts, Explain) and errors the user can act on.
- PGN export (developer, 2026-11-24): on Windows, Copy PGN only (done;
  no Save file dialog). On Android, the system share sheet, a true
  export to any app, which also offers Copy on recent Android versions.
  Open in Lichess: not planned.
- Opening PGN files: considered and deliberately not done (developer,
  2026-11-24). Files can be huge (memory, freezes, hostile input) and
  invite scope creep (picker, search, import). Outside games come in
  only through Paste PGN or FEN, one game at a time
  (paste-fen-pgn-v1.md). Revisit only with new reasons; if ever, a size
  cap, headers-only scan for a picker, open never import.

- All Games: your own rating is now shown, as both players' ratings
  are in the neutral row (game-rows-v1.md).

- Promotion picker: checked on the analysis board (2026-11-12,
  underpromotion to a bishop works).
- Android: dropped from the repository (drop-android-v1.md, 2026-11-12);
  restore from Git history if a phone version is ever designed.

## Windows build

- Windows build confirmed (2026-10-29, new module layout): `./gradlew
  :shared:jvmTest` passes in Git Bash. Still set `git config --global core.longpaths true`;
  keep the clone near the drive root.

## Build

- Done (2026-11-24): the deprecated `loadSvgPainter` (window icon) is
  replaced by rendering the SVG with Skia into a 256-pixel bitmap, in
  Main.kt; no Compose resources library.

- Gradle 10 deprecations (checked 2026-10-05): none in our scripts. Both
  come from the `org.jetbrains.compose.hot-reload` plugin, applied by
  Compose Multiplatform 1.12.1 (`Configuration.setVisible(boolean)`,
  `HotReloadUsageType` as attribute value type). Recheck on each Compose
  upgrade; nothing to do on our side.
- Compose libraries are pinned in `libs.versions.toml` (the `compose.*`
  accessors are deprecated). Material 3 has its own version (1.9.0):
  on a Compose upgrade, check which Material 3 it expects.
