# Time left in minutes, never seconds -- plan v1

Status: approved, implemented; tests and phone check pending.

## Rules (the developer's)

Always rounded down, pessimistic, as before. Only the bottom changes:

| Time left           | Shown                     |
|---------------------|---------------------------|
| a day or more       | "2 days 23 hours left"    |
| 2 hours to a day    | "23 hours left"           |
| 2 to 119 minutes    | "119 minutes left"        |
| 60 to 119 seconds   | "1 minute left"           |
| 1 to 59 seconds     | "less than a minute left" |
| 0 or less           | "time is up"              |

- No seconds anywhere: "1:59" and "0:05" are gone.
- "time is up" replaces the whole "... left" part: "Your turn · time is up",
  "Waiting for your opponent · time is up". The game is still not taken as
  over: only Lichess says so.
- An unlimited game shows no time, as now.

## Refresh

Every 15 seconds, always. The 1-second refresh under 150 seconds goes,
in the Ongoing list and in the play screen's status line. The text may lag
the real clock by up to 15 seconds (the developer does not mind).

## Code

- OngoingTab.kt: `timeLeft(seconds)` keeps returning the bare duration
  ("2 days 23 hours", "1 minute", "less than a minute", "time is up"); a
  new `leftText(seconds)` adds " left", except for "time is up". The
  Ongoing rows and PortraitScreen's PlayStatus use `leftText`.
- OngoingTab.kt and PortraitScreen.kt: the tick becomes a plain 15 s delay.
- PlayerStrip.kt (desktop clocks) shows the bare `timeLeft`, so it gets
  the new wording too: "less than a minute", "time is up". "less than a
  minute" fits CLOCK_WIDTH.
- LiveGameTest.kt: the time-left test rewritten for the table above
  (119 s -> "1 minute", 60 s -> "1 minute", 59 s -> "less than a minute",
  1 s -> "less than a minute", 0 and -3 -> "time is up"), plus `leftText`.
