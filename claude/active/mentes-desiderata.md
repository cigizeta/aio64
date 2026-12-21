# Aio64 desiderata

Mentes was renamed Aio64 (2026-11-24); the filename keeps the old name.

Started 2026-11-17. The developer has changed their mind on the goal of
the project; this document collects what Aio64 should be, as discussed.
Discussion first: no design, no plan yet.

## Goal

Aio64 is a free, phone-first chess app that helps you analyze your games
("aio" is Italian for tutor), built for its developer: it reviews your
own Lichess and Chess.com games with a local engine, explains positions
with your own ChatGPT plan, and lets you play your Lichess correspondence
games. Others may use it; that is a side effect. It does not teach chess,
and is never described as doing so (developer, 2026-12-18).

Of all this, the most beautiful goal is the research challenge: game
review without AI (R8).

## Desiderata

### R1. An app for the developer, Android first, Windows too

- **Requirement:** Aio64 is built for the developer's own use.
  Others may use it (distribution: R16). It runs
  on Android and on Windows, but Android is the main platform: when the
  two pull apart, Android wins. Android is the main target but is built
  last (R18).
- **Explanation:** the developer will use Aio64 mainly on the phone.
- **Rationale:** the app serves its one real user, and that user's
  device is the phone.

### R2. An analysis app, not a database; capped account games

- **Requirement:** Aio64 is an app for chess analysis, not a SCID-like
  database. The user can enter Lichess and Chess.com usernames, and
  their games are downloaded locally. There is a maximum number of
  accounts, and a maximum number of games per account.
- **Explanation:** the caps bound how much the app stores. Games of any
  time control may be downloaded, not just correspondence (playing is
  correspondence only, R6).
- **Rationale:** with the caps, space on the phone (or on Windows) is
  never an issue.

### R3. A master book shipped in the app, not a master database

- **Requirement:** there is no master database of games. Instead, the
  developer's other app, Fattorini, generates a master book in a custom
  format extending Polyglot. The book is embedded in Aio64 and ships
  with it, as Stockfish does.
- **Explanation:** the Explorer's master statistics come from the book,
  read locally; no master games are stored or shown.
- **Rationale:** using the Lichess API as the source of master opening
  statistics would not be ethical, so the data must ship with the app.
- **Revised 2026-11-24 (developer):** Aio64 generates its master book
  itself, with a build-time tool reworked from v1's MasterBuild (the
  book is not a Fattorini feature: Fattorini needs no book for CCRL or
  TCEC). Licensing comes first: the source games must allow shipping
  derived statistics in an AGPL app, commercial redistribution by
  others included. **Lumbra's Gigabase is ruled out** (its terms are
  non-commercial, CC BY-NC or BY-NC-SA, contradicting each other, and
  would clash with AGPL). Chosen instead (2026-11-24): an engine book,
  Stockfish 19's evaluations of the positions in Lichess's CC0
  chess-openings files; no game data at all. Details: master-book-v1.md.

### R4. Stockfish lite embedded in the release

- **Requirement:** Stockfish ships embedded in the app release, as the
  book does (R3), and only Stockfish lite: the build with the small
  NNUE network.
- **Explanation:** the engine is part of the app; nothing is found on,
  or downloaded to, the device.
- **Rationale:** a small footprint (developer, confirmed); the full
  network would make the package much larger, against R2's aim that
  space is never an issue.
- **Revised 2026-11-24 (developer), superseding the above:** there is
  no official Stockfish lite (Stockfish 19 has one network; every
  "lite" build is third-party, and Aio64 does not rely on third
  parties). It ships the official Stockfish release binaries as they are, network embedded
  (about 80 MB): the engine works right after install, offline too,
  and nothing is downloaded from any repository. The Stockfish version
  is pinned; changing it needs a new Aio64 release. Stockfish is the
  only engine: no custom engines, on Windows either. The small
  footprint above is given up. Details: stockfish-embedded-v1.md.

### R5. Windows is the phone with a larger screen

- **Requirement:** Windows has the same features and the same embedded
  assets as Android (Stockfish lite, the master book, the account caps).
  Only the layout differs, to use the larger screen. Exception: the
  local AI model (R7) is Windows only.
- **Explanation:** the developer stated it directly: "Windows is just
  like the phone, only with a larger screen."
- **Rationale:** one product, designed for the phone (R1); Windows does
  not grow features of its own.

### R6. Playing Lichess correspondence games

- **Requirement:** Aio64 supports playing Lichess correspondence games
  (standard chess, correspondence time controls only), posting
  correspondence seeks in the Lichess lobby, and sending and answering
  challenges. The user provides one Lichess personal access token, at
  most one in the app (against abuse such as rating farming), owned by
  one synced Lichess account. Actions: moves, resign, offer, accept and
  decline a draw. No claiming victory (Lichess does it), no takebacks,
  no chat. Aio64 never creates unlimited games; unlimited games and
  challenges received are tolerated. Revised 2026-12-01 (developer);
  design: correspondence-v1.md.
