# Edits to a note, and their merging: plan

Step 1 of aio64-server-design.md. Approved and written on 2027-01-02
(`TextEdit.kt`, `NoteMerge.kt`); the tests pass. Done.

The code that the app and the server will share: what an edit is, and how two
devices' edits are merged. No server, no network, no screen: nothing changes in
the app yet. It is written and tested alone, because a mistake here would leave
two devices with different texts.

## An edit

A walk through the whole text, in three kinds of steps: keep so many
characters, delete so many, insert these. "Nf3" to "Nc3" is: keep 1, delete 1,
insert "c", keep 1.

- It knows how long a text it is for, and refuses any other length, rather than
  spoil the text.
- It is always written in one way: no empty steps, two of the same kind joined,
  an insertion before a deletion at the same place. Two equal edits are then
  equal in code too.
- Characters are counted as Kotlin counts them. A symbol made of two (an emoji)
  is never cut in half.

## What can be done with edits

| Function | What it gives |
|---|---|
| `editBetween(old, new)` | The edit from one text to the other: what is between their common start and common end |
| `apply(text)` | The text after the edit |
| `then(next)` | Two edits, one after the other, as one: those made offline join like this |
| `shiftedPast(other, first)` | The same edit, for a text that another edit, made at the same time, has already changed |

`shiftedPast` is the heart of it. For two edits `a` and `b` of the same text,
`a` and then `b` shifted must give the same text as `b` and then `a` shifted.

Its rules:

- Both insert at the same place: both stay, the one that reached the server
  first before the other (`first` says which).
- Both delete the same characters: they are deleted once.
- One inserts inside what the other deletes: what was inserted stays.
- Both type the same thing at the same place: it is there twice. Known and
  accepted, as in Google Docs.

## The two sides

The rules of the conversation, still without a network: functions from one
state to the next.

- **The server's note:** the text, its version, and its edits so far.
  It receives an edit with the version it started from, shifts it past the
  later ones, applies it, and answers with the new version. An edit has an ID:
  received twice, it is applied once.
- **The device's note:** the text, the last version known, the edit sent and
  not answered yet, and the one made meanwhile, which waits. One edit at a time
  is on its way. What comes from the server is shifted past both.
- **The checksum**, compared at each answer when nothing is waiting.
- **Deletion:** an edit like the others could not say it, since an empty text is
  not a deleted note. A mark of its own, which a later edit takes away: a note
  deleted here and edited there comes back.

## Where

In `shared`, package `notes`, in `commonMain`: it is plain Kotlin. It goes to the
module without Compose when that is made, in the server's step. No new library.

## Tests

- Each rule above, by example, with moves between brackets.
- **At random**, thousands of cases, from a fixed seed so that a failure can be
  repeated:
  - `editBetween(a, b).apply(a)` is `b`.
  - `x.then(y)` does as `x` and then `y`.
  - Two edits of one text, shifted either way, give the same text.
  - Three devices and a server: each edits, goes offline, comes back, loses
    answers, sends twice. Once all have spoken to the server, every text is the
    same, and so is every checksum.
- Short texts of few letters, so that edits overlap often; accented letters and
  emoji too.

## Not in this step

How often to send, what is written on disk, the history's list, pairing: each
in the plan of its own step.
