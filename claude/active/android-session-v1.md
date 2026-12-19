# The session on Android, v1

Status (2026-12-19): design approved by the developer; built and installed.
On the phone a move survived closing the app, and the engine runs. The
other checks below are not reported yet.

## Goal

The open trees survive closing the app on Android, as on the desktop.

## Design

- Same format as the desktop: `session.json`, with the trees, the current
  position of each, the orientation and the selected tree. No window. The
  engine's results and the open tab are not saved.
- Folder: the app's private files folder (`filesDir`). Updates keep it,
  uninstalling deletes it.
- Saved one second after the last change, and whenever the app leaves the
  screen (`onStop`): Android may kill a background app without notice.
- Restored when the process starts, before the board is first drawn. A
  rotation does not reload it: the state outlives the activity.
- Unreadable file: set aside as `session.json.bad`, fresh board. A failed
  save is logged and never crashes the app.
- Live games are not restored yet: Android has no Lichess token.
- **No backup (developer):** nothing depends on Android's backup to a
  Google account, and it is turned off (`allowBackup="false"`).
- **Signing key (developer):** support for an optional personal key, as in
  alfiere. No such key exists yet, so both apps use the debug key for now
  (creating one is in TODO.md). Its purpose: that every setup can update the installed app
  without uninstalling it, which would delete the session. It is named only
  in the gitignored `local.properties`; without it, the default debug key.

## Steps

1. `SessionStore` moves from `jvmMain` to `jvmAndAndroidMain`, and its
   folder is always passed in (the desktop passes `DataDir.path`).
   `Files.readString` and `Files.writeString` are replaced: they need
   Android 13, and minSdk is 31 (Android 12).
2. `MainActivity`: load at start, save after changes and in `onStop`.
3. Manifest: `allowBackup="false"`.
4. `androidApp/build.gradle.kts`: the personal key, from `aio64.keystore`,
   `aio64.keystore.password`, `aio64.key.alias` and `aio64.key.password`.
   Some but not all of them set is an error. `.gitignore`: key files.

## Checks (developer)

- [ ] `./gradlew :shared:jvmTest`
- The desktop app still restores its session: postponed to the desktop
  pass, once the Android work is complete (TODO.md).
- [ ] On the phone: several trees with variations, one flipped, the board
  on a middle move. Swipe the app away from the recent apps, reopen: all
  as before.
- [ ] The same with "Force stop" in the phone's settings.
- [ ] The same after `./gradlew :androidApp:installDebug` over it.
