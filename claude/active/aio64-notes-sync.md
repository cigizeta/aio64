# Aio64: notes by position, synced with GitHub

Spec for Claude Code, working in the **Aio64** repository.
The companion spec, `chess-book-exporter.md`, covers the program that turns the notes into a book.
Section 2 (the note format) is the contract between the two and has the same rules in both files.

Before writing code, read the existing codebase and follow its conventions (Kotlin, Compose,
Material 3, the existing local database, WorkManager). Where this spec and the code disagree
about something already built, stop and ask.

## 1. Goal

The user writes one note per chess position, while choosing a move and again during post-game
analysis. Notes are shared between his devices through a private GitHub repository, and later
become a book.

- Notes by position **replace** notes by game. No notes exist yet, so there is nothing to migrate.
- One text per position. No separate "during" and "after" fields.
- The app works fully offline. GitHub is only for synchronization.

Two repositories:

| Repository | Visibility | Written by |
|---|---|---|
| `chess-notes` | private | Aio64 (branch `notes`, folder `notes/` only) and the user |
| `chess-book` | public | the exporter only; Aio64 never touches it |

## 2. Note format (shared contract)

### 2.1 Position key

The key is the FEN **without the halfmove and fullmove counters**: pieces, side to move,
castling rights, en passant square.

The en passant square is written **only if an en passant capture is actually legal**; otherwise `-`.
Many libraries write it after every double pawn push, so check this explicitly.

### 2.2 File name

`notes/<key>.md`, with `/` replaced by `-` and the spaces between fields replaced by `_`.

| Position | File name |
|---|---|
| 1. e4 | `rnbqkbnr-pppppppp-8-8-4P3-8-PPPP1PPP-RNBQKBNR_b_KQkq_-.md` |
| 1. e4 e6 2. d4 | `rnbqkbnr-pppp1ppp-4p3-8-3PP3-8-PPP2PPP-RNBQKBNR_b_KQkq_-.md` |
| 1. e4 e5 2. Nf3 Nc6 3. Bc4 | `r1bqkbnr-pppp1ppp-2n5-4p3-2B1P3-5N2-PPPP1PPP-RNBQK2R_b_KQkq_-.md` |
| 1. e4 a6 2. e5 d5 (en passant legal) | `rnbqkbnr-1pp1pppp-p7-3pP3-8-8-PPPP1PPP-RNBQKBNR_w_KQkq_d6.md` |

To decode: split on `_` into four fields, then replace `-` with `/` in the **first field only**.

File names are case-sensitive (`N` and `n` are different pieces). Never compare them ignoring case.

### 2.3 Content

UTF-8, `\n` line endings, exactly one newline at the end. YAML header, then Markdown.

```markdown
---
opening: "Italian Game"
number: null
created: 2026-12-26
source: "https://lichess.org/abcdefgh"
draft: true
---

What matters in this position.

### Plans

**White:** ...

**Black:** ...

### Replies

**3...Bc5**: the natural move, because ...

**3...Nf6**: attacks e4 and invites 4. Ng5.

### My games

What I played, and what I learned.
```

| Field | Meaning |
|---|---|
| `opening` | Lichess opening name (2.4). Never changes after the first successful sync, except by hand |
| `number` | Integer, or `null` for the unnumbered note (2.4). Same rule |
| `created` | Date, `YYYY-MM-DD` |
| `source` | URL of the game where the note was created, or `null` |
| `draft` | `true` for every new note. The exporter skips drafts |

Unknown header fields must be preserved when a note is rewritten.

The body has no title and no diagram: both are generated from the header and the file name.
All sections are optional. Text describes only what is on the board, never "the last move",
because the same position can be reached by several paths.

### 2.4 Name and number

Names come from <https://github.com/lichess-org/chess-openings> (CC0), files `a.tsv` to `e.tsv`,
columns `eco`, `name`, `pgn`. Bundle the data in the app, pre-computed as a map from position key
(2.1) to name. No network access.

