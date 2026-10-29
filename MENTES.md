# Mentes -- project brief

A ChessBase-lite chess database and analysis app for small(ish) screens. Hobby
project, AGPLv3, no server. **Windows first**, mobile adaptation deferred.

## Stack

- Kotlin Multiplatform + Compose Multiplatform (targets: Windows desktop now,
  Android later)
- Room (2.7+/3.0) for local storage -- now fully KMP (Android, iOS, JVM
  desktop, native Mac/Linux), so one schema/DAO layer covers both platforms
- Distribution: eventually Microsoft Store via MSIX (`createDistributable` +
  `makeappx`/`makepri`). Known rough edges: needs `runFullTrust` capability
  approval since it's a JVM app, and a documented Java NIO networking bug
  inside MSIX sandboxing (unlikely to matter since Mentes has no networking
  of its own)

## Licensing

- App is AGPLv3 (author is fine with this)
- **No chess engine is bundled or compiled.** Mentes links to *any* UCI
  engine already installed on the user's machine (same model as Scid's
  "manage engines" -- point at an executable, no bundling). This means no GPL
  obligation flows from the engine to Mentes at all -- pure interop, same
  reason ChessBase (proprietary) can plug in Stockfish.
- Communication: spawn the user-supplied engine binary as a subprocess,
  talk UCI over stdin/stdout. Same mechanism works identically on Android
  (`ProcessBuilder`/exec) and desktop JVM (`ProcessBuilder`) -- no per-platform
  divergence needed here.
- Settings needs an "Engine" section: browse for executable, validate by
  sending `uci` and checking for `uciok` back before trusting it.

## Navigation (Windows)

VS Code-inspired activity rail, narrow icon strip on the left, persistent
across the app. Confirmed final set of top-level destinations:

1. **Board** -- the main analysis/viewing screen
2. **Database** -- browse/search games
3. **Settings** -- Engine config, AI backend config, About/licenses (each a
   *section* within Settings, not its own rail icon)

Nothing else needs to be a top-level destination. Import PGN is a button on
the Database screen, not a screen of its own.

## Board screen layout (desktop)

Settled after several iterations -- reasoning behind each choice matters if
it gets revisited:

- **Engine panel: permanent, above the board.** Always visible, no tab, no
  toggle. This was the key fix -- it lets you compare engine eval against
  book frequency without ever switching tabs, which was the whole point of
  having a real desktop window instead of a phone screen.
- **Board**, center.
- **Below the board: one tabbed panel -- Book | PGN.** Only Engine got
  promoted to permanent; Book and PGN share the remaining tab slot, since
  needing both simultaneously is much rarer than needing Engine.
- **AI chat: permanent, right side of the board.** Fixed column, pinned
  input at the bottom, chat log scrolls independently above it.
