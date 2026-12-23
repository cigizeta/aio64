# Windows system tray -- Plan

Status: approved (developer, 2026-12-23); Windows implemented, not built
yet. The phone's "Review ready" notification is not done yet: the shared
text (`reviewReadyText`) and check (`reviewSeen`) are ready for it. The second round of
review-queue-plan.md: the queue goes on with the window closed.

## Decisions (developer)

- **Always in the tray.** Closing the window hides it; Aio64 keeps running
  (the review queue, the Lichess streams, the toasts). The "Close Aio64?"
  dialog goes: closing no longer quits.
- **The tray icon, as Google Drive's:**
  - left click: the window comes back (shown, restored, in front);
  - right click: a menu with one item, **Quit Aio64**, no confirmation
    (the queue is in the database and resumes at the next start);
  - tooltip: the queue length, "Aio64 -- 2 games to review", or "Aio64"
    when the queue is empty.
- **Starts at sign-in, hidden in the tray**, unless the user turns it off
  in Windows Settings, Apps, Startup.

## Already there

- One instance per data folder (`Instance`): a second start raises the
  window. With the window hidden, "raise" must also show it.
- Toasts for correspondence moves (`DesktopNotifier`), with the window
  minimized or now hidden: `onBoard` treats a hidden window as out of
  sight, as a minimized one.

## Starting at sign-in

- The packaged exe writes `HKCU\Software\Microsoft\Windows\CurrentVersion\Run`,
  value `Aio64` (the channel's name, so dev and release stay apart) =
  `"<exe>" --tray`, at every start, as the toast scheme and the scheduled
  task are kept up to date now. Never under `./gradlew :desktopApp:run`.
- Windows Settings' Startup switch writes its own key
  (`...\Explorer\StartupApproved\Run`); Aio64 never touches that one, so a
  user's "off" stays off even though the Run value is rewritten.
- `--uninstall` deletes the Run value, with the task and the scheme.
- `--tray`: starts with the window hidden.

## The scheduled task

Kept, every 15 minutes, with its notifications (developer). When Aio64
runs, the check finds the instance and hands over (`Instance.UPDATE`):
the running app reads and notifies itself, as the task would. When Aio64
is not running (after Quit, or with the start at sign-in turned off), the
check notifies moves as today.

## A toast when a review finishes

As the ChatGPT web app (developer): not when the user already sees the
result. A finished review is always notified, except when the window is
shown (not hidden, not minimized) with that game on the analysis board and
its Review tab open: there the table appears in front of the user. The
same rule as the correspondence toasts' `onBoard`.

- Title: "Review ready"; text: the players, as the list shows them
  ("calogero81 vs Bob, 2026-12-18" form, the followed player first).
- A click opens the game on its Review tab, through the same link scheme
  as the correspondence toasts: a third kind, `<scheme>:review/<site>/<id>`.
- One toast per game; seeing the game's Review tab removes it, as a seen
  live game's toast is removed now.
- The phone: the same rule (no toast only on that game's Review tab, the
  app in front), through its existing notification channel. Decided here
  so both platforms match.

## Code

- `Main.kt`: `Window(visible = shown && !closing)`; the X sets `shown =
  false` and saves the session; `Tray(...)` from Compose desktop with the
  icon, tooltip and the one menu item; Quit runs today's `close()`.
- Raise (`Instance.RAISE`, a toast's click) and the left click set `shown
  = true`, restore and bring to front.
- The engine while hidden: as minimized today (it keeps running only for
  the queue; analysis stops with nothing on screen to show it).
- The window icon is reused for the tray, at the tray's size.

## Tests

Mostly by hand on Windows: close hides, left click shows, Quit ends,
sign-in starts hidden, the Settings switch is respected, a second start
shows the hidden window. Unit tests: the Run value's command line, and
`--tray` parsing.
