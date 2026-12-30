# A notification for a new game as Black -- Plan

Status: approved and written (2026-12-30); tests to be run, to be tried.

A new game where you play Black was not notified until White's first move,
which can take days: you did not know that your seek had been accepted.
Replaces "Notifications: unchanged" in seeks-plan.md.

## What it does (developer, 2026-12-30)

Any new game, not only an accepted seek: which seek became which game is not
tracked, and a game started on Lichess itself counts too.

| New game | Text, under "Bob (1900)" |
|---|---|
| You are White | "New game. Your turn." (as before) |
| You are Black, no move yet | "New game. You play Black." |
| You are Black, White had already moved when first read | "New game. Your turn." ("Your turn." before) |

- One notification per game, as before: the opponent's first move replaces it
  with "Played e4. Your turn."
- It stays until the game is opened or something newer replaces it. Every read
  takes away the notification of a game where it is not your turn: a game with
  no moves is now the exception.
- Nothing at the first read after a token, as before.
- The same on Android and Windows: the rules and texts are shared.

## Steps

1. **`MoveNotifier.kt`:** `opponentMoved` also gives a game not stored yet with
   no moves, whoever is to move; `movedText`'s new texts.
2. **`Correspondence.readAll`:** no `cancel` for a game with no moves, unless it
   is on the board.
3. **Tests:** the rule, the texts, and a new game as Black read twice, then
   White's first move; on the board, nothing.

## To check

- `./gradlew :shared:jvmTest`.
- The next seek accepted with you as Black: one notification, still there at the
  next read, replaced at White's first move. On the phone with the app closed,
  within about 15 minutes.
