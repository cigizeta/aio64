# The Wikibook in Aio64: desiderata, v1

Status (2026-12-20): **desiderata settled, plan approved and written in
code** (wikibook-plan-v1.md), to be tried on the phone.

The book is taken to be Wikibooks' "Chess Opening Theory": one page per
position reached by moves. The Explorer says what people played; this book
says why.

## Decided (developer)

- Read online and cached; the cache is updated every now and then.
- No page is ever evicted from the cache: the whole book is small (below).
- A sanity limit of about 8 MiB for the whole cache. Proposed: when it is
  reached, new pages are read online but no longer stored.
- A tab of its own, after the Explorer: seven symbols fit, tried on the
  phone. Its symbol is a W (drawn, not a font, and not Wikipedia's own W,
  a trademark); the Explorer keeps the open book.

- **Page by page, in simplified HTML** (2026-12-20), from Wikibooks' text
  extracts (`prop=extracts`). First plain text (`explaintext`), but that
  loses bold moves and lists. Links are not rendered: their words stay as
  plain text. The HTML goes through a library's allow-list (jsoup, MIT) and
  is drawn by us, never by a web view.
  One whole page per request is that service's limit, so the whole book
  would take about 2,700 requests at every refresh: not done, neither by
  the app nor when building it. (Raw wiki markup comes many pages per
  request, but would have to be converted by us.)
- **Sections dropped** (2026-12-20): those left empty, whatever their name;
  and those whose heading starts with "Theory table", "All possible",
  "References", "See also" or "External links", ignoring capitals. Lichess
  looks for exact headings in the HTML, and misses them when the wiki words
  them differently. What stays is the prose.

- **A stored page always appears at once**, however old (2026-12-20).
- **Once a week, only the list of pages with their revision numbers**
  (2026-12-20), never their text: `generator=allpages` with the prefix
  "Chess Opening Theory/" and `prop=info`, 500 pages per request, so about
  6 requests (tried: each page comes with its `lastrevid`). A stored page
  whose number changed is downloaded again when next opened, the old text
  showing meanwhile.
- **The list says in advance which positions have a page:** only existing
  pages are asked for, and "no page" needs no cache and no connection.

- **The tab's own space says what is going on** (2026-12-20), updated at
  every position: the page, or one short message. No dialog, and no dimmed
  W when there is no page (a dimmed share symbol was barely visible).

- **Pages are matched by position** (2026-12-20), though the Wikibook files
  them by sequence: the moves in each title of the list are played, and the
  page belongs to the position reached, so transpositions find it.

## Details, approved together (developer, 2026-12-20)

- Matching, in detail: titles are read tolerantly ("3.Bd2" without the
  space, "4. Nf3 Nc6" without the slash, "0-0" with zeros) and skipped when
  unreadable. With several pages for one position, the one with the board's
  own move order wins, else the longest (the list gives the lengths). When
  the page's moves are not the board's, they are shown at its top, as its
  text speaks of another order. Redirects are ignored: matching by position does their work.
- The messages:
  - "Loading..." while a page not stored yet is downloaded, or the list the
    very first time. Never over a stored page: that one shows at once.
  - "No page for this position."
  - "No connection: this page is not stored yet." With a list but no
    connection, the app knows that the page exists.
  - "No connection: the Wikibook has not been read yet." Without a list.
  - "Wikibooks did not answer." with a Retry button, for other failures.
  - "Live game on Lichess: the Wikibook is off.", as the Explorer says.

- The list is fetched when the tab is opened and the last one is over a
  week old; the very first time, the tab has to wait for it.
- From Lichess's code: a wait of half a second while moves are stepped
  through quickly.
- A "Read on Wikibooks" link at the bottom, to the full page.
- Headings shown in bold; bold, italics, lists and quotations kept. Tables
  are left out.
- A page is fetched only when the tab is open.
- Off during live games, like the Explorer: it is help.
- A limit for a single page too, perhaps 256 KiB.

## Size of the book (2026-12-19)

- 2,707 pages, by Wikibooks' own search (redirects perhaps included).
- About 3.5 to 4 MB of wiki markup, estimated from 98 random pages of about
  1.3 KB on average. The largest page seen is a list of ECO codes, 65 KB.
- Most pages are very short, about 1 KB: many positions will show little
  text.

## To check or settle

- The license (checked 2026-12-20: Wikibooks' copyright page, its API and
  the license's own text): **CC BY-SA 4.0.** Asked of us: a link to the page
  (enough as credit to its authors), the license named and linked, and a
  word that the text was changed, since sections are dropped. So at the end
  of every page a link, "Read this page on Wikibooks"; the license and the
  shortening are said in the README and in About, not under every page
  (developer, 2026-12-20; Lichess does not either). The text stays under its
  own license, apart from Aio64's.
- How Wikibooks wants apps to behave (checked 2026-12-20, MediaWiki's "API
  etiquette"): no fixed limit on reading, one request at a time, and a
  User-Agent with the app's name and a contact. Proposed contact: the
  repository's address, never an e-mail address.

## Width of a tab

| Screen | Six tabs | Seven | Eight |
|---|---|---|---|
| 320 dp (old, small phones) | 53 | 46 | 40 |
| 360 dp | 60 | 51 | 45 |
| 412 dp | 69 | 59 | 52 |

Android recommends at least 48 dp for what is tapped. Seven is the limit.
