# Aio64: move lines in position notes

Superseded, see move-lines-plan.md.

Spec for Claude Code. Read the existing note editor, the chess rules code and the
database code before changing anything, and reuse what is there. If the code
contradicts this spec, stop and ask.

## 1. Summary

Aio64 has notes attached to positions, edited in a plain text field with a status
selector (Draft) and a Save button. In a note, moves are written in square brackets:

```
Maybe Black should play [a6], trying to control b5. The idea is
[a6; c5 bc5; dc5 Rb7+] trying to stop White's king from entering
Black's territory.
```

The goal is for Aio64 to parse every bracket, check the moves against the note's
position, and mark mistakes in the editor.

Each item below is labelled:

- **Decided**: settled by the author.
- **Proposed**: a default suggested in discussion. Implement it unless told otherwise.
- **Open**: ask the author. Do not implement.

## 2. Note format

- **Decided**: moves go in square brackets.
- **Decided**: links are not allowed. `[text](url)` has no special meaning, so the
  bracket is checked as a move line like any other.
- **Proposed**: no Markdown at all. A note is plain paragraphs separated by blank
  lines, plus move lines. (The author is choosing between this and a strict Markdown
  subset. Plain text is the starting point because syntax can be added later without
  breaking old notes.)
- **Proposed**: the saved text is exactly what was typed. Never normalize or rewrite it.

## 3. Move line syntax

```
line       = "[" separator* content separator* "]"
content    = moves (separator+ evaluation)? | evaluation
moves      = move annotation? (separator+ move annotation?)*
annotation = "!" | "?" | "!!" | "??" | "!?" | "?!"
evaluation = "+-" | "+/-" | "+/=" | "=" | "=/+" | "-/+" | "-+" | "~"
separator  = whitespace | ";"
```

- **Decided**: semicolons are for readability on long lines.
- **Proposed**: the parser treats them as whitespace, wherever they are. These are equal:
  `[a6; c5 bc5; dc5 Rb7+]`, `[a6 c5; bc5 dc5; Rb7+]`, `[a6 c5 bc5 dc5 Rb7+]`.
- **Proposed**: every line starts from the note's position, never from the end of an
  earlier line.
- **Proposed**: an empty line `[]`, a nested `[`, or a line with no `]` before the end
  of its paragraph is an error.

### Moves (all proposed)

Lenient on form:

- `x` may be missing: `bc5` means `bxc5`.
- `+` or `#` may be missing.
- `+` is accepted on a move that gives mate.
- Castling: `O-O` / `O-O-O`, also `0-0` / `0-0-0`.
- Promotion: `e8=Q`, also `e8Q`.
- More disambiguation than needed is accepted.

Strict on chess:

- The move must be legal and unambiguous.
- `x` on a move that captures nothing is an error.
- `+` on a move that does not give check is an error. So is `#` on a move that is not mate.
- A promotion without a piece is an error.
- Letters are case-sensitive: `bc4` is a pawn capture, `Bc4` is a bishop move. Never
  guess one from the other.

### Annotations and evaluations

**Decided**: lines may contain move annotations and symbolic evaluations. No numeric
evaluations. **Proposed**: the notation below.

An annotation touches its move, after any check sign: `a6!`, `Rb7+!?`.

An evaluation is a separate token, at most one per line, always last. It judges the
position at the end of the line. Alone in brackets, it judges the note's own position:
`[+/=]`.

| Typed | Rendered | Meaning |
|---|---|---|
| `+-` | +− | White is winning |
| `+/-` | ± | White is clearly better |
| `+/=` | ⩲ | White is slightly better |
| `=` | = | equal |
| `=/+` | ⩱ | Black is slightly better |
| `-/+` | ∓ | Black is clearly better |
| `-+` | −+ | Black is winning |
| `~` | ∞ | unclear |

- The space is required, because `+` also means check: `Rb7+ -/+` is a check, then an
  evaluation. `Qh5+-` is an error, with the message `put a space before +-`.
- Evaluations are the author's judgement. Never check them against an engine.
- ⩲ and ⩱ are missing from many fonts. Check the app's font, and show the typed form
  if the symbol is not available.

## 4. Checking

Parse and replay each line from the note's position using Aio64's existing move
generator. Only the rules are applied: no Stockfish, no evaluation.

The parser should be a pure function with no Android dependency, for example:

```
checkLines(noteText, startPosition) -> list of Line

Line:  range in text, list of Token
Token: range in text, status, canonical SAN (if valid), error reason (if any)
status: OK | ERROR | UNCHECKED
```

Stop at the first error in a line. Later moves are `UNCHECKED`, because the position
is no longer known. Other lines in the note are still checked.

Error reasons (short, shown to the user):

| Reason | Example message |
|---|---|
| Not a move | `not a move` |
| Illegal | `illegal move` |
| Ambiguous | `ambiguous: Nbd2 or Nfd2` |
| Wrong capture sign | `not a capture` |
| Wrong check sign | `not check` / `not mate` |
| Missing promotion | `promotion piece missing` |
| Evaluation | `put a space before +-` / `evaluation must come last` |
| Bracket problem | `empty line` / `missing ]` |

## 5. Editor

- **Decided**: everything between square brackets is parsed and checked.
- **Decided in direction**: an error gets a simple red underline.
- **Proposed**: use red text plus the underline, so it differs from the red underline
  of Android's spell checker.
