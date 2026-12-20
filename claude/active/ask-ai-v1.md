# Explain becomes a prompt shared with an AI app: design and plan, v1

Status (2026-12-20): **approved, "To approve" included; the three steps
written and tried on the phone; the tab then redone as below, and works
there. The simplification that follows is not yet compiled nor tried.**

**Simplified** (developer: is a custom default prompt necessary?). Where the
rest of this document differs, this holds:

- No default prompt to customize, no Ask AI section in Settings, on the phone
  or the desktop. AI apps have custom instructions of their own.
- No placeholders, no Insert menu, no check on words in braces: what is typed
  is sent as it is.
- With nothing typed the question is "Explain this position.", shown in gray.
  Nothing says that the facts are added: the user sees them in the AI app.
- The moves, the FEN and Stockfish's analysis always go below the question,
  so it always waits for depth 20, unless the game is over.
- Of all this only the AI app chosen last is saved.
- The tab's symbol is a robot's head (developer: the speech bubble did not
  evoke AI, and sparkles evoked only Gemini).

Changed after approval (developer): no "Share" button, which undersells. The
button says "Ask Claude" (or the app chosen), and the list of the other apps
is joined to it, at its right edge; with only one app there is no list. The
row thus holds two things: that button and Insert. Where this document says
Share, read that button. With no AI app found the tab shows only the message.

