# Notes' file names safe on Windows -- Feature request

Status: requested (2026-12-30), from Chess Scriptorium, the tool that makes a book
from the notes. To be designed here first; no plan, no code yet.

## The problem

In the notes' repository on GitHub, a note's file is named after its FEN:
`notes/<FEN with "-" for "/" and "_" for " ">.md` (`notePath` in `NoteFile.kt`).
In a FEN, capitals matter: `N` is a white knight, `n` a black one. In Windows' file
names they do not, nor in a Mac's as it is normally set up.

So two different notes can have names that are one and the same file there, when their
positions have the same squares occupied and differ only in the color of some pieces,
or in who may still castle (`KQ` and `kq`). An invented example:

    4k3-8-8-8-8-8-8-N3K3_w_-_-.md
    4k3-8-8-8-8-8-8-n3K3_w_-_-.md

In a clone on Windows, Git writes one over the other, then shows a change that nobody
made. Committing it would put one note's text in the other's file. It is rare, but
nothing prevents it, and a format for anyone's notes should not have this flaw.

**Aio64 itself is not affected.** It never clones: it reads and writes through GitHub's
API, which tells capitals apart. On the device, `NoteStore` already names files by the
key in hex, for this very reason, with a test (`piecesDifferByCaseAlone`). Only the
names in the repository are left.

## What is asked

1. **The file's name** is the FEN in Base32, in lower case, without the final `=`, then
   `.md`:
   - the FEN is the real one, with `/` and spaces, without its two counters: pieces,
     side to move, castling, en passant only when the capture is legal. That is
     `position.sanitized().noteFen`, as today but for the replaced characters;
   - its bytes are ASCII; the alphabet is RFC 4648's (`a` to `z`, `2` to `7`). The RFC's
     own example: `foobar` gives `mzxw6ytboi`.
2. **The FEN is written in the header,** so that whoever opens the file knows the
   position:

       ---
       fen: 4k3/8/8/8/8/8/8/N3K3 w - -
       ---

       The text.

3. **The existing notes are renamed,** once, and get the `fen:` line.

Why Base32: it is an encoding, not a hash, so two notes can never share a name, and
the name alone still gives the position: `list()` goes on needing no note's content.
Not Base64, which uses both capitals and small letters. Not hex, which is longer: at
most some 130 characters in Base32, 162 in hex. The Scriptorium already uses Base32 for
the addresses of its pages, so a note and its page will have the same name.

What is lost: a position can no longer be recognized from the list of files on GitHub.
Hence the `fen:` line. The commits' messages ("Note: ...") can keep the readable key.

## To settle in the design

- **The renaming.** Proposed: by Aio64, in a single commit through GitHub's Git Data API
  (a new tree, a commit, then the branch), so that there is never a moment with half of
  the notes renamed. The other way is to read both names for a while, and rename each
  note at its next save: then what happens when both files are there must be said too.
- **The branch.** `notes` comes and goes, and without it `list()` reads the default
  branch: the old names can be on either.
- **An older Aio64 on another device.** `noteKeyAt` gives null for a name it does not
  know, so every renamed note looks deleted on GitHub: when it is shown, `refresh` moves
  the local copy to the trash. Nothing is deleted on GitHub, but saving there would make
  a file with the old name again. Every device is to be updated before renaming, or the
  new version must cope with old names that come back.
- **The local notes** know the SHA of their file. The `fen:` line changes the content,
  so it changes the SHA too: after the renaming, each will look changed on GitHub and
  be downloaded again. Texts not saved yet must survive this without a false conflict.
- **`fen:` in `NoteContent`.** The header's unknown lines are kept as they were. This one
  is Aio64's own: written from the key at every save, and left out when reading, as
  `draft:` is, or it would be written twice.
- **A `fen:` that contradicts the name,** in a file edited by hand. Proposed: the name
  counts, and the line is put right at the next save. The Scriptorium will stop with an
  error instead.

The key inside Aio64 need not change: only the names in the repository, `notePath` and
`noteKeyAt`, and the header.

## Tests

- a FEN to its name and back, for the starting position, en passant, no castling;
- the two invented positions above have names that differ also when capitals are ignored;
- a name that is not Base32, or not a position's, is not a note and is left alone;
- the `fen:` line is written once, however many times the note is saved, and other
  header lines are kept;
- the renaming: from old names, from a mix of the two, and when run twice.

## Together with Chess Scriptorium

The format is an agreement between the two, as `NoteFile.kt` says. The Scriptorium will
read the new names once this is designed, and must be changed at the same time as the
notes are renamed: until then it reads the old ones.
