# Aio64 -- Position Notes feature (design summary)

Written with Claude.ai after a chat there, brought here by the developer
on 2026-12-21. Desiderata, not an approved design. Corrected here: the
dashes, Stockfish's origin, Explain's new name. It reverses two decisions
in TODO.md (Aio64 is not a database; user comments not planned), to be
settled when the feature is taken up.

## Decided with the developer (2026-12-21)

- **Purpose:** notes fill the gap of PGN annotations, hard to type, and
  make a small offline personal Wikibook. Keyed by position, as here.
- **Not in the PGN:** never written into it, never shown as text in the
  PGN tab; Copy PGN unchanged. Notes are the user's own text kept by
  Aio64: the one exception to "not a database".
- **The mark in the PGN tab** after a move whose position has a note:
  it says a note exists, it is not a comment.
- **One symbol for the tab and the mark:** Material's `edit_note`, drawn
  by Aio64 like its other symbols (not the font's pencil).
- **The Notes tab reads and edits:** the note shown like a Wikibook page;
  a tap edits it, the cursor where tapped. Saved on the device as typed
  (a second after the last keystroke, as the session is), so nothing is
  lost if Android kills the app; but the note's **version goes up once
  per editing session**, when the editing ends (leaving the tab, a move
  on the board, the keyboard's Done, or the app leaving the screen): one
  session is one change for the locking and, later, one write to the
  server. Empty, the note is deleted (its mark and dot go too); no note:
  "Add a note for this position", a tap starts one.
- **Optimistic locking:** each note has a version; an edit records the
  version it started from. Saving checks it is still the stored one; if
  not (the same note changed on the other device meanwhile, the stale
  case: one user, but two devices), nothing is overwritten and a message
  says so. When online, editing starts from the latest version fetched.
  The conflict is resolved at once, one text wins: the stored one or the
  device's (the loser is gone). No merged "both texts" note.
- **Never the show/hide-password pattern** for reading and editing: no
  symbol that may mean either the mode or the action.
- **Into editing: an "Edit" button where Ask AI has "Ask ChatGPT"**
  (the least evil, developer): the Notes tab mirrors Ask AI's, the note
  in the same rounded frame, the button pinned in its lower right corner
  in the same style, a word, no symbol. The text keeps a bottom margin as
  tall as the button, so its last line scrolls above it, and never
  reacts to taps: scrolling cannot start editing. No note: "No note for
  this position" and the same button. Rejected: tapping the text (risky
  while scrolling), a second tap on the tab (hidden), a pencil in the
  top bar (next to the selector's triangle), any symbol that turns into
  another.
- **The editing screen's top bar:** a back arrow and a title, the
  position written about ("after 14. Nd5"), in place of the board's
  selector: the one reminder of the position while the board is hidden.
  The same bar as the AI answer's full screen (ai-chat-desiderata-v1.md).
- **Out of editing:** the back arrow, Android's Back, or the keyboard
  hidden, as do the other ends above. No "Read | Edit" switch.
- **The board while editing (phone):** the keyboard rules it out (a
  board as wide as the screen and the keyboard leave 2 or 3 lines). The
  note takes the whole screen above the keyboard, the board hidden, as
  with the AI's answer; it comes back when the keyboard closes. Reading:
  the board at full size, the note in the tab's area below it, like the
  Wikibook.
- **Plain text,** paragraphs separated by a blank line; no Markdown in v1
  (plain text stays valid if Markdown comes later).
- **Stored like the Wikibook** (`WikiStore`): JSON files, no SQLite. An
  `index.json` of the notes (position key, version, change time,
  deleted notes' records), kept in memory for the marks; one file per
  note, `notes/<key>.json`; each written to a temporary file then
  renamed. The key is the position's Zobrist key, the normalized FEN
  kept in the note to rule out a collision. As the Wikibook is kept
  current against Wikimedia by revision, notes will be against the
  server by version, with writing besides reading. This replaces the
  SQLite, FTS5 and embedding parts of the data model below; later search
  scans in memory.
- **Synced through Aio64's own server** (developer, 2026-12-21; replaces
  Google Drive below, which did not convince): a small server in Kotlin
  (Ktor), sharing the notes code with the app, run by the developer on
  the desktop and reached only from the LAN; anyone cloning or forking
  Aio64 runs it wherever they wish. It keeps one file, the latest
  version of each note, no history; the version check of the locking is
  the server's (a stale write refused). **A separate program, in this
  repository:** a `server` Gradle module beside `shared`, `desktopApp`
  and `androidApp` (as JetBrains' multiplatform wizard lays out a Ktor
  server), JVM only, using `shared`'s notes code, started with the
  Gradle wrapper. Open: finding it on the LAN (mDNS, never an address
  in the repository), pairing a device (a code, then a token), plain
  HTTP on the LAN or HTTPS, and security if someone puts it on the
  internet.
- *Superseded:* **Synced through Google Drive's API**, in the user's own Drive: one
  private file holding the latest version of each note, with its version
  number (for the locking) and the deleted notes' records. **No history**
  of notes, by the developer's choice: Drive drops a file's old revisions
  by itself (30 days or 100 revisions). Permission `drive.file`: Aio64
  sees only its own files. The token kept like the Lichess token.
  Automatic: fetched at start and on return to the screen, sent when a
  note is saved. Drive cannot refuse a stale write by itself: the check
  is Aio64's, by version number, read just before writing (one user, so
  no real race).
  - **To verify with Google:** that `drive.file` needs no review; how to
    sign in on Android without tying the app to each machine's debug
    key (device sign-in, if it allows `drive.file`).
  - Rejected: a GitHub private repository (it keeps every version, by
    how Git works), Cloudflare (a Worker to write and deploy, for
    everyone), a folder synced by another tool (manual steps), a secret
    Gist (readable by anyone with its address).
- v1's size: one note per position, the Notes tab, the overflow slot for
  Finished and Ongoing games, the mark. The rest waits.
- **The server comes after the Windows pass.** v1 keeps the notes on the
  device only, but shaped for the server from the start: each note's
  version number and change time, deleted notes' records, so nothing
  changes in the stored notes when syncing arrives.

## Goal
A local database of user notes attached to chess positions, integrated into the analysis screen, with strong discoverability of existing notes.

## Data model
- Key notes by **position**, not move sequence (survives transpositions).
  - Normalized FEN: pieces, side to move, castling rights, en passant only if a capture is actually possible; **no** halfmove/fullmove counters.
  - Also store a Zobrist hash for fast lookup; keep the normalized FEN for collision checks and export.
- Storage: SQLite (whether through Room, or what the desktop's games
  database already uses, is to be checked).
  - `notes(id, pos_key, fen, text, created, updated)`
  - `note_tags(note_id, tag)` -- tags kept out of FTS text, used as exact filters/facets.
  - FTS5 virtual table over note text (see Search).
  - Optional per-note embedding blob (see Fuzzy search).
- Notes are global by default; optional link back to the game/analysis where written.
- Later: export/import (PGN comments or JSON), saved arrows/highlights, feed notes into Ask AI's question.

## UI: tab row
The tab row keeps **7 slots**:

```
e4 | engine | book | W | NOTES | robot | [overflow ▾]
```

- **Notes tab** after W, before the robot (Ask AI). Shows/edits the note for the current position; empty state "Add a note for this position".
  - Icon: Material `edit_note` (preferred) or `sticky_note_2`; avoid plain pencil (reads as "edit game").
  - Show a dot on the icon when the current position has a note.
- **Overflow slot** holds **database** and **postcard**.

### Overflow slot behavior (standard pattern: PatternFly, ServiceNow Horizon, Salesforce Lightning, OrcaSlicer)
- The selected tab is always visible in the strip; the last slot takes the selected overflow item's icon.
- With only two items, showing the last-used one is reasonable.
- Always draw a small **▾** marker so the slot never looks like an ordinary tab.
- Tapping the slot **always** opens the overflow list (current item checked).
- Underline under the slot only while one of its items is selected.

### Rejected alternatives
- Notes inside W tab: long Wikibooks text competes with the note.
- Notes in book tab / ☰ menu entry: superseded by the dedicated tab.
- Scrollable tab row: hidden tabs get forgotten; awkward while stepping moves.

## Discoverability of existing notes
Exact-position matching rarely fires on its own, so notes must be surfaced actively.

### Markers in the e4 (PGN/move list) tab
- Small note glyph after the move (e.g. `14. Nd5 ✎`), visually distinct from NAGs and eval coloring.
- Filled glyph = exact note; hollow = structural/related match (if scopes are added).
- Tapping the glyph jumps to the move and opens the Notes tab.
- Mark moves in variations too, not only the mainline.
- Optional setting: inline gray preview of the first words.
- Cost: one hash lookup per node on load / move add.

### Lookahead
- Mark legal moves from the current position whose resulting position has a note (move list/book tab, optional faint arrow). ~30-40 lookups per position.
- Optionally 2-3 plies deep along book/database moves.

### Note scopes (possible extension)
A note may match more than one position; user picks scope when saving:
- Exact position
- Pawn structure (pawn-only bitboard key)
- Opening line (subtree)
- Material signature (endgames)
Each scope is just another hash key → O(1) lookup.

### Game review integration (later)
List notes relevant to the game, especially where the player deviated from a noted move.

## Search (☰ menu → "Search notes")
Global search by words/tags/fields. Current-position lookup is **not** needed here: Notes tab + e4 markers already do it.

### Text search: SQLite FTS5
- **BM25** ranking (Elasticsearch/Lucene default).
- Prefix (`isol*`), phrases, boolean, NEAR.
- Tokenizers: `porter` (stemming) and/or `trigram` (substring, typo tolerance); can index twice and merge.
- `snippet()` / `highlight()` for results.
- Keep SAN moves (`Nd5`, `O-O`) as single tokens.
- Field syntax parsed into filters: `tag:iqp`, `eco:B22`, `side:black`; rest goes to FTS.
- Lucene on Android judged overkill.

### Tags
- Facet chips with counts above results; tap to filter.
- Autocomplete from existing tags to avoid duplicates (`iqp`/`IQP`/`isolani`).

### Results list
Mini board + highlighted snippet + tag chips; tap loads the position in an analysis tab.

### Optional later: semantic text search
On-device sentence embeddings, only if keyword search proves insufficient.

## Fuzzy search based on the current position
"Show notes on positions similar to this one." Notes count is small (thousands) → **brute-force scan** over all noted positions, rank by score, top k with a threshold.

### Handmade distance (start here)
- Bitboard Hamming distance: 12 bitboards (768 bits), XOR + popcount.
- Weight by piece type: pawns high, kings/castling side medium, minor pieces lower.
- Partial credit for nearby squares (precomputed 64×64 square-distance table).
- Feature bonuses: same material signature, same castling sides, same pawn structure per wing (queenside / center / kingside).
- Tune weights by eye on ranked results.

### Stockfish NNUE embedding (experiment)
Stockfish on the phone is the official ARM binary, run as a separate process
(packaged as `libstockfish.so`, android-stockfish-v1.md): an exported
function would first need Stockfish built by Aio64 itself, as a library.
Then:
- Set position, refresh accumulator, copy the feature-transformer output (clipped, pairwise-multiplied L1 vector, both perspectives, side to move first) as uint8 embedding.
- Store per note; rank with cosine similarity.
- Caveat: HalfKAv2_hm features are **king-relative** (mirrored); king placement may dominate similarity. Network is trained for eval, not similarity.
- Tests: move only the king one square (g1→h1) and measure cosine drop; compare top-5 vs handmade distance on familiar positions.
- If king effect is too strong, blend: `score = a·handmade + b·nnue_cosine`.
- Stockfish can also add cheap features: eval bucket (equal / edge / winning), best-move class from a short search.
- (Fattorini's NNUE not usable here.)

### UI
- "Similar to current position" mode in search, or a button in the Notes tab when there is no exact note.
- Results: mini board, similarity %, snippet; highlight differing squares on the mini board.

## Suggested order
1. Schema + position normalization + Notes tab + overflow slot.
2. e4 markers + one-ply lookahead.
3. FTS5 search with tags and field syntax.
4. Fuzzy position search (handmade distance).
5. Experiments: pawn-structure scope, Stockfish NNUE embedding.
