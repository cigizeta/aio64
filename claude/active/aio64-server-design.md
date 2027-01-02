# Aio64 server: design

Discussed with the developer on 2027-01-02. Step 1 is done, the rest not begun.
Each step below gets its own plan before any code.

**Decided** means the developer said or accepted it. **Proposed** means it was
suggested and not objected to: confirm it in the step's plan.

## Goal

A personal server for Aio64: it syncs the notes between the user's devices
and, later, reviews games while the devices are closed. It replaces the direct
connection to GitHub.

## Decided

- **A Linux server**, on Debian. Under WSL 2 at first, on a Raspberry Pi
  later. Nothing in it may depend on WSL.
- **On the local network alone at first.** Tailscale comes later, probably with
  the Raspberry Pi. Never exposed to the internet.
- **Syncing is the server's task alone.** The app needs the server for it, not
  a shared folder or a mounted disk.
- **No GitHub, in the app or in the server.** Nobody should have to give a
  server access to their repositories.
- **The app has no export.** It is made for the developer, and for the few who
  would set up a server as well: whoever wants a book of their notes, or a
  backup, sets up the server. (An export to a zip was written and dropped the
  same day: notes-export-plan.md.)
- **The Chess Zibaldone is built from the server**, from its notes alone: one
  still waiting on a device is not in the book yet.
- **The app knows nothing about where the server backs up.** Only the server
  does.
- **No Save button:** a note is saved by itself, always on the device, and on
  the server when possible. As Google Docs with a document available offline.
- **A note can have a mistake in its moves**, on the device and on the server.
  It is marked, as now, and the Zibaldone refuses or skips it.
- **Notes first, reviews second.**

## A note's text (decided, the details proposed)

There is no draft, no Save, no Discard, and nothing is asked on leaving a
position. This reverses what was decided before: that only Save saves
(2026-12-26), and that a saved note has no mistakes (2026-12-29). Drafts with a
dialog on leaving were planned and rejected (note-drafts-plan.md).

- **On the device:** stored a second after the last keystroke, and at once when
  the editor is left or the app hidden.
- **On the server:** sent after a longer pause, some seconds, and when the
  editor is left. Not at every keystroke: the edits join into one.
- **Shown:** one line, "Saved on this device" or "Synced". Without a server,
  nothing.
- **An emptied note** is deleted only when the editor is left, its last text
  going to the trash: a text is often emptied only to be written again.
- **A history**, in place of Discard: see below.

## The history (wanted by the developer, the details proposed)

- The server keeps every edit, for as long as the note exists, and from its
  first day: what is not recorded cannot be recovered. Replayed, they give the note as it was at
  any moment.
- In the Notes tab, a list with one line per writing session, edits close in
  time counting as one: when, on which device, and whether it was a merge. A
  tap shows the note as it was, with "Restore this version".
- Restoring is an edit like any other: nothing after it is lost.
- On the server alone: without it, there is the editor's undo. What changed
  between two versions is not shown.
- The trash stays apart: it is for whole notes, and works offline.
- The screen comes with the app without Save, which takes Discard away.

## Syncing (proposed)

- **Edits are sent, not the whole text** (decided), as Google Docs does: "at
  120, delete 2, insert Nc". The app works them out from the text before and
  after. Made offline, they join into one that waits.
- Each note on the server has a version number, which grows at every edit. An
  edit is sent with the version it started from. If the note has moved on, the
  server shifts the edit past those the device had not seen, then applies it;
  the device does the same with the edits it receives. Every device ends with
  the same text. (Operational transformation, on plain text, with the server
  deciding the order.)
- A checksum of the text goes with each answer: if a device's text differs, it
  takes the server's whole text, its own going to the trash first.
- A change not sent yet is marked on disk, so that it outlasts the app. Retried
  at the start, on return to the app, after a successful contact with the
  server, and every few minutes while something waits. Never while the app is
  closed. A failure opens no dialog.
- The same change sent twice, its first answer lost, changes nothing.
- The device asks for what changed since its last contact, and keeps all the
  notes: losing the server loses no note already on a device. Opening a note
  to edit it asks for that one first.
