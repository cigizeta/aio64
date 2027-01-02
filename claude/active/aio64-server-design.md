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
  server access to their repositories.
- **The app has no export.** It is made for the developer, and for the few who
  would set up a server as well: whoever wants a book of their notes, or a
  backup, sets up the server. (An export to a zip was written and dropped the
  same day: notes-export-plan.md.)
- **The Chess Zibaldone is built from the server**, from its notes alone: one
  still waiting on a device is not in the book yet.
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

- With a draft left when the app closed or was killed, the next start opens its
  position, in the editor: no list leads to it.
- A note restored from the trash opens on its position as the draft.

### The Notes page (decided)

Two lists, Conflicts and Trash. "Not saved" goes away with the drafts.

### Syncing (proposed)

- Save always works, with or without a network, and the note is sent after.
- Retried at the start, on return to the app, after a successful contact with
  the server, and every few minutes while something waits. Never while the app
  is closed. A failed retry opens no dialog.
- Notes waiting for the server have no list, as they need nothing from the
  user: a line on the note, and their number in Settings, by the server, which
  also says when the device has to be paired again.
- A deletion made offline waits too, with the note in the trash meanwhile.
- **Conflict:** both the device and the server changed the note since they last
  agreed. A difference alone is not one: one side is just out of date. It is
  detected at every contact with the server, which refuses a write based on an
  old version: nothing is overwritten. Opening a note to edit it gets the
  server's version first, which prevents most of them.
- **The user settles each conflict** (decided), choosing one text; the other
  goes to the trash, as now. There can be several, from notes edited offline
  on two devices. Until one is settled, the server keeps its own text, and the
  Zibaldone is built from that.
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

1. **Drafts and the dialog**, with the new states. GitHub is still the remote.
2. **The server with notes:** pairing, syncing, scheduled backup, the notes as
   files. First milestone: one note, stored and read back from the phone on
   the local network. GitHub sync is removed from the app only when the server
   has replaced it, the Zibaldone's source included.
3. **Reviews on the server.**

## Open questions

- **Settling a conflict:** besides choosing one text, is keeping both, one below
  the other in the same note, a useful third choice?
- **Moving to step 1:** what becomes of texts left "not saved" by the present
  version? There can be several, some with mistakes.
- **Step 1, before the server:** does automatic sending already apply to
  GitHub, or does it wait for step 2?
- **First pairing:** are the notes on the device sent without asking? And if
  the device and the server have different notes on a position?
- **The local network without Tailscale:** how the connection is encrypted, as
  the token and the notes would otherwise cross it readable, and Android
  refuses plain HTTP by default. And how WSL is reached from other devices:
  mirrored networking, or port forwarding.
- **Reviews:** which games does the server review, and who asks for it: the
  app, or the server by itself?
