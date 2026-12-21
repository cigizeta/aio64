# Position notes, plan v1

Design: position-notes-desiderata-v1.md, "Decided with the developer
(2026-12-21)". Status: approved by the developer on 2026-12-21;
implemented and checked by the developer the same day (tests, desktop
compile, phone, app killed while typing). Not checked: the conflict
dialog, which needs the server. Left for later: the server (after the
Windows pass), the desktop's Notes tab (Windows pass), and the
desiderata's other features.

Added while implementing: a draft is kept apart (`drafts/<key>.json`)
from the note until its session ends; drafts left by a killed app are
committed at the next start. A session that changed nothing changes no
version. Android's Back needs no handler: the keyboard is always open
while editing, and Back closes it first, which ends the session.

## Scope

On the phone (portrait): one note per position, kept on the device, the
Notes tab, the overflow slot for Finished and Ongoing games, the mark in
the PGN tab. Stored so that the server (after the Windows pass) changes
nothing in what is kept. Not in v1: the server, tags, search, scopes,
lookahead, similar positions, the desktop's Notes tab.

## Steps

1. **The position's key** (`shared`, chess). `Position.zobrist` already
   leaves out the move clocks and counts en passant only when a capture
   is legal: it is the key. Add `Position.noteFen`, the FEN with the
   same normalization (no clocks; en passant square only when legal),
   kept in each note to rule out a collision. Tests: transpositions give
   the same key and FEN; an en passant square without a legal capture is
   dropped; the clocks do not matter.

2. **`NoteStore`** (`shared`, jvmAndAndroidMain, as `WikiStore`). In its
   folder: `index.json`, every note's key, version, change time and
   deleted flag; `notes/<key in hex>.json`, one file per note (key, FEN,
   text, version, change time). Each file written to a temporary file,
   then renamed. A file that cannot be read counts as absent; one that
   cannot be written is reported, not hidden (a note must not be lost
   silently). A deleted note keeps its index entry, flagged, with its
   version and time, and loses its file.
   - `index()`: the notes known, kept in memory by the caller.
   - `note(key)`: the note, or null.
   - `draft(key, fen, text)`: saved as typed; the version unchanged.
   - `commit(key, base)`: the editing session ends: refused if the
     stored version is not `base` (the optimistic lock; on one device it
     cannot happen, but the check is there for the server); otherwise
     version + 1 and change time now; an empty text becomes a deletion.
   Tests: draft then commit raises the version once; several drafts in
   one session, once; a stale `base` is refused and changes nothing;
   empty means deleted, and the entry stays; a damaged file counts as
   absent; reading back after a new `NoteStore` on the same folder.

3. **`AnalysisState`**: `notes`, set by the app (as `wikibook`), and the
   index in memory. `hasNote(position)` for the marks and the tab's dot;
   the editing session: start (fetch the note and its version), text
   changed (a draft a second after the last keystroke, as the session is
   saved), end (commit). The session ends on: the back arrow, Android's
   Back, the keyboard hidden, a move on the board, another tab, the app
   leaving the screen. **Off in a live game** (developer, 2026-12-21):
   no reading, no writing, no marks, as the engine, the Explorer and the
   Wikibook; a note is free text and could carry engine lines from
   elsewhere. A finished game opened from Finished games has its notes.
   Tests (JVM, a folder in a temporary directory): one session, one
   version; a move on the board ends it; a live game shows no note.

4. **The `edit_note` symbol**, drawn on a Canvas like the robot's head
   and the postcard: a sheet's lines and a pencil, after Material's
   outline. One function, two sizes: the tab's and the mark's.

5. **The tab row** (`PortraitScreen`): `PortraitTab.Notes` after the
   Wikibook, before Ask AI. Eight tabs do not fit: the last slot becomes
   the **overflow slot** for Finished and Ongoing games: three dots side
   by side (developer, after the first try: the slot stands for every
   tab that does not fit, not for the last one used, so not its symbol
   with a ▾; horizontal, as Apple's and Chrome's "more tabs", not ⋮,
   an app menu's); a tap always opens the list of the two, symbols only
   like the tab row (developer), the current one underlined as there;
   the line under it only while one of them is shown. A dot on the Notes
   symbol when the board's position has a note.

6. **The Notes tab, reading:** the note in Ask AI's rounded frame, its
   text scrolling, with a bottom margin as tall as the button; the text
   ignores taps. **"Edit"** pinned in the lower right corner, in "Ask
   ChatGPT"'s style. No note: "No note for this position" and the same
   button. Live game: "Live game on Lichess: notes are off."

7. **The editing screen:** the note's text field over the whole screen
   above the keyboard, the board hidden; the top bar a back arrow and a
   title, the position ("after 14. Nd5", or "Starting position"). The
   cursor at the **start** of the text when it opens (developer: the
   start is what is in view), then where the user taps; never moved
   when the keyboard opens (as Ask AI's field now). `BackHandler` for
   Android's Back. Its ends as in step 3.

8. **The mark in the PGN tab** (`PgnFlow`): after a move whose position
   has a note, the small `edit_note`, variations too; a tap on it goes to
   the move and opens the Notes tab.

**Android as generally as possible** (developer, 2026-12-21): everything
but the wiring in shared code, composables included, so the desktop
takes it up in its Windows pass. Until then the desktop is not fixed: if
the shared marks show there without a Notes tab to open, that is left
for the Windows pass.

9. **Android wiring** (`MainActivity`): `NoteStore` in `filesDir/notes`,
   kept by app updates, deleted on uninstall.

## To check

- `./gradlew :shared:jvmTest`
- `./gradlew :desktopApp:compileKotlin` (compiles, opens nothing)
- On the phone: write a note, close the keyboard, read it; the mark
  after the move, its tap; the dot on the tab; the same position by
  another move order shows the same note; empty the text: the note, the
  mark and the dot are gone; Android killing the app while editing (in
  developer options: "Don't keep activities"), the text kept; the
  overflow slot with Finished and Ongoing games.