- A deletion is a change like the others, and waits like them, with the note in
  the trash meanwhile.
- Notes waiting for the server have no list: their number is in Settings, by
  the server, which also says when the device has to be paired again.

### Deletion is real (decided)

- A deleted note is in the trash for 30 days, and can be restored. Then it is
  erased, on the server and on every device: its text and its whole history.
  The server keeps only a mark, without any text, that the note of that
  position was erased.
- A device that was away meanwhile learns it from the mark, and erases its copy.
  If the note was edited there without knowing, it comes back as a new note,
  with that device's whole text and no history.
- The server's backups have it until they are replaced in their turn: they must
  not be kept for ever. The notes written as files lose it at the deletion,
  without waiting for the 30 days.
- Proposed: "Delete forever" in the trash, to erase one at once.

### No conflicts

- **Everything merges, and nothing is asked** (decided), even when two devices
  changed the same words. The result can be nonsense, as in Google Docs: the
  user corrects it, or goes back to an earlier version. It can happen only to a
  note edited on two devices while one was out of reach.
- Proposed: the note then says "Merged with changes from another device", until
  it is next edited, and the history has both texts as they were. A move broken
  by a merge is marked as any other mistake.
- Proposed: a note deleted on one device and edited on another comes back, with
  the edited text.
- **No live editing** of the same note on two devices at once (decided): not
  needed. The format of the edits would allow it later.

### The Notes page

The Trash alone: "Not saved" and Conflicts go away. Proposed: More opens it
directly, as "Deleted notes".

## The server (proposed)

- A new module in this repository, in Kotlin, sharing the chess, notes and
  review code with the app. That code is now in `shared`, together with the
  screens: a module without Compose is split from it first.
- One systemd service, one data folder, one settings file. Moving to another
  machine is installing it, copying the folder, and giving the app the new
  address if it changed.
- A setup script builds everything from a clean Debian.
- It states its protocol's version, and the app says when one of the two is too
  old.
- Stockfish for each architecture: x86-64, and ARM64 for the Pi.
- Each user runs their own; there is no public service. Every note has an
  owner in the database all the same, in case that changes.
- It is not assumed to be always on. Unreachable is a normal state, and a
  review queue goes on from where it stopped.

### Pairing

No password. The server shows a code, valid once and for a few minutes, typed
in the app's Settings. The device gets a token of its own, in the system's
secure storage; the server keeps only its hash. Each device can be revoked
alone.

### Backup

- On a schedule, the server writes to a folder named in its settings a copy of
  its database, made safely while it runs, and keeps the last few. What takes
  the files from there is not its concern.
- A restore puts the database's copy back in the data folder.
- It also writes the notes as files, one per note, in the format they have on
  GitHub today: for the Zibaldone's exporter, and readable without Aio64.
- The live database is never in a folder synced by another program, which can
  corrupt it.
- **No note may exist only on the temporary server.** Real notes go there once
  syncing and a restore have been tested.

## Order

1. **The edits:** made from two texts, joined, shifted, applied, in code the app
   and the server share. Tested first and alone, with thousands of random edits
   in random orders: every side must end with the same text.
2. **The server with notes:** pairing, syncing, scheduled backup, the notes as
   files. First milestone: one note, stored and read back from the phone on
   the local network.
3. **The app without Save**, syncing with the server. GitHub goes in the same
   step: with no Save, each pause in the typing would be a commit there. Until
   then the notes stay as they are.
4. **Reviews on the server.**

## Open questions

- **First pairing:** are the notes on the device sent without asking? And if
  the device and the server have different notes on a position?
- **A restored server** is older than the devices: how do they notice, and send
  again what it lost?
- **The local network without Tailscale:** how the connection is encrypted, as
  the token and the notes would otherwise cross it readable, and Android
  refuses plain HTTP by default. Recommended, not answered yet: a certificate
  the server makes for itself when installed; the app learns its fingerprint at
  pairing, and from then on accepts that server alone. And how WSL is reached from other devices:
  mirrored networking, or port forwarding.
- **Reviews:** which games does the server review, and who asks for it: the
  app, or the server by itself?