**The tab redone after trying it on the phone** (developer: opening and
closing the keyboard was unpleasant; it should work like a chat's field).
This replaces what the rest says on the editor in the tab:

- A field that fills the tab (developer: there is space, and the prompt is
  not one line). On the open keyboard it is as tall, with the same lines
  in view, covering the board's lower part. Longer text scrolls. Inside it, below the text: Insert on
  the left, "Ask Claude" on the right.
- Empty, it shows the default prompt in gray and sends it: the usual question
  is one tap.
- A typed question replaces the default prompt; the moves, the FEN and
  Stockfish's analysis are added below it, but for those inserted by hand.
  So it always waits for depth 20; a default prompt without `{stockfish}`
  does not.
- Once sent, the field empties. What is not sent stays until the app closes;
  it is not saved, and there is no "Reset prompt".
- Nothing moves when the keyboard opens, but the field, which rises on it,
  over the tab row and the board's lower part.
- The default prompt is edited in Settings only.

Replaces explain-any-url-v1.md, explain-models-v1.md,
explain-per-position-v1.md and the menu and icon of share-question-v1.md.

Why: a local model does not understand chess. Only the user's own AI app
does, so Aio64 writes the question and hands it over; the answer stays there.

## Decided (developer)

- The local model goes: answers, server address, model list, settings.
- The tab: a dropdown on the left with the AI apps found on the phone, out of
  a fixed list, and a button that shares with the chosen one. With none
  found, a message and no button.
- The rest of the tab is an editor for the user's own prompt, which supports
  placeholders.
- Placeholders are built in and cannot be customized. Only the default prompt
  can, in Settings.

| Placeholder | Becomes |
|---|---|
| `{fen}` | The FEN of the position on the board |
| `{pgn}` | The moves that led to it, in a variation too: the minimum for chess, so no names, dates, comments or later moves |
| `{stockfish}` | The engine's name and depth, then its lines; "Checkmate: White wins." or "Stalemate: draw." when the game is over |

- The original default prompt: one sentence and the facts. A frontier model
  needs no instructions (developer).

```
Explain this position.

Moves: {pgn}
FEN: {fen}
{stockfish}
```

- **Nobody has to remember or type a placeholder** (developer): they are
  inserted from a dropdown menu, which takes little room.

## Inserting a placeholder

- One row for everything, above the editor, also while the keyboard is open:
  the app's dropdown, "Insert" with its triangle, Share.
- The Insert menu says what each one is, in plain words:
  - "Position (FEN)"
  - "Moves so far (PGN)"
  - "Stockfish's analysis"
  - under a rule, "Reset prompt", so that it needs no room of its own.
- A tap puts the placeholder at the cursor, replacing a selection, with a
  space around it where one is missing; the cursor goes after it and the
  keyboard stays as it was. Without a cursor yet, it goes at the end.
- In the editor a placeholder is drawn in the app's violet, so it reads as
  one thing and not as code to be written. Backspace right after it deletes
  it whole.
- Settings has the same Insert menu for the default prompt, with "Restore
  the original" under the rule. The desktop too.
- Typing one by hand still works; the check on unknown ones stays, for those
  broken while editing.

## Details

- `{pgn}` from a first position that is not the usual one starts with the
  `SetUp` and `FEN` tags, without which the moves mean nothing. Before any
  move it becomes "none".
- Only the three placeholders are replaced, in one pass over the prompt. Any
  other word in braces (`{fenn}`) is not sent: Share names it in a dialog.
  Braces around anything but a single word are plain text.
- Share needs depth 20 only when the prompt has `{stockfish}` and the game is
  not over. Otherwise the dialog that exists today says what to wait for.
- An empty prompt: the button is disabled.
- Live game: no row and no editor, only "Live game on Lichess: no AI help.",
  as in the Explorer and the Wikibook.
- The button always stays in place and is never gray for lack of depth, as
  decided in share-question-v1.md.
- The app chosen last is remembered; if it was removed from the phone, the
  first of the list is chosen. The list is read again when the app returns
  to the front.
- "Other app..." goes, and Android's Share menu with it: an app removed in
  the meantime gives a message.
- What is typed in the tab is kept across positions and restarts. Until
  something is typed the tab follows the default, so a new default shows
  there at once. "Reset" returns to the default, after a confirmation.
- Settings: an editor for the default prompt, with the menu above.
- Desktop: the same editor, with Copy in place of the app and Share.

## To approve

1. **The keyboard.** The board takes half of the screen and the keyboard most
   of the other half: the editor would be a line or two. Proposed: while the
   keyboard is open, the board, the evaluation bar and the bottom bar step
   aside, and the editor has all the space; closing the keyboard brings them
   back.
2. **The name.** The prompt may ask anything, so "Explain" becomes "Ask AI"
   in Settings, on the desktop's tab and for screen readers. The speech
   bubble stays.

## Step 1: the prompt (pure functions, tested)

- `shared`, commonMain, new `prompt/Prompt.kt`: the original prompt, the
  placeholders, `fill(prompt, node, engineName, result)` and
  `unknown(prompt)`; inserting at a cursor and deleting a whole placeholder.
  The text of the moves and of the engine comes from `Explain.kt`.
- `Settings.kt`: `defaultPrompt`, `prompt` (both null until changed) and
  `aiApp`; `explainBaseUrl` and `explainModel` go. An old settings file still
  loads: unknown fields are ignored.
- Tests: each placeholder; a variation; no names; the first position; an
  unusual first position; mate and stalemate; unknown words; braces that are
  text; a placeholder's content is not searched for others; inserting at the
  start, in the middle, at the end and over a selection; deleting.

## Step 2: the tab and Settings

- `AskTab.kt` in place of `ExplainPane` and `ShareQuestion`; `PromptSettings`
  in place of `ExplainSettings`, on both platforms.
- `AnalysisState.kt`: `shareRefusal` and `questionHere` work on the prompt.
- `PortraitScreen.kt`: the keyboard (point 1).
- `Platform`: `shareText` returns whether the app was there.
- Tests: ShareQuestionTest rewritten: depth needed only with `{stockfish}`,
  live game, game over, following the default until edited.

## Step 3: what goes

- `ChatCompletions.kt`, `EndpointUrl.kt`, `Explain.kt`, `ExplainAnswer.kt`,
  `ExplainModels.kt`, `ExplainSettings.kt`, `ModelMenu.kt`, their tests, and
  the Explain part of `AnalysisState.kt`, `MainActivity.kt` and `Main.kt`.
- Libraries: Ktor (used only there) and the Markdown renderer. Ktor brings
  kotlinx-serialization-json with it, which settings and others use: it
  becomes a dependency of its own. JNA stays, for the Lichess token.
- Android: the home network permission and the configuration that allows
  plain http. INTERNET stays, for Lichess, Chess.com and Wikibooks.
- README: the features, and "No API keys" (the Ollama part goes).

The desktop's deletion of the old saved API key at startup stays.

## To check

- `./gradlew :shared:jvmTest`
- `./gradlew :desktopApp:compileKotlin`
- On the phone: each app found gets the whole text; the last one chosen is
  remembered; the row fits with the longest app name; inserting and deleting
  placeholders; typing with the keyboard open; a wrong placeholder; below depth
  20 with and without `{stockfish}`; Reset; a new default in Settings; the
  prompt after a restart; a live game; Explorer, Wikibook and the Lichess
  token still work without Ktor.
