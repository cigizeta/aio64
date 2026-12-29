# Proofread, in place of Draft and Fair copy -- Plan

Status: approved (developer, 2026-12-29); written, not yet compiled, tested or
tried.

## Draft and Fair copy go

The notes are no longer meant for a published treatise, only for a proof of
concept: the distinction is of no use.

- The menu goes, from the reading and from the editor.
- Aio64 no longer writes `draft:` in a note's file. An old file is still read;
  it loses the line at its next save, not before. The header stays, even empty
  (`---`, `---`): a file without one is no note.
- To check in the exporter, the other repository: it must take a file without
  `draft`, and ignore an old `draft: true`.

## Proofread

- "Proofread", with a triangle, where Draft was: at the left of the row below
  the note. It opens the list of the AI apps ("With Claude", ...), the last used
  first; the choice is shared with Ask AI. A tap on one sends the note.
- Only when reading, not in the editor.
- The text is sent as shown, saved or not.
- No engine analysis, so it never waits for a depth.
- Not on the board of a live game, as Ask AI.
- On the desktop a long text is copied, to be pasted, with Ask AI's message.
- "Not saved" moves above the text.

The prompt (developer: a frontier model knows what proofreading is; to be
changed if one starts discussing chess). The first one, "Proofread this chess
note without rewriting it.", made ChatGPT give the whole note back, a title put
in italics (2026-12-29). The second, "List the English mistakes in this chess
note. Do not repeat the note.", made it fill the list with matters of style, and
advise the opposite once they were followed. The third, being tried:

```
List only the definite English mistakes in this chess note, not matters of style. If there are none, just say so. Do not repeat the note.

Position (FEN): <fen>

<the note>
```

## To check, on the phone and on the desktop

- The menu, and the note arriving in the app chosen.
- A long note on the desktop: copied, with the message.
- An old note, with `draft: true` on GitHub: shown as saved; edited and saved,
  the line is gone.
- "Not saved" above the text.
