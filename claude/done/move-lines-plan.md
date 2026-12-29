# Moves in the notes: plain text, checked lines -- Plan

Status: done (2026-12-29), all four steps pushed, tried by the developer on
Windows (the MSI) and on Android, with the system's fonts; a fallback font only
if a phone ever lacks a symbol. Left: the exporter's part. It starts from
aio64-notes-move-lines-spec.md, written in a Claude.ai chat, and replaces it
wherever they differ. It also replaces "Moves in the text" and "Markdown" in
notes-by-position-plan.md.

## Decided (developer, 2026-12-29)

- **Notes are plain text.** No Markdown, no links, no rich editor later: the
  notes are for playing chess, not for looking nice. Read or edited, a note
  shows exactly what was typed, line breaks included.
- **Moves stand in square brackets:** `[e4 e5; Nf3 Nc6;]`. Every pair of
  brackets is a line of moves, and is checked. Backticks mean nothing.
- **A semicolon after every Black move, the last one too,** out of discipline.
- **`x` is optional, `+` is not.** A pawn's capture can be as short as `fg`.
- **Errors are underlined in red,** in the editor, and block Save.
- **Nothing typed is ever replaced,** as Word does. A row of buttons above the
  text inserts the evaluations' symbols, which no keyboard has.
- **Evaluations as chess books print them:** the notes are no programming
  language. One character each, but for `+-` and `-+`, which have none (a plain
  `+` is a check and `-` is nothing).
- No boxes around moves.

## The syntax

- Every line starts from the note's position, which says who is to move: no
  numbers, and no dots when Black begins (`[Nc6; Bb5 a6;]`).
- **Semicolon:** right after a Black move and its annotation, before anything
  else, the evaluation included: `[e4 e5; ⩲]`. Anywhere else it is an error.
- **Captures:** `Nxe5` or `Ne5`; `fxg5`, `fg5` or `fg`. An `x` on a move that
  captures nothing is an error.
- **Check and mate** (`#` proposed, as `+`): the sign is there exactly when it
  is true. Mate is `#`, not `+`.
- **Castling:** `O-O`, `O-O-O`, or with zeros. **Promotion:** `e8=Q` or `e8Q`; the
  piece is required.
- **Origins:** more than needed is accepted (`Ngf3`); less is an error.
- **Case matters:** `bc4` is a pawn's capture, `Bc4` a bishop's move.
- **Annotations,** touching the move after its check sign: `!`, `?`, `!!`, `??`,
  `!?`, `?!`.
- **Evaluation:** at most one, last, after a space. Alone, it judges the note's
  own position: `[⩲]`. From White winning to Black winning: `+-` `±` `⩲` `=` `⩱`
  `∓` `-+`, and `∞` for unclear. No typed stand-ins: `+=` is an error.
- Changed later (developer, 2026-12-29): the buttons write `+−` and `−+`, with a
  true minus (U+2212). With the keyboard's hyphen, `+-` and `-+` are right too,
  and stay as typed.
- An empty line, a bracket inside a bracket, a `]` alone, or a `[` not closed
  before the paragraph's end are errors.

## The errors

The first error of a line is underlined, in red text too, to differ from
Android's spell checker. What follows it in the line is grey: the position is
no longer known. The other lines are still checked.

A missing semicolon underlines the Black move it should follow. The moves after
it are still clear, but the rule is the same: one error at a time.

The reasons, in a few words: "not a move", "write ; instead of :", "illegal move", "ambiguous: Nbd2 or
Nfd2", "not a capture", "check: + missing", "mate: # missing", "not check",
"mate: # instead of +", "not mate", "promotion piece missing", "semicolon
missing after Nc6", "semicolon only after a Black move", "the evaluation comes
last", "put a space before +-", "empty brackets", "] missing", "[ missing".

## In the editor

- **When marked:** a second after the last keystroke, so that a move half
  typed is not red. Marking never touches the text, the cursor, the selection.
- **The reason** is at the left of the row below the text, empty since Draft
  went, when the cursor is in the wrong move. No bubble, no dialog.
- **Save** stays enabled. With an error nothing is sent, the cursor goes to the
  first one, and its reason is shown. The text stays, not saved, as always.
- **The row of buttons,** above the text: the eight evaluations. A tap inserts
  the symbol at the cursor, and nothing else: no space, no brackets. The
  keyboard stays open. The eight share the width, so that all are
  always in sight.
- **"Keep this device's"** in a conflict is a save too: refused the same way,
  with a dialog, both texts staying as they are.
- **Ongoing games too:** only the rules of chess are applied, no engine.

## Reading

- The text as typed, with the same marks: a note written before this can have
  errors, and is asked to be put right at its next save.
- The rows of the notes lists show the note's first line as typed.

## The code

- `notes/MoveLines.kt`, a pure function: the text and the note's position in,
  the marked ranges with their reasons out. It has its own reader of a move:
  `moveFromSan`, lenient, stays as it is for PGN files.
- One marking function for the editor and the reading.
- `Markdown.kt` and `MarkdownTest.kt` go; `NoteText.kt` becomes the marked text.
- The files stay `.md`: renaming them would touch every note and the exporter.

## The font

The system's fonts first (developer, 2026-12-29), on Android and on Windows. `∞`
is already in the app; `⩲` and `⩱` are missing from many fonts, `∓` perhaps from
some.

1. Step 4 is first tried without a font of our own, on the phone and on Windows.
2. A font of our own is only a fallback, for unusual phones: used for a symbol
   the system says it cannot draw, and for no other. Whether to add it is
   decided after the trial (DejaVu Sans should have all five symbols; to be
   checked, with its license).

## For the exporter, the other repository

- Moves in brackets, with this syntax, no longer between backticks.
- Winning can come with a hyphen or a true minus: both to be printed as the
  latter.
- The text is plain: Markdown's characters are to be escaped (`3. Bc4`, `*`,
  `_`, `#`, `$`, `@`) and line breaks kept.

## Not now

Numbered moves (the spec's canonical rendering), a marker for squares in the
text (`{b5 w}`), buttons for brackets and annotations.

## Steps

1. The checker, with tests.
2. Plain text and marks when reading; Markdown removed.
3. Marks and reasons in the editor; Save blocked.
4. The row of buttons, tried with the system's fonts; then the fallback font, if
   wanted.

## Tests

- `[e4 e5; Nf3 Nc6;]` right; without the last semicolon, wrong at `Nc6`; with one
  after `Nf3`, wrong there.
- A note after 1. e4: `[e5; Nf3 Nc6;]`.
- `[e4 f6; Qh5+]` right, `[e4 f6; Qh5]` and `[e4 e5; Nf3+]` wrong; a mate with
  `#`, with `+`, with nothing.
- After 1. e4 d5: `[ed Qd5; Nc3]`, `[exd5 Qxd5; Nc3]`; `fg` with two such captures
  is ambiguous.
- `[e4 e5; Ke3 Nc6;]`: `Ke3` illegal, the rest unchecked, another line still
  checked.
- `[d4 d5; Nf3 Nf6; Nd2]` ambiguous; `bc4` never read as `Bc4`.
- Castling, promotion with and without its piece, en passant.
- Annotations; each evaluation; one not last; one touching a move; alone.
- Empty, nested and unclosed brackets; a text without any.
- Save with an error: nothing sent, the note as before, the text kept. The same
  from a conflict.
