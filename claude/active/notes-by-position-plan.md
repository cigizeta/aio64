# Notes by position, saved on GitHub -- Plan

Status: approved (developer, 2026-12-26). Steps 1 and 2 are written
and on the phone; step 3 is written and pushed; step 4 is written and
its tests pass, and it saves on GitHub from the phone; Windows still to be
checked (TODO.md has the list). The repository
`chess-notes` is created: private, `main` with a README, squash merges only,
branches deleted after a merge. It starts
from aio64-notes-sync.md, a spec written in a Claude.ai chat, and replaces it
wherever they differ. It also replaces game-notes-plan.md (one note per game)
and, in position-notes-desiderata-v1.md, the notes server on the LAN.

## Decided (developer, 2026-12-26)

- **One note per position**, no longer per game. No notes exist yet: nothing
  to migrate.
- **Every board has notes, except TV.** Your ongoing games too: your own notes
  are fair in correspondence, as an opening book is.
- **Kept on GitHub**, in a private repository (`chess-notes`). Aio64 writes
  only to its branch `notes`, never to `main`. The developer opens a pull
  request from `notes` to `main` when he wants, and squash-merges it; GitHub
  then deletes `notes`. Aio64 never touches the public `chess-book`.
- **Save commits.** One button: Edit, which reads Save while editing. Nothing
  else ever sends a text.
- **Leaving without Save loses nothing and asks nothing** (to ask AI, for
  instance): the text stays on the device, and is there as it was left.
- **The same note changed elsewhere meanwhile:** the commit is refused, and a
  dialog asks which text to keep. No merged text.
- **A new note is an empty page.** No template.
- **Markdown, typed by hand**, shown formatted when reading. Version 2: a rich
  editor for a subset of it, the files unchanged; designed for the desktop
  first, where the book is written, the phone getting the actions that fit
  (developer, 2026-12-26).
- **Draft or Fair copy:** every new note is a draft; a fair copy is ready for the
  book. The word stands at the left of the row below the note and opens a menu
  with the two. Not a switch: neither is the other turned off. Not two halves
  side by side: with a large font they would not fit a phone. The file says `draft: true` or `draft: false`.
- **No title in Aio64:** the exporter makes it. No path of moves either: a
  position has several, none of them special. No game IDs: the book is not
  about the developer's games.

## The file

`notes/<key>.md`. The key is `Position.noteFen` (pieces, side to move,
castling, en passant only when a capture is legal), `/` written as `-` and
spaces as `_`:

`rnbqkbnr-pppppppp-8-8-4P3-8-PPPP1PPP-RNBQKBNR_b_KQkq_-.md`

```markdown
---
draft: true
---

What matters in this position.
```

UTF-8, `\n`, one newline at the end. Header fields Aio64 does not know are kept
as they are. A file without a header, or whose name is no position, is left
alone.

On the device the files keep their names in hex, as now: Windows ignores case,
and `N` and `n` are different pieces.

## The Notes tab

```
[ the note, formatted                     ]

 Draft v                 Delete   [ Edit ]
```

- The note of the position on the board; it changes with every move.
- "No note for this position." without one, and no menu.
- **A text not saved yet:** shown as it was left, with "Not saved" in the
  menu's place. Edit goes on from there.
- **Choosing the other word commits at once** when reading: it is deliberate
  too. The menu is in the editor as well (developer, 2026-12-26), where the
  choice is saved with the text, by Save.
- **Discard** (developer, 2026-12-26), in the editor, beside Save, only when
  something changed: after a dialog, the note is again as it was last saved.
  Nothing is deleted, and nothing goes to the trash. Not Delete, which there
  could mean the note or what was just typed.
- **Saving:** the button reads "Saving..." until GitHub answers. Done, the
  editor closes. Failed, a dialog says why, and the editor stays with its text.
- **Delete** (developer, 2026-12-26), beside Edit, only when there is a note:
  what is deleted is in sight. No Clear in the editor, too much like it. A text not saved goes with it. A dialog asks first; both go to
  the trash (see "GitHub"). If GitHub cannot be reached, a dialog says why and the
  note stays.
- **Emptied and saved,** the note is deleted too. An empty new one is not
  created.
- **Portrait:** the editor covers the board, as now. Its top bar reads "Note
  after 3. Bc4". The text has its rounded frame, and Save is at the bottom
  right, above the keyboard, as in landscape (developer, 2026-12-26): the rich
  editor's actions (version 2) will go at the top, below the bar. The back arrow
  and the keyboard closing leave without saving.
- **The move list** marks the moves whose position has a note, with the Notes
  symbol, in variations too.

## Finding notes again: the Notes page

- **No list of the saved notes** (developer, 2026-12-29): arranging them is the
  exporter's job. The page, in More, has "Sync notes", the notes not saved and
  the trash. Saved notes are found on the board: the Notes tab and the marks in
  the move list. The first version listed every note.
- **Not saved (2),** only when there are some: nothing else leads back to them.
  To be reviewed: the developer has feedback to give on it.
