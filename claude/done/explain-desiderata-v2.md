# Explain: desiderata, v2

Status (2026-12-19): desiderata agreed with the developer. Feature 1 is
done (explain-any-url-v1.md, explain-models-v1.md), and so is feature 2
(share-question-v1.md); feature 3 has no design yet.

Found while using feature 1 (developer, 2026-12-19): the experience is
right, but a small local model (Qwen3) does not understand chess; only a
frontier model is up to this. Those need a key or a subscription, so
feature 2 is the way to reach one without a key.

Where they disagree, this replaces
mentes_zero_api_key_authentication_llm_integration_spec.md and
mentes_explain_no_api_keys_plan.md: "this machine only" is dropped, and
ChatGPT comes last, not first. "Never an API key" stays.

## The principle

The board and the explanation in view together, where the work is done. This
is what was missing in Mcp64, a board inside an AI chat: uncomfortable,
above all on a phone, and the reason Aio64 was started. So the answer
belongs inside Aio64, and handing the question to another app is an extra.
A link between Aio64 and Mcp64 was considered and dropped for this reason.

## Three features, in this order

### 1. Any URL, never a key (phone and desktop)

Any OpenAI-compatible URL that answers without a key, not only this
machine or the home network.

- What protects from surprise bills is the missing key, not the address: no
  `Authorization` header is ever sent, so a paid service refuses.
- Proposed by Claude, agreed unless the developer objects: refuse addresses
  that carry a key (`?key=...`, `user:password@`), which would be a way
  around the rule.
- Proposed: `http://` is allowed (home servers use it); for an address on
  the internet, a short note that the question travels unencrypted, without
  blocking.
- On the phone: a Settings > Explain section (URL, model, Test) and the
  Explain tab, where the answer appears below the board.
- To check before the plan: Android's exception for `http://` (it cannot be
  limited to home addresses by range, as far as known); whether Android
  17, which the app targets, asks a permission to reach devices on the home
  network; whether the model's server must be told to accept other
  machines (Ollama listens on its own machine only by default), and what to
  tell the user about it.
- Existing code: `ChatCompletions.refusal` enforces "this PC only" today,
  in Settings and on every request; its tests and the texts in the
  desktop's Settings and the README say the same.

### 2. Hand the question to another app

- **Phone: "Share question"**, through Android's Share menu: ChatGPT,
  Claude, Gemini or any app that takes text. The answer stays in that app.
- **Phone and desktop: "Copy question"**, to paste anywhere. On the desktop
  the two windows fit side by side; Windows' own share window is not worth
  it.
- The question: position, moves, engine lines; no player names.
- Off on ongoing games, as Explain is.
- Not now: pasting the answer back into Aio64.

### 3. Sign in with ChatGPT (last, perhaps never)

A subscription has a fixed cost. Features 1 and 2 may be enough. If not:
first a small sign-in test on the phone, since OpenAI's documents did not
cover phones when the spec was written. No subscription is needed before
that.

## Open

Nothing.
