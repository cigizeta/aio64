# Lichess correspondence -- Design (draft)

Status (2026-12-01): layout agreed with the developer; play actions,
the Lichess side and the plan not designed yet. Requirements: R6 in
mentes-desiderata.md (R10, phone notifications, waits for the phone).

## Scope

- Windows only for now; the phone is postponed (R18). Code goes in
  `commonMain` as usual, so the rules below carry over; only the layout
  will be redone.
- Distribution does not change it (TODO.md, 2026-12-01).

## Token

- At most one Lichess API token in the app, to prevent abuse (rating
  farming with several accounts, for instance).
- It is owned by exactly one synced Lichess account and is set on that
  account's row in Settings. If the token's account is not synced yet,
  Aio64 adds it, counting toward the 10-account cap; with the cap
  reached, the token is refused. Removing the account deletes the
  token.
- Stored in the Windows Credential Manager. It costs nothing, so the
  no-API-keys rule (R7) does not apply to it.

## Layout

- **A fifth tab, Ongoing,** right after All Games: PGN, Explorer, All
  Games, Ongoing, Explain (Explain stays last).
- **Rows:** the two-line game rows of All Games (game-rows-v1.md). The
  result square becomes a "your turn" marker, and each row shows the
  time left on your clock. Games where it is your turn come first.
- **Seeks:** a "New seek" button in the Ongoing header opens a small
  dialog (days per move, rated or casual, color; standard chess only).
  The pane shows a count of your open correspondence seeks, posted from
  any device (for example "2 open seeks"). No Cancel.
- **Where the count comes from (checked 2026-12-01):** `GET
  /lobby/seeks`, the endpoint the official mobile app uses, lists every
  correspondence seek in the lobby (id, username, rating, days, color,
  rated or casual); Aio64 counts those whose username is the token's
  account. It is not in the public API spec, so it may change without
  notice: if the call fails, the count is hidden, nothing else breaks.
  The list may be cached, so a new or joined seek can show late. A
  list kept by Aio64 itself was rejected: it would be wrong as soon as
  seeks are posted from another device.
- **No Cancel:** the documented API has none. The mobile app's `DELETE
  /api/board/seek?sri=...` (also undocumented) identifies the seek by
  the posting client, so it could not cancel seeks posted elsewhere.
- **Opening a game:** a click opens it as a live game in the tree
  selector, clearly marked (for example "Lichess: vs opponent", with an
  icon). Clicking the same game again selects its entry; never two
  entries for one game.

## Live game: no help of any kind

While a live game is selected, every control that could help cheating
is disabled (not hidden, so the layout does not move):

- Stockfish: stopped, engine lines empty, depth square disabled.
- Explain: the "Explain this position" button.
- The whole Explorer: Book (it holds Stockfish evaluations) and
  Personal.
- Copy FEN (controls), Copy PGN (PGN tab), Paste PGN or FEN (the app
  menu).

The board accepts only your legal moves, only on your turn; stepping
through the moves played stays possible. Play actions take the place of
the analysis actions in the controls (list to be designed).

## When a game ends

- It is no longer ongoing: it moves at once from Ongoing to All Games,
  without waiting for the next sync.
- An open entry stays, as an ordinary finished game: analysis enabled.
- Feedback (a notification or a popup) is chosen later; none for now.

## Desiderata to update

- R6 says "the Explorer with the master book is allowed": no longer
  true, the book holds engine evaluations.
- The Play Store lines (R1 and around it) contradict the distribution
  decided on 2026-12-01.

## Open

- Play actions (resign, draw, takeback, claim victory, chat) and where
  they go.
- How Aio64 learns about moves and new games (streaming or polling).
