# Share question, Copy question: design and plan, v1

Status (2026-12-19): approved by the developer; **code written, not yet
compiled, tested or checked on the phone** (see Checks). Feature 2 of explain-desiderata-v2.md.

Why: only a frontier model understands chess well enough, and Aio64 takes no
key. Sharing hands the question to the user's own ChatGPT, Claude or Gemini
app; the answer stays there.

## Design

- **The text:** the question Explain asks, with the coach's instructions
  above it. One question, built in one place, for both uses.
- **New in it, for Explain too: the moves that led to the position,** along
  the board's own line (a variation included), never the moves after it, nor
  the players' names. If the game did not start from the usual position,
  its first position is given too.
- **Phone:** a share icon opens Android's Share menu. No separate Copy: the
  menu offers it on recent Android versions.
- **Desktop:** a copy icon, which turns into a check mark, as Copy PGN does.
- **Enabled** at depth 20 or more, or when the game is over; never in a live
  game. No address or model is needed. Unlike Explain it does not wait for
  the depth: the icon is gray until then. It stays enabled after an answer.

Example, after the instructions:

```
Explain this position (after 3. Bb5).
Moves: 1. e4 e5 2. Nf3 Nc6 3. Bb5
FEN: r1bqkbnr/pppp1ppp/2n5/1B2p3/4P3/5N2/PPPP1PPP/RNBQK2R b KQkq - 3 3
Stockfish 18, depth 24
1) +0.35  3... a6 4. Ba4 Nf6 ...
```

Changed after trying it on the phone (developer, 2026-12-19); this replaces
what the rest of this document says on the same points:

- **The icon is never gray:** a small gray icon looks like an active one that
  does nothing. Below depth 20 a tap opens a dialog: wait for depth 20 (or:
  engine paused, no engine, live game). Not the depth now: the engine goes
  on, and it would soon be false.
- **The AI apps come first:** a tap opens a menu of those installed, then
  "Other app..." for Android's Share menu (at once when none is installed).
  Android has no category for AI apps, so the known ones are listed by exact
  package name: ChatGPT, Claude, Gemini, Perplexity, DeepSeek, Mistral,
  Grok. The list is in `Platform.android.kt`; the manifest declares
  `<queries>` so that Android shows them to Aio64.
- Found: Claude's answer is much better than the small Qwen's.

## Space (developer: little room once the progress is shown)

- **The icon is hidden while a request runs.** The row with the knight, the
  counter and Stop stays exactly as it is now.
- Otherwise it stands at the right of the button (developer), small (a 16 dp
  drawing in a 40 dp tap area), with no text. It takes its width from the
  model's name, which is already cut with "..." when too long. No new row.

Cost, accepted by the developer: nothing can be shared while an answer
arrives; Stop, or wait. If missed, an entry in the ☰ menu would allow it
without taking room in the row.

## Steps

1. `Explain.kt`: `message` adds the "Moves:" line (and "Start:", the first
   FEN, when not the usual one); none at the start position. New
   `question(...)`: the instructions, a blank line, the message.
2. `AnalysisState.kt`: `questionHere(): String?`, null when it cannot be
   shared (live game, depth below 20 and the game not over).
3. `Platform.kt`: `sharesText` (true on Android) and `shareText(text)`.
   Android: `ACTION_SEND`, `text/plain`, through the system's chooser.
   Desktop: never called, since it copies instead.
4. `AnalysisScreen.kt`: `ShareIcon`, drawn like `CopyIcon`, and the button in
   `ExplainPane`'s row.
5. Tests: the moves' line (main line, variation, start position, unusual
   first position, no names), and when `questionHere` is null.

## Checks

- `./gradlew :shared:jvmTest`
- `./gradlew :desktopApp:compileKotlin`
- On the phone: below depth 20 the icon opens the dialog, then the menu of AI apps;
  the text arrives whole in another app; while Explain runs the icon is gone
  and the counter has the room it has now; "Explain again" still fits next to
  a long model name; on an ongoing game nothing can be shared.
- On the desktop, in the Windows pass: the copy icon.
