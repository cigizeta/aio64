# Notes' file names safe on Windows -- Plan

Status: approved (2026-12-30); the tests pass, the 27 notes are renamed and
pushed, and the old `draft:` lines are removed from them. The starting position's note
opens under its new name. Left: Chess Scriptorium reads the new names; then the code
that ignores `draft:` can go, and the script be deleted. The reasons are in `note-file-names-request.md`.

## Decided (developer, 2026-12-30)

- The existing notes are renamed by hand, once, with a throwaway script. Aio64 has no
  code for it.
- No backward compatibility: Aio64 knows the new names only. A file with an old name is
  not a note, and is left alone.
- The script stays in this repository's folder, ignored by Git.

## 1. Aio64

`NoteFile.kt`:

- A small Base32 encoder and decoder: RFC 4648's alphabet in lower case, no `=`.
  Kotlin's common library has Base64 only.
- `notePath(key)`: `notes/<Base32 of the FEN>.md`. The FEN is the key with its `/` and
  spaces back.
- `noteKeyAt(path)`: decodes the name, and takes it only if it is a position's and
  `notePath` of its key gives the same path again. This refuses capitals, stray final
  bits and old names.
- `NoteContent.write(key)`: `fen: <FEN>` is the header's first line, then the unknown
  lines as they were.
- `NoteContent.read`: leaves out a `fen:` line that is not indented, as it does `draft:`.
  So the line is never written twice, and the name counts if the two disagree: the line
  is put right at the next save that changes the text.
- The comments that describe the names are updated.

`NotesState.kt`: `send` passes the key to `write`.

Unchanged: the key inside Aio64, the files on the device, the commits' messages.

## 2. Tests

`NoteFileTest`:

- Base32: the RFC's own examples (`foobar` gives `mzxw6ytboi`), and back;
- a position to its path and back: the starting position, en passant, no castling;
- two positions that differ only by a piece's color, or by `KQ` and `kq`, have paths that
  differ also when capitals are ignored;
- not notes: an old name, a name in capitals, one with stray final bits, Base32 of
  something else, another folder or extension;
- `fen:` is written once after reading and writing twice, the other header lines are
  kept, and a wrong one is corrected.

`NotesSyncTest`: its GitHub in memory passes the key to `write`.

## 3. The script

`data/RenameNotes.java`: `/data/` is already ignored by Git. One Java file, started by
`java` without a build. It is given the path of a clone of the notes' repository, and:

1. stops, changing nothing, if the clone is on no branch (a detached HEAD, where a commit
   is easily lost), if it has uncommitted changes, or if two names in
   Git's index differ only by capitals: on Windows one has already overwritten the other;
2. finds the old names in `notes/`, and leaves every other file alone, new names included,
   so that running it twice does no harm;
3. stops, changing nothing, if a file has no header or its new name is already taken;
4. writes each note under its new name, with the `fen:` line first in its header, and
   removes the old file;
5. prints how many it renamed. It does not commit: the developer looks at the result
   first.

## 4. The renaming, in this order

1. On every device, save or discard every text not saved yet. The `fen:` line changes the
   files' SHAs, so a text left there would show a false conflict later.
2. Close Aio64 on every device. A version that does not know the names on GitHub takes
   the notes for deleted, and moves each one that is opened to the local trash.
3. Check that the notes are on one branch only. Today they are all on `notes`, and the
   default branch has none: the renaming is done on `notes`, with no merge before it. If
   `notes` has been merged and deleted meanwhile, it is done on the default branch.
4. Switch the clone to that branch, update it, run the script, look at the result, commit and push.
5. Switch Chess Scriptorium to the new names.
6. Install the new Aio64 on every device. It looks at GitHub once an hour at most: open
   it for the notes when an hour has passed since the last look. Each note is downloaded
   again when it is shown.

## Done when

The tests pass, the notes open on every device after the renaming, and a note saved then
appears on GitHub with its new name and one `fen:` line. Delete the script, and move this
plan and the request to `done/`.
