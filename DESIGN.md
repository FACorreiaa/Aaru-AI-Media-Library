# Aaru — Design

Aaru is agentic-first. That does not mean a chat bubble stack over a movie app.

**The home is a workspace the agent can change**, not a poster grid with a chat drawer.
Chat is how you speak. The views below are what you look at.

> **Changing (owner, 2027-01-01).** The Tonight refocus (`FLD-001…022`, design in
> `docs/superpowers/specs/2027-01-01-tonight-refocus-design.md`) replaces the navigation (§18), Home and Tonight
> (§1, §5, §13), Library's tabs (§6), the calendar (§7), Discover (§13a), parts of Sports (§13c) and Groups
> (§17), and the palette's values and radii ("Brand").
> What is below is what is built today. Each item rewrites its part here when it lands.

## Design rule

The agent only emits **native Aaru components** — title card, season map, import ledger,
tonight strip. It does not invent random web UI.

That is the A2UI idea: trusted catalog, host-rendered, undoable.

Keep a **canvas** beside intent so work does not die in the scroll.

---

## 0. Welcome (signed out)

The app's landing screen, and the web landing page's twin. Mascot on its disc, wordmark, one
display headline, three plain pillars (one library, private by default, bring your history), then
Sign in with Apple and Continue with email pinned to the bottom on iPhone. Side by side on iPad
and Mac. No carousel, no feature tour, no "AI". `WelcomeView` in `aaru-ios`. That rule is for the
signed-out screen; a new account's first run is §0a.

The web landing (`src/routes/index.tsx`, owner 2026-10-20) is centred: a privacy pill, the
display headline, Get started, then App Store, Mac App Store and Google Play buttons at equal
weight ("Coming soon" until a listing exists; URLs in `src/lib/site.ts`; one universal purchase,
so iPhone and Mac open the same listing). Below sits a still fan of real
posters (`PosterFan`) that fades into the page; it enters once and never sways. Then one card
per thing tracked (TV shows, movies, anime, books, music, sports), each with a small fan of
three covers (`KindCard`); then "Your teams, live." (`SportsLive`, owner 2026-12-19): what following
a team gets you (alerts, the lock-screen match, tables, fight results; off until turned on) beside
a lock screen drawn in Night and On-scrim, so it reads alike by day and night, no screenshot;
then imports, native apps, FAQ. The header and footer link to X. Art is
hotlinked from TMDB, Open Library and the Cover Art Archive (`src/lib/landing/art.ts`); sports
use type tiles.

`WelcomeView` follows the landing's hero (2026-12-17): the privacy pill ("Private by default.
No ads, no feed."), the same two-line headline with "One calm library." in Accent, and the same
line under it, centred on iPhone; leading beside the owl on iPad and Mac. It keeps the owl, the
wordmark, the three pillars and the pinned sign-in buttons. The landing's store buttons, kind
cards, imports, FAQ and X link stay on the web: in the app they would be the tour this screen
does not have. So does the poster fan: on a signed-out screen it would load TMDB and Open
Library art before anyone has signed in, and the owl is already this screen's picture.

On an iPhone the copy steps down a type size, and the owl shrinks, before it runs under the
pinned buttons. Where it still runs on (an iPhone SE, larger text), the page scrolls and the
copy fades into the paper over the buttons' top edge with a down chevron, until its end is in
view (2026-12-21). At the accessibility text sizes the buttons follow the copy, not pinned.

Android's Welcome (`aaru-android/feature/welcome`) is the same screen with the still owl. A phone on
its side keeps the owl and the buttons in view on one half while the copy scrolls on the other.
Email sign-in fills the screen there instead of a sheet.

## 0a. First run (ONB-001, owner 2026-11-09)

A new account's first screens, once, before Home: say what you keep, pick what you have
already watched, read or heard, and land on a Home that is not empty. Every screen has Skip at
the top right, which ends the whole flow and keeps what was already saved; nothing asks twice.
A skipped AI sharing question (step 5) waits until an AI feature is used (2026-12-23).
Accounts made before it shipped never see it (`Me.onboardingPending`).

1. **What do you keep?** The six kinds as cards, pick any. The owl (curious) sits above the
   headline, the one place in the flow it appears. A tap anywhere on a card picks it, its
   posters included. "Bring your history instead", a full-width outline button with "From Trakt,
   Letterboxd, Goodreads, MyAnimeList and more" under it, takes the history path (below) in place
   of steps 2 and 4. An import from an earlier visit is said above the cards, with the way back:
   "Your Letterboxd import is ready to review" (**Review import**), "Aaru is matching your …
   import" (**See how far it is**) or "Your … import is in your library" (**Continue setup**, on
   to the favorites). The one waiting for the user comes first (2026-12-23).
2. **Pick shows you watch** (one screen per kind chosen, in Library's kind order; "Pick books
   you've read", "Pick albums you've heard"…). A search field, then rows of well-known titles:
   Popular, then by genre (by subject for books, one Popular row for albums). A tap marks the
   poster with a status chip, the first tap being Watched / Read / Listened; more taps cycle
   Watching / Reading and Plan to…, then off. A long press (right-click on the web and Mac)
   opens the status menu and Remove. The pill at the bottom reads "Continue (3)", or "Skip
   shows" with nothing picked: no minimum. Continue saves the screen's picks as one action.
3. **Your favorites.** The titles marked Watched / Read / Listened, by kind: tap to star, up to
   ten a kind, in tap order (FAV-001). Shown only when there is one.
4. **More from what you picked.** Sequels, prequels, side stories, spin-offs, adaptations and
   sources of the picks, from the relation graph (GRAPH-001), grouped "More from Dune". A tap
   adds Plan to… Never "for you" or "because you watched": it is the catalog's relation data,
   and the step is left out when there is none.
5. **Let Aaru use AI with your data?** (PRV-002, owner 2026-11-12.) The AI sharing disclosure
   (below, "AI data sharing"): what Aaru would send Anthropic, with **Allow** and **Don't allow**
   side by side, the same size. Either answer is saved and goes on. Always shown; Skip leaves the
   answer unset, which sends nothing.
6. **Never miss a new episode.** A sample alert for one of their Watching shows, "Turn on
   notifications" and "Not now". Only when a show or anime was picked as Watching (airing alerts
   follow those alone) and the device can take push.

**Bring your history instead** (the history path, 2026-12-17) is a branch, not an exit: kinds →
import → favorites → AI sharing → alerts → finish. The import is Settings' Import: Trakt, the
files in the import order, AniList, CAT, Stremio, and the plan to approve. On the Apple apps it
sits inside the flow, with Back and Skip, and "Continue" (or "Skip import" before any import) at
the bottom. On the web the flow opens Settings → Import, which a pending account may open
(nothing else in the app), under a bar that says where things stand and "Continue setup" back to
`/app/welcome?from=import`. Coming back, the flow reads the library:

- **Favorites** offer its finished titles, highest rated first, then the most recently finished,
  thirty a kind, with "From what you imported" in the line under the headline. An import writes
  nothing until its plan is approved, so one still matching or waiting for approval has added
  nothing to star; the screen is then left out, as it is for picks with nothing watched, and the
  import's footer says so before you go on ("Aaru keeps matching while you go on. The plan waits
  on Home, and nothing is added until you approve it."). Favorites never show titles that are
  not in the library yet.
- **AI sharing** as on the picks path.
- **Alerts** when the library holds a show or anime in progress (the sample is one you follow
  before an anime left in the backlog) and the device can take push.

No related step on this path: an import is the user's own history, not picks to grow from. The
flow ends once, with one `PUT /v1/me/onboarding`, whichever screen ends it; an import still
matching goes on behind Home.

The picks were watched before today, so they are journaled as kind `onboarding`: undated ticks,
no points, no streak day, not in the Recap, one badge summary. A status the user picked is
theirs: a later import never moves it back. The flow is app chrome; the agent never emits it.

## 1. The Field (home)

Open the app into a calm vertical canvas, not "Movies / Shows / Books" tabs.

Top: one composer.

- "Bring my Trakt."
- "What should we finish this week?"
- "Mark S03 of Andor watched."
- "Make a list of rainy-night books I own but never started."

Below that, **pinned artifacts** the agent keeps updating:

- **Now** — in progress (one show, one book, one movie)
- **Airs this week** — CAT-like calendar, generated from the library
- **Unfinished business** — dropped / stalled with a suggested resume point
- Last import job, collapsed

Poster grids exist, but they are an artifact you ask for ("show my 2024 films"), not the
default chrome.

Inspiration: Apple TV "Up Next" + Things 3 today list + Copilot canvas.
Mood: a lit room at night, navy with ice-blue light, lots of air.

**Built 2026-10-21 (web, iPhone, iPad, Mac), in the Mindspace language below:** the page is
headed "The Field" with one line of when it is and what is live ("Tuesday evening · 3 in
progress · 2 airing today"). **Tonight** (§5) leads, then the user's rows, then Discover. On a
wide screen (web ≥1024px, iPad and Mac at regular width) a side column holds what Aaru is doing
for the user: requests waiting for an answer, the **last import** (collapsed `JobLedger`, the
owl while it matches, opens the import), the last 7 days, status counts, the recap banner and
the user's lists. A phone has its own, shorter Home since 2026-12-25 (§13, HOME-001). The nav
label stays "Home".

**The composer, 2026-10-23 (AG-006, capture only):** one field under the heading, above Now
playing and Tonight: "Paste titles, a link or a screenshot", a picture button (the photo picker
on Apple, a file picker, paste or drop on the web) and Send, with "Nothing is added until you
approve what Aaru found." under it. Sending opens the capture's review; until it is approved or
dropped, it waits as a "Your capture" card at the top of "Waiting for you" (the owl while Aaru
reads it, then "Add 7 · 2 need a pick"). Past the free month's captures it says so (the Plus
paywall on Apple, a line on the web: Plus is bought in the Apple apps). It is not yet a chat with
the agent (AG-004).