1. If the position is in the data, use its name.
2. Otherwise use the name of the closest earlier named position **in the game being viewed**.
3. If there is none, use `Unnamed`.

The number makes the pair (`opening`, `number`) unique:

- `null` only if the position itself is in the data (rule 1) **and** no other note has that name
  without a number.
- Otherwise, one more than the highest number used with that name, starting at 2.

Rule 1 alone does not guarantee uniqueness: about 300 names in the data cover more than one position.

The number is **provisional until the note has been pushed once**. Two offline devices can choose
the same number (see 4.4).

## 3. User interface

- **Notes tab**, after the Wikibooks tab (W) and before the robot; database and postcard move into
  the overflow slot. If the current navigation has already changed, ask where it should go.
- The tab always shows the note of the **position on the board**. If there is none, offer
  "Create note", which inserts the template of 2.3 with empty sections.
- Markdown editor and preview: see 3.1.
- A "Draft" switch that sets `draft`.
- The move list marks the positions that have a note.
- Autosave to the local database only. Saving never causes network traffic.
- The Notes tab shows no engine output. Existing rules about not analyzing games in progress stay
  as they are.
- Deleting a note asks for confirmation, and is propagated at the next sync.

Settings: repository (`owner/name`), access token, "Sync now".
Show the last successful sync time and the last error, if any.

### 3.1 Markdown editor and preview

**Two modes, one at a time:** Edit and Preview, with one button to switch. No split view: the board
already takes most of the screen. A position that has a note opens in Preview; a new note opens in
Edit. Switching mode keeps the scroll position as far as possible and never loses text.

**Edit** shows the Markdown source as plain text; no rich-text editing. A small toolbar above the
keyboard inserts: heading, bold, italic, list, link, and **move**. The move button lists the legal
moves of the current position and inserts the chosen one in bold, with the right number:
`**3. Bb5**` for White, `**3...Bc5**` for Black. Take the number from the game being viewed.

**Preview** renders the note as the reader will see it: the title from the header (`opening` and
`number`), then the text. The YAML header is never shown, in either mode. `draft` has its own
switch, and the other fields are managed by the app. Empty sections are hidden, as in the book.

**Supported Markdown:** paragraphs, headings (`###` and below), bold, italic, lists, links,
quotes, inline code. Anything else is kept in the text and shown as it is. No HTML and no images.

The book is rendered by Quarto, which uses Pandoc. The preview must not promise something
different, so follow Pandoc where the rules differ: a list or a heading needs a blank line before
it, and a single line break does not start a new line.

**Moves at the start of a line.** In Markdown, a line starting with `3. Bc4` is a numbered list, so
the move number is lost or changed. Bold moves (`**3. Bc4**`) are safe. When a line starts with a
number, a period, a space and a legal-looking move in SAN, write the period as `\.` when leaving
Edit mode. Do not touch real lists.

**Rendering:** first check what the app already uses to show formatted text, for example in the
Wikibooks tab, and reuse it if it is suitable. Otherwise propose a maintained library for Compose
and ask before adding it. Rendering works offline.

## 4. Synchronization

### 4.1 Access

- GitHub REST API; no Git on the phone.
- Fine-grained personal access token, restricted to `chess-notes`, with *Contents: read and write*.
- Store it encrypted with a key from the Android Keystore. Never log it, never include it in
  backups or error messages.
- Tokens expire. On 401 or 403, stop, keep everything local, and show a clear message.

### 4.2 When

- When the app goes to the background and there are local changes, through WorkManager with a
  network constraint.
- When the app starts, to receive changes.
- On "Sync now".

Only one sync runs at a time. If nothing changed, no commit is created.

### 4.3 The branch

The app always uses the branch **`notes`**, and never writes to `main`.

The user opens a pull request from `notes` to `main` whenever he wants and squash-merges it.
GitHub then deletes `notes`. If the app does not find `notes`, it recreates it from `main`.