- **Explanation:** the developer plays correspondence on Lichess.
  On ongoing games, nothing that could help is allowed: Stockfish, AI
  (Explain), the whole Explorer (the book holds engine evaluations,
  2026-12-01; the personal books, R14), copy and paste. Aio64 does not
  track positions across tabs. Care is needed in All Games: opening a
  game from a list must never give analysis on a game that is still
  ongoing. Past games and current games are kept separate: All Games
  holds past games only; current Lichess games are listed apart (the
  Ongoing tab), with no analysis. Ongoing Chess.com games are not
  supported at all (developer, 2026-12-01): not listed, not shown.
- **Rationale:** the app is for the developer, and only incidentally
  for others (R1).

### R7. AI through the user's own OpenAI subscription

- **Requirement:** AI (Explain) runs on the user's own OpenAI (ChatGPT)
  subscription, through Sign in with ChatGPT, as already specified in
  mentes_zero_api_key_authentication_llm_integration_spec.md. Aio64
  never accepts an API key.
- **Explanation:** an open-source app can do that; the user brings
  their own plan. On Windows only, a second option: a local model
  through the OpenAI-compatible protocol, with no key. On the phone,
  ChatGPT only.
- **Rationale:** already agreed (2026-11-14): no API key, free or
  metered, so the app can never cost its users money.

### R8. Game review: classifying moves and chess patterns (the core)

- **Requirement:** a game review feature that classifies the moves of a
  game and recognizes chess patterns in it. This is the heart of Aio64
  and its real research. The review does not rely on AI.
- **Explanation:** game review without AI is a largely open problem.
  Others do it, but there is still a lot of room for improvement.
  Prior art, already pretty good (developer): Chess.com Game Review,
  Lichess, ChessSigma. Aio64 improves on them in two ways: it is free
  (no subscription, not a dime), and it analyzes deeper, locally, with
  an ARM build of Stockfish on the phone, where Chess.com's review is
  limited to cloud analysis at depth 20. Stockfish lite is good enough
  for this: it is far stronger than the human whose games it reviews.
- **Rationale:** it is a mind challenge: the part of Aio64 the
  developer wants to work on for its own sake.

### R9. Trees

- **Requirement:** trees stay (an analysis board with moves and
  variations, saved and loaded as PGN), on the phone too. No
  conditional moves when playing: Lichess has no API for them
  (verified 2026-11-17, Q21), so Aio64 does not offer them.
- **Explanation:** (to be given)
- **Rationale:** (to be given)

### R10. Turn notifications on the phone

- **Requirement:** on the phone, Aio64 notifies the user when it is
  their turn in a Lichess correspondence game.
- **Explanation:** the official Lichess app's notifications are bad;
  Aio64 does better. In particular, a game's notification is removed
  as soon as that game is interacted with; stale notifications never
  pile up.
- **Rationale:** (to be given)

### R11. License: AGPL-3.0-only

- **Requirement:** Aio64 is licensed under the GNU Affero General
  Public License, version 3.0 exactly (SPDX `AGPL-3.0-only`), with its
  source published.
- **Explanation:** AGPLv3 may be combined with the embedded Stockfish
  (GPLv3, section 13). For a local app it behaves like the GPL; its
  network clause matters only if someone runs a modified Aio64, for
  instance the game review (R8), as a web service: they must then
  publish their source.
- **Rationale:** the developer likes Affero; it keeps the research
  open. "Exactly 3.0" rather than "or later": no trust delegated to
  future license versions.

### R12. Private and offline

- **Requirement:** no telemetry, no analytics, no ads, no Aio64 account
  and no Aio64 server. The network is used only to sync games
  (Lichess, Chess.com), to play on Lichess, and to reach ChatGPT;
  everything else works offline.
- **Explanation:** the device talks only to the services the user
  chose. Aio64 collects nothing. Cookies, if any arise at all (for
  instance in a sign-in page), are only the strictly required ones.
  Android's backup of app data to the user's own Google account is
  allowed: it is the user's account, and without device sharing it is
  the only protection against losing the phone.
- **Rationale:** the developer has no server of their own anyway, and
  the app is for the developer (R1).

### R13. Practice and puzzle extraction

- **Requirement:** the review (R8) leads to practice: Aio64 extracts
  puzzles from the games, and the user practices on them. Puzzles come
  from any player's moves, the user's and the opponents'.
- **Explanation:** both are research topics, alongside game review, and
  deliberately open-ended: prototype modules may spot errors, weak
  style, or anything else, and propose exercises. Room for creativity.
