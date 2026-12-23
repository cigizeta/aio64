# Sending dialog -- plan (2026-12-23)

Every play action in a live Lichess game shows a dialog while it is on its way, instead of
the grey "Sending e4…" texts. Developer's design, discussed 2026-12-23.

## Decisions

- Actions covered: Send (a move), Offer draw, Resign (both confirmed in ☰'s card), Accept and
  Decline (the opponent's draw offer). Take back is local and instant: no dialog.
- The dialog is modal and cannot be dismissed while waiting: a spinning circle and the
  action's text ("Sending e4…", "Offering a draw…", "Resigning…", "Accepting the draw…",
  "Declining the draw…").
- Acknowledged (Lichess's reply or the stream's echo, whichever first): the dialog goes, and
  the space the buttons held goes back to the tab, with no message.
- Timeout: 10 seconds (Chess.com's value is not published; one constant, tuned after use).
  The dialog then says "Lichess did not answer." with a Close button.
- Close takes the move back (it leaves the board, the tab gets its space back); for the other
  actions nothing is restored (Offer draw and Resign are not re-asked).
- A late arrival is accepted as today: the stream's moves are the truth, so a move or action
  Lichess took after all simply shows in the game. If it comes while the timeout dialog is
  open, the dialog goes as if acknowledged.
- A reply to a timed-out send is ignored (each send has a serial number), so it cannot end a
  later send's dialog. The HTTP request itself is left to finish or fail on its own.
- Sending again after a timeout may be refused by Lichess (the first copy got there): the
  existing refusal path handles it; the stream then brings the real move back.
- No connection (Sent.Offline, before the timeout) and refused (Sent.Refused): the same
  dialog turns into the failure text with Close, without waiting for the timeout:
  "No connection to Lichess." or "Lichess refused: <message>". Close then does as on a
  timeout. (Today: back to waiting, or a notice.)
- The ☰ card closes at Confirm, as today; the sending dialog takes over.
- The grey "Sending…" texts under the board go: that line only says whose turn it is.

## Changes

### AnalysisState.kt

- New `Sending` state: `gameId`, `serial`, `label`, the move node (or null for an action),
  and `failure: String?` (null while waiting). Replaces `sending` and `sendingAction`.
- `confirmMove`, `confirmAction`, `answerDraw` start a `Sending` with a new serial and pass
  the serial to `onLiveMove`, `onResign`, `onDraw`.
- `moveSent` / `actionSent(gameId, serial)`: end the dialog if the serial matches.
- `moveNotSent` / `actionNotSent` / `moveRefused` / `actionRefused` gain the serial and set
  `failure` instead of going back to waiting or setting `notice`.
- `timedOut(serial)`: sets `failure = "Lichess did not answer."` if still waiting.
- `closeSending()`: for a move, removes it from the board and sets `realPly` back (as
  `moveRefused` does); clears the state.
- `applyLive`: a stream echo of the sent move or action ends the dialog (also when failed).
- `canPlay()` false while a `Sending` exists.
- `SEND_TIMEOUT_MS = 10_000`.

### Dialogs.kt

- `SendingDialog`: spinner and label while waiting; failure text and Close once failed.
  `LaunchedEffect(serial) { delay(SEND_TIMEOUT_MS); state.timedOut(serial) }`.
  Shown from `ScreenDialogs`.

### PortraitScreen.kt, EngineParts.kt

- Drop the "Sending…" branches of `PlayStatus` and its landscape equivalent.

### Main.kt, MainActivity.kt

- The callbacks carry the serial back to the state.

### Tests (LiveGameTest)

- Acknowledgement ends the dialog; stream echo ends it.
- Timeout gives the failure; Close removes the move; a late echo after Close plays it.
- A reply with an old serial is ignored.
- Offline and refused give the failure text.
- Existing tests on `moveNotSent`, `actionNotSent`, `moveRefused` updated.

## Separate cleanup

Not done: `postSeek` and `GameRequest` are not unused. The desktop Ongoing tab's "New seek"
uses them, and lists seeks from the undocumented `/lobby/seeks` (see the correction in
seeks-decision.md). Left for the developer to decide.

## Revision (2026-12-23): no dialog while waiting

Tried on the desktop, the waiting dialog only blinked: Lichess answered almost at once.
Developer's revision:

- While waiting, the buttons stay where they were, both off, the pressed one reading
  "Sending…", "Resigning…", "Offering a draw…", "Accepting…" or "Declining…".
- Offer draw and Resign: ☰'s card stays open on the question until Lichess answers, then
  closes.
- Only a failure (timeout, no connection, refused) shows a dialog, with Close; a sent move's
  buttons stay behind it until Close takes the move back.
- The timeout runs in `ScreenDialogs`, with no dialog shown.

## Progress

- 2026-12-23: implemented as above, with `sendResult(serial, sent)` in the state so both apps
  map the reply the same way. Not yet built or tested.