- **Proposed**: mark only the first wrong move. Show unchecked moves in grey.
- **Proposed**: while the cursor is inside a line, wait for a short pause (about 1 s)
  before marking it. Mark it at once when the cursor leaves.
- **Proposed**: tapping a marked move shows its reason in one short line. The tap must
  still place the cursor.
- **Decided**: errors block Save, whatever the status of the note. A saved note never
  contains an invalid move line.
- **Proposed**: Save stays tappable. Tapping it checks every line at once, without the
  typing pause. If there is an error, nothing is saved, the cursor jumps to the first
  error and its reason is shown.
- **Proposed**: unsaved text is never lost. If the user leaves the editor or Android
  kills the app, keep the text as a local recovery copy, separate from the saved note,
  and restore it when the editor is reopened. Never sync or export it. Delete it after
  a successful Save, or when the user discards it.
- **Proposed**: notes saved before this feature may contain errors. They still open and
  display, and must be fixed at the next Save.
- **Proposed**: a symbol row just above the keyboard, visible only while the editor has
  focus, so nothing depends on what the Android keyboard offers:
  `[ ]`  `;`  `+`  `!?`  `±`
  - `[ ]` inserts both brackets and puts the cursor between them.
  - `!?` opens the six annotations, inserted touching the move.
  - `±` opens the eight evaluations, shown as symbols with their meaning. It inserts the
    ASCII form, adding a space before it if needed. Outside brackets it inserts the
    brackets too, e.g. `[+/=]`.
  - Tapping the row must not close the keyboard. Insertions can be undone.
- Marking must not change the text, the cursor, the selection or undo.

## 6. Canonical rendering

**Proposed**: a pure function that turns a checked line into numbered SAN, for a
preview now and the book export later.

- The side to move and first move number come from the note's position. Here the
  number is the one in the current game.
- A line starting with Black opens with `N...`.
- Missing `x`, `+` and `#` are added. Semicolons are dropped.
- Annotations are kept. The evaluation is rendered with its symbol, after a space.
- A line with an error (unsaved text or an old note) is shown as typed.

After 35. Kb4, `[a6; c5 bc5; dc5 Rb7+]` renders as `35...a6 36.c5 bxc5+ 37.dxc5 Rb7+`.

Build the function and its tests. Do not add a preview screen without asking.

## 7. Tests

| Position | Input | Expected |
|---|---|---|
| Start | `[e4 e5; Nf3 Nc6]` | `1.e4 e5 2.Nf3 Nc6` |
| Start | `[e4; e5 Nf3; Nc6]` | same: semicolons ignored |
| After 1.e4 | `[e5; Nf3 Nc6]` | `1...e5 2.Nf3 Nc6` |
| After 1.e4 d5 | `[ed5 Qd5; Nc3]` | `2.exd5 Qxd5 3.Nc3` |
| Start | `[e4 f6; Qh5]` | `1.e4 f6 2.Qh5+` |
| Start | `[e4 e5; Ke3 Nc6]` | `Ke3` illegal, `Nc6` unchecked |
| Start | `[e4 e5; Nf3+]` | `Nf3+` not check |
| Start | `[e4 e5; bc4]` | `bc4` illegal, not read as `Bc4` |
| Start | `[d4 d5; Nf3 Nf6; Nd2]` | `Nd2` ambiguous: Nbd2 or Nfd2 |
| Start | `[e4 hello]` | `hello` not a move |
| Start | `[e4! f6?; Qh5 +/=]` | `1.e4! f6? 2.Qh5+ ⩲` |
| Start | `[e4 f6; Qh5+!? +/-]` | `1.e4 f6 2.Qh5+!? ±` |
| Start | `[=]` | `=`, about the note's position |
| Start | `[e4 f6; Qh5+-]` | put a space before `+-` |
| Start | `[e4 = e5]` | evaluation must come last |
| Start | `[]` | empty line |
| Start | `[e4 e5` | missing `]` |
| Start | `[Ke3] and [e4]` | first line wrong, second valid, Save blocked |

Also test castling, promotion, en passant, and text with no brackets.

Save: a note with any error is not written and the previously saved version is
unchanged; after the fix it saves; unsaved text survives closing and reopening the app.

## 8. Out of scope

- Engine evaluation of lines.
- The AI check of the note's English.
- GitHub sync and the Quarto export. For later: Quarto reads Markdown, so the export
  must escape plain text. A paragraph starting with `35. Kb4` would otherwise become a
  numbered list, and `*`, `_`, `$`, `@` and `#` can be misread.

## 9. Open questions

1. Plain text only, or a strict Markdown subset?
2. In ongoing games, mark errors live or only when Save is tapped? Live marking reveals whether
   a visualized line is legal. Save always reveals it, because errors block Save.
   Until answered, mark live everywhere.
3. Squares in prose (`via b5`) are outside brackets, so the book's algebraic/descriptive
   toggle will miss them. Descriptive names also depend on the side. Add a marker such
   as `{b5 w}`?
4. Small editor changes, not part of this task: opening with the cursor at the end; the back arrow on the left.

## 10. Order of work

1. Parser, checker and tests.
2. Marking in the editor.
3. Error reason on tap.
4. Blocking Save, and the recovery copy.
5. Symbol row.
6. Canonical rendering and tests.

Show the diff and wait for approval after each step.