The app never force-pushes.

### 4.4 Algorithm

For each note, store locally the **base**: the text and blob SHA at the last successful sync
(none if never synced). Compare file contents only, never commits or timestamps: commit history is
rewritten by every squash merge, while blob SHAs survive it.

A blob SHA can be computed locally: SHA-1 of `"blob " + byteLength + "\0" + bytes`.

1. Read the ref `heads/notes`. If missing, create it from `heads/main`. If creation fails because
   it now exists, another device was faster: read it.
2. Read its commit and the recursive tree. Consider only `notes/*.md`.
3. For each file, compare local (L), base (B) and remote (R):

| Case | Action |
|---|---|
| L = R | Nothing; set the base |
| L = B, R differs | Take R |
| R = B, L differs | Push L |
| L, R, B all different | Conflict (4.5) |
| No B, no R | New note: push it |
| B exists, R missing, L = B | Deleted remotely: delete locally |
| B exists, R missing, L differs | Keep L and ask the user: restore or delete |
| Deleted locally, R = B | Delete remotely |
| Deleted locally, R differs from B | Take R, and tell the user |

4. Check the number of every never-pushed note against all the notes now known; renumber the
   never-pushed one if the pair (`opening`, `number`) is taken.
5. If there is something to push: create **one** tree (with `base_tree`), **one** commit whose
   parent is the ref read in step 1, and update the ref with `force: false`.
6. If the update is rejected, or the ref no longer exists, start again from step 1
   (at most 3 times, then report an error).
7. Only after success, update the bases.

Commit message: `Notes: N changed, M deleted`.

### 4.5 Conflicts

Keep both texts in the same note, and mark the note as conflicted in the interface:

```text
<<<<<<< this device
...
=======
...
>>>>>>> GitHub
```

The user edits it by hand. A note containing these markers is never pushed.
Keep R as the new base, so that the corrected text is pushed normally.

### 4.6 Never lose text

If the user closes a pull request **without merging** and `notes` is deleted, the recreated branch
lacks the latest notes. By the table above, every device would delete them or go back to older text.

- Every local text that a sync replaces or deletes goes to a local **trash**, kept for 90 days,
  with a "Restore" action.
- If one sync would replace or delete more than 5 local notes **and** `notes` had to be recreated,
  ask for confirmation before applying anything.

## 5. Structure

Keep the sync engine separate from notes, as a "sync this folder" component that knows nothing
about chess. Conflict handling and the check of step 4 are supplied by the caller. Game reviews may
use the same component later. **Do not implement review sync now.**

## 6. Tests

- Key and file name: the four examples of 2.2, encoded and decoded.
- 1. e4 e6 2. d4 and 1. d4 e6 2. e4 give the same key.
- Naming: exact match, inherited name, name already taken, no name.
- Each row of the table in 4.4, with a fake GitHub server.
- Two devices, both offline, create different notes with the same provisional number.
- Rejected update, then success on the second attempt.
- Branch missing after a squash merge: unsynced local notes are pushed, nothing else changes.
- Branch missing after a pull request closed without merging: confirmation is asked, nothing is lost.
- Header fields unknown to the app survive an edit.
- Markdown: `3. Bc4 is natural` at the start of a line is shown with its number, `**3. Bc4**` is
  unchanged, and a real numbered list stays a list.
- Edit, Preview and Edit again leave the text identical, except for that escape.

## 7. Order of work

1. Key, file name, note format, opening names, with tests.
2. Notes tab with editor and preview, local only.
3. Sync engine against a fake server, with tests.
4. Real GitHub, with one note travelling between two devices.
5. Trash, conflict display, error messages.

Stop after each step so that the user can try it.

## 8. GitHub settings (done by hand, once)

In `chess-notes`: private; allow **only squash merging**; turn on **Automatically delete head
branches**. The second setting matters: if `notes` survives a merge, later pull requests show false
conflicts.
