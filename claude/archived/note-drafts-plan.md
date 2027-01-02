# Drafts of the notes: plan

**Rejected on 2027-01-02, never implemented:** notes are to be saved by
themselves, with no Save button and no drafts. Superseded, see
aio64-server-design.md.

## The rules

- **A draft** is a text typed and not saved. There is one at most. A text equal
  to the saved note is not a draft.
- **Nothing is asked without a draft** (developer).
- **Leaving a draft's position asks:** "Save your note?", with Save, Discard and
  Keep editing.
- **Save needs GitHub**, when a repository is set, as now: if it fails, the text
  stays the draft (developer). Nothing is sent later by itself: that comes with
  the server.
- **A mistake in the moves** refuses the save, as now.

## When it asks

The user does something that takes the board away from the draft's position: a
move played or taken back, the arrows, a move tapped in the list, another game
or board opened, a position pasted, the board closed.

What was asked for waits for the answer:

| Answer | Then |
|---|---|
| Save | Saved, then the board goes on |
| Save, but a mistake in the moves | The editor, the cursor at the mistake; the board stays |
| Save, but it fails | The reason is said; the board stays, the draft too |
| Save, but the note changed meanwhile | Today's dialog of the two texts; the board stays |
| Discard | The draft is dropped, the board goes on |
| Keep editing | The editor; the board stays |

## When it does not

- Another tab, a calculation, a list (Ongoing, Finished) or another page: the
  board's position is the same. The draft waits, and the next board opened asks.
- The editor's back arrow, or the keyboard closed: the text is shown in the tab
  under "Draft", with Edit, in place of "Not saved".
- The board moved by itself (the opponent's move, a game ended): never a dialog
  on top of what the user is doing. The draft is then on a position no longer
  on the board: the next step asks, and Keep editing goes back to it.
- The app hidden or closed, the desktop's Quit included: the draft is on disk
  already, and comes back. This is simpler than the design, which asked on
  closing.

## At the start

A draft left there: the app opens on its position, at the Notes tab, in the
editor. A notification's tap or a review opened comes first: that game opens,
and the question is asked then.

## The Notes page

- Two lists, Conflicts and Trash. "Not saved" goes away.
- **Restore** makes the trash's note the draft of its position, and opens it in
  the editor. With a draft elsewhere, the question comes first. Still refused
  when the position has a note.

## Texts not saved by the present version

There may be several. None is lost: the last changed is the draft, and when it
is saved or discarded the next one takes its place, at the next start.

## The code

1. **`NotesState`:** `draft`, the last changed of the texts not saved. A
   `restore` that makes a draft. The draft keeps the note's header lines, which
   `UnsavedNote` does not have yet: a new field with a default, so that the
   present files are still read.
2. **`AnalysisState`:** one function, `leaving(action)`, through which every
   action of the user's that changes the position goes. Without a draft it
   runs the action at once; with one, it keeps the action and raises the
   question. Moves that come by themselves do not go through it.
   `leaveNote` stays for these.
   A step that would not move the board (Back at the first position) asks
   nothing.
3. **The save's end:** `save` tells how it went, so that the waiting action
   runs only after a success. With GitHub that is some seconds later: the
   dialog says "Saving..." meanwhile, its buttons disabled.
4. **The dialog**, beside the notes' other dialogs.
5. **`NotesScreen`:** without "Not saved".

## Tests

- Each way of leaving, with a draft and without one: asked or not, and nothing
  moved before the answer.
- Each answer, a failed save, a mistake and a conflict included.
- The opponent's move: no question, then asked at the next step; Keep editing
  goes back.
- A start with a draft, and with several texts from the present version.
- Restore: with no draft, with one, with a note on the position; the header
  kept.

By hand, on the desktop and the phone: the arrows held down, a move dragged on
the board, another game opened, no network, the app killed while writing.