- **Navigation bar**: two button groups. Left: jump-to-start, previous,
  next, jump-to-end (steps through whichever line you're currently on).
  Right, past a divider: back-to-main-line, flip board.

### PGN is a tree, not a flat list

Storage doesn't change -- `moveText` stays one raw PGN text blob per game,
since PGN's parenthesized variation syntax already encodes the tree. The
tree is an **in-memory** structure built by parsing that text when a game is
opened: each move node has a parent and a list of children, where
`children[0]` is the mainline continuation and any others are variations.

Required tree navigation:
- Click any move anywhere in the tree to jump straight to that position
  (not just linear stepping)
- "Back to main line" button -- returns to where you branched off
- Sibling-variation cycling at a branch point with multiple alternatives --
  **not yet designed**, trickier to fit as an always-enabled button since it
  only applies contextually

### Position-based game search belongs on the Board screen, not Database

The user's actual search habit is by position, not by player name -- this
came up late and reshaped an earlier (wrong) assumption that player-name
search should be the default quick field.

Reference: Scid's Tree window (their equivalent of our "Book" panel) has an
"Adjust-Filter" checkbox that live-filters the game list to only games
matching the *current board position* -- no search dialog, no explicit
search action, it just follows wherever you navigate on the board.

Mentes plan: same idea, added to the Book panel -- a checkbox
("from this position") that reveals a small live-updating list of games
reaching the current position, right there in the same panel.

**Data model implication**: the existing `book_positions` table only stores
*aggregate* counts (move, frequency, W/D/L) -- it doesn't remember which
games contributed them. Listing/opening actual games from a position needs
a second index, built during the same import pass:
`position_games(positionHash, gameId, plyNumber)`.

## Database screen

- Plain sortable table, no tabs-vs-panels complexity needed here (confirmed
  against both Scid and ChessBase -- both keep search separate from the
  results list, either as a dialog or, in our case, a small persistent form)
- Columns: White, Black, Result, ECO, Event, Date -- click header to sort,
  click again to reverse
- **Two databases as tabs**: "My games" / "Master" -- maps directly onto the
  `Game.source` enum (`OWN` / `MASTER`) already in the schema. Same idea as
  Scid's "Database Switcher."
- **Search: a small, persistent form** (not a dialog). Went back and forth
  on this -- ChessBase's and Scid's real search UIs are both on-demand
  dialogs (ChessBase literally calls it a "search mask," Ctrl+F), which is
  the right call *for them* because their search is genuinely heavy
  (multiple tabs, position/material search). Mentes's version is five plain
  fields (Player, ECO, From year, To year, Result) with no space pressure
  competing on this screen -- for a search this lean, the cost of a
  permanent form is negligible, so it stays visible rather than hidden
  behind a shortcut.
- Status line shows filtered count vs. total, and should visibly indicate
  when a filter is active (matters once "My games" grows past a glance-able
  size)
- Import PGN button lives here

## Data model (Room)

```kotlin
enum class GameSource { OWN, MASTER }

@Entity(tableName = "games")
data class Game(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val white: String,
    val black: String,
    val whiteElo: Int?,
    val blackElo: Int?,
    val result: String,      // "1-0", "0-1", "1/2-1/2", "*"
    val date: String?,       // PGN dates often partial: "2024.??.??"
    val event: String?,
    val eco: String?,
    val moveText: String,    // full SAN movetext incl. variations, one blob
    val source: GameSource
)

@Entity(
    tableName = "book_positions",
    primaryKeys = ["positionHash", "move"],
    indices = [Index("positionHash")]
)
data class BookPosition(
    val positionHash: Long,  // Zobrist hash
    val move: String,
    val count: Int,
    val whiteWins: Int,
    val draws: Int,
    val blackWins: Int
)

// Still needs adding -- for position-based game search (see above):
// position_games(positionHash: Long, gameId: Long, plyNumber: Int)
```

Open decision, deliberately deferred: whether the user's own imported games
feed into the *same* `book_positions` counts as the bundled master book, or
stay in a separate table for a "Book (masters)" vs "Book (mine)" split.
Merging is simpler to build first.

## Master game database (for the book)

**Never distribute raw PGN** -- parse a source once, offline, on the
developer's own machine, into the position-hash book DB, and only that
generated file ships with the app or lives in the repo.

Free, classical-OTB-only sources shortlisted (no online/rapid/blitz games,
no engine-vs-engine games):

- **PGN Mentor** -- free, curated master games, organized by
  player/opening/event. Simplest starting point.
- **TWIC** -- weekly classical tournament games since 1994. Filter out any
  rapid/blitz stragglers by event name during import.
- **Lumbra's Gigabase -- the OTB split specifically** (10.3M+ games), not
  their "online" split. **Status: possibly dropped** -- terms unclear
  (site has a paid subscription tier alongside the free access; unverified
  whether redistributing aggregated derivatives is permitted). Check before
  relying on it; PGN Mentor or KingBase are the safe fallbacks either way.
- **KingBase** -- ~2.2M classical OTB master games, discontinued 2019 but
  mirrored on the Internet Archive.

## AI chat tab

- **Fully opt-in.** Off by default, zero cost/dependency until configured.
- **Backend-agnostic, same request shape either way**: an endpoint URL plus
  an optional key. Point it at a cloud provider's API with a key, or at
  `http://localhost:...` for a local model server with no key -- the client
  code doesn't need two code paths.
- **Windows only, for now** -- local models via Ollama/LM Studio (both
  expose an OpenAI-compatible endpoint) are a realistic option on desktop;
  Android would be cloud-key-only if/when the AI tab reaches mobile at all.
- **Principle**: Mentes never manages payment or nudges anyone toward
  spending. If someone points it at a paid API, that's entirely their
  account, their key, their bill.
- Ruled out explicitly: routing through someone's Claude or ChatGPT
  *subscription* instead of an API key. Anthropic explicitly and
  server-side blocks third-party apps from using Pro/Max subscription
  credentials (since April 2026) -- using it would risk the user's account,
  not just fail quietly. OpenAI currently tolerates something similar for
  its own CLI's OAuth flow being reused by other coding-agent tools, but
  it's undocumented, unofficial, scoped to coding agents as far as anyone
  can tell, and could be shut off the way Anthropic's was. Not worth
  building on.

### Architecture: Mentes is the MCP client

- Mentes has one small internal server exposing tool-style functions that
  wrap existing Room queries and the engine subprocess:
  `analyze_position`, `get_book_moves`, `get_game`. Since client and server
  are the same app, this is an in-process interface, not a real spawned
  subprocess/stdio pair -- no reason to pay that overhead just to talk to
  yourself.
- Mentes also builds the **client**/orchestration loop itself: send the
  user's question plus available tool definitions to whichever backend is
  configured, get back an answer or a tool-call request, execute that
  against the internal server, feed the result back, repeat. This is what
  turns the AI tab from "one fixed explanation" into "ask a follow-up, the
  model can go get more data on its own."
- **The MCP layer is only touched when the AI tab is actually open and in
  use.** Engine panel, Book panel, PGN tree, and the game list all keep
  talking to Room/the engine directly, exactly as designed -- MCP doesn't
  sit in the middle of anything that already works. Someone who never opens
  the AI tab never exercises that code path at all.
- There's an official Kotlin MCP SDK (maintained with JetBrains) targeting
  JVM/Native/JS/Wasm -- the same multiplatform spread as Compose
  Multiplatform -- supporting stdio, SSE, and WebSocket transports, so the
  tooling exists and fits the stack even though Mentes only needs the
  in-process case.
- UI placement: input field pinned to the bottom of the AI chat panel/tab,
  messages scroll independently above it (standard chat-app pattern).
  Opening the AI tab probably wants to auto-expand any sheet/panel it lives
  in, since a collapsed single-line view doesn't leave room to type
  (relevant mainly for the eventual mobile layout).

## Explicitly deferred / not yet designed

- Mobile layout adaptation (Windows ships first; mobile was explicitly
  tabled -- don't assume anything above needs a phone-sized equivalent yet)
- Sibling-variation cycling UI (switching between multiple alternatives at
  one branch point in the PGN tree)
- Whether "my games" and "master" book counts merge or stay split
- Verifying Lumbra's Gigabase terms before depending on it
- Full Settings screen layout (sections identified: Engine, AI backend,
  About/licenses -- not yet mocked up)
