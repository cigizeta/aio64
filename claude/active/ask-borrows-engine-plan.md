# Ask AI borrows the engine

Approved by the developer, 2026-12-25. Written; the tests pass, being dog-fooded.

## The problem

A question needs the engine at depth 20 on the board's position. While the
reviews had the engine, Ask showed "The engine is at depth 0. The question
goes as soon as it reaches depth 20.": the depth stayed at 0 until every
queued review was done, and the question then went by itself, perhaps long
after. With the engine paused, Ask was refused.

## The design

- **Reviews under way:** a waiting question borrows the engine, as a TV game
  between bots does. The review is interrupted, the board's position is
  searched, the dialog shows the depth rising; at depth 20 the question goes
  and the review resumes. Its finished searches are in the store, so at most
  the one cut short is repeated.
- **Paused engine:** it stays paused (the pause bars stay, no bar), but
  analyzes this position for the question, and stops again afterwards.
- **Cancel, another position, leaving the board or the app:** the engine goes
  back at once. Back in the app with the dialog still open, the wait goes on.
- A position already at depth 20 goes at once, as before.
- An engine that stops while a question waits: the dialog closes and a message
  says why, instead of closing silently.

## Steps

1. `AnalysisState`: `questionWaits`, set by `waitForDepth`;
   `questionOwnsEngine`, beside `watchedOwnsEngine` in `reviewOwnsEngine`,
   `holdReviews` and `analyzeCurrent`. `askRefusal` and `askWaitsForDepth` no
   longer mind reviews or a pause.
2. `AskTab`: tells the state when the wait starts and ends.
3. `AskTest`: the pause. `ReviewStateTest`: a review interrupted by a
   question, then completed.

## To check, on the phone

- Queue some games, open an analysis on a new position, Ask: the depth rises,
  the AI app opens, the reviews go on behind it.
- The same with Cancel.
- Pause, move to a new position, Ask: the question goes, the engine is still
  paused.
