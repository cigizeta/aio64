# Notes and GitHub: one look now and then -- Plan

Status: approved (developer, 2026-12-29). Steps 1 to 3 are written and
their tests pass. Steps 4 and 5 are written, not yet compiled, tested or tried
on the desktop and the phone.
Replaces "Syncing" and the page's "Sync notes" in notes-by-position-plan.md;
the rest of that plan stands.

## Why

Aio64 is not a file synchronizer. Today it downloads every new or changed note
at the start and at each return to the app, and has a "Sync notes" button that
only retrieves, though its name suggests that it sends. Both go.

## Two truths

1. Without calling GitHub, Aio64 cannot know the real state of a note.
2. One call, now and then, tells which notes are out of date, without
   downloading any: an estimate, not always exact, but good enough.

## Agreed

### The estimate

- One call: the list of the files, with each note's name and fingerprint (SHA).
  Not the list of commits, which was considered: after a squash merge, or a
  change made by hand on GitHub, it may not say which notes changed.
- Made when the Notes tab is opened, if the last one is more than an hour old
  (developer, 2026-12-29). With the tab closed, never. So a note written on
  another device can take up to an hour to show.
- Kept on the device with the time it was made. A save or a delete updates it
  for its own note.
- A failed call or an incomplete list leaves the old estimate as it is.
- No timer, no call when the window regains focus, no button.

### A click on the Notes tab

| On this device | Estimate says | The tab shows | Calls |
|---|---|---|---|
| No note | No note | "No note for this position." | 0 |
| Note | The same | The note | 0 |
| No note | There is one | Downloads it, then shows it | 1 |
| Note | Changed | The copy at once, then the new text | 1 |
| Note | Gone | "No note for this position."; the copy goes to the trash | 0 |
| Text not saved | Anything | The text, never touched | 0 |

- Only the note in the tab is ever downloaded.
- Download failed: the copy stays, with a line saying that a newer one is on
  GitHub; without a copy, a line says that the note could not be downloaded.
- Estimate wrong: an old text is read, or Save finds out.

### Conflicts

- **A conflict:** a text not saved, begun from one version of the note, while
  GitHub has a different one. Not when the two texts are the same, nor when the
  note is gone from GitHub: Save makes it again.
- **Found at the click,** from the estimate: a line in the tab, "This note has
  changed on GitHub", with "Compare", which downloads GitHub's text.
- **Found at Save,** for certain: the dialog opens by itself.
- **Resolved in one dialog,** the same for both: the two texts, "Keep this
  device's", "Keep the stored one" and, new, "Cancel", to decide later.
- **Aio64 never throws a text away:** the one not kept goes to the trash. Today
  it is lost. The one exception is Discard, which says so.

### The Notes page

- A menu with three entries (developer, 2026-12-29): "Not saved (2)",
  "Conflicts (1)" and "Trash (14)", each a screen of its own, 20 to a page with
  the Finished list's pager.
- The screens' titles say that they are about notes (developer, 2026-12-29):
  "Notes not saved", "Notes in conflict", "Notes in the trash".
- No "Delete forever" nor "Empty trash" (developer, 2026-12-29): it empties
  itself after 30 days.
- The rows are only previews, without buttons: a note is saved or restored with
  the whole of it and its position in sight.
- **Not saved, Conflicts:** a tap opens the position on the board, at its Notes
  tab.
- **Trash:** a tap shows the whole note with its position, and Restore, which
  opens the position on the board.

- **A note in conflict,** also not saved, is listed under Conflicts alone: each
  note is in one place.

### Settings, Notes on GitHub

- No button. One line: "Last checked GitHub at ...", or why the check failed.

## Details

- **Connect and "Use this repository"** in Settings look at once: the answer
  tells whether the token and the name work.
- **Return to the app with the tab open** counts as a click.
- **The tab already open** while the board moves counts as a click at each
  position: a note new or changed is downloaded, after a short pause so that
  positions passed quickly cost nothing; and the hourly look can happen then.
- **A look that failed** is tried again at the next click, though not within a
  minute, instead of after an hour.
- **Marks** in the move list, and the dot on the tab's symbol, come from the
  device and the estimate together: a note only on GitHub has its mark, one gone
  from there has none.
- **A note restored or never sent to GitHub,** while GitHub has one there, is a
  conflict too.

## Steps

Each can be tried before the next.

1. **The estimate.** `SyncRecord` keeps the names and SHAs and the time;
   `NotesState` makes the look, and `sync`, `syncIfDue` and the calls at the
   start and on return go. `NotesRemote` stays as it is: `list` is the look,
   `read` the one download.
2. **The click.** The table above; the tab's lines for a download under way or
   failed; the marks.
3. **Conflicts.** The saved copy keeps the version the text began from until
   the conflict is resolved (today a refused save replaces it at once). The line
   and Compare in the tab, Cancel in the dialog, the text not kept to the trash.
   Equal texts, known once downloaded, settle it without a question.
4. **The Notes page:** the menu, the three screens, the pager shared with
   Finished games, Back one step at a time, the trash's note with its position.
5. **Settings:** the line in place of the button. "Sync" goes from every text
   about notes; the delete dialog names More, Notes.

## Tests

- Each row of the table, with the number of calls.
- Failed and incomplete lists keep the old estimate.
- A save and a delete update the estimate for their note alone.
- A conflict at the click and at Save; none for equal texts, nor for a note gone.
- Each answer to the dialog; the text not kept is in the trash; Cancel changes
  nothing.
