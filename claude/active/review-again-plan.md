# Review again, when the rules have changed -- Plan

Status: approved (developer, 2026-12-25); written, first tried, checks below still open. Follows review-service-plan.md.

## Why

The review's rules (cutoffs, bands, what pass 2 looks at) are still young
and change often. A saved review may be wrong only because it was made with
older ones, and today nothing says so, nor can it be made again.

Not the same as a deeper review, a feature of its own for later (TODO.md).
At any moment only one of the two makes sense, so the user will never have
to choose: "Review again" while the rules are older than today's, "Review
deeper" once they are not.

## Decided (developer, 2026-12-25)

- Each review comes with the version of the rules it was made with.
- "Review again" serves the developer now, and users after an update that
  changed the rules.

## Design

- **`ReviewRules.VERSION`**, a whole number, 1 now. Raised at every change
  that can give a move another class: a cutoff, a band, the margin, the
  sacrifice's rule, pass 2's filter, the depths, the engine.
- **Older reviews** have no version: they count as 0, so all of them can be
  made again, those classified by WDL among them.
- **The Review tab** of a game whose review is older than today's rules:
  - a button "Review again", where Review and Cancel are;
  - a line above the counts: "This review was made by an older version of
    Aio64. Review again for a more accurate one." (developer's choice);
  - A review with today's rules shows neither: the button would change
    nothing.
- **While it waits or runs:** Cancel in the button's place, the usual line
  about the queue, and the old counts below it. The old symbols stay in the
  Moves tab too. The new review replaces the old one when it is done;
  cancelled or failed, the old one stays.
- **The Finished list:** people in line while the game is queued again, then
  the accuracies as before. No mark for an outdated review there: it would
  be on every row after each change.
- **Too short to review** (developer, 2026-12-25): a game needs at least one
  move by each side. Otherwise (won on time against someone who never moved)
  its row in the Finished list shows a greyed bulb that cannot be pressed
  (developer, after first seeing a blank there): no people in line, no
  accuracies, even if a review was saved before. The Review tab says "Too few
  moves to review." with no button, in place of "No moves to review.". Such a
  game is not queued, and one already in the queue leaves it unreviewed.
- **Nothing is queued by itself:** a game is reviewed only when asked
  (review-queue-brainstorm.md).
- **Time:** the searches are stored by position and depth, so a review made
  again is mostly the rules applied anew, in seconds. A game reviewed before
  the store was last emptied (2026-12-25) takes a whole review.

## Steps

1. The database: a column `rules` in `reviews` (`ALTER TABLE ... ADD COLUMN
   rules INTEGER NOT NULL DEFAULT 0`), `StoredReview.rules`, saved and read.
   Not a column named `level`: an old migration drops the whole table when it
   finds one. That migration goes when the levels come.
2. `ReviewRules.VERSION`, and a test holding the constants and depths of the
   current version: changing one fails it until both are updated. It cannot
   see a change in the logic itself: that is on whoever makes it.
3. `AnalysisState`: a queued or running game says so even with a review;
   `BoardReview` knows whether it is outdated.
4. The Review tab and the Finished list's mark, as above.
5. Games too short: one rule, two moves or more in the main line, used by the
   database when queueing, the queue's loop, the Review tab and the list (a
   game's summary has to tell it).
6. Tests: games of no move, one and two; the version saved and read, old rows as 0; an outdated review can
   be queued, keeps its classes meanwhile, and is replaced at the end; a
   cancelled one stays.

## To check

- `./gradlew :shared:jvmTest`.
- A game reviewed before this change: the line and the button; pressed, the
  old counts stay until the new ones come; then no button.
- The same, cancelled: the old review is still there, and so is the button.
- The Finished list: a greyed bulb beside a game where one side never moved.
