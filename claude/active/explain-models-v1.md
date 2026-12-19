# Explain: choosing the model from the server's list, v1

Status (2026-12-19): design discussed with the developer; plan waiting for
approval, **no code yet**. Follows explain-any-url-v1.md. Shared by the phone
and the desktop.

## What is possible

`GET <base>/models` is part of the OpenAI-compatible protocol, and Test
already reads it. Limits: some servers have no list, so typing a name stays
possible; the list has names only and may include models that cannot chat
(embedding models), which are not recognized or hidden.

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

## Checks (developer)

- [ ] `./gradlew :shared:jvmTest`
- [ ] `./gradlew :desktopApp:compileKotlin`
- [ ] `./gradlew :androidApp:installDebug`
- [ ] Settings > Explain with the saved address: "Connected, N models"
  without touching anything.
- [ ] Nothing happens while typing an address; Done connects.
- [ ] Ollama stopped: the error, then Retry after starting it again.
- [ ] The model's row lists the installed models; "Type a name..." works.
- [ ] Explain tab: change the model, "Explain again" at once; the answer
  names the new model.
