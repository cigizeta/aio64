# Explain: choosing the model from the server's list, v1

Status (2026-12-19): **done**, checked on the phone and pushed by the
developer; the desktop is checked in the Windows pass (TODO.md). Follows
explain-any-url-v1.md. Shared by the phone and the desktop.

## What is possible

`GET <base>/models` is part of the OpenAI-compatible protocol, and Test
already reads it. Limits: some servers have no list, so typing a name stays
possible; the list has names only and may include models that cannot chat
(embedding models). Those are listed like the others, and Explain shows the
server's error if one is asked (developer). Not chosen: hiding them by name
(a heuristic), or trying the chosen model with a tiny question.

## Design

**Settings > Explain**

1. **No Test button.** Aio64 connects by itself on Done on the keyboard, on
   leaving the address field, and on opening the section with a saved
   address. Never while typing: it would try half-written addresses and
   bring up Android's permission question too early.
2. **A status line under the address:** "Connecting...", then "Connected, 3
   models", or the error with **Retry**. Editing the address clears it and
   drops an attempt under way.
3. **The model is a row to tap,** opening a dialog: the server's models in
   alphabetical order, the current one marked, "Type a name..." last.
4. **Cases:**
   - one model only, and none chosen yet: chosen by itself;
   - the saved model is not in the list: kept, with "not on this server";
   - no list, or an empty one: the text field, as today;
   - not connected: the saved model is shown, and can still be typed.

**Explain tab**

5. **The model's name beside the button;** a tap opens the same dialog, and
   the choice is saved as in Settings. Not while an answer is arriving.
6. **Each answer shows the model that wrote it.** With another model
   chosen, "Explain again" is allowed at once, not only with a deeper
   engine. The new answer replaces the old one, as today.

Not chosen (developer): offering a corrected address (a missing `/v1`, `/`
instead of `:` before the port), which might confuse the user. The example
under the field shows the right form.

## Steps

1. `ChatCompletions`: `models(): List<String>` in place of
   `testConnection`, same errors; a missing list (404) is told apart from a
   failure. Nothing here needs a model.
2. New `ui/ExplainModels.kt`: the state of the connection (idle,
   connecting, connected with the models, no list, failed with its
   message), one attempt at a time, the latest address wins. Held by
   `AnalysisState`, so Settings and the Explain tab share it, and loaded by
   a function the app sets, which on Android asks the permission first.
3. New `ui/ModelDialog.kt`, used in both places.
4. `ExplainSettings`: the status line, Retry, the model's row; Test goes.
5. `ExplainAnswer.model`; `canExplainHere` also true when the model
   differs; the Explain tab's model name. A live game still allows nothing.
6. `MainActivity` and the desktop's `Main.kt`: the new functions.
7. Tests: the list's parsing and order, 404 and an empty list, one model
   chosen by itself, a saved model kept, a late answer for an old address
   ignored, "Explain again" after changing the model, never on a live game.

## Changes while implementing

- **After Vesus's filters** (developer, after the first look: the bordered
  row and the dialog were not liked): two filled fields of the full width,
  label above the value, line below; the model's list drops down under its
  field, as wide as it, the chosen model marked. No dialog any more. The
  Explain tab drops the same list from the model's name.
- **No "Type a name..." and no Connect** (developer): a name can be typed
  only when the server has no list, in the same field; Done, or tapping the
  model, connects. Retry stays.
- **No model without an address** (developer): with the address empty or not
  valid, the model's field is empty and gray; leaving the address empty
  deletes the saved model too. Another valid address keeps it, with "Not on
  this server" when it is missing there.
- **The explanations belong to the board in view** (developer): another
  board (selected, opened, pasted, or after closing one) drops them all and
  stops the one arriving. Other moves of the same board, other tabs and
  Settings keep them. To revisit if explanations are ever saved in the
  database.
- **One row above the answer** (developer, to save room on the phone): the
  model, and "Explain" or "Stop"; no move (it is the one on the board), no
  divider; "Answer by" only
  when the model was changed since.
- **The model's reasoning is not shown** (developer: as Claude Code in VS
  Code, no longer as DeepSeek's chat). While a request runs, a pulsing
  knight (the board's own; first a star) and a counter take the model's place in that row: "Thinking... 12s · 340
  tokens", then "Answering...". Nothing is left of it at the end. The
  tokens are the pieces of the stream, reasoning included.
- **The answer never scrolls by itself** (developer; it followed the end
  before), each answer keeps its scroll position across tabs, moves and
  Settings, and no longer blinks while it arrives: the Markdown library went
  back to an empty state at every token (`retainState` keeps the text).
- **The button after an answer** (developer): disabled while the engine is at
  the depth the question was asked with; "Explain again" once it is deeper
  (or another model is chosen). After a stopped or failed answer: "Explain".
- The address and the model live in `AnalysisState`, which both apps and
  both places share; the apps only save them.
- Not covered by a test: "Explain again" after changing the model (it needs
  a complete answer, so an engine and a server); checked by hand.

## Checks (developer)

- [ ] `./gradlew :shared:jvmTest`
- [ ] `./gradlew :desktopApp:compileKotlin`
- [ ] `./gradlew :androidApp:installDebug`
- [ ] Settings > Explain with the saved address: "Connected, N models"
  without touching anything.
- [ ] Nothing happens while typing an address; Done connects.
- [ ] Ollama stopped: the error, then Retry after starting it again.
- [ ] The model's row lists the installed models.
- [ ] Explain tab: after a complete answer, change the model: "Explain" is
  available at once, and "Answer by" names the old model until then.
- [ ] Another board and back: no explanation; one arriving is stopped.
