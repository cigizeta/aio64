# The Wikibook in Aio64: implementation plan, v1

Status (2026-12-20): **approved, written, and working on the phone, with
simplified HTML (below); stored pages show without "Loading...", also after
a restart.** A small lag on stored pages is left as it is: pages are not kept
in memory (developer). Still to try: a transposition, airplane mode, quick
stepping. Desiderata: wikibook-desiderata-v1.md.

**Simplified HTML instead of plain text** (developer, 2026-12-20), where the
steps below still say plain text:

- The same request without `explaintext`. It comes with headings,
  paragraphs, bold, italics, lists and quotations, its links already removed.
- `WikiHtml.kt` (jvmAndAndroidMain): jsoup (MIT) cleans it with an allow-list
  of tags without any attribute, then it becomes blocks of styled text that
  the tab draws itself. Links left in would be plain words; tables, scripts
  and images are dropped.
- `WikiText.kt` keeps only the rules on which sections are shown.
- Pages are stored in `html/`, not `pages/`, so that the plain texts stored
  before are not taken for HTML. The list is in `index.json`, unchanged.

As done, differently from below: the files are `WikibooksApi.kt` and
`StoredWikibook.kt` (which holds `WikiStore`); a page is asked by its
number, not its title; a weekly list that fails is not asked again for an
hour; the wiki's note to its writers is dropped from the text too.

Three steps. Each compiles and is tested alone; the phone shows something
only from step 3.

## Step 1: reading titles and texts (no network)

`shared`, commonMain, new package `wikibook`. Pure functions, all tested.

- `WikiTitles.kt`: from a page's title to its moves and its position.
  - The part after "Chess Opening Theory/" is split at slashes and spaces;
    move numbers ("1.", "1...", "3." stuck to "Bd2", "1…" with the single
    character) are removed; what remains is read with the existing
    `moveFromSan`, which already takes "0-0", "+" and "!?".
  - A title with anything unreadable or illegal is skipped, never guessed.
  - Result: the moves in numbered SAN, for the top of the page, and the
    position's `zobrist`. Positions of common beginnings are kept while a
    list is worked through, not played again for each title.
- `WikiText.kt`: from the plain text to what is shown.
  - Split into sections at the lines `== Heading ==` (any number of `=`).
  - Dropped: sections whose heading starts with "Theory table", "All
    possible", "References", "See also" or "External links", ignoring
    capitals, with the subsections inside them; then sections with no text
    of their own and no subsection left.
  - Result: a list of headings (with their level) and paragraphs.

Tests: the irregular titles seen ("3.Bd2", "4. Nf3 Nc6" without the slash,
"0-0", "5...Bb4+"); an illegal one; two move orders with one position; the
text of 1. e4 shortened, with its empty "Statistics" and "All possible
Black responses"; a dropped section with subsections; a text without
headings.

## Step 2: network and storage

`shared`, jvmAndAndroidMain, package `wikibook`, on `HttpURLConnection`
like `AccountCheck` (Android has no `java.net.http`).

- `WikibooksApi.kt`: two requests, one at a time, gzip accepted.
  - The list: `generator=allpages`, `gapprefix=Chess Opening Theory/`,
    `gapfilterredir=nonredirects`, `gaplimit=500`, `prop=info`, following
    `continue` to the end. Title, `lastrevid` and length of each page.
  - A page: `prop=extracts|info`, `explaintext=1`, `redirects=1`, one title.
    Its text and `lastrevid`. An answer over 256 KiB is refused.
  - User-Agent: "Aio64 (chess analysis app; <the repository's address>)".
    No other request of the app changes.
  - "Slow down" answers (429, 503) count as failures: no automatic retry.
- `WikiStore.kt`: a folder `wikibook/` in the app's private files (Android)
  or the data folder (desktop), written atomically as `SessionStore` does.
  - `list.json`: when it was fetched, and for each readable page its title,
    revision, length, moves and position. The positions are worked out once
    per list and stored: doing it at each start would be slow on a phone.
  - `pages/<page id>.json`: title, revision and text as received, so that a
    change of our rules for sections needs no download.
  - Over 8 MiB in total, new pages are shown and not stored.
  - An unreadable file counts as absent.
- A list that arrives incomplete is thrown away; the old one stays.

Tests, with a small local HTTP server as the other API tests, never the
real Wikibooks: a list in two parts; a list that breaks in the middle; a
missing page; a page too large; the User-Agent; storing and reading back;
a damaged file; the 8 MiB limit.

## Step 3: the tab

- `Wikibook.kt` (commonMain): the interface the screen uses, given to
  `AnalysisState` by the app at startup, like the Explorer's book.
- `WikibookTab.kt` (commonMain), in place of "not implemented yet" in
  `PortraitScreen.kt`. At every position, while the tab is open:
  1. Live game: "Live game on Lichess: the Wikibook is off." Nothing is
     read or asked.
  2. No list yet: "Loading...", then the list.
  3. Position not in the list: "No page for this position." At once.
  4. Page stored: shown at once. If the list has a newer revision, the new
     text is fetched and replaces it without a message; on failure the old
     one stays.
  5. Page not stored: "Loading...", half a second of rest on the position,
     then the request.
  - A list over a week old is fetched again behind what is shown.
  - Failures: "No connection: ..." or "Wikibooks did not answer." with
    Retry, as worded in the desiderata.
  - Leaving the tab or the position cancels what waits; an answer already
    on its way is still stored.
- Several pages for a position: the one with the board's own moves, else the
  longest.
- The page: "Same position, by 1. d4 d5 2. c4" only when its moves are not
  the board's (first its moves always, which doubled the page's own heading,
  developer); then headings in bold and paragraphs, scrolling from
  the top at each new page. At its end, a link on a line of its own, "Read
  this page on Wikibooks", to that very page, tall enough for a finger. The
  license is named in `AboutDialog` and the README only (developer).
- A line about Wikibooks and its license in `AboutDialog` and in the README,
  and the feature in the README's list.
- The desktop gets the tab with the shared landscape layout, not now; the
  code is shared already.

Tests: which page wins for a position; what the tab says in each state,
with a false `Wikibook` in place of the network.

## To check on the phone

`./gradlew :shared:jvmTest`, then `./gradlew :androidApp:installDebug`:

- The first opening: how long the list takes (fetching about 6 answers, and
  playing some 2,700 titles).
- 1. e4: text without empty headings, readable without bold moves.
- A transposition, such as the Queen's Gambit by 1. c4 d5 2. d4.
- Airplane mode: a page seen before, one never seen, a position without one.
- Stepping quickly through a game: no flicker.

## Open

Nothing. The starting position shows the book's main page, "Chess Opening
Theory" (developer, 2026-12-20): it has a chapter on it, comparing the first
moves. Lichess shows none there.