- **Rationale:** (to be given)

### R14. Explorer: master book and personal books

- **Requirement:** the Explorer shows the embedded master book (R3) and
  personal books, one per account, built from that account's synced
  games, each viewable three ways: both colors, as White, as Black.
- **Explanation:** accounts are never merged into one book.
- **Rationale:** merging accounts would be confusing (developer).

### R15. Session restore

- **Requirement:** Aio64 saves the session when closing and restores
  it at startup (open trees and tabs, at the same position), on both
  platforms.
- **Explanation:** on Android there is no reliable "closing" moment:
  the system may kill the app in the background without notice. So on
  the phone the session is saved whenever the app goes to the
  background, which covers closing too.
- **Rationale:** (to be given)

### R16. Distribution without spending

Revised 2026-12-18 (developer), superseding the version of 2026-12-01,
which still allowed publishing an MSI.

- **Requirement:** no releases and no support, on either platform: no
  published APK or MSI, no app stores, no WinGet. Whoever wants Aio64
  builds it from the source code. Development happens on branches
  squash-merged into `main`.
- **Explanation:** Aio64 is a personal tool, written for the developer's
  own use and shared as it is, the same philosophy as Alfiere.
- **Rationale:** Aio64 is free and earns nothing, so no money is spent
  on it: no certificate, no paid signing, no store fees.

### R17. English only

- **Requirement:** the interface is in English only. No
  internationalization.
- **Explanation:** translations would have to be checked by the
  developer, who could not verify them in other languages.
- **Rationale:** nothing ships that the developer cannot verify.

### R18. Develop on Windows until the features are done, Android last

Revised 2026-11-24 (before: Android code alongside, run on the phone
after each milestone).

- **Requirement:** all features are developed on Windows first. Android
  comes last: its layouts, plus the Android-only plumbing and features
  (the engine as a native library, the Keystore, Sign in with ChatGPT
  through a Custom Tab, notifications and background checks (R10),
  session saving when sent to the background (R15), backup (R12)). It
  is then run on the developer's phone, connected by cable (USB
  debugging); no emulator. The local LLM (R7) is the only feature
  Windows has and Android lacks.
- **Code placement:** while on Windows, shared logic stays in
  `commonMain`; the few desktop-only parts (engine process, database
  driver, secret store, HTTP engine) sit behind small platform
  interfaces with only the Windows implementation. Android then means
  adding implementations, not rewriting.
