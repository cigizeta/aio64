# Opening a game froze the UI -- plan (2026-12-23)

## Found

On the desktop, opening a game from the Ongoing list took a few seconds, the click seemingly
doing nothing. `Correspondence.watch` closed the previous game stream on the UI thread, and
`ConnectionLineStream.close` closed the input stream first. Java's HTTP input stream is used by
one thread at a time, and another thread was blocked in `readLine` on it, so the close waited
until Lichess's next keep-alive line. Not confirmed by measurement; deduced from the code.

## Changes (applied)

- `HttpLichessApi.ConnectionLineStream.close`: `disconnect()` first (closes the socket, ending
  the blocked read), then the reader (not `conn.inputStream`, which after a disconnect might
  reconnect).
- `Correspondence.closeInBackground(stream)`: every close of a game or event stream from
  `watch`, `stop`, the watchdog and a play action going offline runs on the io dispatcher.
  The `finally` closes stay as they are: the reading loop has ended there.

## Check

Open a game from Ongoing right after leaving another live game's board: immediate.
