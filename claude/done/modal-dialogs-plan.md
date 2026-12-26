# Modal dialogs

Asked by the developer on 2026-12-23, agreed on 2026-12-24: a dialog that
asks or tells something is modal, a menu closes with a tap outside.

## Decisions

- Modal: a tap outside, Back and Esc do nothing, only the dialog's own
  buttons (OK, Close, Cancel or Stop) close it. These are: notice, game
  over, move not sent, promotion, paste, add and delete account, add bot,
  revoke the token, new seek, sync games, the two of Ask AI, the two of the
  notes.
- Menus, closed by a tap outside, Back or Esc as before: the ☰ of the
  boards, the ☰ of the play board, the account filter of Finished games,
  and the small lists attached to a button (the AI apps, the rating gaps of
  New seek).
- No Close button added to the menus (considered, then dropped by the
  developer): where a Close is not natural, the common behaviour stays.
- The play board's ☰ is a menu until Offer draw or Resign is picked; then
  it is a question with Cancel, and modal.

## How

- `onDismissRequest = {}` in the modal ones. Not
  `dismissOnBackPress = false`: the dialog would then leave Esc to the
  desktop window, which would go Back behind the open dialog.

## Progress

- Written, pushed and closed by the developer on 2026-12-24.