**Aaru Plus, 2026-10-23 (BIL-003/004):** the paywall is a sheet: what Plus includes, one row per
plan with its App Store price and period, Restore Purchases, the renewal terms, and Terms and
Privacy links. It opens from the capture limit and from Settings → Account's "Aaru Plus"
section, which shows the state ("Active · renews 3 November", or this month's captures) and, on
iPhone and iPad, Manage Subscription. The web shows the same section with no button.

**Now playing and the week, 2026-10-21 (owner, SCR-008):** while a player plays, the
`NowPlayingCard` (§15) runs across the full width between the heading and Tonight, and Tonight
and Continue watching leave that show out. The last 7 days left the side column: it is a
horizontal strip in the main column under Tonight (four figures in a row, the week's bars with
their days, "Insights →"). The figures stay smaller than Tonight's title, and the streak card
beside it shows no bars of its own: the week is drawn once (web, 2026-12-24). The side column
keeps requests, the last import, status counts, the recap banner and lists.

**Android (AND-030, 2026-12-24)** has the same page in one column: the heading and its line, Tonight, the
user's rows, the last 7 days, the status counts (a tap opens Library on that status), then Discover. Tonight's
art stands beside its words from 760 dp. A tick, a season and a Reading step each show the toast with Undo;
"Not tonight" and "Not for me" say nothing, as on Apple. Offline it opens on the last load and says so. The
user's lists are chips after the counts (AND-032), and the last import is a card above the last 7 days, with its bar while
Aaru matches (AND-033). The composer stands under the heading with its picture button and Send in a row of their
own, and captures wait under it (AND-034). Agents' requests follow the captures (AND-035). The side column waits for its own milestone
(`aaru-android/PLAN.md`, M3).

## 2. Intent preview (before it writes)

Never let the agent mutate the library invisibly.

You say "import Trakt and clean duplicates." The view is a **plan card**:

- 412 history rows → 380 titles
- 14 unmatched
- 3 possible merges (same IMDb, different year)
- Autonomy dial: *ask me* / *fill empty only* / *overwrite if newer*

Approve, then it runs. This is the "before" half of agentic UX: intent, preview, permission.

## 3. Work ledger (while it runs)

Imports and bulk episode ticks are long jobs. Give them a **timeline**, not a spinner.

Each step is a row you can tap:

1. Talk to Trakt
2. Map IDs
3. Hydrate TMDB
4. Upsert library
5. Apply ratings

Partial failure stays visible. "14 unmatched" opens a queue the agent and you finish
together. GitHub's canvas lesson: durable state, human gates. Built for one row at a time (IMP-011): each unmatched row has "Find it", the
catalog search started on the row's own title and kind; the pick brings the file's status,
rating and episodes with it, into the plan before approval or as its own undoable action after.

Built for file and account imports (IMP-017, web + Apple): Read your file (or library) · Wait for
a free slot · Match each title to the catalog ("840 of 2,001" with a bar) · Check against your
shelf · Ready for you to review. Done steps carry a check, the current one a ring, the rest stay
muted. A retry shows as a pause with its reason, never as an error. Nothing loops; the bar moves
only when the count does. The page says you can leave, and a job still in line can be cancelled.

## 4. Title room (deep artifact)

One title is a room, not a settings form.

**Before it is yours (LIB-006, 2026-10-24).** A search hit or a list member that is not in the
library opens the title's page anyway (a Discover card opens its quick look first, with "All
details" on the web): poster, kind, year, synopsis, the season and
episode count or the tracklist, with Add (a tap plans it, hold for another status) and Add to
list. Nothing is written until one is tapped; once added, the Title room takes the page's place.
The web addresses it by one provider id (`/app/catalog/show/tmdb/1399`); a title already in the
library redirects to its room.

**Again (LIB-008, owner 2026-12-19).** A finished title (not an album), or one in progress only
because more is to come (owner, 2026-12-22), offers Start rewatch /
Start reread (not for a film) and Log a rewatch / reread, with the count beside them ("Watched
3×"). An open run shows when it began and its progress, a reread's page or chapter, Finish and
Stop; on a show the season map and the next-episode button tick the rewatch ("Mark S1 · E2
rewatched"), and "Show first watch" brings the original ticks back. Finished runs are listed under
it, each removable. Every write has the undo toast. Now lists an open run as "Rewatching" or
"Rereading".

- Left or top: poster, status chips, `isOwned`, rating.
- **Rating (LIB-009, owner 2026-12-22):** 0 to 10 in half points, on one slider with the number
  large above it and Clear beside its name. It saves once, on release (keys and VoiceOver after a
  short pause), and never per step: each save is an undoable action. Not rated says so, with no
  gold on the line and the thumb quiet in the middle, so it never reads as a 0, which is a score.
  A rating shows as "8.5/10" everywhere, in ink; the line's fill is the gold. No stars.
- Center: **season map** — a heat grid of episodes (Serializd energy, calmer). The agent can
  paint a season in one move, then you tap to correct two episodes.
- Right or bottom: notes, "why it's here" (Trakt history 2023-11-02), next air date.

The agent is allowed to drop extra cards into the room: cast you actually care about,
"you left off S02E04", "book pairings."

**Built 2026-10-20 (iPhone, iPad, Mac, web):** the season map is a grid with one cell per
episode in four states (watched, up next, aired, not aired yet); a tap ticks through the same
optimistic write as the list. Below it each season's list shows a still, the name, the air date
(with a time only when the catalog knows it) and a synopsis line. Tapping an episode opens the
**episode sheet**: still, `S1 · E8`, name, air date, runtime, synopsis, the tick, and
previous/next. Only the season holding the next episode starts open. A title that fails to load
says so with a retry, never an endless spinner.

**An album's room (MUS-001, 2026-10-21)** is an album page, not a season map: a big square
cover with almost no chrome, the title in the display face, the artist under it in muted, the year,
genre chips, the same status / rating / notes as any title, then the tracklist (number, name,
length in tabular figures; "Disc 1"… only when there is more than one). No playback and no
ticks: the tracklist is catalog data. Without one yet, a quiet "Tracklist not available yet".

**A manga's room (MNG-001, 2026-10-23)** is a book's room with chapter and volume in place of the
page: two number fields, each with its total when AniList knows it, saved together. The byline
is the story and art credits.

**Built 2026-10-21 (web, iPhone, iPad, Mac):** the room opens on a hero: the title's backdrop
under a veil that fades into Paper (or, without art, the room's own reed code, seeded by the
title id so each room has its rhythm), the poster standing over the hero's lower edge, the name
in the display face. One row of next steps sits under it: **Mark S4 · E3 watched** for a show with an
aired, unwatched episode, then the status in the kind's words. On a wide screen the title's
layer (About for films and books, the tracklist, the season map and seasons) is the main column
and the user's layer (rating, owned, page, notes; About for shows) a side column; on a phone
they stack, the user's layer first on Apple. The next cell on the season map stands on Paper in
a gold ring. Every write is the one the room already made.

**Android (AND-024, 2026-12-24)** has the same room in one scroll, with a side column from 840 dp. A tap
on a cell ticks it and a long press opens the episode sheet; a cell not aired yet has nothing to
tick, so its tap opens the sheet. The rating is saved half a second after the last change. In the
Library a tap opens the room, and a long press the short sheet (Mark watched, Remove).
A search result opens the room, or for a title not in the library its catalog page (AND-025): **+ Plan to
watch** adds in one tap, **Another status** holds the others, and once added the room takes its place.
History (AND-026) is a row on More until Android has Settings; the toast after a removal leads to it.

**Related titles (GRAPH-002, 2026-11-06, web, iPhone, iPad, Mac).** Under About (and the
tracklist), above the episodes, the room, and the page of a title not in the library, show what comes before and after
it, what it is based on and adapted into, and its side stories: small posters in a row per group,
each with its year and format ("2013 · OVA"), the person's status, and **Start here** on the first
main-chain title they have not finished. **Graph** opens the whole graph: the main chain along the
top in release order (story order a toggle away when a numbered series says so), every other title
in the column of the one it hangs from. Main-chain lines are solid in the accent; other relations
dashed with a small label. The centre is ringed. A title opens its page; Centre walks the graph out
from it. Relations are catalog data: the graph never adds anything, and says so quietly when it is
still finding titles. Nothing related leaves the section out; a read that fails says "Related titles
could not be loaded" with Try again, never silence (2026-11-10). **Ask Aaru for more** (owner,
2026-11-10; shown while the assistant answers) opens the Assistant card with the question already
asked: what else is set in this title's world. Providers link sequels and adaptations, not every
show of one universe; the owl's answer is its own suggestion, reviewed before anything is added,
and never joins the graph. Credit: "Relations from AniList,
TMDB and Wikidata."

**Where to watch (CAT-014, 2026-11-17, web, iPhone, iPad, Mac).** Above Related, for a film, show
or anime: the services that stream, rent or sell it in the device's country, as quiet outlined
chips with the service's logo, grouped Stream, Rent, Buy. "All options" opens TMDB's page; Aaru
plays nothing and has no link per service. The JustWatch credit sits under the chips. Nothing to
show is no section at all.

**Related titles on Android (AND-055, 2027-01-01)** sit in the same places. The graph is a page of its own, not a sheet,
so a title opened from it comes back to it: it scrolls both ways and two fingers zoom it. Add the chain opens the
import to review. A list's Graph is in its bar. "Ask Aaru for more" is beside Graph (AND-098).

**"From here" on Android (AND-056, 2027-01-01)** is the same tree under Related, and the same sheet once after a tap
finishes the title. Its tiles grow with the text and each row is as high as its highest tile.

**Worlds (GRAPH-007, 2026-11-17; web, iPhone, iPad, Mac).** A title that is part of a
larger story says so in one panel above Related, the one lit edge in that part of the page: the
World's name, "5 of 11", its kinds, a thin bar. It opens the map. The map is a row per kind, the
way the story spread: books first if the book came first. Posters sit on a rail; the rail is
accent between two finished titles, so the path walked is one lit line, and hairline ahead. A
dashed rung drops to the lane a story crossed into and stops above its label. One title is
ringed and says "Start here"; each lane's next says "Next"; what is not in the library is
quieter, never hidden; a side story is smaller. The map fades in once and then holds still. It
shows what exists and where the user stands, and suggests nothing. "Share my path" makes an
image of dots, not posters: the user's own count, safe to post. "Add the rest" opens the import
review, where everything is unticked or approved before a thing is added. A universe past the
map's size says it is shown from its first title.

**Worlds on Android (AND-057, 2027-01-01)** opens from Library's View menu. The map is a page, not a sheet, so a title opened
from it comes back to it. The page scrolls down as one, and only the map scrolls sideways, so the map keeps its room at
large text. Each lane is as high as its highest tile.

**From here (GRAPH-005, 2026-11-11, web, iPhone, iPad, Mac).** Under Related, a small tree in the
manner of a game's skill tree: this title on the left, ringed in the accent, a trunk down from it,
and a labelled row branching off for the person who made it (the director, the creator, the
studio, the author, the artist, by name), for the series, and for what it is based on or adapted
into. Tiles are posters joined by straight and
right-angle lines. A title the person finished is lit: full colour with the accent ring. One in
their library is full colour with its status. One they do not have is dimmed with a hairline ring,
and still opens. In a person's row the first titles are what they made next, in order; the last two
are their best known, each with a small star. Three branches of five at most: it is a signpost, not
the graph, and Graph stays where it is. The tree never adds anything; a title opens its page. When
a tap on the title page makes the title finished, the same tree opens once in a dialog (a sheet on
Apple) titled "From here", the trunk and then the tiles arriving after the tap; Reduce Motion
cross-fades. On the page it does not animate. No branch means no section and no dialog. A film or
show also has a row for its lead actor ("Lead · name") and its second ("Also starring · name")
under the director's (GRAPH-006), and one line of chips over the tree to narrow the person rows:
All, Director, Lead, 2nd. Where there is room (the web, Mac, iPad) it starts on All, five rows at
most. On an iPhone there is no All and one person's row shows at a time, so the section is no
taller than it was: the phone is never given more rows than before. The series and adaptation
rows stay whatever the chip says, a chip changes only the person row, and it never loads anything.
No chips when there is one person. The copy
never says "for you", "recommended" or "because you watched": it is who made this and what the
catalog lists by them, the same for everyone. Flat as everything else: no shadow, and gold fills
nothing.

**Roadmaps (GRAPH-003, 2026-11-06, web, iPhone, iPad, Mac).** Ask the owl what to read before
Secret Wars and the answer is a roadmap: numbered steps in the reply, and the same steps sent for
review, every row showing its step, note, Optional and side-by-side pair. Approve makes a list that
opens on its steps (Order, the plain editable list, is a switch away): each step's heading and note,
its titles with their notes, an Optional tag on the strong extras (they join the list, not Plan to
read), a thin accent bar down titles read side by side, and Start here on the first one not done.
What Aaru could not find stays as text in its step, so the order is never lost. Comics are their
collected editions, with the issues as the note. From any graph, **Add the chain** sends the main
chain, in the chosen order, to the same review. A roadmap list's **Graph** draws it the way a title's
graph is drawn (GRAPH-004): a column per title in step order, titles read side by side stacked in
one column, optional ones hanging under the title before them. A list without steps has **Graph**
too and draws in its order (2026-11-10): the list "Add the chain" makes is one. A roadmap is always
its own list (ASK-012, 2026-11-26): approving the same roadmap again saves "Name (2)" beside the
first, which keeps its steps.

**Android (AND-032, 2026-12-25)** opens a roadmap on its steps, with a Steps / Order switch, and changes the
order only in the second. Every list has Edit in its bar: a tap takes a title off and its handle drags it, and the
row's own actions do the same for TalkBack. A long press offers Move up, Move down and Remove. "Add titles" opens
search aimed at the list, where Add means the list and leaves the library alone. A list write has no Undo in its
toast, only the way to History. Lists opens from a row over Library and from Home's chips.

## 5. Tonight

A nightly composed view. Not recommendations-as-a-product — a **short plan**.

> "You have 48 minutes. Episode of Slow Horses, or the last 60 pages of Piranesi."

Two cards, one reject, one "not tonight." The reject teaches the agent. This is the return
moment after an agent run.

**Pulled forward, client-composed (owner, 2026-10-21):** until M13, Tonight on the Field is
composed on the device from rows the Field already loads, with no new endpoint and no ranking:
the next episode at the top of Continue watching, else the first unwatched airing today; then
"Also tonight", one more from the other source, never the same show twice. The reason line is
only real fields (runtime, episodes left, "Last one aired", air time, premiere/finale). It has
Mark watched (the same write as the Continue card) and Open; no reject and no "not tonight"
until the agent composes it. Same rule on the web (`lib/home/tonight.ts`) and Apple
(`Home/Tonight.swift`).

**Server-composed, client fallback (2026-10-23, AG-005):** the Field now shows
`GET /v1/tonight` for the viewer's local day: shows in progress, today's airings, books in
progress and wishlist films, ranked on the server with template reasons. The last answer is
kept (Home's cache on Apple, `localStorage` on the web, cleared on sign-out), so Tonight opens
offline. The device composes it as above only when no answer for today exists. Each pick has
"Not tonight" (gone for the day) and "Not for me" (ranked lower for 14 days), each saying so
in a "…" menu (and a context menu on Apple). The card moves on at once, then Tonight loads
again. On Apple the card's buttons, and the Title room's, are the system's regular size in a
capsule (owner, 2026-11-10: large is for a screen's one main action, not a row inside a card).
Mark watched shows only when the pick is a show's next episode. "Season N watched"
(PROG-006, owner 2026-10-23) ticks every aired episode of that season, shown only while
episodes after the next one remain in it; since 2026-10-28 it sits in the "…" menu too, so the
card shows two actions, Mark watched and Open. The art sits above the words until the screen is
wide enough for both side by side (1280 px on the web).

## 6. The shelf (library as query, not as app section)

Library is a **saved question**.

- "Shows I own that are in progress"
- "Books finished in 2025"
- "Movies with no rating"

Each shelf is a named artifact. The agent creates them. You can pin them to The Field.
Classic filters are how a shelf is edited, not how you enter the app.

Visual cue: Letterboxd lists + Ryot filters, presented as pages of reeds rather than a
spreadsheet.

**Now (APP-017, built 2026-10-21).** Library opens with what you are in the middle of, the
"Now" of §1 made real before The Field: **Watching** (shows, anime, films) and **Reading**
(books), newest activity first, as big cards, not posters in a grid. A video card is the
backdrop with the title on it; a book card is its cover. Each shows how far along it is ("4 of
10 episodes" with a bar, "35%", "Page 120") and the one next step: **Mark S1 · E5 watched**
ticks the next aired episode, **Update page** moves a book, **Mark read** / **Mark watched**
closes it (wording aligned 2026-10-21, UX-043/044). The filters sit under the page title,
above Now (2026-10-22). A kind chip narrows Now with the shelf; choosing any status hides it,
since the shelf is then that list. **Status tabs** (LIB-007, owner 2026-10-25): under the kind
chips, one strip of tabs the MyAnimeList way round, **All · Watching · Plan to watch · On hold ·
Watched · Dropped**, worded for the chosen kind (Reading / Plan to read / Read for books and
manga, Listening for albums, In progress / Planned / Finished with no kind) and each with its
count of that kind's titles. Every tab shows, at 0 too, so the strip never shifts; it scrolls
sideways on a phone, and the chosen tab is the filled chip. The tab is the `?status=` filter on
the web and the router's `LibraryFilter.status` on Apple, so Home's count chips land on it.
**On hold** is one word for every kind: paused on purpose, out of Now, Up Next and the week,
and back to Watching with the next tick. Every status picker (Add menus, a title's status, a
Discover card's hold) offers it. Each group shows its newest six, with "Show all N" to open
the group's own page (APP-018, 2026-10-24): every title in progress as backdrop cards (Grid) or
dense rows (List), the choice remembered per device, sorted by the last tick, the next airing or
A–Z, narrowed by kind. A Watching card or row adds the show's facts, one per line: "Apple TV+ ·
Returning", "Next S2 · E3 · Name", "7 left · 5h 40m", "Airs S2 · E10 · Tomorrow", or "Caught
up". Films, shows and anime imported as watching and never touched in Aaru (the **backlog**, APP-019)
leave Now, Up Next and Tonight: a quiet "38 in your backlog →" under Watching opens that page's
collapsed Backlog, below "Keeping up". A show already begun stays when it has a new episode. One live tick brings a title up for good. Below Now the shelf has its own heading, naming the filter ("Shows ·
Watching", "All titles") with a count; arriving with `?status=` or `?kind=` scrolls to it.
Cards scroll sideways on phones and sit in a grid wider. **Listening** (albums, cover and artist, **Listened** to close) joined on 2026-10-21. Books
carry Open Library's page count, so a page reads "Page 120 of 412" with its bar. Manga joined
Reading on 2026-10-23 (MNG-001): a portrait cover like a book, "Ch. 112 of 364 · Vol. 12" (the
totals only when AniList knows them), **Read ch. 113** as the next step and **Mark read** to
close it.

A **list** is the hand-made counterpart: membership in an order the user chose, titles in the
library or not. It fills from inside: "Add titles" opens search aimed at the list, and a hit
reads "On this list" once it is there. Every library row also offers "Add to list". A list row
says what the title is doing: show status (Returning, Ended…), the next episode and when it
airs, and the library status and progress when the title is on the shelf (LST-003).

## 7. Catch-up calendar

You came from Pogdesign CAT. Steal the *feeling*, not the site.

Month canvas of **your** airings only, shaped like Stremio's calendar: a month switcher with the
neighbouring months as buttons, poster thumbnails in each day (two small posters and a "+N" on
phones, three on wider screens), and an agenda beside the grid (below it on phones) grouped by
date. Agenda rows carry the poster, show, code and name, network · time and the badge; tapping
one opens the **episode sheet**: the still, the poster, when and where, the synopsis, a watched
toggle and "Open show". On a phone, tapping a day opens that day as a sheet.

Week, Month and **Missed** are three modes of one Calendar destination; weeks start on Monday.
Missed is the catch-up list: what aired in the last four weeks without a tick, one card per
show, oldest miss first, with how many episodes and how much time it adds up to. **Filters**
(hide watched, premieres or finales only, shows or anime) apply to every mode, live in the URL,
and show as removable chips. Every tick is a 44px round toggle that a pending write disables.
(CAL-002 web, CAL-003 iPhone, iPad and Mac, 2026-10-21: the same modes, rows, sheets and filters;
on Apple the filters are a toolbar menu and the episode sheet has medium and large detents.)
**Group by: Day | Channel** (CAL-005, owner, 2026-10-24) sets how Week and Month lay out: by
channel, the episodes in view sit under the channel or streamer they air on (busiest first,
"Other" for none, last), and each row's line reads the day and time instead of the network. The
wide Week trades its day columns for those sections; the phone keeps the day strip and groups the
chosen day; Month's agenda covers the whole grid. It is a layout, so the filter badge never
counts it; on the web it is a segmented control in the toolbar and in the URL, on Apple a picker
at the top of the filter menu.
Agent highlight later: "three premieres, one finale, you are behind on
two."

ICS import lands here first, then the agent offers to add the missing shows to the library.

**Android (AND-031, 2026-12-25)** has all of it in one tab: Week, Month and Missed over what they show, the way
through time and the filters in the top bar. A phone's week is a strip of seven days over one day at a time, swiped;
from 760 dp it is seven columns, and the month has its agenda beside it. A day of a phone's month opens a sheet over the
agenda. What has not aired cannot be marked, on a row or up close. Home's "Airing soon" opens the same episode sheet, and its
"See calendar" leads here.

## 8. Import studio

A dedicated canvas for migrations. Chat is the brief. The canvas is the map.

Drop a Goodreads CSV, an IMDb ratings file, a CAT `.ics`, paste "here are the shows I follow."
Agent lays out three columns: **matched / needs eyes / unknown**. You drag a mismatch onto the
right TMDB title. That human correction is gold for later imports.

Seenr already does "paste a note, AI turns it into an import." Aaru should make that the
*main* onboarding, not a buried tool.

**Android (AND-033, 2026-12-26)** has the page the Apple apps have: what is under way first, then Trakt, then a
row per source under its kind, then what is done. A file goes through the system picker, a username through a
small dialog that stays until its import is under way, and CAT and Stremio have pages of their own. An import
shows its steps (IMP-017), then the counts with one filled button, "Approve and import", then its rows: not
matched first, with "Match all" and "Find it", which opens Search on the row's words. Discarding a plan asks once.

## 9. Undo ribbon

Every agent write has a 30-second (and later, history) undo.

> "Marked 18 episodes watched on The Bear."

Ribbon at the top. One tap reverts. Action audit is a first-class view, not a log file.

**Undo toast (PROG-005, 2026-10-22).** Until the ribbon exists, a bulk tap undoes from a toast
at the bottom: "Marked 62 episodes of Severance · Undo", about six seconds, a success haptic on
iOS, read out by VoiceOver and the web's live region. A show that stays Watching says "Caught up on
18 aired episodes · Undo"; nothing to tick says "Already caught up", with no Undo.

**Home's taps (web, 2026-10-25).** Every write on the Field offers the same toast: a tick on a
Continue watching card or Tonight ("Marked S1 · E3 of Blue Box · Undo"), Tonight's season tick
("Marked season 2 of Blue Box"), and Tonight's verdicts, which also say what they do ("Blue Box
set aside for today", "Blue Box ranked lower for 14 days"). Ticks undo their journaled action
(the API names it in the `Aaru-Action` header); a verdict is not journaled, and Undo clears it
(`DELETE /v1/tonight/{id}/feedback`). The Reading row's steps say what they did ("On page 140
of Dune", "Read to chapter 112 of Frieren", "Marked Dune read") and undo the same way. The Apple
apps offer the Reading row's toast; their ticks and verdicts have not followed yet.

**Mark show watched.** A long press on a show's card (iOS: Library, Home's rows) or its card
menu on the web (⋯, right-click, long press) offers "Mark show watched"; a film offers "Mark
watched". It applies at once, with the toast above, never a dialog. Choosing Watched for a show
on its page does the same. A show with an episode dated ahead, or one that aired its newest within
ten days, stays Watching and its page shows "Caught up" beside the status; any other fully watched
show reads Watched, running or not (PROG-008, owner 2026-12-25).

## 10. Mac companion

On Mac, the agent lives in a **sidebar + inspector**, library in the middle
(Mail / Notes / Music pattern).

Menu bar: "log last episode", "what's on tonight", paste a list.

The Mac is where imports and shelves get built. iPhone is The Field + Tonight + check-offs.

What the Mac app does today (Apple audit, 2026-10-21, `docs/audit/apple.md`):

- **Window.** One `WindowGroup`, 1180 × 780 by default, `windowResizability(.contentMinSize)`
  over a 760 × 520 minimum. Settings is the Settings scene, sized to its content.
- **Menu bar.** File → New List (⌘N). Edit → Search Titles (⌘F, the catalog search sheet over
  any destination). View → Refresh (⌘R, the selected destination reloads), the standard sidebar
  and toolbar commands. Go → every page in order, ⌘1…⌘9 for the first nine. ⌘, opens Settings. A hardware
  keyboard on iPad gets the same shortcuts, with Settings in Go.
- **Settings scene.** Seven panes (§18), each the same page view iPhone and iPad push, each with
  its own stack for an import job or History.

## 11. Capture (paste anything, get a plan)

Recommendations arrive as mess. A text thread. A screenshot of somebody's list. A photo of a
shelf, spines only. A paragraph in a newsletter. Every other tracker makes you retype that
into a search field, one row at a time, and most of it never gets typed.

Capture is one target for all of it. Share sheet, paste, drop, photo.

> You paste a group chat. Aaru: "Nine titles. Seven matched, one needs eyes, one I cannot
> find." You fix the one, approve, done.

Import studio (§8) is the same idea for a 2,000-row CSV. Capture is the same idea for nine
lines of chat, and it is the version people use weekly rather than once. Under the hood it is
literally an import — same ledger, same three columns, same plan card — so it inherits undo
for free and adds no new furniture.

The feeling to protect: **it never writes what it guessed without showing you the guess.**
Extraction from a screenshot is a guess. One row or ninety, the `MatchTable` comes first.

**Built 2026-10-23:** the review is the import's own page, titled "Your capture", headed "Add 7 ·
2 need a pick", with **Approve** and **Not this**, "Find it" on unmatched rows, and the Undo toast
after Approve. Its back link and "Not this" return to Home. The "ready" notification opens it.
The Share Extension is not built yet.

## 12. Approvals (a plan from somewhere else)

Aaru is not the only place you talk to an agent. You are on a laptop, in some other chat,
and you say "catch me up on Andor in Aaru."

Your phone buzzes.

> **Claude · laptop** wants to mark 18 episodes watched on Andor.
> 18 episodes · S01E05 → S02E04 · nothing overwritten
> [ Approve ]  [ Not this ]

That is the whole feature. The outside agent gets to *propose*. The plan waits in The Field
like any other artifact. Approval happens here, in Aaru, on the same plan card a first-run
import uses — and afterwards it is one row in the ribbon, with the caller's name on it, one
tap from gone.

Nothing else in this category can do this, and the reason is boring: every write already
carries its own inverse. The trust comes from the plumbing, not from a promise.

**Built 2026-10-20.** Until The Field exists, waiting requests pin to the top of Home as
"Waiting for you", on web and Apple: the caller's name, the summary, a counts line ending
"nothing changes until you approve", the changes when there are several, then **Approve** and
**Not this**. The push reads "Laptop wants to change your library" and opens the request. A
request whose library moved meanwhile says so and applies nothing; ask the agent again.

The feeling to protect: **the buzz is a question, never a receipt.** The moment a notification
tells you what an agent already did, Aaru is somebody else's app.

## 13. Home rows (Phase 2)

The Field's pinned artifacts take a concrete shape borrowed from Trakt's web home: horizontal
rows of wide cards, one job per row.

- **Continue watching** (`ContinueRow`) — backdrop card per in-progress show or movie. Overlay
  carries runtime or time left ("1h 27m left"), a "Finale" dot when the next episode ends a
  season, and "N left · Xh" for what remains. Title, `S1 · E8 · Episode name` under it, a check
  to mark the next episode watched. The newest 12, then "All N" to the Watching page (APP-018).
  On the web each row opens with "Skip <row>" for the keyboard, shown on focus.
  A row's back and forward arrows show only when it holds more than fits, and the one at the
  row's end is dimmed; its scrollbar is thin and takes the hairline colour.
- **Start watching** (`StartRow`) — poster cards for wishlist titles with runtime, so the row
  answers "what can I start in two hours."
- **Calendar** (`CalendarRow`) — the next few airings of tracked shows and anime, badged
  `Today` / `New` / `In 3 hours` / `In 2 days`.

- **Discover** (`DiscoverRow`, DISC-001) — after the user's own rows, public poster rows from
  the catalogs: Trending shows, this season's anime ("Fall 2026 anime"), Trending movies, On
  the air, Trending anime, New shows, In theaters, Trending books, then New albums and Coming
  soon (MUS-002, square covers; an upcoming album wears its release day, "Tomorrow", "Oct 30"). A card not on the shelf is
  an add (tap: wishlist; hold or the chevron beside Add: a status or a list); a card on the shelf wears a check
  and opens the item. A new account sees a slim "Add a show to see what's next" header above
  them instead of an empty screen. The same rows for everyone; never "because you watched".

**Added 2026-10-20 (APP-013),** so Home is never blank:

- **Last 7 days** (GAM-006d, 2026-10-21; was "This month") — a quiet stats strip: seven small
  bars, one per day by time, with a muted track under empty days, then episodes · hours ·
  finished · active days. Tapping it opens Insights on 7 days. On the web it is a wide strip
  under Tonight since 2026-10-21 (§1): the four figures as number over word, always all four,
  and the bars with each day's initial; "Insights →" opens Insights. Shown at zero too ("Nothing
  tracked yet"), so a new account sees where its week will land.
- **Status counts** — one chip per status with its per-kind label and count, On hold beside In
  progress (LIB-007); a tap opens Library on that status tab.
- **Unfinished business** (`UnfinishedRow`) — the §1 artifact made real: every dropped item and
  anything in progress untouched for 30 days, "Dropped" or "Paused 6 weeks", with "Resume at
  S2 · E3" for a show. Never a title already in Continue watching.
- **Lists** — chips for the user's lists plus "New list".

The side column (web, 2026-10-28) has one recipe: an uppercase label above, then the plain card
or a wrap of chips, 32 px between blocks. Achievements, Last import, Your library (the status
counts) and Lists follow it; the agent's lit cards under "Waiting for you" and the recap callout
are the two deliberate exceptions. One chip everywhere (`chipClass`, the look of `Segmented`'s
`chip`), 44 px tall under a finger. The last import names its source ("From MyAnimeList"), never
the file; an agent request lists five changes, then "See all N". The streak says
"Today is still open", never asks for a tick, and the Achievements link reads the streak aloud.
Only the side column has uppercase labels: in the main column Tonight and Last 7 days have the
rows' own heading, Discover is one step larger because it heads rows of its own, and Now playing
names its state in a plain line (web, 2026-12-24).
- **Reading** (owner, 2026-10-25) — books and manga in progress as Now cards, last touched
  first, after Continue watching: the page, the chapter or "Read" in one tap, with Undo in the
  toast. The newest 12, then "All N" to the Reading page (APP-018); absent when there are none.
  Web and Apple.
- **Listening** (MUS-001, 2026-10-21) — square album covers for albums in progress, after
  Reading; absent when there are none.

Album covers are **square everywhere** (Apple Music style), the same width as a poster in the
same row, with the artist in muted under the title and the year as the badge.

Discover on Home is DISC-001's rows above, not a separate teaser. On the web, Search opens in
place on Home and an add shows up in the rows without a reload.

Rows are the Field's artifacts, not new chrome. The composer still sits on top.

**iPhone (HOME-001, owner 2026-12-25).** Fifteen stacked blocks hid what the user was watching, so
a phone's Home is a short list first. In order: Now playing while something plays, Waiting for you
while something waits, then **TV shows** and **Anime** (`WatchingList`), the backlog in one line,
Reading, Listening, Airing soon, and the composer last.

- The section watched last comes first, four rows each, then "All N" to the Watching page for that
  kind. A film in progress sits with TV, and the heading then reads "TV & films".
- A row is a small poster, the title, `S4 · E1 · The Arrival · 10 left` and one check. A tick
  offers Undo in the toast. A long press has Mark watched and "Watching now…".
- An episode aired in the last 7 days wears "New" and leads; the rest follow by last watched. An up
  to date show sits last, dimmed, with "S2 · E3 airs Tuesday" and no check.
- "Backlog · N" opens the untouched imports (APP-019) on the Watching page.
- Left off a phone's Home, each with its own place: Tonight (the order replaces it), Plan to
  watch, Unfinished and the counts (Library), the streak, the last 7 days and recaps (Insights),
  lists (Lists), the last import (Settings → Imports) and Discover's rows (Discover). A phone with nothing
  under way and nothing airing still gets Discover's rows, and a new account the welcome above them.
- The Watching page opens as rows on a phone, as cards elsewhere, until the user picks.

iPad, Mac and web keep the layout above. Android follows this one on a phone, also on its side, and
the layout above on a tablet (owner, 2026-12-30).

## 13a. Discover (pulled forward 2026-10-20)

Something to add without typing. The Discover tab/page (APP-012) is DISC-001's rows, the ones
Home shows under the user's own, as a full destination: Trending shows, this season's anime,
Trending movies, On the air, Trending anime, New shows, In theaters. Each card
carries a kind badge and a date badge; a card the user already has (`libraryItemId`) reads "On
your shelf" and opens the item, anything else offers Add (with a status) and Add to list. TMDB
and AniList credits sit in the footer. Since 2026-10-25 (DISC-004, NAV-001…002) Discover holds
shows, films and anime only: the book, manga and album rows live on their own pages (§13d), and
Concerts on Music. Home shows three rows (2026-10-28, from the Field's critique) after a break
from the user's own: the first row of each kind the user keeps most, then more of those kinds,
then any; the user's main kind leads, and an empty library takes the first three. It changes
which public rows show, never what is in them. "More on Discover" leads to the rest.

It is catalog data, the same lists for everyone. It is **not** recommendations: no "because you
watched", no taste profile, nothing read from other users. The first run's "More from what you picked" (§0a) is the
relation graph, not this rule bent. A tab on iPhone, a sidebar
destination on iPad, Mac and the web (§18).

**On air (DISC-003, owner 2026-10-24).** Today | On air | Seasons. On air is the week's airings
organised by where they air: one row per TV channel or streamer (HBO, Netflix, BBC One),
busiest first, "Other" last, with "N shows" under the name. Each poster card says the next
episode and when ("S2 E5 · Thu 9:00 PM" in the viewer's zone when the time is exact, else the
day alone), and in muted "Also on Hulu and Max" for the viewer's country. On the web that line
links out to TMDB's where-to-watch page; on Apple it's in the card's context menu as "Where to
watch". The Today row "On the air" has a "By channel" link to it. The footer credits TMDB,
TVmaze and JustWatch. Nothing is personalised: the same guide for everyone, and the country
only picks which services to name.

**Seasons (DISC-002, 2026-10-21).** A Today | Seasons control sits under the title (pinned under
the large title on iPhone, in the toolbar on the Mac). Seasons shows one season as an object:
its name in the display face as the headline ("Fall 2026"), "Oct – Dec · 84 anime" under it in
muted, a step to the season either side (a swipe across the name on iPhone), then the kind
switch (Anime · New shows · Returning · Movies) and a poster grid, popular first, with "Show
more" rather than endless scroll. A new season comes in from the side it lies on (about 200 ms,
entrance only; a fade with reduced motion). While a season loads, still placeholders at the
real poster size stand in: nothing shimmers. A provider that is down says so on its own kind.

**Android (AND-050, 2026-12-30).** The same three views. A season's kinds are chips, only its name
slides in from the side, and "Where to watch" is offered by holding a card on On air.

**Concerts (MUS-003, 2026-10-21; on the Music page since 2026-10-25).** A view of the Music
page (§13d), absent while the server has no concert provider. Two sections: "Your artists on tour" (artists of
the user's own albums, like the calendar, so not a recommendation) and "Near <city>" with "Use my
location" and a 25 · 50 · 100 km switch. A date-led list: each row opens with a ticket-stub date
block (the day large in the display face, month and weekday small), then the act, "venue ·
city" in muted, "distance · time", and "Tickets ↗" out to Ticketmaster. Aaru never sells, holds
or prices a ticket. Dates and times are the venue's, never converted. On iPhone and Mac a List |
Map switch shows the searched area as a circle on a map; the web is list only. "Use my location"
asks for an approximate position once (reduced accuracy on Apple) and says it is not saved; the
saved city lives in Settings → Friends & privacy → Location ("Concerts near"), with Remove. Placeholders at the real row size
while loading, no shimmer; a silent provider says so in one line.

**Concerts by artist (MUS-010, 2026-10-24).** The "Near" section carries a search field, "Search
an artist", that runs on submit (Return), never while typing. A submitted name turns the section
into that artist's dates: the heading reads "<name> near <city>" or "<name> anywhere", a
Near <city> | Anywhere switch sits beside the radius chips, and the chips hide in Anywhere, where
each row's distance is from the city or position when there is one. Clear (the field's ✕, or
cancelling search on Apple) returns to everything near. Empty reads "No <name> concerts within
50 km." with "Try Anywhere." in Near, "No upcoming <name> concerts listed." in Anywhere. On iPhone
and Mac it is the screen's own search field with search scopes; Anywhere is list only (no Map).
Submitting first offers "Which one?": Ticketmaster's performers for the name, each a row with a
round picture (or the initial) and the name, then a last muted row with a magnifier, "All events
matching “<name>”". Picking a performer fills the field with their name and lists only their
dates; the last row lists everything matching the name. With no performer to offer, the list goes
straight to everything matching (2026-10-25).

**Concerts on Android (2026-12-31).** An Albums | Concerts | Listens switch under the bar, as Discover's
views; Concerts is left out where the server has none.
The search is a field in the "Near" section, as on the web, and the section's title opens the city
picker in a bottom sheet, which also removes the saved city. List only: there is no map yet. A row's
distance is in miles where roads are measured in them; the radius is always in km.

## 13b. Insights (pulled forward 2026-10-20)

The Recap's numbers, browsable instead of played. `StatsPanel`: a 7 days / 30 days / month /
year / all time switch, totals, bars per bucket, by kind (films, shows, anime, books), the top titles, a
ratings histogram, and the longest run. "Play as story" hands a month or year to the Recap.
Since 2027-01-01 (§18) it opens from the account menu on every client.

The rolling windows (GAM-006d) add a line "Oct 15 – Oct 21 · Private to you", and each tile
shows its change against the window just before as an arrow and an absolute number (`↗ +3`,
`↘ −2 h`): accent when up, muted when down, never colour alone, hidden when nothing changed,
never a percentage. Their chart is time per day (so a film night shows), with a track under
empty days. They have no "Play as story" and no stepper.

Static: bars are drawn at their final height, nothing counts up. The Recap motion rules (§17)
still apply to anything that ever moves here.

Music (MUS-008, 2026-10-21) comes last, under the library's numbers, and shows even when nothing
was tracked: listening is not library activity. Two tiles (listens, hours) with the same change
rules, an Artists / Tracks / Albums switch over the top five, and "All listening ›" to Listens
on the Music page (§13d). Listens is Recent and Top: rows of a 40pt cover (a ♪ while the album is unknown), the
track, "artist · album" and the time, under Today / Yesterday / date headings, fifty at a time;
Top is twenty rows for 7 days, 30 days, this year or all time. Wide screens show both side by
side; a phone switches Recent | Top. An album row is a link only where it leads somewhere.

**Listens on Android (AND-053, 2026-12-31)** is Music's third view, with both lists side by side from 720 dp. What to rank
and the time are chips. With large text the time and the count go under a row's words. The empty log says a
scrobbler is connected on the web, as Android has no Connections yet (AND-093). Pulling reads both lists again,
and so does turning to the view; the way back from an album does not.

## 13c. Sports (SPT-003…004, owner 2026-10-24)

A tab of its own, and the only place sports appear: nothing on the Field, in the library, the
calendar, Insights or a friend's profile. SofaScore is the reference for density, not for
colour. A segmented control switches **Favorites**, **All** and **Tables** (SPT-006).

- **Day bar** (SPT-011…012, owner 2026-12-19). Over Favorites and All, never Tables: a strip a
  month either side of the chosen day (weekday over the day's number, Today in the accent, the
  chosen day filled, scrolled to it), a calendar button for any day within a year of today (a
  popover; a sheet on iPhone), and Today while another day is chosen. On iPhone the chosen day's
  name sits above the strip, and a sideways swipe across the list moves one day. The web keeps
  the day in `?date=` across Favorites and All.
- **Symbols** (SPT-016, owner 2026-12-24). A badge is Aaru's own: the sport's symbol on iPhone and
  Mac, the name's first letter in a circle on the web, initials in the match Live Activity. No
  crests, photos, event pictures or channel logos.
- **Favorites.** The chosen day's events of what the user follows, grouped by league as in All:
  a followed team's games, a followed fighter's or promotion's cards, a followed league's events.
  A quiet line when nothing followed plays that day. On today, under **Following**, one card per
  follow, in follow order: badge, name, sport. Under it, a live
  game first (both sides, the score large in the display face, the clock beside a live dot),
  else the next fixture (local day and time), then the last result in muted. A UFC or WWE card
  has no sides: its name. A follow still being fetched shows a placeholder at the real
  size, then fills in on its own. After the last card, "Find leagues and teams" opens Follow, so
  adding more never depends on the toolbar.
- **All.** The chosen day's events of the followed leagues and the followed teams' other games,
  grouped by league under the league badge; leagues with a favorite first. A row is time or
  clock, the two sides with badges, the score; a followed team's row, and a followed fighter's or
  promotion's card, carries the accent edge.
- **Starred events** (SPT-014…015, owner 2026-12-19). The event sheet (web) and event detail
  (iPhone, Mac) have Star / Starred: a starred match or card shows in Favorites on its day, even
  with nothing followed, and alerts like a followed team's match with sports alerts on. A starred
  row shows a gold star; a followed team's also has the gold bar. 50 at most, gone 7 days after
  the event.
- **Team, player and league pages** (SPT-013, owner 2026-12-19). A follow card's badge and
  name, an event's side and a search hit open a sheet for that one: badge, name, what it is and
  Follow, then Live, Next (soonest first) and Results (latest first), a few each way as the
  provider lists them, each row opening its event. A fighter's are their promotion's cards. "No
  fixtures listed" when the provider has none.
- **Tables** (SPT-006, owner 2026-12-14). One card per league the user follows, then their
  followed teams' leagues, at most ten: badge, name, season, then the table: rank, team with
  badge, P, W, D, L, GD, Pts and form. A followed team's row carries the accent edge; the
  provider's note (promotion, relegation) sits muted under the team. A heading per conference
  or group when the league has them. On a phone W, D, L and GD leave; form shows from tablet
  width. A league with no table says so; fight cards have none.
- **Event.** A sheet: the sides, score or kick-off, status, venue and round, then "Where to
  watch": channels in the chosen country first; with no country chosen, one line that points to
  Sports settings; "Other countries" folded, grouped by country. A match also folds its
  league's table, fetched on first open. A card (UFC, MMA, boxing) lists its **Results** fight
  by fight under Main card, Preliminary card…: "Winner def. Loser", then weight class, method,
  round and time; a draw or no contest worded as such (SPT-009). Results come as the provider
  posts them, so before any are posted it says they will show here.
- **Follow.** Search across leagues, teams and players with a Follow toggle. First run, before
  anything is followed, shows the owner's picks (Premier League, La Liga, NBA, NFL, UFC, WWE…)
  as tappable badges.
- **Refresh.** Every 90 s while the tab is visible and a live game is on screen; never a spinner
  over content that is already there. "Data: TheSportsDB" closes the tab, small and muted.
- **Settings.** A Sports section holds the "Where to watch" country. Notifications has a
  **Sports** switch (SPT-007…009): kick-off, goals and full time for followed teams, fight results
  for followed promotions and fighters, and on iPhone the match Live Activity. A sports alert opens
  the event's sheet (web `?event=`). The switch is offered once per device (owner, 2026-12-19):
  after the first follow it would alert for (a team, a player, or a fighting promotion; never a
  league alone) while it is off, as an alert ("Get alerts for Arsenal?" · Turn on / Not now) over
  Sports once the search sheet closes. Turn on takes the Settings path: the system's permission
  first, and on the web this browser's sign-up. iPhone and web; the Mac takes no push. The first
  run's alerts screen says a followed team's goals can alert too.
- **Where.** In Explore's kind selector (§18). Hidden everywhere while the server has no sports provider.

**Sports on Android (AND-054, 2027-01-01)** is a page over More, and so is everything it leads to: a match, a team and
the search open over each other, and Back goes one step. A match's page has its league's table folded, and the country
picker is a sheet where the saved country can also be removed. A table shows won, drawn, lost and form where the names
still have room, and with large text its numbers stand under the name. A row's status stands over the sides then. On a phone a table
has played, difference and points; in a league without points it has won and lost instead.

## 13d. Books, Manga, Music (NAV-001…002, owner 2026-10-25)

One page per kind, all in More (§18), built from one shape so they read alike:

- **Your shelf first.** In progress, then Planned, each a short poster row in the kind's words
  (Reading / Plan to read for books and manga; Listening / Plan to listen for albums) with "See
  all" into Library filtered to that kind and status. An empty shelf says so in one quiet line.
- **Then the kind's Discover rows** (§13a, by `kind`): Trending books, Classics, Science fiction,
  Science and Business; Trending manga and Publishing now; New albums and Coming soon. Same cards,
  same Add, same "On your shelf". A row marked `kindPageOnly` never shows on Home.
- **Books adds** (BOOK-002), above its shelf: a card of this year's reading (Read this year · Reading
  · Plan to read) that opens Insights and hides at all zeros; captures waiting, as on Home; and the
  import box while the shelf is empty, which reads books only from a pasted chat, up to five
  pictures or a photo, with a Goodreads shortcut under it. Once there are books the box moves to
  the toolbar's `+`, in a sheet (on the web, an "Import books" button and a dialog). Its shelf also has On hold and Read rows.
- **A planned capture is chosen row by row** (BOOK-001): its rows come before Approve, each with a
  tick, all ticked to start, and the counts follow. Other imports keep their order and have no ticks.
- **An order** (BOOK-003): when a capture named a list, the review says above its rows "Approve also saves
  these in order as the list "X-Men reading order"." The Books box says it takes a request too. When the owl
  sends a list, its reply has a "Review the list" button that opens that review.
- **Match all** (IMP-021) sits on the Not matched heading of any plan still waiting, and reads "Matching
  12 of 30" while it runs. A filled row moves to Will be added: small cover, what the catalog calls it,
  its author, `Best guess for "what the list said"`, a tick and Change. Rows it could not fill keep Find it.
- **Credits** name only the providers on the page: Open Library; AniList; ListenBrainz,
  MusicBrainz and the Cover Art Archive, with Ticketmaster for concerts.
- **Music** has three views, Albums · Concerts · Listens: Albums is the shelf and rows above,
  Concerts is MUS-003/MUS-010 moved from Discover, Listens is the listen log (Recent | Top). On the
  web Listens is `/app/music?view=listens`; Insights' "All listens ›" and Library's menu open it.
  The page is **Music** (the albums kind) and the log keeps its name, **Listens**.

## 14. Week grid (Phase 2)

The `CalendarMonth` (§7) answers "what did I miss." The week grid answers "what is on this
week," and it is the closest Aaru gets to copying Pogdesign CAT outright, because that page is
right.

- Seven dense day columns, today highlighted, paging by a day (← →) or a week (« », PageUp /
  PageDown), Today, and a date to jump to.
- One cell per episode: banner art, show title, `S01E05`, episode name, network · local time.
  Tapping the cell opens the episode sheet (§7); there is no hover-only tooltip.
- A round 44px tick on every cell marks it watched in place.
- State colours: watched (dimmed), premiere, finale, today, and new-season. Colours come from
  the brand palette, not CAT's yellow and red.
- Banner art is the show's backdrop (TMDB) or banner (AniList), then the poster, then a tint.
  Date-only air dates (TMDB) show the day without a time; anime from AniList has exact times.
- Your shows only. No global schedule.

On Mac and web the grid is the default calendar view. On iPhone and phone web it collapses to a
day strip (tall day pills) over that day's episodes as poster rows.

## 15. Now playing (Phase 2, live in Phase 3)

`NowPlayingCard`: art, `S1 · E8 · Episode`, a progress bar, "41m left", "Ends at 1:20 PM".
Tapping the bar flips between time left and end time. Set by a manual check-in in Phase 2 and
by scrobbles from Plex, Jellyfin or Stremio in Phase 3. The same data drives the Live Activity.

**Live 2026-10-21 (SCR-008):** fed by `GET /v1/me/now-playing` from Stremio's `player` events
and the browser extension. Players report only on start, pause and stop, so the client adds the
time since the last report while playing. A playing session counts until its end plus 10
minutes, a paused one for 30 minutes after the pause. The eyebrow names the state and the player
("Now playing · Stremio", "Paused · Disney+"); a pause shows time left only. Web: full width
across the top of the Field, asked again every 30 s while the tab is visible, with Mark watched
and Open. iPhone and Mac: the same card above Tonight. The Live Activity is pushed by the server
over APNs (push-to-start on a session's first start, updated on pause and resume, ended by the
stop: "Watched" for 8 s when it ticked), and the app starts it itself when it opens on a
session it has no activity for. A push-started activity has no poster until the app opens.
Nothing animates.

**Several at once, 2026-10-22 (SCR-009):** the card and the Live Activity hold up to three
things playing together: library episodes and movies, a YouTube video, then a track. The first
leads in full as above (a video with its 16:9 thumbnail, a track with its square cover whole on
the accent ground); the others follow as compact rows: art in its own shape (2:3 poster, 16:9
thumbnail, square cover, or the kind's glyph), the name, "subtitle · service", a thin bar and
time left when the length is known, "Paused". Episode and movie rows open the library item and
carry Mark watched; a video or track with a link opens it in a new tab. The Lock Screen stacks
the rows with their art aligned and the times in one column; the Dynamic Island shows the first
item's art on the left and the second's glyph on the right (its countdown when it plays alone),
and the expanded island the first in full over two rows. A track's time is a plain countdown;
it never flips to an end time.

**Settings groups, 2026-10-21** (owner): five groups (Account, Imports & export, Connected apps,
Insights & recaps, About). Superseded the same day by the eight pages of §18.

**Stremio, built 2026-10-20.** Settings has a Stremio section on web, iPhone and Mac: connect,
then the install links (Open in Stremio, Install on Stremio Web, Copy) show once, because they
carry the secret. Live links list their last use and a Revoke. Writing back to the library
beyond "watched" is an opt-in at connect time. Stremio's events land as journaled actions
named "Stremio: …", so the undo ribbon and history treat them like a tap. What Stremio plays
shows as the Now playing card (§15, SCR-008). Under the intro, a collapsed "How to set it
up" lists the install steps, what Stremio's marks do here, where it works, and that a lost link is
revoked and made again; the same text on web and Apple.

Settings → Import offers **Import from Stremio** (IMP-016): a sheet (web: an inline panel)
with the code in large monospace, an "Approve on stremio.com" button and a QR for approving
from another device, and a quiet "Waiting for approval…" line. It polls on its own and, once
approved, opens the import's plan, which is approved like any other import. Nothing is written
before that approval.

**Connections, built 2026-10-20** (OUT-004). Settings has a Connections section on web, iPhone
and Mac for AI agents that reach the library over MCP. Pick the agent (Claude Code, Codex,
Hermes, Gemini CLI, any other MCP client) and its setup steps show at once, with a placeholder
where the token goes; every block has Copy. Name it, choose **Allow changes** (off by default:
one item at a time, as a tap would; never a removal or many items at once) and **Allow imports**
(off by default: it may hand Aaru a list, which you review as any import), and connect: the same
steps come back with the token filled in, shown once, and the sheet will not swipe away until
Done. Last comes a message to paste into the agent so it checks itself. Live connections list
their agent, what they may do and their last use, with a confirmed Revoke. Changes they make
land as journaled actions named after the connection ("Claude Code: marked S01E01 of X
watched"), so history and undo treat them like a tap.

**Claude** is first in the list and has no token: its steps say to add Aaru in Claude
(Settings → Connectors → Add custom connector, with the URL), and Claude sends you to Aaru's
**consent page**. That page names the app and, in bold, the host it will return you to (apps
name themselves; the host they cannot fake), then a name for the history, **Allow changes**
(off), and **Allow** / **Not now**. A signed-out visitor signs in first and lands back on it.

**Muse, 2026-12-17** (OUT-004, owner's choices). Muse is an agent app that builds the connector
itself from a message and asks for the token in its own secure credential prompt. It is a choice in
the same picker, after Claude, and setup only: its one step is that message (the endpoint, the
`Authorization: Bearer <key>` header, "ask me for the key through your secure credential prompt"),
never a token. Connecting makes an `other` token named Muse; the token is then shown on its own,
above the message, with "Paste your key only into your assistant's secure credential prompt, never
into a chat." The web's button reads **Connect Muse**. On iPhone and Mac the sheet is titled
**Connect your AI assistant**, Muse is named only in the picker and the step label, the button
reads **Create a key**, and **Send setup to my computer** shares the message alone. The public page
`/mcp` ("Connect your AI assistant") carries the same message, Claude's connector steps and the
generic URL + Bearer header block.

**Saying what it is for, 2026-12-17** (OUT-004, owner: advertise it in Settings). The page keeps
its name, Connections, because Stremio, MyAnimeList and scrobblers live there too; the agents card
is titled **Connect your AI assistant** on every client (the section id stays `agents`). It opens
with **What can it do?**: three questions a user would ask, each answered by one tool on a
read-only connection ("What airs this week from the shows I follow?" `list_airs` calendar; "What
am I in the middle of, and what should I start next?" `list_airs` up_next; "Which books are on my
plan-to-read list?" `read_library`), then a link to `/mcp` (**Full guide** on the web, **Learn
more** on Apple). The web's Connections page says so under its title and in the phone list's
hint; on iPhone and iPad the Connections row has the line "Ask your AI assistant about your
library" (no assistant named on Apple), and the card's button reads **Choose your assistant**.
No modal, nag or badge.

**Browser extension, 2026-10-21** (SCR-007, owner's choices). It is the last choice in the same
Connections picker, not a section of its own. Choosing it shows no token: one sentence on what it
does (finish an episode or a film on Netflix, Disney+ or Prime Video in your browser and it is
marked watched; it can't read your library), three numbered steps (install for Chrome or Firefox;
click Aaru in the toolbar, then Connect; approve on the page it opens) and the store buttons
(Chrome Web Store and Firefox Add-ons, both since 2026-12-31). On iPhone and Mac the row "Browser
extension" opens a sheet with the same sentence, steps and store links; connecting happens in the
desktop browser, and an iPhone says to open the links there. Connected browsers list with the
others ("Chrome on macOS · Marks what you watch · used 2 h ago"), with Revoke.

Connecting is **one click, no secret shown**: the extension opens `/connect/extension`, styled
like the consent page — "Connect Chrome on macOS to Aaru?", the same sentence, **Approve** /
**Not now**. Approve stays disabled until the extension answers on the page, so a browser
without it is told to install it, with the same store buttons, instead of minting a token nobody
holds; a token the extension
does not take within five seconds is revoked. Then: "Connected. You can close this tab."

The extension draws nothing inside the streaming sites. Its toolbar badge is the only signal:
✓ matched, ? not matched, ! connect again. Its popup shows what is playing now and what Aaru
matched it to, the last few plays with their result (marked, finished, not matched), and
Connected · Disconnect, in Aaru's paper and ink with the display face for the title.

## 16. Widgets (Phase 2)

Widgets are where a tracker earns a daily glance. Sequel ships the richest set and the only
interactive mark-watched widget seen in the category. Aaru matches that and adds what nobody
ships.

- **Up Next** (S / M / L) — next unwatched episode per show. M and L carry an interactive
  "mark watched" button (App Intent, same write path as a tap).
- **Airing countdown** + Lock Screen accessories — next airing of a tracked show or anime.
- **Week** (L / XL) — the week grid in miniature, CAT style.
- **Now playing** Live Activity (SCR-009) — Lock Screen and Dynamic Island, up to three rows
  (episodes, movies, a YouTube video, a track), progress plus "Ends at". "Now watching" (one
  episode) remains for a check-in started by hand.
- **Listening** (S / M, MUS-001) — square covers of albums in progress; a tap opens the album.
- **Streak** (WID-007, pulled forward 2026-10-22) — small and Lock Screen accessory: a flame,
  the day count and the last seven days as bars. It flips at local midnight from the snapshot
  with the app closed, using AaruCore's `Streak` rule.
- **macOS** — the same widgets on the desktop and in Notification Center. Almost no tracker
  ships Mac widgets.

Widgets read a snapshot the app writes. They never become a second client with its own logic.

**Android (AND-042, AND-043, 2026-12-31)** has Up Next, Next episode, This week, Listening and Streak in
`aaru-android/widgets`, with Glance. A widget there can be any size, so each shows as much as its height and
the reader's text size have room for: Up Next one, two, three or five shows, never half a row. A widget runs in
the app's own process and draws from what Home and the library already keep, so there is no second store. The
launcher counts an episode's last day down by itself; everything else is drawn again when it would read
differently (midnight, an episode airing, an hour later). In the week, what was watched is grey instead of
faded, and an episode reads "S2E8", because a day there is about 40 dp wide, or "E28" where even that would be cut. There is no lock screen widget:
an Android phone has none.

## 17. Social surfaces (Phases 4–6)

Private by default stays. Everything below is opt-in, friends-only by default, and does not
ship before the Phase 2 gate.

- **Friend stories** (`FriendStories`, Phase 4) — Trakt's "Today" pattern: a row of friend
  avatars, tap into a full-height card per title a friend watched today ("Kevin · Watched S2 ·
  E9 · 12:11 PM"), with a bookmark to add it to your wishlist.
- **Profile and stats** (`ProfilePanel`, pulled forward 2026-10-22 without badges) — MAL-style
  all-time numbers, private to you: a medallion at the leading end of Home's toolbar (iOS, as a
  sheet) and of Home's heading (web, `/app/profile`) opens it. In order: name, @handle and "In
  Aaru since"; the time in days and hours in the display face, with hours and episodes under;
  four tiles (shows watched · watching, anime, films, books read); where the time went (TV,
  anime, films, one stacked bar); the top eight genres; the three titles with the most time;
  networks; mean score and the ratings histogram; Favorites; then Insights and Recap. It counts
  the library as it is, undated ticks included, and says so ("Includes episodes without a watch
  date"). Static, like §13b. Badges (`BadgeShelf`) live on Achievements (below). An "Edit
  profile" button under the name opens the editor.
- **Edit profile** (`ProfileEditor`, SOC-001b, owner 2026-10-27) — one screen for who you are, in
  order: Photo (a round preview with Change and Remove; the device crops it square), First name
  and Last name (both optional; others see them joined), Handle, Email (read-only, with "Friends
  can see my email", off until you turn it on; an Apple "Hide My Email" address says it cannot be
  shared), then rows to Favorites (FAV-001) and to "Sports you follow" (the Sports tab's
  Favorites; follows never show on the profile). On the web it is Settings → Account's profile
  section; on iPhone and Mac a screen pushed from the profile and from Settings → Account.
- **Avatars** (SOC-001b) — your photo, on the medallion disc, wherever your monogram showed: the
  web's account row and top bar, the account button on every tab, the profile, a friend's view of
  you, group members and messages, Board posts and comments, Friends, requests and the
  leaderboard. The monogram stays the fallback while it loads, without a photo, and on the public
  invite page, which never shows one.
- **Favorites** (`FavoritesRow`, FAV-001, owner 2026-10-23) — a top 10 per kind (Films, Shows,
  Anime, Manga, Books, Music), any title from the catalog, first is the favorite. Picked in
  Settings → Account; on the profile, one numbered row of covers per kind with something in it,
  and "Edit" back to Settings (with no favorites, one line saying where to pick them). The only
  part of the profile a friend also sees: on their view of you, after Recently finished, while
  you share your library.
- **Badges** (`BadgeShelf`, pulled forward 2026-10-22) — discovery badges and milestone badges,
  tiered. See "Achievements" below.
- **Leaderboard** (pulled forward 2026-10-22) — friends only, weekly, opt-in. Never global.
- **Watch channel** (`WatchPanel`, with groups since 2026-10-20; was the Phase 6 Room) — watch
  or read together inside a group: countdown to "press play", who is in, reactions, drift from
  scrobbles ("Ana is 2 min ahead"). The lobby says "When the host ends, this is marked for
  you" beside a "Mark it for me" switch, on until the member turns it off. The ended screen
  says what was marked and carries Undo; a member who switched it off sees "Mark watched for
  me" instead. A session for a book or manga reads **Reading session** and asks for a page or
  a chapter. No screen share, video or voice (ROOM-005, owner 2026-11-10).
- **Conversations** (`ConversationView`, Phase 6) — end-to-end encrypted DMs. A lock and a
  safety-number check live in the header, not in a settings screen.

The feeling to protect: **social is a room you invite people into, not a feed you are fed.**

### Friends and profiles (SOC-001/003, pulled forward 2026-10-21)

Friends and Board sit beside Groups in Explore (§18), and Settings → Friends & privacy links to
Friends. They are two views of one page: Board, and Lately, which the switch calls Friends
(BOARD-002, below). Lately is one quiet row
per friend, title and day ("Ana watched 3 episodes, up to S1 · E3 Severance", "Today"), with the
poster, and Earlier for more. No unread badge and no push: you visit it. Below come Invite,
requests, friends and blocks.

A friend's profile is shelf first, like visiting someone's shelf. A monogram, their name in the
display face, "@ana · Friends since October 2026" and "42 films · 12 shows · 8 books". Then
Watching (covers with "S2 · E4" or "Page 120"), a "You both" card (titles you both want, how many
you both finished, what they loved that you haven't), and Recently finished with their ratings. A
friend who hides their library shows only the header and one line saying so.

Interactions stay small (SOC-006/007). A friend's row in Lately takes one of six reactions
(❤️ 😂 😮 😭 🔥 👏) from a small "+" (a menu on Apple); counts sit under the row, yours ringed in
accent, and your own rows show what friends left. A title page and a friend's profile offer
Recommend: pick friends or a title, add a note of up to 140 characters. What friends sent you sits
at the top of Friends, "For you from friends", with Add to Plan to watch and Dismiss. A profile
also offers Invite to a group, through the group invites that already exist.

### Invites (SOC-002, pulled forward 2026-10-21)

A friend invite is a letter, not a growth hack. The page or sheet it opens shows the mascot
medallion, "{Name} invited you to Aaru." in the display face, their handle, and, when the
invite carries a title, its poster with "Watch Arrival with me." and a switch to add it to Plan
to watch (on by default; the friend's tap is the consent). One ink button: Join Aaru when signed
out, Add {Name} as a friend when signed in. One line under it: your library stays private,
only friends see it. A spent, expired or revoked link says so plainly, with no detail about why.

The sender invites from Friends: "Invite a friend", or "Invite to watch something together"
through the title picker. The link opens the share sheet (copied to the clipboard on desktop
web), and open invites list what they say, the days left, and Revoke.

### Share links (SHR-002, owner 2026-10-25)

A share link is a postcard, not a letter: it shows what was shared first and asks nothing of
whoever opens it. The web page (`/s/{code}`) is the wordmark, then one card per kind: a title's
poster, name, kind, year and synopsis; a match with the score up front in the display face
(accent while live, the kick-off when it has not started) over its status and venue; a concert's
image, bill, day and place. "From {Name}" and the note in quotes sit above the card only when the
API sends them, which it does for the sender's friends alone. One ink action per kind: Add to Plan
to watch (or "In your library · Watching · Open" when it is already theirs), Open in Sports, or
Tickets on Ticketmaster. Signed out, the title's action is "Add to my Aaru", which goes through
sign-in and comes back to save it once. A quiet "What is Aaru?" closes every page. A match or
concert the provider cannot give right now says so in one line; an unknown code says the link
doesn't work. No install push, no store badge: the web is the app.

Share sits beside Add to list and Recommend on a title (and in an album's header), on the
catalog preview, in a sports event sheet's header and on each concert row. It opens a sheet in
two steps: an optional note of up to 140 characters, labelled "Only your friends see this note",
and Create link; then the link with Share (the device's share sheet) and Copy link, and one line
that anyone with the link sees the title and only friends see who sent it. The same sender,
target and note give the same link.

In the Apple apps a share link opens as a sheet over whatever is on screen, signed in or out, with
the same card and the same one action as the web page. Signed out, "Add to my Aaru" closes onto
Welcome and the sheet comes back after sign-in to save the title once. "Open in Sports" opens the
event sheet on top. On a title Share is in More, after Recommend; on the catalog preview and a
sports event sheet it is a toolbar button; a concert row has a share button beside Tickets.

**Invites and share links on Android (AND-070, 2027-01-02)** open as the same two sheets over whatever is on
screen. "Open" and "Open in Sports" close the sheet first, and the page opens in the app. A link that did not
load says so and offers Try again: only an unknown or spent one is called bad. A shared roadmap shows its name
and "Open on the web" until AND-072b. Making either link is AND-072.

### Shared roadmaps (SHR-003, owner 2026-12-29)

A roadmap's link (`/r/{code}`) is a page to read, then to keep. The wordmark, the list's name, then
its numbered steps as the list page draws them: posters, notes, Optional and side-by-side marks.
Titles Aaru could not find are not there. Nothing links into the app, and nothing says whose list it is
except to the owner's friends ("From {Name}"). One ink action, **Track this in Aaru**: signed in it
opens the import review; signed out it goes through sign-in and comes back to do it once. Under the
steps, quietly, **Report this list**: the same dialog as a post's, for anyone, signed in or not
("Whoever shared it won't know you reported it"). "What is Aaru?" closes the page.

Share is on a list that has steps, and only there. The sheet says what will be seen before anything
is made: "Anyone with the link sees this list's name, steps, notes and titles. Not your statuses,
ratings or name. Your friends also see it's from you." Once shared it holds the link with Share and Copy link, **Update link** when the
list has changed since ("The link still shows the older version"), and **Stop sharing**. Titles a
public page can't show are counted there, and ones still being checked are counted apart with
"Update the link in a few minutes".

In the Apple apps Share is in the list's More menu, and a roadmap link opens as the same sheet a
share link does, with the steps drawn as the list screen draws them. The sheet closes for the review.

### Board (BOARD-002, 2026-10-23)

The Board lives on Friends, not in a Social tab (owner, 2026-10-23; the spec's tab is dropped).
Friends opens on **Board**; a `Board | Lately` segmented control holds Lately (For you from
friends, activity, leaderboard, Invite, requests, friends). No nav rename, Groups untouched.

- **Composer.** An inline box at the top of Board that grows on focus: no floating button, no
  dialog. It offers + Title, the rating slider, the spoiler choice, and, once a title is chosen, a
  one-line review effect ("Adds Severance to Watched, 9/10"; "Watched, or Watching if it's still
  airing" for a show; "Updates your rating. Its status stays." for a title already in the
  library). `@` suggests your friends; there is no `@aaru` until BOARD-004. It also starts
  with a title from `/app/friends?title=<library item id>`, which is where "Write about this" goes.
- **Post rows.** Author, day, words, the attached title with its rating, Upvote and the comment
  count. The poster is not a link: title pages are library items and a friend's title is
  usually not yours, so friends' posts carry "Add to my library" instead. A spoiler sits behind
  `SpoilerVeil`; the author never sees a veil.
- **Recent / Top this week.** Recent is the default and pages with "Show older"; Top this week is
  one ranked page.
- **Empty.** The owl: no friends points to Invite (in Lately); friends with no posts says it is
  quiet. The composer stays either way.
- **Post page** (`/app/friends/posts/$postId`). The post, the upvoters' names beside the Upvote
  button, then the thread: comments with one level of replies. Reply is a visible button; when
  answering a reply it prefills `@name`. A deleted comment with replies reads "Comment deleted"
  in muted text with its replies still under it. Menus: Edit and Delete on your post, Report
  and Block on a friend's; a comment's ⋯ menu holds Report comment and Block for someone else's,
  and Delete where you may. A group message offers Report and Block the same way.
- **From friends on a title.** After the notes on a title page: up to five post rows about this
  title and "Write about this" (to Friends with the title in the composer). Hidden when there
  are no posts and no friends.

**On Apple (BOARD-003, 2026-10-24).** Board sits beside Groups and Friends in Explore, as on the web (§18). A post's comment count pushes the post screen in the
Friends stack. Upvote gives a light haptic. On iPad and Mac the column is capped at about 640pt
and centred. ⌘R reloads the Board and ⌘↩ posts from the composer on Mac. The Apple composer rates
with the title page's `RatingSlider`, on its own row above the spoiler choice.
"From friends" on a title page shows up to five compact rows, and "Write about this" opens the
Board with the title in the composer. With friends but no posts it shows "None of your friends has
written about this yet." and the button, as on the web. The composer's draft lives in the Board's
model, so switching to Lately or opening a post keeps it.

### Achievements (GAM-001…005, WID-007, pulled forward 2026-10-22)

Achievements are a shelf of medallions you fill by living with your library, not a game layered
over it. Calm first: nothing shouts, nothing counts down at you.

- **Where it lives.** Achievements is not a destination (like Recap and Listens). It opens from
  the Home strip (`StreakBar` with the level), the "You" card at the top of Friends, and
  Insights. Web: `/app/achievements`. Apple: pushed from those three.
- **The page.** Level and points to the next level on top, then `StreakBar`, then the badges by
  family (Films, Shows, Anime, Books, Music, Ratings, Lists, Imports, Discovery, Streaks,
  Social). Earned medallions first in each family, then the rest with "62 / 100" under them.
  A hidden badge not yet earned is a blank medallion reading "???" with no hint. "How you
  earned it" opens the points ledger, newest first.
- **Medallions.** A round mark with the badge's glyph. Tier 1 a Stone ring, tier 2 an Ink ring,
  tier 3 a gold hairline, tier 4 a double gold hairline (the Mindspace gold rule: gold is edge
  light and never fills). Names in the display face; tier as "Bronze · Silver · Gold · Platinum" in a
  small eyebrow. Unearned medallions are Stone at reduced contrast that still passes AA for
  their text.
- **The unlock.** A quiet toast at the bottom (web) or top (Apple): the medallion, "Night Owl ·
  earned", tap to open the shelf. A success haptic on iPhone. Reaching a badge's top tier gets
  one full card, once, with the medallion settling into place (`motion/mini` on the web, a
  spring on Apple; a cross-fade under Reduce Motion). Several at once collapse into one toast
  ("3 badges earned"); an import or the first-run backfill is always one summary ("Your history
  earned you 14 badges"). No push.
- **On a friend's profile.** Under the header: level and a single row of their most recent
  badges, "See all" for the rest (`BadgeShelf`). Hidden when they turned the switch off; badges
  about notes and owned items are never shown.
- **The board.** On Friends, "This week": you and friends who joined, ranked by this week's
  points, your row marked. Before you join, one card explains it and offers "Join the board".
  No global board, no all-time board.

### Groups (GRP-004/005, pulled forward 2026-10-20)

A group is a small, private place where friends talk about what they watch and read. It is
shaped like a Discord server, with Aaru's calm: a few people, a few channels, and titles as the
thing being talked about.

**Layout.**
- **Desktop web and Mac:** four columns. `GroupRail` (monogram circles, an unread dot, a
  mention count, `+` to create), `ChannelList` (group name with its menu: invite, settings,
  mute mentions, leave; channels grouped by kind), the channel (`MessageList` with its composer), and
  `MemberList`, which folds away.
- **Tablet web and iPad:** the rail and channels share one sidebar or drawer.
- **iPhone and phone web:** a stack, groups → channels → chat. Members open as a sheet from the
  header.

**The channel.**
- The header carries the name, the topic, a quiet "Not end-to-end" chip and the member strip
  (`MemberStrip`: up to four faces and the count; a tap opens Members). Never hide the chip.
  The header and the kind's panel sit above the messages; nothing scrolls under them.
- Messages are flat rows, not bubbles. A run by one author within five minutes shares one
  name and monogram. Days get dividers, and a thin accent line marks where you stopped reading.
  Scroll stays pinned to the bottom, and "Jump to present" appears only while the newest
  message is off screen.
- Each kind has its own header. `title` shows the `TitleCard` and, for members who opted in,
  where they are. `shelf` shows the shared list. `watch` shows the `WatchPanel`. `text` shows
  only the topic.
- A message the reader is not caught up to sits under a `SpoilerVeil`: blurred, with "S2 · E5"
  and a tap to reveal. It never shows a spoiler by default.

**Composer.** One box, auto-growing. Enter sends and Shift+Enter adds a line. `@` suggests
members, with Aaru first, wearing the owl. A sent message appears at once, dimmed until
the server confirms, and gets a retry if it fails.

**Aaru in a group.** Aaru speaks only when tagged, as a member row with the medallion. While
it works, the owl breathes in its row ("Aaru is thinking…"), never bouncing dots. Its answer
is short text plus catalog cards (`TitleCard`, `CalendarRow`, `Shelf`). Every button on a card
acts for whoever taps it. Aaru never adds anything for the group on its own.

**Empty and first run.** No groups yet: one sentence, "Make a place to talk with friends,"
plus Create, plus any pending invites. A new group opens on `#general` with an invite prompt
in the channel.

### Recap (`RecapStory`, GAM-006a, pulled forward 2026-10-16)

Spotify Wrapped's shape, Aaru's calm. One full-screen card at a time: intro, time watched,
episodes with a month (or day) bar chart, the top title, the top five, what was finished, the
longest run of days, ratings, the first and last title, and a summary that shares an image.
A card with nothing to say is left out, and an empty period gets a sentence, not a story.
Backdrops cycle Ink, accent and Surface; type is the display face.

The Year in Review (GAM-006e, 2026-10-21) adds, for a year only: the biggest day after the
episodes chart; a soft glow of the top title's own poster behind it (blurred, on screen only);
the top three genres after the top five (a month gets this card too); where the time went by
kind; and a persona card before the summary, one of six words the server picks by rule from
the user's own numbers (The Binger, The Bookworm, The Anime Devotee, The Completionist, The
Explorer, The Steady One; copy is the owner's to approve). Year order: intro · time · episodes ·
biggest day · top · top five · genres · kinds · finished · run · ratings · bookends · persona ·
summary. The share image adds the top genre and the persona, stepping its type down a size past
five lines; still no posters.

"On repeat" (MUS-008, 2026-10-21) follows the top five, month or year, only when the period has
listens: the top artist large, "N plays · H hours", and that artist's three most played tracks.
The share image and the persona ignore music, and a period with listens but no library activity
still gets no story.

Motion rules (the first written ones; they hold for any later surface):
- Entrances only. Elements rise in once on a short stagger, numbers count up once, bars grow
  from the baseline once. Nothing loops, pulses or bounces after it lands.
- Cards advance on their own every 6 s; a hold pauses, a tap on the left third goes back.
  Keyboard: arrows, space, Esc.
- **Reduce Motion** (iOS setting, `prefers-reduced-motion` on the web): no count-up, no growth,
  no auto-advance; cards cross-fade and wait for a tap.
- The share image carries only the user's own numbers and the brand, no posters, so the web
  canvas and the Apple renderer draw the same card. Nothing is shared without a tap.

On the web, one component library, then performance:
- **shadcn-solid on Kobalte, every component (owner, 2026-10-21).** This reverses the
  2026-10-20 "native HTML first, Kobalte measured and dropped" rule. All 46 shadcn-solid
  components live as source in `aaru-client/src/components/ui` (Kobalte, plus corvu, embla,
  cmdk-solid, somoto, unovis and solid-table where the registry uses them) and are imported
  only through the `~/components/ui` barrel. One `cn` (`tailwind-merge` + `clsx`, in
  `~/lib/utils`), `cva`/`cx` as the registry ships them (`~/lib/cva`). shadcn's CSS variables
  are Aaru's tokens, so `bg-primary` is the accent and a menu's highlighted row is accent with
  on-accent text, the way a system menu highlights; Aaru's own looks (pill buttons at 44 pt,
  `quiet`/`ink`/`soft`, segment chips) are variants on those components.
- **Enter and exit from `tw-animate-css`.** Kobalte overlays animate with its
  `data-[expanded]:animate-in` / `data-[closed]:animate-out` classes. With reduced motion a
  global rule in `styles.css` turns every one of them off (and the components' transitions),
  so Kobalte unmounts at once. Page entrances stay CSS keyframes.
- **Measured (2026-10-21, gzip):** every page's shared JS 72.0 → 83.7 KB (+11.7), `/app`
  95.3 → 115.4, `/app_/week` 88.8 → 111.5, `/app_/settings` 75.4 → 95.5, `/app_/title/$id`
  88.3 → 125.4 (the heaviest, with Kobalte's ToggleGroup, Switch, Dialog and somoto), all JS
  247.5 → 291.5, CSS 13.9 → 25.2. Accepted by the owner. Without `"sideEffects"` in
  `package.json` the barrel did not tree-shake and every page carried 152 KB; keep it.
- **Motion only for what CSS cannot do:** an exit before an element leaves, siblings sliding
  into the gap (FLIP), direction-aware swaps, and one short scale pop when the user ticks an
  episode (never on load). Through `src/lib/motion.ts` on `motion/mini`, only `transform` and
  `opacity`, and nothing at all with reduced motion. Pages that only ask whether motion is
  reduced import `src/lib/reduced-motion.ts`, so they do not load `motion/mini`. Every
  animation follows a tap, so `motion/mini` is never preloaded: it loads when the browser is idle.
- `npm run size` holds every route to `size-budget.json` in CI.
- **One choice of a few is a radio group.** Every one-of-N switch (a view, a kind, a period, a
  layout, a status picker) is `Segmented` (`src/components/Segmented.tsx`, `pill` or `chip`) on
  shadcn-solid's SegmentedControl: "radio, 2 of 3", arrows move the choice, a second tap never
  clears it. There is no ToggleGroup; a real on/off is a Switch or a Checkbox.
- **Long screens filter, then page (LIB-005).** Library, Lists, a list and Discover carry
  `FilterField` (`src/components/Paged.tsx`) and show 20 at a time with `PageControls`
  (shadcn-solid Pagination, page in the URL). The filter searches every item the screen holds,
  never just the page; a new filter starts at page 1. Apple uses `.searchable` and shows 20 more
  as the end scrolls in (`Design/Paging.swift`).
- **Overlays play their exit.** A dialog, sheet or drawer takes `open` and stays mounted on its
  last value (`lastShown` in `src/lib/presence.ts`) while Kobalte plays the close, then the page
  lets it go. None is mounted only while open.
- **Raw controls are a lint error.** `button`, `input`, `select`, `textarea` and `dialog` come
  from the barrel. The one exception is the router's default error page, which spells out the
  primary button so every page's first load does not carry Kobalte and tailwind-merge; for the
  same reason `cardClass` sits in a module with no imports.
- **Measured after step 2 (2026-10-22, gzip, against `main` with its query cache):** shared
  77.4 → 79.1 KB, the landing page 86.0 → 88.7. A signed-in page's first load (shell included,
  cached across navigations): Home 99.1 → 156.7, Title 93.0 → 161.4, Calendar 92.2 → 140.1.
  The per-route table and the follow-ups are in `docs/audit/web.md`.

## 18. Navigation and Settings (owner, 2026-10-21; four tabs 2027-01-01)

Same names, same order, on every platform. Findings that led here and the work list for each
client: `docs/audit/ux.md`.

**Four tabs** (owner, 2027-01-01; FLD-002 to FLD-004): **Tonight · Library · Calendar · Explore**.
Every other page belongs to one of them or to the account menu, and nothing is more than one menu
away. This replaced six destinations and More (2026-10-21, 2026-10-25).

| Tab | Holds |
| --- | --- |
| Tonight | The Field (§1): Now playing, what is waiting for you, the capture box, the rows |
| Library | A **View** menu: Titles, Lists, Worlds, History. Titles has the kind selector |
| Calendar | Week, Month, Missed |
| Explore | Today, On air, Seasons, Groups. Today has the kind selector; Groups holds Groups, Friends and Board |

- **Kind selector.** One menu, the same words in the same order wherever it stands: All media, TV,
  Films, Anime, Sports, Books, Manga, Music. Books, manga, music and sports are as first-class as TV and
  films: in Explore, picking one opens its page. Sports is listed only while the server has it, and not
  in Library until the match diary gives it something to show there (FLD-012, FLD-014).
- **Owl and you.** The owl (the assistant) and your photo stand side by side on all four tabs, and no
  tab puts anything else there. The photo opens the **account menu**: Profile, Insights, Achievements,
  Recap, Settings, Sign out. A tab's own controls go in a row under the bar.
- **Search** covers the catalog from anywhere: the system's search tab on iPhone and iPad, a toolbar
  button and ⌘F on the Mac, a rail entry and ⌘K on the web.
- **Mentions** in Groups count on Explore, and again on its Groups part.
- **iPhone.** The system tab bar with the four, and Search as its own round button. Settings, Insights
  and the other account pages are sheets with Done.
- **Android.** A bar at the foot of a phone and a rail in a wider window, with the four. Search is a round-cornered
  button over the foot of Tonight and Explore. Lists, Worlds, History and the kind pages open over their tab, with
  Back. Groups is not built yet, so Explore has three parts, and the account menu has Settings and Sign out.
- **iPad and Mac.** The `sidebarAdaptable` tab view: a floating bar on iPad, or the sidebar, which adds
  "Your groups" and an account row at its foot. On the Mac, Settings is the Settings scene (⌘,) and
  nothing else, and a Go menu opens every page, ⌘1…⌘9 for the first nine.
- **Web.** One shell for every `/app` page; no page draws its own header or nav.
  - From 1024px, a 220px rail the user can fold to icons: the wordmark, Search, Ask Aaru, the four tabs,
    "Your groups" (folds, and remembers it), and the account row at the foot.
  - From 640px to that, the same rail as 72px of icons.
  - Under 640px, a top bar (wordmark, Search, owl, photo) and the four tabs on a bar at the foot.
  - Detail pages (a title, a list, an import, a channel) have a back link that names where you came from.

Addresses did not change with the names: Explore is still `/app/discover`, Tonight `/app`, and every
`aaru://` link and push opens what it did. The screen names the apps send the assistant did not change
either. `/app/history` is new; Settings → Your data keeps the same list.

**Names.** Calendar is the destination; Week, Month and Missed are its modes. The web URL is
`/app/calendar` (`/app/week` redirects). Tonight is the tab and "The Field" its page's heading (§1)
until FLD-011 redraws it. Recap opens from the account menu, Insights plays it ("Play as story"), Tonight offers it in
its window, Your data keeps the shortcuts. The listen log is **Listens** ("All listens ›" from
Insights, and Listens beside Albums on Explore's Music page), never "Music", which is the albums kind. An agent's plan is
"Waiting for you" on Home and "Request" when a push opens one. In groups, a `shelf` channel
reads **List** and a Room reads **Watch party**, or **Reading session** when its title is a book
or manga (ROOM-005): UI labels only, the stored kinds and code names stay `shelf` and `watch` /
Room (owner, 2026-10-21).

**Settings: eight pages, in this order.** Each is its own page; none scrolls into the next. A
new import source or connected app joins its page; it never gets a page of its own.

| # | Page | Web slug | Sections, in order |
| --- | --- | --- | --- |
| 1 | Account | `account` | Name and handle (one editor) · Favorites (a top 10 per kind, FAV-001) · Signed in with, Link Google · Aaru Plus (state; buy and manage on Apple only) · On this device: Appearance (System / Light / Dark) · Sign out |
| 2 | Friends & privacy | `friends` | Add a friend · Asking you · Waiting on · Friends · Blocked · Show my badges and level to friends · Join the weekly friends board (2026-10-22) · Location: Concerts near, Remove (only while concerts are on). Footer: "Friends find you by your exact handle. Nobody can search or browse for you, and your library stays private." |
| 3 | Notifications | `notifications` | New episodes · Mentions in groups · Group invites · Sports · this browser's alerts (web). Footer: "Requests from your connected agents always alert you." The switches are per account, so the Mac shows them too: "Alerts go to your iPhone and your browsers." |
| 4 | Import | `import` | Under way: imports still matching or waiting for a yes, only when there are any · Trakt · the other sources by what they hold, in `CLAUDE.md`'s import order inside each group (2026-12-23): Films and shows (Stremio history, IMDb, Letterboxd, Pogdesign CAT, Netflix, TV Time), Books (Goodreads, Kindle highlights), Anime and manga (MyAnimeList, AniList), Anything else (Any other CSV) · Music history (MUS-004): Last.fm, ListenBrainz (usernames), Spotify, YouTube (files), into the Music log · Imports (the jobs that are done; "No imports yet." when none). A listening import's page shows new, already in the log and left out, then Add N listens, then Undo this import |
| 5 | Connections | `connections` | Connect your AI assistant (the agents card): What can it do?, the guide link, the picker (Claude, Muse, Claude Code, Codex, Hermes, Gemini CLI, other MCP client, Browser extension) and live connections · Stremio: the addon, with "Import your Stremio history" linking to Import · MyAnimeList: connect, what goes over (status, episodes and score per season; only changes from now on, both ways, forward only; removals stay on the other side), "Connected as … · since …" and "Last read …", the entries removed on MyAnimeList that Aaru keeps, Reconnect when MAL stopped accepting Aaru (SCR-005, SCR-010, owner 2026-10-23) · Music: scrobblers, the last listen → Listens. One verb: Disconnect |
| 6 | Your data | `data` | AI data sharing: the disclosure and its switch (PRV-002) · Recaps: this year, last month, last year · History: every journaled action, newest first, by whom (you, an import, a connection), with Undo · Export: Everything (JSON), Library spreadsheet (CSV) |
| 7 | About | `about` | Wordmark, version, channel (Apple) · Credits · Privacy policy, About Aaru, Contact · Ask me to rate Aaru (Apple, on by default) |
| 8 | Delete account | `delete` | One sentence on what goes, a link to Your data → Export, **Delete account** in danger styling; confirm "Delete account?" with **Delete account and library** / Keep it |

Where each existing piece goes:

| Page | Web (`aaru-client/src`) | Apple (`aaru-ios/Aaru`) |
| --- | --- | --- |
| Account | `AccountPage`: `ProfileEditor` (handle and name), `FavoritesEditor` (kind chips, move up/down, remove, Add through `TitlePicker`), Signed in with + Link Google, Aaru Plus (`plusLine`), `AppearanceSection`, Sign out | `AccountSettings` first section; `PlusSection` + `PlusPaywall` (`Aaru/Plus`); `ProfileEditor` from `Social/ProfileEditor.swift`; Favorites under Handle on Friends & privacy opens `FavoritesEditor` (`Aaru/Profile`, drag to reorder, swipe to remove, Add through `TitlePickerSheet` fixed to the kind); `AppearancePicker` (off the Settings root and the Mac "General" pane) |
| Friends & privacy | `FriendsCard` (handle, the way to `/app/friends`, Show my library to friends); `ConcertPlaceSection`. The friend lists (`FriendsSection`, with `InviteFriends`) live on `/app/friends` | `FriendsPage` (`Social/FriendsView.swift`): handle, a Friends row that opens Friends (`router.showFriends()`), Show my library to friends; `ConcertPlaceSection`. The friend lists, invites and requests live on Friends (`FriendsScreen`), as on the web |
| Notifications | `NotificationsSection` | `NotificationsSection`, out of `AccountSettings`, on iOS and Mac |
| Import | `ImportsPage`: `TraktImport`, `StremioHistoryImport`, `FILE_SOURCES` tiles, `CatImport`, the AniList form, the jobs list → `/app/imports/$id`. Trakt returns to `/app/settings/import?trakt=` | `ImportsSettings` without `ExportDataSection`: `TraktSection`, the history section, `CATImportSheet`, `StremioHistoryImport`, the jobs → `ImportDetailView` |
| Connections | `ConnectionsSection`, `StremioSection`, `MusicSection` | `ConnectionsSection` (+ `ConnectionSetupView`, `BrowserExtensionView`), `StremioSection`, `MusicSection` (from `ConnectedAppsSettings`) |
| Your data | `_shell.app_.settings.data`: recap shortcuts, History (`/v1/actions`, Undo per action), Export | recap shortcuts (`RecapDeck`'s, now also in Library's menu); `ExportDataSection`; History (new) |
| About | `_shell.app_.settings.about`: wordmark, `Credits`, links | `AboutView` without the delete section, plus the "Ask me to rate Aaru" switch (`Aaru/Review`) |
| Delete account | `_shell.app_.settings.delete` with `ConfirmDialog` | `AboutView`'s delete section and dialog |

**Presentation.**

- **Web.** `/app/settings/<slug>` under the settings layout. A desktop sub-nav lists the eight,
  Delete account last after a divider in danger text; `/app/settings` redirects to `account`.
  A phone shows the list with one hint line per page and each page has "‹ Settings". Old slugs
  redirect: `imports` → `import`, `connected` → `connections`, `recaps` → `data`.
- **iPhone and iPad.** The system Settings shape: a grouped list of `NavigationLink`s, each
  symbol in a small tinted square. The account row on top (name, how you sign in) opens
  Account; then Friends & privacy (`person.2.fill`), Notifications (`bell.badge.fill`); then
  Import (`tray.and.arrow.down.fill`), Connections (`app.connected.to.app.below.fill`), Your data
  (`externaldrive.fill`); then About (`info`); then Delete account alone, its title in danger.
  `aaru://settings/<slug>` opens a page, so an empty state can send you to its fix.
- **Mac.** The Settings scene is a `TabView` of seven panes in the same order: Account, Friends
  & privacy, Notifications, Import, Connections, Your data, About. Delete account sits at the
  bottom of the Account pane under a divider; a pane holding one destructive button is not a
  Mac pane.

**What changed from the plan, and why.**
- iPhone kept five tabs on 2026-10-21 so the Groups badge stayed visible; on 2026-10-25 the
  owner chose a More tab instead, and on 2027-01-01 four tabs without one (above).
- Appearance had no page: it joins Account as "On this device", and the Mac "General" pane goes.
- "Concerts near" moves from Account to Friends & privacy → Location: it is the only place Aaru
  stores where you are.
- Connections also holds the Stremio addon and music scrobblers: they reach Aaru with a token,
  as agents do. Stremio *history* stays in Import.
- Insights leaves Settings for the sidebar. Your data keeps the recaps as shortcuts and gains
  History, which every "undo it from your history" line already promises. History (with Undo)
  and Remove from library on the title page are built in this pass on web and Apple (owner,
  2026-10-21).
- TV Time joins Import, in its `CLAUDE.md` place, when its import lands (separate PR, with a
  Bingers import).
- On the Mac, Delete account folds into Account and Settings leaves the sidebar.
- The web Calendar route follows its name.

**Apple, as built (audit, 2026-10-21, `docs/audit/apple.md`).**

- **Shell.** Replaced on 2027-01-01 by the four tabs above. `AppRouter.select(_:)` is the one way to go
  anywhere: `AppTab` names every page, `host` says which tab shows it, and each tab remembers its page. One catalog search sheet at the root, opened by each screen's Search button and ⌘F.
- **States.** A first load that fails shows `LoadFailedView` (the reason and Try again), never an
  empty state; an empty state shows only after a load succeeded. Panels above a group chat use
  the compact `PanelLoadFailed`. Later failures keep what is on screen and show the
  `ProblemBanner`, a button that dismisses.
- **History.** Your data → History: the journal newest first, who made each change (you, an
  import, a connection, Aaru), when, and Undo with a confirm; undone rows are struck through.
  An applied import or agent request links "See it in History" / "Open History".
- **Remove from library.** Library's context menu and the title room's More menu, confirmed:
  "Its status, rating, notes and progress go with it. You can undo this in Settings → Your
  data → History." Afterwards a ribbon offers "Undo in History".
- **Library.** On iPhone a Lists row tops the grid and the rows, and the toolbar has a Lists
  button. Layout reads Grid / Rows; More holds Insights, Listens and Recaps. A new account sees
  "Your library is empty" with Search and "Bring your history"; with filters on, "No titles
  match these filters" with Clear filters.
- **Lists.** A split view on iPad and Mac ("Choose a list" until one is picked), a stack at
  compact width. Deleting a list is confirmed. Members not in the library have an Add control
  (tap: Plan to …, hold: pick a status). The picker is titled "Add “X” to a list" and marks the
  lists that already hold it.
- **Calendar.** `CalendarEmptyState` on every view, with Clear filters when filters hide
  airings. The episode sheet has Done. On iPhone the Week / Month / Missed switch sits under
  the bar, which holds Today and the week arrows. On iPad, where the bar is shared with the
  tab bar, a row over the grid steps by week and day. The Mac's toolbar holds all five. Keys:
  ⌥⌘←/→ week, ⌘←/→ day or month, ⌘T today.
- **Home.** One empty headline, "Add something to see what's next", with Search, Browse
  Discover and "Bring your history". A new account sees no numbers: the last 7 days, the streak
  and level, and the counts wait until something is behind them, and the recap is offered only
  when it has something to play. With titles in the library but none planned, in progress or
  airing (an import of films seen), the headline is "What's next?" with Search and "Your
  library", and the import is not offered again (2026-12-23). Airing soon opens the episode sheet, with "Open show".
  One column below 760pt. The Live Activity item reads "Watching now…" here and in the title
  room's More menu, which also holds "Discuss in a group…" and "Remove from library…". Albums
  are not in Start watching.
- **Groups.** The `shelf` channel kind reads **List** (`list.bullet.rectangle.portrait`), the
  `watch` kind **Watch party**; code names stay. The shared list shows the channel header with
  "Not end-to-end", and the header's popover adds the `@aaru` line when the group has it.
  Discuss in a group lists every group: Open, Start (managers) or "An admin can start one."
  The owner's menu has "Leave group…", which explains handing the group on first. In the split
  view Members is always the inspector, open by default (owner 2026-11-14) and remembered once
  closed. Web shows the member column from 1280px wide.
- **Words.** One episode code, "S1 · E8"; "S01E05" only in the week grid's cells. Discover's
  credit is "Rows from" the providers on screen, and no error names a vendor. Listens is
  "Listens", linked as "All listens ›", with 7 days / 30 days / Year / All time and a
  "Connect a scrobbler" button when empty.

---

## AI data sharing (PRV-002, owner 2026-11-12)

Before anything of a user's goes to Aaru's AI provider, Aaru says what and to whom and gets a yes.
The rule is the server's (`ai_sharing_required`); the clients show one disclosure, the same words
everywhere, taken from `docs/privacy.md`:

> **Let Aaru use AI with your data?**
> The owl, capture and @aaru in groups are answered by an AI model from Anthropic. If you allow
> it, Aaru sends Anthropic:
> - What you ask Aaru, typed or spoken, with the screen you are on and your time zone, and the
>   files, pictures and long pastes you attach.
> - Text and pictures you send to capture.
> - What Aaru reads from your account to answer: titles in your library with their status,
>   progress and rating, your lists, stats, favorites, listens and followed sports.
> - In a group, your messages among a channel's last 30 when someone tags @aaru.
>
> Anthropic uses it to write Aaru's answer and does not train on it. Aaru does not sell it or use
> it for ads. If you don't allow it, these features stay off and the rest of Aaru works the same.
> You can change this in Settings. *Privacy policy*

Android's last sentence names its own place: "You can change this in Settings → Your data."

It never says more than the policy does. The two answers have equal weight: same size, side by
side, neither a faint link. It shows in three places and nowhere else, never on its own on opening
the app (the full-screen ask of 2026-11-12 was removed on 2026-12-23):

1. **The first run** (§0a, step 5): **Allow** / **Don't allow**, with the flow's Skip.
2. **In place**, when an AI surface is used without a yes (unanswered or declined): the owl's
   card on a question, a file or the microphone; capture on text or pictures (a link alone needs
   no ask: it is never sent); a group composer when the message tags @aaru. **Allow** / **Not
   now**. Allow carries on with what the user was doing; Not now leaves it unsent, the question
   or draft still in the box. The owl's History stays open either way, to read and delete chats.
   In a group only the tagger is asked, and nothing tells the others who has or has not allowed.
3. **Settings → Your data → AI data sharing**: the disclosure and a switch. Under it: "Turning
   this off stops Aaru sending anything new to Anthropic. Chats you already had stay until you
   delete them", pointing at "Delete my chats with Aaru" on the same page and the owl's History.

Declining leaves the rest of Aaru exactly as it was. The disclosure is app chrome; the agent
never emits it.

## Assistant (the owl card, ASK-009)

**The owl.** The owl's head sits in the top bar of every main screen, beside Search, and on title
pages (where the card is told which title is open). It shows only while the server has the
assistant on. Tap opens the card ready to type, with the keyboard up. Long press (0.4 s, with a
haptic on a phone) opens it listening, so the user can talk at once; with no mic permission or no
voice on the server it opens ready to type. On the Mac it is a click, and ⌘K (Ask Aaru, in the
menu bar and on an iPad keyboard) opens it. ⌘K with a card open closes it, as Spotlight does.

**The card.** A floating card (`.lift()`, the one floating layer) rising from the bottom over the
current screen, which dims. The content behind an open card is disabled: the card is the only
thing that takes input. Sheets and in-screen sheets close for it, or the card mounts above them
(a title opened from Search), so it never sits behind something that takes no input. The card
grows with the reply; swipe down, the close button or ⌘K dismisses it, and closing cancels the
turn (a write already applied stays journaled). Tapping a title card closes it and opens the
title. Under Reduce Motion the card fades in and out: no rise, no breathing.

**Mic states.** Listening (the field becomes "Listening…" and a level meter, which moves in steps
under Reduce Motion), then Reading what you said (the words go up once Aaru has read them), then
the answer. Silence says "I didn't catch that" and uploads nothing. Audio is held in a temp file
that is deleted when the recording ends, sent or not. With the mic denied typing still works and a
line opens Settings. Written replies are read aloud only after a spoken question, in the
language the user spoke, with an on-device voice; a mute button stops it and is remembered on the
device. On Android a voice that needs a network is never used, and leaving the app stops the microphone
and the reading.

**The undo ribbon.** A change Aaru applies to one item shows a ribbon in the card with Undo, which
reverts the library and the screen behind it together. A larger change is a Plan card with
Approve; its Undo toast also shows inside the card, not dimmed behind it.

**Files (ASK-010).** A paperclip beside the field picks photos or files; on the Mac and the web a
file can be dropped on the composer, and a picture pasted. A paste longer than a question
(4,000 characters, such as a whole ChatGPT answer) becomes a file instead of filling the field.
Each file is a chip above the field: its name, then what Aaru read it as ("a Letterboxd export
of 412 rows", "a picture"), or "Reading…" while the server checks it, with a remove button. A
file the server refuses leaves no chip and one muted line saying why. Up to five go with one
question, which may then be empty. The question bubble lists the files it carried. A reply
that made an import shows "Review the import".

**Roadmaps (ASK-011).** A reply that planned a list shows it in the card as a `RoadmapCard`: the
list's name, its numbered steps with a heading and a note, and under each the titles as Aaru
named them, with their year, their note ("#1-12"), Optional, and "side by side" for a pair. A
plain list is one step with no heading. One button, "Review and save", opens the import review,
where the titles are matched and nothing is added until the user approves; after approval the
review links to the saved list. The card never adds from a roadmap itself. Aaru's words above it
are a sentence or two: the list is not written out twice.

**Ask from Search (ASK-012, 2026-11-26, web, iPhone, iPad, Mac).** Search (web ⌘K, the Apple
search sheet) ends its results with one more row, "Ask Aaru: “the roadmap to watch Dune”", on
every scope and under "No results"; Discover's filter offers the same row when nothing on Discover
matches. It opens the card with the typed text as the question, exactly as typed: the row never
guesses what the text is, and a one-word query simply asks the owl about it. It shows only while
the assistant is available, and never while Search is picking a title for a list.

**Sources (ASK-004).** A reply that searched the web lists the pages it cites under its words,
as `ChatSources`: a small "Sources" label, then one line a page, its title as a link in the accent
colour and its site muted beside it, at most five, each opening in the browser. A page whose
address is not http or https is not shown. Sources are never read aloud, and the reply's words
carry no links of their own. History shows them the same way.

**Chats (ASK-011).** A chat continues for 15 minutes across openings of the card, on any screen.
The card's header has New chat, which empties the card and starts another, and History, which
lists the user's chats by the start of their first question and when they were last used. A tap
opens one with its turns, cards and roadmaps as they were, and the next question continues it;
each can be deleted there. Settings → Your data lists the same chats, deletes one, and Delete my
chats with Aaru (confirmed) empties them all and the open card with them. A chat picked in
Settings opens the card on it on the web; on iPhone and Mac, where Settings is a sheet or its own
window, it opens to read, and carrying on with it is the card's History. Chats are kept until
deleted. On iPhone and Mac the header's buttons are symbols: New chat (a pencil on a square) and
Chats (two bubbles), which becomes a back arrow while the list shows.

**Scores (ASK-011).** Asked how good a title is, Aaru gives the audience score from TMDB (films,
shows) or AniList (anime, manga), names that source, and may sum up what a few of its users
wrote. These are never called critics' reviews. With no score it says "I can't see that yet".

The card, owl, mic and composer are chrome and are never agent-emitted; replies carry only
components from the catalog below. Colours and type follow the Brand section.

**On Android (AND-061, 2027-01-01)** the card is a bottom sheet: Back, a swipe or a tap beside it closes it and
nothing under it, and turning the phone keeps it open with its answer coming. The owl stands in the same top bars,
whole and not only its head. A reply brings its titles, plan, list, change and pages as on the iPhone (AND-062). A title, an import
or History opens as a page once the card is closed, and what came of a tap is said in the card, because the app's toasts
are under the sheet. The mic (AND-063) and files (AND-064) work as on the iPhone; a file can also be dragged in from
another app, and a picture pasted or sent from the keyboard. Past chats (AND-065) open
from the card's Chats button and from Your data; Back closes the card also while they are listed.
Search, Discover's filter and Related hand the card a question as on the iPhone (AND-098). It is asked as the card
opens, without the keyboard. Before a yes to AI sharing it waits for one, and beside a file left in the card it waits
in the field, for the user to send.

The owl sits beside your photo on all four tabs (§18); on the web's rail it is the "Ask Aaru" row. ⌘J (Ctrl+J)
toggles the card, since ⌘K is Search. The card is a bottom drawer, as wide as the reading column.
Long press on the owl opens it listening; tap the mic again to send early, and silence sends on
its own. Enter sends, Shift+Enter starts a new line. A reply that made a capture or an
import shows "Review the import", which opens that import's review, on every client. Read aloud on the web uses only an
on-device browser voice (privacy).

## Component catalog the agent may emit

Build these as SwiftUI views. The model only returns their names and props.

| Component | Job |
| --- | --- |
| `TitleCard` | Add / status / owned / rating |
| `SeasonMap` | Episode heat + bulk tick |
| `PlanCard` | Preview of a mutation |
| `JobLedger` | Import or bulk progress |
| `TonightStrip` | 1–3 next actions |
| `Shelf` | Filtered library page |
| `CalendarMonth` | Your airings |
| `MatchTable` | Import reconciliation |
| `UndoRibbon` | Last agent write |
| `WeekGrid` | Seven-day airing grid, check in place (Phase 2) |
| `ContinueRow` | In-progress titles with time left (Phase 2) |
| `StartRow` | Wishlist titles with runtime (Phase 2) |
| `CalendarRow` | Next airings with relative badges (Phase 2) |
| `NowPlayingCard` | Current watch, progress, ends at (Phase 2) |
| `DiscoverRow` | Public provider rows to add from, not library items (DISC-001, 2026-10-20) |
| `UnfinishedRow` | Dropped or stalled items with a resume point (2026-10-20) |
| `StreakBar` | Current streak and week ticks (Phase 5) |
| `FriendStories` | Friends' watches today (Phase 4) |
| `BadgeShelf` | Earned badges (Phase 5) |
| `StatsPanel` | Insights: month, year or all-time numbers (GAM-006c, 2026-10-20) |
| `ProfilePanel` | Profile: all-time numbers from the library as it is (GAM-006b, 2026-10-22) |
| `RecapStory` | A month or year as a story (GAM-006a) |
| `WatchPanel` | Watch-together session in a group (was `RoomPanel`) |
| `ConversationView` | E2E conversation (Phase 6) |

`VIEWS.md` is the authoritative list, with props and the reason each one was added.

If the model wants something else, refuse and pick the nearest catalog piece. That keeps Aaru
looking like Aaru.

---

## Visual references (steal tone, not layout)

| Look at | Take this |
| --- | --- |
| Apple Music / TV | Up Next, now playing, huge artwork, almost no chrome |
| Letterboxd | Diary as a feeling, lists as identity |
| Serializd | Season/episode as the real unit |
| Things 3 / Craft | Calm density, one obvious compose box |
| Pogdesign CAT | Month-as-object, your shows only; the dense week grid with a check per cell |
| Trakt (web, 2025 redesign) | Continue / Start rows, time-left and "Finale" badges, streak bar, "Today" friend stories, now-playing card |
| MyAnimeList / AniDB | Profile stats as identity; anime as its own catalog with precise episode data |
| Sequel | Widget range, interactive mark-watched |
| Cursor / Copilot canvases | Plan → work → artifact, not chat log |
| Linear | Command palette as a peer of the mouse |

### Brand (owl poster, owner 2026-10-22)

The standard is the poster `docs/brand/source/owl-poster.png` ("Aaru Owl: Your stories. Your
world."). It supersedes the teal bird, the reeds and the heron. Every client follows it; when a
branch conflicts with main on a brand file (`design/tokens.json`, the generated tokens, colour
sets, brand assets), main wins.

- **Palette.** Night navy (`paper` dark `#0f1929`), silver-white ink, **ice blue** as the accent
  (the hologram's colour: actions, links, selection, focus) and **amber** for two things only
  (FLD-001, 2027-01-01): `live`, the dot beside a live clock or the word Live, and `gold`, the
  owl's glow and a badge's ring. Light mode is derived from it: silver-white paper, navy ink, a
  deeper blue that passes AA. Dark-first in the art; both follow the system unless the
  Appearance setting pins one.
- **Type.** The system sans for everything (SF Pro on Apple, `system-ui` on the web), headings
  set apart by weight and size. No bundled or serif faces. The wordmark is the poster's geometric
  "Aaru", used as artwork, never set in a font.
- **Mark and icon.** The A with the amber star and the swoosh. The app icon is that mark on
  night navy.
- **Mascot.** The white and amber robot owl, always on the `night` disc (the poster's sky, the
  same in both appearances, so the white owl reads). Its head on the same disc is the agent's
  mark (`OwlMark` on the web, `Image(.owlMark)` on Apple): it breathes slowly while Aaru works
  and holds still under Reduce Motion.
- **Where the owl lives (owner, 2026-10-23).** Signed-out surfaces, and in the app: beside
  "The Field" on Home, in screen-level empty states (`OwlEmpty` / `OwlUnavailableView`, never
  inside a picker, a filter result or a settings row), on errors, the 404 and the load-failed
  view, on the first run's opening screen (§0a), on the recap cover, on an earned badge. Never on a plan card, which an outside
  connection wrote.
- **Poses.** Standing (the poster's owl) by default; **curious** when nothing matches (search,
  the 404), **sleeping** when nothing airs or you are caught up, **celebrating** for a
  milestone (the badge reveal, the unlock summary). One owl, four poses: never a new
  character, and no pose is invented in code. Two motions, never both at once: the
  **breath** means Aaru is working; **idle** (a slow float and an amber glow behind the eyes) is
  the owl at rest, on Home and empty states only. Errors and recap cards stay still. Under
  Reduce Motion the owl never moves.
- **The owl in 3D (BRD-011, owner 2026-11-12: an experiment).** On the web (beta, and production
  since the owner saw the recoloured owl, 2026-11-12) and in the Apple app (every build, the App Store's included, owner 2026-11-13), the owl on the sign-in page and the Welcome screen is the 3D model,
  full-body and **off the `night` disc**: the one exception to the rule above, kept to those two
  screens until the owner's verdict. It is the standing owl at rest: a breath, a blink, a slow
  drift of the head, an amber pulse, and a look toward the pointer or a touch. Its lights are the
  `gold` and `accent` tokens, and the soft amber glow sits behind it in place of the disc. The
  still (without the disc) shows first and stays under Reduce Motion, Save-Data and Low Power
  Mode, and whenever the model cannot be drawn. **On the web that still is the 3D owl too**
  (owner, 2026-12-31): the model's own first frame, so the owl a visitor sees first is the one
  that starts to move. Never put the poster's owl there: it is a different drawing, and it
  changed in front of the visitor when the model arrived. The App Store build shows the still on the disc,
  as above, and so does every other screen. One more place on the web (owner, 2026-11-12): the landing page's hero, above the headline, where the same owl stands on its stack of
  books. It moves the same way and follows the same rules; where the model is not set, the hero
  has no owl. And one more on every client (owner, 2026-11-12): the first run's
  opening screen, where the 3D owl is **curious**: its head tilted, one ear flicking now and
  then, its eyes a little wider. It is the curious pose in motion, not a new pose; the curious
  still shows first and stays wherever the model cannot be drawn. Sleeping and celebrating have
  no motion yet.
- **Tagline.** "Your stories. Your world."
- **Enforced.** `.github/workflows/ci-brand.yml` runs `scripts/generate-tokens.mjs --check` and
  `scripts/brand-guard.sh`: no colour literals outside the generated tokens, no serif or bundled
  faces in any client.

Assets and how they are made: `docs/brand/README.md`. Colour tokens (`Paper`, `Surface`,
`Stone`, `Ink`, `Muted`, `Medallion`, `Night`, accent, `OnAccent`, `Gold`, `Line`,
`LineStrong`, `Scrim`, `OnScrim`, `Danger`) are generated into the asset catalogs,
`aaru-client/src/tokens.css`, the extension's popup and the PWA manifest's two colours from one
file, `design/tokens.json`. `live` is the same amber in both appearances and only ever fills a dot, never words: on white it
is 2.5:1. `gold` is darker by day, so words beside a live dot may use it (5:1). By night the hairlines (`line`, `line-strong`) are ice
blue, the poster's hologram edge, so a card separates from the page without a shadow; by day
they are navy ink. `scrim` is a navy veil in both appearances (over artwork, behind floating
layers) and `on-scrim` the light text on it. `medallion` is the silver disc under avatars and
kind marks; the owl sits on `night`. The marks and icons come from `docs/brand/owl_poster.py` (BRD-002), the owl
and its head from `docs/brand/owl_mascot.py` (BRD-003). The guard rejects the retired heron and
reed mark by name.

### Mindspace (visual language, 2026-10-21; palette and type replaced 2026-10-22)

Aaru is a constructed room for stories, lit at night: navy dark, ice-blue light.
Calm and editorial first; the uncanny is a texture, never an effect. No glitching or "broken
AI" UI.

- **One token source.** `design/tokens.json` holds every colour, light and dark, plus the
  pairs that must pass WCAG AA (4.5 text, 3 non-text). `scripts/generate-tokens.mjs` writes
  `aaru-client/src/tokens.css`, `src/lib/tokens.gen.ts`, the extension's popup tokens and badge
  values, and the colour sets in both Apple asset catalogs, and fails on a pair below AA; CI runs
  it with `--check`. A translucent token is checked as the colour it composites to. **Gold** and **live**
  (amber) are never an edge, a fill, a star, a slider or a progress bar: those are the accent, and
  where two accents would sit side by side (a finale beside a premiere) the second is ink. Text on an accent fill is **on-accent**, never white (2.4:1 on the dark
  accent). No pure black.
- **One scale source (2026-10-23).** The same file holds the radii (card 14, panel 14, field
  10, row 8, thumb 8, pill), the tint steps (tint 0.08, wash 0.15, ghost 0.25, half 0.5),
  the motion (fast 150, base 240, slow 420 ms; one ease-out curve, `cubic-bezier(0.2, 0.7,
  0.2, 1)`) and the 4 pt spacing grid (4, 8, 12, 16, 20, 24, 32, 40, 48). The generator
  writes them as `aaru-client/src/tokens.theme.css` (`rounded-card` … `rounded-pill`,
  Tailwind's `sm`…`xl` remapped to thumb/row/field/panel, `ease-aaru`), `--motion-*` and
  `--alpha-*` variables, `RADIUS`/`ALPHA`/`MOTION` in `tokens.gen.ts`, and
  `AaruRadius`/`AaruAlpha`/`AaruMotion`/`AaruSpace` in `Tokens.gen.swift` for the app and the
  widgets. A radius, tint, duration or padding outside the scale is a review comment. Apple
  corners are always `.continuous`. Web spacing is Tailwind's 4 px scale. Widgets read the same colour sets (their own catalog carries every role) and mark their glyph and title `widgetAccentable`, so the tinted Home Screen and vibrant Lock Screen modes still read.
- **Elevation.** Flat: Paper, Surface and Stone separate by tint and hairline, never by
  shadow. One `lift` (a line-strong ring and a soft navy shadow) belongs to layers that float:
  menus, popovers, dialogs, drawers, toasts, a dragged card. Gradients exist only as a glow
  (accent or gold, radial, fading to transparent) or a scrim. Never a gradient fill or gradient
  text, never glass by default.
- **Buttons and pills (FLD-001).** A button with words has the field radius; an icon button is round.
  A pill is a chip you choose or a small tag on art, and each client draws it in one place: `Pill`
  on Apple, `Segmented` / `chipClass` on the web, `ChoiceStrip` on Android. A view switch is a
  quiet Stone track with the choice raised on it.
- **Counts (FLD-001).** "1,908" in every region, tabular: `Int.numeral` on Apple, `numeral()` on
  Android, `toLocaleString('en')` on the web. Ratings, distances and dates keep the reader's own
  format.
- **Appearance.** System, Light or Dark, per device. The web keeps it in the `aaru_appearance`
  cookie and renders `<html data-theme>` on the server, so nothing flashes; Apple keeps it in
  `@AppStorage("appearance")` and applies `preferredColorScheme`. Widgets follow the system. The PWA manifest's two colours are the dark paper (an installed app's splash is one colour, so it is dark-first in both appearances); the browser's `theme-color` follows the paper.
- **Type.** The system sans. Titles and headings use `--font-display` on the web and
  `Font.aaruDisplay(_:)` on Apple (relative to a text style, so Dynamic Type scales it); widgets
  use `Font.widgetDisplay` for their one heading. Small uppercase eyebrows (tracked 1.5) over
  sections. Dates, `S·E` codes, counts and ratings use tabular figures. On the web the
  eyebrow is the `.eyebrow` class and nothing else (12 px, 600, 0.12 em; `text-2xs` for the
  smallest); the sizes are Tailwind's plus `text-2xs` (11 px, badges) and `text-md` (15 px,
  message bodies), never an arbitrary `text-[…]`; tracking is `tracking-tight` on display
  text, `tracking-wide` on shortcut hints, and the eyebrow's. Motion durations and the curve
  come from the motion tokens; the landing hero's 700 ms `rise` is the one longer entrance,
  and the signed-in app has no page-load choreography. Under Reduce Motion every transition
  is instant and every entrance is a cross-fade; only the loading spinner still turns.
- **Badges.** Premiere and new season are accent, Finale is ink, both under Paper text (the web's
  `accent` and `ink` badge tones). Gold never carries small text.
- **Texture, on the Field and the Title room only.** Two faint pinstripes of different pitch
  (the room's "code"; the Title room seeds them from the title id), film grain on the web, a
  blue daypart wash, strongest at night (`data-daypart`, set once before paint), and a hairline on
  the card whose art runs to its edge (`hairline` / `.hairline()`). All static: nothing animates.
  All gone under increased contrast, forced colours or Reduce Transparency. Every other screen
  is flat Paper with hairlines.
- **Agent presence.** Quiet: the owl's head on the night disc beside "Waiting for
  you" or an import that is matching, only while something is in progress, and still under Reduce
  Motion.

Research basis (2026-10-09): the user's screenshots of Trakt web home, Trakt "Today" stories
and the Pogdesign CAT weekly schedule, plus web research on tracker widgets and social
features. ScreensDesign was not used: its research tools need a Pro plan (DSN-001).

---

## Do not

- Make chat the only surface. Agents that only talk feel like support bots.
- Default to a 5-tab "Search / Movies / Shows / Books / Settings" movie app with an AI tab.
- Let the agent dump markdown tables of 400 titles. Emit a `Shelf`.
- Auto-write the library without a plan card on first-run imports.
- Copy ChatGPT's bubble stack. Aaru should feel like walking a field, not sitting in a ticket
  queue.
- Let an outside agent change the library without an approval inside Aaru. A push that says
  "done" instead of "may I" is the whole trust story, lost.
- Let capture skip the `MatchTable`. Extracted rows are guesses and are shown as guesses,
  even when there is only one.
- Ship social surfaces before the Phase 2 gate without a recorded owner's exception, or make
  any of them public by default. Private stays the default; friends are invited, never
  inferred. Groups have no invite links and no directory.
- Let Aaru speak in a group without being tagged, or blur a group message (server-visible)
  with a DM (end-to-end) in copy, icons or code.
- Build a global feed or a global leaderboard. Friends only.
- Award points for anything a user can undo and redo for profit. Points follow the ledger,
  not the tap.

---

## Next docs

- `VIEWS.md` — surfaces + component catalog, in build order.
- `ARCHITECTURE.md` §"Agent tools" maps each view to a server tool: `search_titles`,
  `read_library`, `plan_import`, `apply_library_patch`, `list_airs`. §"Outbound agent
  surfaces" covers App Intents, MCP, tokens, and remote approval.
- `docs/superpowers/specs/2026-09-07-agentic-surfaces-design.md` — why §11 and §12 exist and
  what they deliberately do not add.