- **Phone layout:** inspired by Chess PGN Master (developer: "very high
  hope"); its ideas, not its look. When a screen is designed, its phone
  version is at least sketched in the design doc; no Android code until
  the end.
- **Explanation:** dealing with phone details before Windows is done
  does not speed development up (developer). The phone is slower, but
  that only takes patience: review depth and time are a setting, not a
  design constraint.
- **Rationale:** Windows development is easier; doing Android once, at
  the end, avoids redoing it as the design changes.

## Non-goals

- No master games, no SCID-like database features.
- No paid tier, no ads, no income of any kind.
- No Aio64 account, no Aio64 server.
- No data shared between devices.
- No conditional moves.
- No variants other than standard chess for seeks.
- No real-time play on Lichess, no takebacks, no chat; no unlimited
  seeks or challenges sent from Aio64.
- No releases, no support, no app stores (R16).
- No translations: English only.

## What changes from v1

- v1 was a Windows desktop app; Android was dropped from the repository
  (drop-android-v1.md, 2026-11-12) and is now the main platform again.
- The publication checklist in TODO.md ("Later") targeted WinGet and the
  Microsoft Store; since 2026-12-01 no store is a goal (R16).
- The long-term direction in mentes-v1-design.md ("Game rows": Aio64
  becomes a general chess database) is dropped, and so is the planned
  brainstorm on competing with SCID-like apps (TODO.md, item 2).
- The Lichess correspondence client, superseded in the 2026-11-07
  status (token, ongoing games, playing, seeks; see
  m1-token-and-games-v1.md in `archived/`), comes back.
- The Explorer's Personal source (step 8b) had no color distinction;
  personal books now split by color: both, as White, as Black (R14).
- Account sync (step 7) had no cap on accounts or games; now it does.
- The master database goes (step 9: MasterBuild.kt, `buildMaster`,
  `appendMaster`, MasterDb, master game rows, `openMaster`); the
  Explorer's Master source reads the embedded book instead. Building
  the data moves out of Aio64, into Fattorini.
- Stockfish lite is embedded in the app rather than found on the
  machine; step 5's found-engines list in Settings goes. The Stockfish download
  candidate in TODO.md is dropped.

## Open questions

- Q1. Answered by R3: no master database; an embedded book instead.
- Q2. Answered by R3, R4 and R5: Stockfish lite is embedded, on
  Windows too. The found-engines list (step 5) goes away (developer).
- Q9. Answered: R4's rationale confirmed, a small footprint.
- Q10. Answered: Aio64 may post a correspondence seek in the Lichess
  lobby, standard chess only (developer). Verified 2026-11-17: the
  Board API seek endpoint (`POST /api/board/seek`) accepts `days` per
  turn (1, 2, 3, 5, 7, 10, 14), `variant`, `rated` and `ratingRange`.
  Chess.com: its public API is read-only. Current Chess.com daily
  games were to be listed read-only, for symmetry with Lichess;
  revised 2026-12-01 (developer): not supported at all.
- Q11. Answered: the user provides a Lichess personal access token
  (developer), as the earlier correspondence client did. It costs no
  money, so it fits R7's stance. Kept in Credential Manager on Windows
  and the Android keystore on the phone. Scopes (revised 2026-12-01):
  `board:play`, `challenge:read`, `challenge:write`. At most one token
  (R6).
- Q12. Partly answered: on ongoing games Stockfish and AI are
  forbidden; the Explorer with the master book was allowed (developer),
  revised 2026-12-01: the whole Explorer is forbidden, since the book
  holds engine evaluations; copy and paste are forbidden too.
  Personal books (R14) are forbidden too (developer). Answered: the
  ongoing game's tab allows no analysis by any module; there is no
  position matching against trees (developer). Formerly asked:
  can the position be copied into a tree (or by FEN) and analyzed
  there, or must Aio64 recognize it?
- Q14. Answered: the local model (OpenAI-compatible protocol, no key)
  stays on Windows only; the phone has ChatGPT only (developer). This
  is the one stated exception to R5 so far.
- Q15. R8, move classes: which ones (best, good, inaccuracy, mistake,
  blunder, and also brilliant, only move, book, missed win?), and on
  what basis: Stockfish lite evaluation, win probability, the master
  book for "book" moves?
- Q16. R8, patterns: which kinds (tactical motifs such as forks, pins
  and discovered attacks; positional and structural themes; recurring
  mistakes across the developer's games?), and recognized how: by rules
  over the position and engine lines, or by AI?
- Q17. Partly answered: the review does not rely on AI (developer).
  Still open: may AI add an optional layer on top (prose explanations
  of the review's findings)?
- Q19. Answered: free, and deeper local analysis (developer; see R8).
- Q20. Answered: Stockfish lite stays, for review too. It is good
  enough for reviewing human games: it is far stronger than the
  developer (developer). Still open, for later: the target depth or
  time per move on the phone (battery, heat), and whether a review
  keeps running with the screen off (deferred by the developer).
- Q18. R8, scope: one game at a time, or also across all synced games
  (statistics, "you often miss forks")?
- Q13. Answered by R10: yes, and a game's notification is removed when
  that game is interacted with. "Interacted" means both: the game is
  opened in Aio64 (cleared at once), or the game changed anywhere (a
  move on lichess.org or in the Lichess app, the game ended, the
  opponent resigned), seen at the next background check (developer).
- Q3. Answered: no sharing between devices (developer). Each device
  downloads games on its own and keeps its own trees, reviews and
  settings; PGN export and import is the manual way across.
- Q4. Answered by R7: yes, Explain through Sign in with ChatGPT, no API
  keys. The local-model part moves to Q14.
- Q5. Answered (developer, 2026-11-24): at most 10 accounts, each
  keeping its 5,000 most recent games (older ones removed after each
  sync; about 3 to 4 KB a game, under 200 MB in all).
- Q6. Answered by R3: the master database does not survive.
- Q7. The book: what does each entry hold beyond Polyglot (game counts,
  results, average rating, year?), and what size budget does it have
  inside an app package? Where is the format specified: in Fattorini,
  with Aio64 only reading it? Deferred by the developer.
- Q8. Answered: a new book reaches the app only with a new app release.
- Q23. R18: the Android module was removed (drop-android-v1.md) and
  must be restored, with the Android SDK set up on the Windows machine.
  Answered: the phone check is done after each milestone (developer),
  not after each feature.
- Q22. Legal checks (R11), not legal advice, to verify before a
  release: the terms of the Stockfish network files; whether the
  source game collection allows shipping statistics derived from it
  (EU database right); whether OpenAI's terms allow a third-party app
  to use a user's ChatGPT plan (R7, the largest risk); the Lichess and
  Chess.com API usage policies. Also: is the repository public now, or
  only at the first release?
- Q21. Answered: verified 2026-11-17, the official Lichess OpenAPI spec
  has no endpoint for conditional premoves (Lichess calls them
  "forecasts" internally); they exist only on the website, not even in
  the Lichess mobile app. Decision (developer): no API, so no
  conditional moves feature in Aio64.
