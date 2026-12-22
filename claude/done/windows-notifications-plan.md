# Windows notifications -- plan (design in progress)

The phone notifies an opponent's move and a game's end, even with the app
closed (notifications-plan.md). Windows does not yet. Alfiere (../alfiere)
already notifies on Windows with its app closed; Aio64 mirrors it
(developer, 2026-12-22: "Mirror Alfiere").

## Decided

- **Mirror Alfiere's Windows design**, adapted to Aio64's notifications.
- **Two channels, as Alfiere.** Dev (the default build): identity
  `io.github.cigizeta.aio64.dev`, name "Aio64 (dev)", the repository's
  data/ folder, for `run` and the packaged dev exe alike. Release
  (`-Paio64.release`): identity `io.github.cigizeta.aio64`, name "Aio64",
  %LOCALAPPDATA%\io.github.cigizeta.aio64, its own build folder.
- **The release MSI too, as Alfiere's:** WiX, per user, uninstall deletes
  the task and the registry keys (`Aio64.exe --uninstall`).
- **Reminders, as Alfiere's:** a toast stays on screen until clicked or
  closed (a Close button, which Windows needs for that). A toast gone
  after 5 seconds is as good as lost on Windows (developer, 2026-12-22).
- **As the phone (no question):** the same texts (movedText, endedText);
  Windows' default sound; one notification per game, a newer one replacing
  it, gone when the game is opened (MoveNotifier); a check every 15
  minutes with the app closed; with the window open, notified as soon as
  known, but for the game on the board.

## How (from Alfiere)

- **Toasts:** WinRT through Java's FFM (`java.lang.foreign`), no library:
  Native.kt, Toast.kt, ported. Differences from Alfiere: one toast per game
  (Tag = the game's id, Group = "moves"), so `cancel(gameId)` removes just
  that one; always a popup with sound; the click's address names the game.
- **Identity:** an AppUserModelID and a URL scheme under HKCU, written at
  every start (Identity.kt); the toast's header and icon come from it.
- **Background check:** a per-user Task Scheduler task, `Aio64.exe --check`
  every 15 minutes, on battery too, caught up after sleep, stopped after 5
  minutes (Task.kt). `--check` reads the correspondence games as the
  phone's MovesWorker does, notifies, tells an open window, and never lets
  an error reach the launcher (logged to the data folder).
- **One window:** a lock file and a loopback port in the data folder
  (Instance.kt). A second start hands over to the open window and exits;
  Aio64's message carries the game to open, not one byte.
- **Click:** the toast opens `<scheme>:game/<id>`; Windows starts Aio64 if
  closed, which opens that game, or hands it to the open window.
- **Gradle:** the dev properties in jvmArgs (forward slashes: the exe's
  .cfg reads backslashes as escapes), the .ico as an app resource for the
  toast, `packageReleaseMsi`, a `sampleToast` task.

## Open

- Nothing left; the rest mirrors Alfiere or the phone.

## Rounds

1. **Toasts under `run`:** Native, Toast, Identity; the dev channel; a
   desktop MoveNotifier wired into Correspondence; one window (Instance);
   `sampleToast`. Check: a move on Lichess pops up an "Aio64 (dev)" toast
   with the window open (minimized, or on another board); a click on it
   opens the game in Aio64. The scheme moved here from round 2 (developer,
   2026-12-22: a click opens Aio64, never the browser): the packaged dev
   exe (`createDistributable`, data/ and the dev identity) registers it at
   its start; a click hands the game to the open window (`run`'s or its
   own), or starts the dev exe on it. Before the dev exe ever started, a
   click under `run` does nothing.
2. **Closed app:** `--check` and the scheduled task. Check: with Aio64 closed, a
   move pops up a toast within 15 minutes; a click starts Aio64 on it.
3. **Release:** `-Paio64.release`, the MSI with WiX, `--uninstall`. Check:
   install, notified, uninstall leaves no task and no keys.

## Status

Approved, 2026-12-22. Round 1 done and committed. Rounds 2 and 3 written
(developer: finish the rounds before dog-fooding): Task.kt and Check.kt
(`--check` does nothing when a window answers, as the phone's job in
front), `--uninstall`, msi/aio64.wxs and `packageWixMsi` (Compose owns the name
`packageReleaseMsi`). The MSI's
IconUri is the .ico Aio64 copies to its data folder. To be built and
checked by the developer.