- A row: a small diagram and the note's first line. A tap on a note not saved
  opens the position on the Analysis board, at its Notes tab; Back returns to
  the page. If the analysis there has the position, the board goes to it;
  otherwise the position replaces the analysis.
- **Fair play:** the current position of an ongoing game opens that game, never
  the Analysis board: one tap would put it in front of the engine.
- **An idea for version 3 (developer, 2026-12-26), not designed:** a navigator
  on the Analysis board, from note to note: the nearest ones ahead ("Leads
  to") and behind ("Reached from"), with the moves between. It needs a graph
  of moves really played, from the games or the Explorer's book.

## Moves in the text (developer, 2026-12-26)

- **No move numbers.** The same position comes up at different numbers: the
  Petroff 3. Nxe5 d6 4. Nf3 Nxe4 5. d3 Nf6 6. d4 d5 is the Exchange French, two
  moves later. The position says who is to move.
- **Between backticks,** a pipe after each Black move, where the next number
  would be; three dots first when the line begins with Black:

  ```markdown
  The main line is `Bd3 Bd6 | O-O O-O | Bg5`, while `c4` attacks the centre at
  once.
  ```

- **Every line starts from the note's position** (developer, 2026-12-26):
  `Bc4 Bc5 | c3`, never `c3` alone for the move after them, which would mean
  c3 at once. So a line can always be numbered, checked and played.

- **Backticks mean moves, always:** notes have no other use for code. So `e4`
  in backticks is the move, and e4 without them the square. Bold is only
  emphasis.
- **Shown in a bordered box,** a thin divider for each pipe.
- It is how the developer writes: Aio64 neither checks nor corrects it, and a
  box shows whatever is between the backticks. Later, perhaps: a tap on a box
  plays its line on the board.

### Later: move numbers when shown (developer, 2026-12-26)

Not for version 1; the algorithm is to be worked out in a later version. The
text still holds no numbers; whoever shows it adds them.

- **On a board in Aio64:** from the moves played there.
- **In the book:** from the most played path to the position, the same one that
  gives the title. Not the shortest: always legal, but it can be another
  opening (the Petroff above would be numbered as the French) or go through a
  blunder.
- **Perhaps also:** the path must appear whole in one real game. Then no graph
  is needed: of the games that reach the position, take the most common order of
  moves. Open: ties, frequent deep in a game, where each order was played
  once; and a position no game reached.
- **The games are Lumbra's,** or another PGN the user brings, not the
  developer's. So a thematic game is no trouble: Chess.com gives it as a FEN
  and the moves after it, without the opening's, but its start is a common
  position.
- **A position those games do not have** (proposed, not settled): first the
  lines in the other notes, each playable from its note's position, join the
  graph; if still not reached, the exporter asks for the moves once and records
  them in `chess-notes`, as it does a title.

## Markdown

- Our own small renderer: paragraphs, headings, bold, italic, lists, links,
  quotes, moves (inline code). Anything else is shown as typed. First to be checked:
  what the Wikibook tab's rendering can lend.
- As Pandoc, which makes the book: a list or a heading needs a blank line
  before it; a single line break is a space.
- **No numbered lists** (developer, 2026-12-26): a number and a period at the
  start of a line are text, always, so that a `3. Bc4` typed out of habit is
  never an item. Nothing is guessed, and Save never changes what was typed. Lists have
  dashes. Only GitHub's own page still shows such a line as a list.

## GitHub

Settings, a section of its own: the repository (`owner/name`), "Connect to
GitHub", the last sync or error, and "Sync notes".

**The token** (developer, 2026-12-26) is a fine-grained one, made on GitHub for
the notes' repository alone, with Contents: read and write, and pasted in
Settings on each device. A GitHub App, whose device flow needs no pasted token,
was written first and dropped: the developer does not want to register one.
Nothing is taken for granted in the code, so that whoever clones Aio64 can use
an account of their own: the repository comes from Settings and its default
branch is asked of GitHub (wherever this plan says `main`).

The section itself holds the instructions (developer, 2026-12-26), until
connected:
1. Create a private repository on GitHub for your notes, with a README.
2. Type its name here, as `owner/name`.
3. Create a token for that repository only. (Button: opens the page.)
4. Paste it here. (Hidden as a password; "Connect" checks it with GitHub.)

Once connected: the account, the repository, the last sync or error, "Sync
notes" and "Remove token". The token is stored encrypted as the Lichess token is
(Android Keystore, Windows Credential Manager), never logged nor shown. One that
GitHub refuses, expired or revoked, is forgotten, and Settings asks for a new
one.

Until a repository is chosen in Settings, Save keeps the note on the
device, as in step 2, and it counts as saved. Once one is chosen, such notes
read "Not saved" until each is saved there: Edit, then Save.

**What the device remembers** for each note: the text last seen on GitHub with
its blob SHA, and the text not saved yet with the SHA it started from.

(To be replaced: see notes-github-check-plan.md, developer, 2026-12-29.)

**Syncing** (the developer's word, 2026-12-26, as "Sync games", which only
brings in too), at the start, on return to the screen, and with "Sync notes",
in Settings and on the Notes page, where "Last synced at ..." stands above the
list. It never sends a text not saved: it only says how many there are.
1. One call lists the branch's files with their SHAs (`git/trees/notes`,
   recursive). Without the branch, `main` is read: it has the same files after
   a squash merge.
