# Windows pass -- plan (design in progress)

The desktop takes the tablet's landscape layout (landscape-plan.md), so
that what the developer sees on Windows is how every tablet held sideways
works, and tablets need no more testing on the emulator.

## Decisions (developer, 2026-12-22)

- **Windows becomes the tablet.** One board of each kind, the rail with
  Ongoing, Finished and More, the six symbols, the same Settings and
  About. The desktop-only features go: several open boards with their
  tabs, All Games, Explain. Any of them may come back later, for both
  platforms at once. Every remaining difference between Windows and a
  tablet is either a bug or chosen on purpose, and listed here.
- **Ask AI on Windows: AI websites instead of apps ("D+").** The tab
  lists AI sites, looking like Android's list of apps. A tap copies the
  whole question to the clipboard and opens the site in the browser; the
  tab says the question was copied, to paste with Ctrl+V. When the
  question is short enough (about 2,000 characters, a length every site
  accepts) and the site takes it in its address, it also goes in the
  address, so the chat opens filled in. Long questions (Stockfish's
  lines, long PGNs) fall back to the paste; using it will show which
  questions are long.
- **The AI sites:** the same seven as Android's apps, by their known
  addresses: ChatGPT (chatgpt.com), Claude (claude.ai), Gemini
  (gemini.google.com), Perplexity (perplexity.ai), DeepSeek
  (chat.deepseek.com), Mistral (chat.mistral.ai), Grok (grok.com). Which
  take the question in their address is checked when implementing.
- **The window:** opens at 80% of the screen's free area, at most
  1280 x 800 dp (the medium tablet), at least the minimum; never
  maximized by default. (First tried at 1280 x 800 or the free area: on
  the developer's laptop, itself 1280 x 752 dp free, that filled the
  screen, "too big".) Resizable, at least 960 x 600 dp (the smallest
  tablets held sideways), less only if the screen itself is smaller. On
  Windows a dp is a pixel at 100% display scaling. A small laptop
  screen: the window opens at most as large as the screen's free area
  (without the taskbar), so it never opens partly off screen; where even
  960 x 600 dp does not fit (a 1366 x 768 screen at 125%), the minimum
  shrinks to the free area, and the layout is then a little smaller than
  any tablet's.
- **Closing (developer, 2026-12-22):** the X asks "Close Aio64?" (Close,
  Cancel). Once confirmed the window goes at once, the session is saved,
  and the Lichess streams and Stockfish close behind it, the process
  ending after five seconds at most (the X had seemed to hang).
- **Moving pieces:** click and click, as tapping on the tablet, and also
  dragging with the mouse, on Windows only.
- **Settings:** the tablet's Settings screen, in the app's place, with
  its sections and back arrow; the desktop's own Settings window and its
  menus go. Settings only Windows needs become entries in the same
  screen.
- **The keyboard, the basics only:** Left and Right, the previous and
  next move; Home and End, the start and end; Esc, as Back on the
  tablet (the board to its list, a section to Settings). The whole app
  usable from the keyboard stays its own TODO item.
- **Scroll bars:** on Windows only, as Windows apps show them; Android
  keeps hiding them. They take a few dp at a list's right edge and change
  nothing else of the layout.
