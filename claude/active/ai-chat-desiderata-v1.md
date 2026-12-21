# The AI's answers in Aio64: desiderata, v1

Discussion with the developer, 2026-12-21. Not a design yet: what is
wished, what is settled, what is open. Today's Ask AI (ask-ai-v1.md) hands
the question to an AI app and never sees the answer.

## The wish

The AI remembers every question and every answer, and the answers are
read in Aio64.

## Settled

- **Access:** Sign in with ChatGPT, with the user's plan, never an API
  key. OpenAI's people have said publicly that ChatGPT plans may be used
  from third-party open-source tools (OpenCode, Pi), with the same sign-in
  as Codex CLI. Not contractual; the developer expects it to last (it is
  revenue for OpenAI, and the direction the world is going).
- **When:** after the Windows pass, not before (TODO.md). Whether the
  desktop's Ask AI is designed with it or before it is open (below).
- **The conversation lives in Aio64:** it cannot live in the ChatGPT app.
  Aio64 keeps the questions and the answers and sends what is needed with
  each question.
- **A chat history:** past chats are kept and can be opened again.
- **Aio64's own orchestrator:** Aio64 runs the conversation itself, as an
  MCP client: it gives the model tools and runs the calls (what tools is
  open), and does the compacting itself (how is open).
- **Fallback:** sharing to an AI app on the phone, Copy on the desktop,
  stay; also for every AI other than ChatGPT.
- **The desktop:** the answer in a pane beside the board, streamed. The
  old Explain pane (streamed Markdown, a thinking block) is in Git
  history before commit `d72ae4e`, to bring back rather than rewrite. For
  other AIs, the browser: any reputable AI, with the question in the
  address where the AI accepts it (`?q=`, each to verify), else copied
  and the AI's site opened.
- **The phone:** no room for board, question and answer together, and
  none needed. The answer is read **full screen, without the board**: the
  user trains visualization. Back and forth:
  - sending opens the answer's screen, which streams there;
  - answer to board: the arrow at the top and Android's Back; the
    screen's top bar is a back arrow and a title, the same bar as a
    note's editing screen (position-notes-desiderata-v1.md);
  - board to answer: the Ask tab shows the latest answer's first lines,
    a tap opens it again;
  - going to the board while it streams: it keeps arriving, a dot on the
    Ask tab's symbol until read;
  - questions are asked from the board's Ask tab only: about what the
    board shows.

## Open

1. One conversation per position, per game (tree), or a single one?
2. After a move on the board, which answer does the Ask tab offer: the
   latest, or this position's (none if never asked here)?
3. The desktop: Ask AI with the browser in the Windows pass and the pane
   later, or designed once around the pane?
4. The tools given to the model: Stockfish on any position, the book,
   the Wikibook, the user's games? Through Mcp64 (the former MCP server)
   or in-process?
5. Compacting: when (size, age), how (summaries by the model, or cut),
   what is never dropped (the position, the question).
6. Where the history is kept, how long, and whether it can be deleted.
7. Tappable moves in an answer, shown on the board: later.
