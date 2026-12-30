# Lichess correspondence seeks -- Plan

Status: implemented (2026-12-24); the first seek posted from Aio64 was
accepted the same day. Being dog-fooded.
Supersedes the decision in seeks-decision.md.

## Scope (developer, 2026-12-24)

Post seeks, and list those not yet accepted. No cancelling, and no note in
the form about it. Which seek became which game is not tracked: an accepted
seek leaves the list, and its game comes to Ongoing.

## What the user sees, phone and desktop alike

**More, "Lichess seeks"** (between Analysis board and Sync games,
developer): a page with your open seeks (days per move, rated or casual;
Lichess's list does not give the rating range) and a "New seek" button.
Empty: "No open seeks." Unreadable list: a message saying so; posting still
works. Without a token: the message Ongoing shows.

**New seek:**

- Days per move: 1, 2, 3, 5 on one line; 7, 10, 14 on the next
  (developer, 2026-12-24).
- Rated or casual.
- Opponent's rating: a gap below you (-500 to 0) and above you (0 to +500),
  in steps of 50, as in Lichess's app. On one line as Chess.com's
  (developer, 2026-12-24): the two ends side by side, each in a border
  with a small arrow, tapped to choose from a list. The ratings it
  comes to are used, not shown (developer, 2026-12-24).
- No color: Lichess picks it at random for these seeks and ignores the one
  sent.

The choices are remembered, also after a restart. First ones: 1 day,
rated, -500 / +500.

## The rating range

Lichess's API takes two actual ratings ("2024-2424"), not a gap. The user
gives the gap, and Aio64 adds it to their current correspondence rating
(`/api/account`, `perfs.correspondence`).

- **-500 / +500:** a real range as any other, unlike Lichess's app, which
  sends none: the form must not say one thing and do another. "Any rating"
  is never shown (developer, 2026-12-24).
- **Provisional rating** (`prov`): no range is sent, as Lichess's app does.
  The ends read -∞ and +∞, grayed out and unresponsive (developer,
  2026-12-24).
- **Limits:** Lichess refuses ratings outside 400 to 2900, or a minimum not
  below the maximum. Both ends are kept within the limits; 0 / 0 cannot be
  chosen.
- **Rating not read:** nothing can be posted, and the form says why. A range
  asked for is never dropped silently. Opening the form tries again.

## Traffic

Opening the page, or coming back to the app with it open, reads the seeks
and the rating; posting sends the seek and
reads the list again. Nothing is polled. The two requests now made at every
read of the ongoing games (`/api/challenge`, `/lobby/seeks`), shown
nowhere, go away.

## Known limits

- `/lobby/seeks` is undocumented and may change. It returns a limited
  number of seeks, newest first: an old one of yours may be missing.
- Lichess limits the open seeks per user, and may remove one when a new one
  is posted.

- Network down (left as is for now, developer, 2026-12-24, to be judged by
  dog-fooding): a post whose answer is lost is reported as failed though the
  seek may exist, so posting again can make a second one; and the page has
  no "Try again", it reads again when reopened or on return to the app.

## Notifications: unchanged

As White: "New game. Your turn.". As Black: at the opponent's first move
(superseded 2026-12-30: at once too, see new-game-as-black-plan.md).

## Code

1. **Cleanup:** challenges go (`LichessApi`, `LichessPlay`,
   `Correspondence`, `OngoingTab`, their tests), except the events that
   only ask for a read. Seeks leave `Correspondence.readAll`; `OngoingTab`
   loses `gamesOnly`, the "New seek" button and the request rows.
2. **Seeks.kt:** `SeekChoices` (days, rated, the gap; saved) computes the
   range from the rating and makes the `SeekRequest` to post; no color.
   `GameRequest` goes.
3. **LichessApi:** the account's correspondence rating and provisional
   flag; `postSeek` sends `ratingRange` only when there is one, and no
   color.
4. **SeeksScreen** in the shared UI, opened from More, with Back to it, and
   its form, laid out for the phone's width; `GameRequestDialog` goes.
5. **Settings:** the last choices.
6. **Token scopes:** `board:play` covers posting. The challenge scopes stay
   required for now: dropping them is a separate change to signing in.

## Tests

- The range: a plain gap, the widest, provisional, both limits.
- The posted form: with and without a range, never a color.
- The account's rating, provisional or not, from its JSON.
- A read of the ongoing games asks for neither seeks nor challenges.
- By hand: post a casual seek with a range, see it in the list and on
  Lichess, cancel it on Lichess, see it gone when the page is reopened.