- **The AI sites' icons: their favicons**, downloaded the first time the
  list shows and kept in the data folder, fetched again now and then (a
  site's icon may change: no logos bundled with the app). Google's favicon
  service first, the site's own /favicon.ico as fallback (2026-12-22: five
  sites' own icons drew blank), kept as ai-icons/<id>.png. Until one
  arrives, or if it fails, the row shows no icon, only the name
  (developer, 2026-12-22: no drawn letters).
- **The note editor (developer, 2026-12-22).** Landscape and Windows: no
  bar (it repeated the screen's title and back arrow); the editor sits
  under the tab row, in the same outlined frame as the note read, with
  Done where Edit was. Edit and Done sit in a row of their own below the
  frame, never over the text, in portrait too (notes are usually short),
  as tall as the board's bottom bar and lined up with it in landscape.
  Clear on the row's left, as the question's, while editing only: it
  empties the text. Not on the note read, where one tap would delete it
  for good (developer: too dangerous). Portrait keeps its bar, as the only header while
  the board steps aside, its text now "Note: <game>".
- **The PGN is left out of the question, on Android and Windows alike**
  (developer, 2026-12-22, after a long PGN worked): the question carries
  the FEN and the engine's lines only, which keeps most questions short.

- **The Lichess token: the browser sign-in, as on Android.** "Get token"
  opens Lichess in the browser; Lichess answers to a short-lived address
  on this computer (`http://127.0.0.1:<port>`, the usual way for desktop
  apps). Settings is then the same on both; pasting a token goes.
- **The desktop's old screen is deleted** in this pass, once Windows runs
  on the landscape screen and the developer has seen it: AnalysisScreen
  and its tree tabs, All Games, Explain, the desktop SettingsScreen and
  menus. Git keeps the history. The files are removed by the developer
  (`git rm`), Claude edits the rest.

## Steps (draft)

1. `landscapeLayouts` true on the desktop: App then shows LandscapeScreen
   (the desktop has no portrait layout).
2. Main.kt wired as MainActivity: one board of each kind, the saved place
   (tab, board, list positions, Finished's page and account), an ended
   game kept on the playing board, notes per game, the Wikibook, the
   Settings screen with Windows' own entries.
3. The window: 1280 x 800 dp, centered, the first time (and when the
   saved place is off every screen), at most the screen's free area;
   minimum 960 x 600 dp, or the free area; later starts keep the size,
   place and maximized state last used (developer, 2026-12-22, as now).
3b. The Lichess token through the browser, as on Android, with a
   short-lived loopback address for Lichess's answer.
4. Ask AI: the seven sites in place of the apps, with their favicons; a
   tap copies the question, opens the site, and puts the question in the
   address when short enough and the site takes it.
5. The keyboard's basics; scroll bars on the lists and panels.
6. The old screen deleted (files listed for `git rm`), App's fallback
   removed, and what is left of Explain with it (EngineOptions' comment
   still names it; the developer's settings.json had its leftover
   explainBaseUrl and explainModel, removed 2026-12-22).

## Progress

- Round 1 implemented (2026-12-22), steps 1 to 3b: `landscapeLayouts`
  true on the desktop; Main.kt rewritten as MainActivity's wiring (one
  board of each kind, the saved place, notes, Wikibook, PortraitSettings
  with a debounced engine restart, the token dropped and revoked as on
  Android); the window's first size and minimum; LichessSignIn.kt (the
  loopback sign-in) and LichessOAuth's `redirect`; `jdk.httpserver`
  added to the packaged runtime. Not yet built nor seen. The old
  SettingsScreen.kt is unused, deleted in round 2.

- Round 1 seen: the first window size changed to 80% of the free area
  (see the window decision); the X confirms and closes at once;
  `softKeyboard` (false on the desktop) so Ask AI's and the notes' fields
  show their cursor and keep the focus.
- Round 2, first part (2026-12-22): Ask AI's sites (AiSites.kt: the list,
  the address rule, favicons kept in the data folder's ai-icons, a blank
  meanwhile); `sharesText` true on the desktop, `shareText` now
  says Sent, Pasted or Gone; the keyboard's basics in Main.kt; scroll
  bars on the Finished and Ongoing lists (Moves and the Explorer had
  theirs). Not yet built nor seen. Which sites really read the question
  from their address is unconfirmed: ChatGPT, Claude, Grok, Mistral and
  Perplexity are given addresses with `?q=`, from memory; Gemini and
  DeepSeek none.
- Round 2, second part: deleting the old screen. AnalysisScreen.kt also
  holds parts the landscape screen uses (the moves' text, the evaluation
  bar, the dialogs): those move out first, then the rest goes.

## Differences chosen on purpose

What Windows does unlike a tablet held sideways, all decided above:
dragging pieces besides clicking; scroll bars; the keyboard's basics;
Ask AI opening websites instead of apps; the window's size (any, at
least 960 x 600 dp, remembered). Also: no notifications on Windows, and
Stockfish.exe in place of Android's Stockfish (Fake Stockfish only on
the emulator). Anything else that differs is a bug.

## Open

Nothing: the design is complete, waiting for "Start".
