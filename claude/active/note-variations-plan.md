# Variations in the notes' lines of moves -- Plan

Status: approved (developer, 2026-12-30); step 1 written, tests to be run. It starts from
aio64-notes-variations-spec.md, a spec written in a Claude.ai chat and not kept
in this repository, and replaces it wherever they differ. It extends
move-lines-plan.md, whose rules all stay.

Why now: the Chess Zibaldone, made from the notes by an exporter, comes after
it. The syntax is settled and tried here first, then the exporter follows it.

## The syntax

```
[e4 e5; Nf3 (f4 exf4;) Nc6;]
```

- **As in PGN,** a variation in round brackets replaces the move just before it;
  after it, the line goes on as if it were not there.
- **Several in a row** all replace the same move: `[e4 (d4) (c4) e5;]`.
- **Nested,** without a limit: `[e4 e5; (c5; Nf3 (Nc3 Nc6;) d6;) Nf3]`.
- **The semicolon, as today** (developer, 2026-12-30): right after every Black
  move, the last one too, in variations as well. So it comes before the
  variation that replaces that move: `[e4 e5; (c5; Nf3) Nf3]`. The spec put it
  after the variation, and made the last one optional.
- **Evaluation:** at most one in the line and one in each variation, the last
  thing in it: `[e4 e5; Nf3 (f4 exf4; =) Nc6; ⩲]`. After a variation it judges
  the line's own position: in `[e4 (d4) =]`, the one after e4.
- **Spaces** around round brackets are optional.
- Round brackets outside square ones are prose, never read.

## The errors

- **One for each line and each variation:** the first is underlined, and what
  follows it there is grey, variations included. A mistake in a variation does
  not stop the line around it from being checked.
- **Round brackets that do not match** belong to the line: what comes before the
  wrong one is checked, what comes after it is grey.
- **Any error blocks Save,** as today.

New reasons:

| Case | Example | Marked | Reason |
|---|---|---|---|
| No move before it | `[(e4) d4]` | `(` | "no move before (" |
| Empty | `[e4 () e5;]` | `(` | "empty variation" |
| Only an evaluation | `[e4 (=) e5;]` | `=` | "no move before =" |
| Not closed | `[e4 (d4 d5;]` | `(` | ") missing" |
| Not opened | `[e4 e5;) Nf3]` | `)` | "( missing" |

The others are today's: `[e4 (d4;) e5;]` is "semicolon only after a Black move",
`[e4 = (d4)]` is "the evaluation comes last".

## What does not change

- A note valid today stays valid, and is shown exactly as typed.
- No move numbers.
- No buttons for `(` and `)`: every keyboard has them, and the eight evaluations
  fill the row.

## The code

Only `notes/MoveLines.kt`:

1. `(` and `)` become tokens of their own.
2. The round brackets are matched first, giving the wrong one, if any.
3. `checkLine` becomes a function on one sequence of moves, which calls itself
   for a variation, from the position before the last move. It keeps two
   positions: the current one, and the one before the last move.
4. The marks come out in the order of the text, since a refused Save puts the
   cursor on the first mistake.

The editor, the reading, Save and the conflicts dialog use the same function and
need no change.

## Steps

1. The checker, with its tests.
2. Tried on the phone and on Windows.

## Tests

Right, from the initial position unless said otherwise:

- `[e4 e5; Nf3 (f4 exf4;) Nc6;]`, `[e4 (d4 d5;) e5;]`, `[e4 (d4) (c4) e5;]`.
- `[e4 e5; (c5; Nf3) Nf3]`, and nested
  `[e4 e5; (c5; Nf3 (Nc3 Nc6;) d6;) Nf3]`.
- After 1. e4: `[c5; (e5; Nf3) Nf3 d6;]`.
- `[e4(d4)e5;]`, without spaces.
- The evaluations: `[e4 e5; Nf3 (f4 exf4; =) Nc6; ⩲]`, `[e4 (d4) =]`.
- `(as in the Sicilian)` in the prose.

Wrong:

- `[e4 (e5) e5;]`: only the `e5` in the variation, since it replaces White's
  move.
- `[e4 e5; Ke3 (f4) Nc6;]`: `Ke3`, the rest grey.
- `[e4 (d4 Ke6;) Ke6;]`: both `Ke6`, in the order of the text.
- `[e4 e5 (c5; Nf3); Nf3]`: `e5`, "semicolon missing after e5".
- `[e4 (d4 d5) e5;]`: `d5`, "semicolon missing after d5".
- `[e4 (d4; d5;) e5;]`: only the first semicolon.
- Every example of the table above, with its reason.
- Save with a mistake in a variation: refused, the cursor on it.