2. Only the notes whose SHA changed are downloaded.
3. A text not saved yet is never touched.
4. Notes that are gone from GitHub go to the device's trash, without a word
   (developer, 2026-12-26: like a photo deleted on Google Drive). Only when
   GitHub gave the complete list: offline, after an error or with a list marked
   `truncated`, nothing is removed. Nor when the repository was changed in
   Settings: the old one's notes were not deleted.

**The trash** (developer, 2026-12-26), each device its own:
- A deleted note goes there, whether deleted here, on another device, or lost
  with a pull request closed without merging.
- "Trash (3)" on the Notes page, always open (developer, 2026-12-29; it read
  "Recently deleted"); "The trash is empty." without any. "Restore" brings a
  note back as "Not saved" and opens its position, as a tap on a note not saved
  does; Save puts it on GitHub again.
- **Restore is refused when the position has a note,** saved or not (developer,
  2026-12-29): a dialog says to delete that one first, which puts it in the
  trash. Before, the restored text covered the newer note, and one of the two
  was lost at Save or Discard.
- So a position can have several notes there, each a row of its own, the last
  deleted first. A row shows the date and time it was deleted; a tap shows the
  whole note, formatted, with Restore and Close.
- After 30 days a note there is removed for good, without a word.
- A text not saved, on a note deleted elsewhere, stays; saving it creates the
  note again, without asking.

**Saving:** one `PUT`, or `DELETE`, of the one file, with the SHA it started
from. One at a time: GitHub refuses parallel writes. Without the branch `notes`,
it is created first, from the latest commit of `main`; only a write creates it,
never a sync. If GitHub has another SHA, the write is
refused, the note there is downloaded, and the dialog asks. The commit message:
`Note: <key>`, or `Note deleted: <key>`.

**Errors:** no connection; token refused or expired; repository not found (what
GitHub answers also when the token has no access to it). Each says so in plain
words, never with the token.

From GitHub's documentation (read 2026-12-26): the calls above, that writes must
be serial, that a private repository without access answers 404. Not stated
there, so to be tried once by hand: the status of a write with an old SHA (409
or 422) and of an expired token. The code takes both 409 and 422 as a refusal,
and tells by reading the file again.

## Steps

Each can be tried before the next.

1. **The key, the file's name and its content,** as pure functions, with tests.
   `NoteKeyTest` already covers the key.
2. **Notes by position on the device:** `Note`, `NoteStore`, `NotesState`, the
   Notes tab, the marks in the move list, the Notes page. Save keeps the note
   on the device.
3. **Markdown,** shown formatted.
4. **GitHub:** the API behind an interface, with a fake for the tests; Settings
   and the token; Save and sync.
5. **The first real note,** from the phone to Windows and back; then a pull
   request, squash-merged.

## Tests

- The four example names of aio64-notes-sync.md, both ways.
- Moves between backticks: one, a line with pipes, one beginning with Black, a
  backtick never closed (shown as typed).
- Unknown header fields survive a save; a foreign file is left alone.
- Two move orders reach the same note; TV has none.
- Leaving the editor and coming back: the same text, nothing sent. The same
  after the app is killed.
- Save sends once; failed, the text stays; emptied, the note is deleted.
- Changed elsewhere: refused, and each answer to the dialog.
- Syncing: a new, a changed, a deleted note; one with a text not saved.
- Nothing removed after an error, with a truncated list, or when the repository
  was changed.
- The trash: filled by Delete and by a sync, Restore, refused over another note,
  emptied after 30 days.
- The branch missing: read from `main`, created at the next Save, not by a
  sync.
- `3. Bc4` at a line's start, alone and on several lines, stays text; a list
  with dashes is a list.

## For the exporter's spec (chess-book-exporter.md, the other repository)

Decided here, against that spec:

- The header holds `draft` alone: no `opening`, `number`, `created`, `source`.
- The exporter makes the titles: the position's own opening name; else that of
  the nearest named position before it in the graph, the most frequent if
  several; else it asks for one. Each title is recorded in `chess-notes` at the
  first publication and never changes by itself; it can be corrected by hand.
- Notes have no numbered lists: before Pandoc reads a note, the period of a
  number at the start of a line is escaped (`3\. Bc4`), always. The warning
  about such lines goes.
- Moves have no numbers and stand between backticks (see "Moves in the text"):
  that is where the notation switch and `check` find them, played from the
  note's position. A move in backticks that is not legal there is a warning.
- The notation switch (a later version) is prepared by the exporter, in Python
  (python-chess), not in the browser with chess.js: the page holds both forms,
  and the switch shows one. Writing the descriptive form is our own function.
- No link to the source game.
- The frequencies come from a PGN file, whichever the user brings (as this
  repository's book tool does), not from the developer's games. Neither the
  games nor the counts are published.
