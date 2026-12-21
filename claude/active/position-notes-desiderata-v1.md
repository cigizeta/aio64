# Aio64 -- Position Notes feature (design summary)

Written with Claude.ai after a chat there, brought here by the developer
on 2026-12-21. Desiderata, not an approved design. Corrected here: the
dashes, Stockfish's origin, Explain's new name. It reverses two decisions
in TODO.md (Aio64 is not a database; user comments not planned), to be
settled when the feature is taken up.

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
