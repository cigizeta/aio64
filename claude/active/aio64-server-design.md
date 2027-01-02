# Aio64 server: design

Discussed with the developer on 2027-01-02. Nothing is implemented. Each step
below gets its own plan before any code.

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
  server access to their repositories. What users do with exported notes,
  GitHub included, is up to them.
- **Export notes** writes to the user's own device.
- **The app knows nothing about where the server backs up.** Only the server
  does.
- **Drafts:** leaving a position whose note is a draft opens a dialog. Without
  a draft, nothing is asked. This reverses the decision of 2026-12-26 to ask
  nothing.
- **A note with a mistake in its moves cannot be saved**, not even on the
  device alone, as now.
- **A saved note not synced yet needs no action from the user:** the app sends
  it by itself when it can.
- **Notes first, reviews second.**

## The states of a note

| State | Where it is | Until |
|---|---|---|
| Draft | The note being edited, one at most | Saved or discarded |
| Saved | On this device | For good |
| Synced | On the server too | For good |

"Committed" was considered for the last one, but it is Git's word.

Without a server, a note is a draft or saved, and nothing says "not synced".

### The draft (proposed)

- Kept on disk, out of sight, and restored at the next start: Android can kill
  a hidden app without giving it a chance to ask.
- The dialog: Save, Discard, Keep editing. On a mistake, Save goes to it.
- It appears when the board goes to another position, when another game is
  opened, and when the desktop app is closed.
- It does not appear for another tab, a calculation, or the app hidden: the
  position is the same, and the draft stays.
- An opponent's move arriving while the user types does not open it. It
  appears when the editor is left.

### Syncing (proposed)

- Save always works, with or without a network, and the note is sent after.
- Retried at the start, on return to the app, after a successful contact with
  the server, and every few minutes while something waits. Never while the app
  is closed. A failed retry opens no dialog.
- "Not synced" replaces the "Not saved" list in More > Notes, for information
  only. It says so when the device has to be paired again.
- A deletion made offline waits too, with the note in the trash meanwhile.
- **Conflict:** the server refuses a write based on an old version. Nothing is
  overwritten: the note goes under Conflicts, the one list that needs the
  user. One text is chosen, the other goes to the trash, as now.
- Every device keeps all the notes, so that losing the server loses no note
  already on a device. Today a note is downloaded only when shown.

## The server (proposed)

- A new module in this repository, in Kotlin, sharing the chess, notes and
  review code with the app.
- One systemd service, one data folder, one settings file. Moving to another
  machine is installing it, copying the folder, and giving the app the new
  address if it changed.
- A setup script builds everything from a clean Debian.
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
  its database, made safely while it runs, and the same export as the app's;
  it keeps the last few. What takes the files from there is not its concern.
- A restore puts the database's copy back in the data folder. The export is
  for reading, and for other programs.
- The live database is never in a folder synced by another program, which can
  corrupt it.
- **No note may exist only on the temporary server.** Real notes go there once
  syncing and a restore have been tested.

## Export (proposed)

- One zip, one text file per note, in the format notes already have on GitHub.
  Readable without Aio64.
- All the notes saved on the device, neither the draft nor the trash. With a
  server, the app syncs first, and says so if it could not.
- The desktop's "Save as" window; Android's file picker.
- No Import (decided): the developer would never use it.

## Order

1. **Export.** Independent of the rest, and a safety net before the notes are
   touched.
2. **Drafts and the dialog**, with the new states. GitHub is still the remote.
3. **The server with notes:** pairing, syncing, scheduled backup. First
   milestone: one note, stored and read back from the phone on the local
   network.
   GitHub sync is removed from the app only when the server has replaced it.
4. **Reviews on the server.**

## Open questions

- **The Chess Zibaldone:** its exporter reads the notes repository, which Aio64
  fills today. Without GitHub in the app or the server, how do the notes get
  there? Proposed: the exported zip, or the server's backup folder, as its
  source. To be settled before GitHub sync is removed.
- **Moving to step 2:** what becomes of texts left "not saved" by the present
  version? There can be several, some with mistakes.
- **Step 2, before the server:** does automatic sending already apply to
  GitHub, or does it wait for step 3?
- **First pairing:** are the notes on the device sent without asking? And if
  the device and the server have different notes on a position?
- **The local network without Tailscale:** how the connection is encrypted, as
  the token and the notes would otherwise cross it readable, and Android
  refuses plain HTTP by default. And how WSL is reached from other devices:
  mirrored networking, or port forwarding.
- **Reviews:** which games does the server review, and who asks for it: the
  app, or the server by itself?
