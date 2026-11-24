# Explain per position -- Design

Status: done (2026-11-24): implemented as designed below, built and
checked in the app by the developer. UX only: which answer the
Explain pane shows. The Explain backend (endpoint, keys, R7) is the
paused Explain plan, mentes_explain_no_api_keys_plan.md, and is not
touched here.

## Problem (today)

- `AnalysisState` holds one explanation for the whole app (title, text,
  thinking block, status), tied to no position or tree.
- It stays on screen until the next request replaces it: after moving
  to another ply or switching trees, the pane shows an answer about a
  position no longer on the board; only its title says which.
- Moving away cancels a request only before it is sent (while waiting
  for depth 20); once sent, the answer keeps streaming while another
  position is shown.
- Nothing is remembered: a new request overwrites the previous answer.

## Decided

- **Answers belong to positions (developer, 2026-11-24).** The pane
  shows only the answer for the position on the board; on another
  position it disappears (the "Explain this position" button shows
  instead), but the answer stays cached in memory and reappears when
  that position is on the board again.

- **Key: the tree and the move in it (developer, 2026-11-24).** An
  answer belongs to one analysis tree and one move of it, not to the
  board position: no deduplication of positions reached by other move
  orders or in other trees. "The move" means the node of the tree, not
  the ply number, since a variation and the main line share ply
  numbers. Closing a tree drops its answers.

- **A sent request continues in the background (developer,
  2026-11-24).** Moving to another position does not stop it: the
  answer keeps streaming into its own move's cache, out of sight, and
  shows (finished or still arriving) when that move is on the board
  again. Before sending, while waiting for depth 20, moving away still
  cancels the request, as today: the engine stops analysing a position
  the board has left.

- **One request at a time (developer, 2026-11-24),** so a local model
  or the ChatGPT plan is never loaded with parallel requests. While one
  runs (waiting for depth 20 or streaming), "Explain this position" on
  any other move is disabled, with a note naming the move whose answer
  is still arriving.
- **Memory only (developer, 2026-11-24: "cached in memory").** Answers
  are not saved with the session: closing Aio64 forgets them.

- **Stop stops the one running request (developer, 2026-11-24).**
  While a request runs, Stop is shown whatever move is on the board,
  and it cancels that request: there is only ever one to stop. On
  another move it sits next to the note naming the move whose answer
  is arriving.

- **Asking again only with a deeper engine (developer, 2026-11-24).**
  Each answer remembers the engine depth it was asked with. On a move
  with a complete answer, "Explain again" is enabled only when
  Stockfish's result for that position is now deeper than that depth;
  it replaces the answer. A stopped or failed request left no complete
  answer, so it can always be asked again (its partial text, marked
  "Stopped.", or its error stays until then).

## Implementation (developer asked to see it before reviewing, 2026-11-24)

All in `AnalysisState` and the Explain pane (`AnalysisScreen`); no
change to the Explain backend.

1. **ExplainAnswer:** one object per asked move: title (e.g.
   "Analysis 1, after 12... Nf6"), the engine depth it was asked with,
   text, thinking, thinking seconds, status, and whether it completed.
   Its fields are Compose state, so a background stream updates it.
2. **Cache:** a map from tree node to its `ExplainAnswer`, by node
   identity. Closing a tree removes its nodes' answers. Memory only.
3. **One running request:** the running node and its answer are kept
   apart from the cache entry, so the pane knows whether the board
   shows the running move or another.
4. **Request flow:** pressing the button creates the move's answer
   (replacing an old one), waits for depth 20 as today (moving away
   cancels it: "Not sent: the board moved before depth 20.", kept on
   that move's answer), then streams into that answer, wherever the
   board is meanwhile.
5. **The pane** shows only the board's move:
   - a request runs on this move: its answer as it arrives, and Stop;
   - a request runs on another move: this move's answer if any, a note
     "Wait: the answer for <title> is still arriving.", and Stop;
   - nothing runs: this move's answer if any; the button "Explain this
     position" (no answer; nothing else is shown, the button says it
     all, developer 2026-11-24), or "Explain again" (enabled for a stopped
     or failed answer, or when the engine is now deeper than the
     answer's depth).
   The scroll position is per move (a new move starts at the top).

## Open
