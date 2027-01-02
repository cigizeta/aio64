# Export of the notes: plan

**Abandoned on 2027-01-02:** written, then dropped before being committed. The
developer would never use it: the server replaces it, see
aio64-server-design.md.

Every note saved, in one zip on the user's device. There is no import. What
becomes of the zip is up to the user.

## What the user sees

- More > Notes gets a fourth entry, under the three lists: "Export notes".
  Disabled while an export runs, or while a note is on its way to or from
  GitHub.
- With a repository, the notes missing or out of date on this device are
  downloaded first (developer). The entry reads "Exporting... (12 of 40)".
- Then the file is chosen: the desktop's "Save as" window, Android's file
  picker. The name proposed is `aio64-notes-2027-01-02.zip`, with the day's date.
  Cancelled: nothing is written, nothing is said.
- At the end, a dialog: "120 notes exported."
- If some notes could not be downloaded, a dialog asks before the file is
  chosen: "3 notes, new or changed on GitHub, could not be downloaded.
  (the reason)", with "Export" and "Cancel". Of a changed one, the zip has
  this device's older text. If GitHub's list could not be read, it says that
  notes may be missing, without a number.
- Texts not saved are left out, and the last dialog says how many:
  "2 texts not saved were left out."
- Without any note: "There are no notes to export."

## What is in the zip

- The files as they are in the repository: the same names (`notePath`) and the
  same content (`NoteContent.write`), so that unzipped they are the same tree,
  and the book's exporter could read them.
- The notes saved, one never sent to GitHub included; of a note in conflict,
  the saved one. Neither the texts not saved nor the trash.
- Sorted by name, for a stable order.

## The code

1. **`NotesState`:** `export()` looks at GitHub (`look`), whatever the time of
   the last look, then calls `refresh` on each note that differs, one at a
   time, under the same lock as the other calls. It stops at the first
   failure: without a network, each of the others would wait and fail too. It
   gives the files, path and content, and the counts for the dialogs.
   `refresh` keeps its rules: a text not saved is never touched, and a note
   gone from GitHub goes to the trash.
2. **The zip:** a function from the files to the bytes, in
   `jvmAndAndroidMain`, with `java.util.zip`.
3. **Saving it:** an `expect` composable giving a function that asks for the
   file and writes the bytes. Android: `ActivityResultContracts.CreateDocument`,
   which needs no permission. Desktop: AWT's `FileDialog`. It answers written,
   cancelled, or failed with the reason. The writing is off the main thread.
4. **`NotesScreen`:** the entry and the dialogs.

Nothing of this depends on GitHub but the first step, which the server will
replace.

## Tests

In `NotesSyncTest`, with its fake repository:

- Missing and changed notes are downloaded, the others are not.
- A failed download: the count of those missing, the others exported.
- A failed look: the notes on the device are exported, "may be missing".
- No repository: no call at all.
- Texts not saved and the trash are left out.

And the zip read back: names, contents, accented letters and chess signs.

By hand, on the desktop and on the phone: an export, one cancelled, one
offline, one over an existing file.
