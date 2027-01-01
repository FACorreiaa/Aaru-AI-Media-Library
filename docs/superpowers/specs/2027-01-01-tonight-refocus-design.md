# Tonight refocus: design

Approved by the owner on 2027-01-01. The items are `FLD-001` to `FLD-022` in `BACKLOG.md`. Phase 1 is
ready to build. Each later phase gets its own short plan when it is reached, and each phase rewrites
its own part of `DESIGN.md`, `VIEWS.md` and `ARCHITECTURE.md` when it lands.

## Context

The owner wrote a brief, with mockups, for a sharper Aaru: four tabs (Tonight, Library, Calendar,
Explore), a Spoiler-Shield, one evening slate that mixes sport and episodes, a match diary, and Groups
in the same style. The brief began as a cut: TV, films, anime and sport only, and no chatbot. The
owner then changed that. Books, manga and music are equal to TV and films, the assistant stays behind
the owl, and **nothing live is removed**.

Most parts exist but are scattered. Missing altogether: hiding scores or stills, sport or films on the
calendar, an outbound `.ics`, runtime fit, logging a match, and polls.

**Open inputs from the owner:** the brief's text after "Your data stays readable & exportable
forever", and six of its eight sheets (Design System, iOS onboarding, both Android sheets, both web
sheets). Only iOS light and iOS dark arrived. A phase that needs a sheet asks for it first.

## Approaches considered

| Approach | Trade-off |
| --- | --- |
| **Reshape in phases, every page reachable after each merge (chosen)** | Slower to the full look. Beta stays whole and App Store fixes stay possible. |
| The brief's cut, with books, manga and music behind a flag | Fastest and sharpest, but takes live features from people who use them. |
| One large branch for all clients | One clean switch, but it would conflict with every other branch for weeks. |

## Decisions

| # | Decision | Replaces |
| --- | --- | --- |
| 1 | Four tabs, no More. iPhone Home becomes **Tonight** | HOME-001 (12-25), NAV-002, open item NAV-004 |
| 2 | Books, manga, music are first-class through one **kind selector** on Library and Explore. No `ENABLE_SECONDARY_MEDIA` flag | That part of the brief |
| 3 | Owl sits beside the avatar on all four tabs (left rail on web) and opens the assistant. It leaves other headers and date switchers | The brief's "no owl in headers"; BRD-004's owl beside "The Field" |
| 4 | Mascot stays the owl. "Marsh-Fennec / Aarun" in the brief means the owl | Confirms 12-22 |
| 5 | Club marks are Aaru's own: initials in a drawn shield, never a provider's badge | Confirms SPT-016 |
| 6 | Ratings stay 0 to 10 everywhere, matches included. No stars | Confirms LIB-009 |
| 7 | "For You" shows facts ("Sequel to Dune"), never a percentage | Narrows "nothing personalised" |
| 8 | Insights, Recap and badges open from the avatar; Friends and Board sit in Explore beside Groups | The brief's cut list |
| 9 | Amber only for live dots and mentions. The rating slider turns blue | Today's wider use of `gold` |
| 10 | A logged match is stored with its own snapshot, can be undone and is exported | "Sport events are never stored or journaled" |
| 11 | Calendar shows followed fixtures and dated films and albums, and has a private `.ics` link | Calendar is episodes only |
| 12 | Library tabs are Watching, Queue, Done. On hold sits inside Watching, Dropped is a filter in Done. Only the tabs change: status pickers still say Plan to watch, Watched and so on, and stored values stay | LIB-007's six tabs |
| 13 | Counts always use a comma (1,908), whatever the device's region | Today's region-based "1 908" |
| 14 | Public hubs: last, off, and only after moderation works | Confirms "friends-only" for now |
| 15 | Trial and lapsed states: design document only, no code. Selling waits for the three 12-29 conditions | Note: a read-only lapsed state also contradicts "the library stays free"; the owner settles that then |


To compare: `active_day` (OBS-001) before and after the new shell.

## Where everything goes

| Today | iPhone and Android phone | iPad, Mac, web |
| --- | --- | --- |
| Home, Waiting for you, capture, Now playing | Tonight (capture and requests become Quick Log) | Same, with a right rail |
| Library, Lists, Worlds, History | Library; a View menu picks Titles, Lists, Worlds or History | Same |
| Calendar | Calendar | Same |
| Discover (Today, On air, Seasons) | Explore: Today, For You, Coming, Groups. On air and Seasons move into Coming | Same |
| Books, Manga, Music, Sports pages, Concerts, Listens | Explore with that kind picked; your own items are in Library with that kind picked | Same |
| Groups, Friends, Board | Explore → Groups, with Groups, Friends, Board inside | Same, plus a collapsible "Your groups" in the rail |
| Insights, Recap, badges, Settings, sign out | Avatar menu | Avatar row at the foot of the rail |
| Search | Detached round button; FAB on Android | Rail entry, ⌘K |

In Library, **Sports** means: Watching = teams and leagues you follow, Queue = starred upcoming matches, Done = your match diary. A match never becomes a `library_items` row.

Only labels change. `AppTab` raw values (sent to the server as the chat hint), `/app/*` URLs, `aaru://` links and push links stay; old web paths redirect.

---

## Phase 1: Tokens and shell (FLD-001 to FLD-004)

**1a. Tokens** (`design/tokens.json`, then `scripts/generate-tokens.mjs` writes every client). Token names stay, values change by role:

| Token | Light | Dark | Note |
| --- | --- | --- | --- |
| `paper` | `#F2F5FA` | `#0F1929` | the brief's "canvas" |
| `surface` | `#FFFFFF` | `#16233A` | |
| `stone` | `#E7EBF1` | `#1E2F4A` | the brief's "surfaceMuted". Becomes *lighter* than cards in dark, so review every well, and repoint the dark `shadow`, which derives from it |
| `ink` / `muted` | `#16233A` / `#5A6B82` | `#E7EBF1` / `#8FA0B8` | all pass 4.5:1 |
| `accent` / `on-accent` | `#2E69AE` / `#FFFFFF` | `#6AAEEA` / `#0F1929` | |
| `live` (new) | `#E0904F` | `#E0904F` | dot only, always beside a word |
| `gold` | keep `#A35F1C` | `#E0904F` | for "LIVE TONIGHT" text: `#E0904F` on white is 2.5:1 and fails |

- Radii: card and panel 14, field and button 10, row and thumb 8.
- `night` equals the new dark `surface`, so the owl's disc gets a hairline ring or it vanishes on dark cards.
- System sans everywhere. Inter and Roboto Flex are not bundled: `scripts/brand-guard.sh` forbids it.
- One shared pill per client, replacing five or so private ones on Apple. Counts go through one formatter with tabular digits.

**1b. Shell**

- **Apple:** `Navigation/AppRouter.swift`, `MainTabs.swift`, `NavigationHelpers.swift` (owl and avatar as the only trailing items), `AaruCommands.swift`. Delete `MoreScreen.swift` and rewrite `GroupsStack.show`, which rebuilds the More path. Search becomes `Tab(role: .search)`. Update `AaruScreenshots/StoreScreenshots.swift`, which taps tabs by label.
- **Web:** `lib/shell/nav.ts`, `components/shell/AppShell.tsx`: 220px rail, 72px icons under 1024px, bottom bar under 640px (new).
- **Android:** `navigation/AppTab.kt`, `AaruShell.kt`, `Places.kt`, `MoreScreen.kt`. **Merge #431, #434, #435 and #436 (the assistant) first**: the first and third edit these same files, and the rest are stacked on them. More is the only way to sign out today, so the avatar menu lands in the same PR.
- **Every page keeps a way in from the first merge.** This phase also adds the plain entry points: the kind selector on Library and Explore (opening today's Books, Manga, Music and Sports pages), Groups, Friends and Board inside Explore, Library's View menu (Titles, Lists, Worlds, History), and the avatar menu. Phases 4 and 6 only restyle what is behind them.
- Until Phase 3, the Tonight tab shows today's Home under its new name.
- The owl long-press for voice and ⌘J stay.

Three PRs (tokens, Apple and web shell, Android shell). Each leaves a complete app, so App Store fixes stay possible; the suggestion is to release the new look only once Phase 3 is in.

## Phase 2: Spoiler-Shield (FLD-005, FLD-006)

The server enforces it. Hiding only on screen would still leak through VoiceOver, page source, pushes and the Live Activity.

- **Server:** migration for account settings (`hide_scores`, `hide_duration`, `hide_stills`), per show/team/league overrides, and remembered reveals. `GET/PUT /v1/me/spoiler-shield`, and a reveal call per match or episode.
- **Scores:** left out in `sportSideDTO` (`internal/httpapi/sports.go`), plus bouts, standings, clock and extra-time status. Also `internal/sports/alerts.go`: pushes say "Full time: Benfica vs. Sporting", and the Live Activity sends no score.
- **Episodes:** unwatched ones lose name, synopsis and still; clients draw the show's art with an eye-off mark. Airing pushes drop the episode name.
- **Shared match links** (`s.$code.tsx`, `lib/shares/model.ts`): score hidden until tapped, for everyone, and never in the link preview.
- **Messages:** today a "veiled" group or Board message still carries its full text (`GroupMessageDTO`, `board.go`, `realtime.go`). New clients name what they support in a request header (none exists today). They get no text until Reveal. Clients without the header keep today's behaviour, so nothing breaks for them, and that is removed once old versions age out.
- **Default:** off for existing accounts, offered in the first run. Older iPhone apps leave a missing score blank in match rows, but their Live Activity draws it as "0–0", which is wrong. So with the shield on, the match Live Activity starts only on devices whose app knows the shield.
- The assistant is told when the shield is on.
- **Clients:** a settings page, a quick switch in the web rail, per-entity switches on show, team and league pages.

## Phase 3: Tonight and Calendar (FLD-007 to FLD-011)

- **Slate:** `GET /v1/tonight/slate?tz=` built from `sports.Service` favorites and pins, `schedule`, and `tonight.Rank`. Returns fixtures, today's episodes, one fit suggestion, and a Continue queue over every kind.
- **Fit:** kick-off plus a fixed length per sport, then the first Continue item whose runtime is known. No runtime means no suggestion. No model call.
- **Calendar:** add fixtures, and films and albums through a new `titles.release_date` (only the year is stored now). An empty day shows Coming up next (3 to 5) and two backlog picks.
- **Feed:** private, revocable link, `GET /v1/calendar/feed/{token}.ics`; only a hash of the token is stored. Never holds scores or episode names. `docs/privacy.md` changes first. The route also needs adding to the open list in `internal/middleware/auth.go`.
- **Data fixes:**
  - Specials (season 0) reach Calendar and Tonight because `ScheduleCalendar` has no season filter. Keep them out of Tonight, label them "Special" on Calendar, and never "premiere".
  - Library reads "176 of 176 episodes · +1 special".
  - WWE's weekly shows (Raw and the like) exist both as TV shows and as sport events with no link. A small id table joins them: Sports in listings, shown once on the slate.
- **Quick Log:** today's capture and "Waiting for you" cards become one card with the owl, a plain summary and Approve. Larger plans still open their review.
- **Live bar** on web: today's followed match above the slate, with Reveal. No push.
- **Clients:** Apple `Home/*`, `Calendar/*`, `Week/WeekDayPager.swift`; web `_shell.app.tsx`, `_shell.app_.calendar.tsx`, new right rail; Android `feature/home`, `feature/calendar`.

## Phase 4: Library and Explore (FLD-012, FLD-013)

- Restyled kind selector, three tabs, grouped count, `?status=` links for on hold and dropped open the matching tab with its filter, one row per title: in-progress titles no longer appear as both a card and a row (`LibraryModel.swift:78`, `_shell.app_.library.tsx`, `LibraryShelf.kt`).
- Labels follow the kind: Reading, Queue, Done for books and manga.
- Explore: four sub-tabs, no "Filter Discover" field, one corner icon per poster, 2 columns on phones and 4 on desktop.
- For You: reuse `internal/catalog/onboarding_related.go`, `catalog_relations`, `catalog_credits` and Worlds. Every card states its fact; a title without one is not shown.

## Phase 5: Match diary and live cards (FLD-014, FLD-015)

- New table with its own snapshot (teams, league, date, venue, score), watched on TV or attended, rating 0 to 10, note, man of the match. Journaled with undo, in the export, never shown to friends.
- "24 watched this season". The "of 34" appears only if the provider gives the season's length.
- Live Activity and widgets follow the shield (`MatchLiveActivity.swift`). The "finished, tap to rate" card opens the title's rating; single episodes do not get ratings. Android live updates wait for the Firebase project (AND-040).

## Phase 6: Groups (FLD-016 to FLD-018)

- Kinds: `general` and `theories` are today's `text`; `episode` is a `title` channel with a required episode; `matchday` is new. A poll is a message in any channel, not a channel kind.
- **Trap:** installed Apple apps read the channel kind as a closed list (`@frozen enum ChannelKind`), so an unknown kind breaks the whole group. Serve new kinds only to clients whose header (Phase 2) names them.
- Locked channels: no preview, unread snippet or message text until watched or "Reveal anyway". Last-message previews do not exist yet and are added with this rule.
- Safety: report a specific message (today only a person can be reported), flag as spoiler, mute a person.
- The pasted TypeScript types guide the work; `openapi.yaml` stays the contract. `watch` and `shelf` channels stay.
- Clubs still wait for the four-week test. This gives them the episode lock, not the schedule.
- Android Groups is a first build (AND-080 to AND-085).

## Phase 7: First run (FLD-019, FLD-020)

- Import first, with Trakt, TV Time and Letterboxd on top and the other sources (books, manga, music) under "More sources". Then kinds and picks if starting fresh, Shield setup with leagues and clubs to follow, AI sharing, alerts.
- Accept `.zip` for TV Time and Letterboxd. `internal/upload` refuses archives today, so this needs strict limits on size, file count and nesting, CSV only, and a fuzz test.


---

## How each phase ships

1. Worktree off `origin/main`, draft PR at first push, handoff updated.
2. Server first, then the promote PR, then clients, because beta talks to production.
3. Apple and web together, Android after.
4. The owner is asked before every merge, promote and release. Each client phase asks for its sheet first.

## Verification

- **Every phase:** server `make generate`, `AARU_REQUIRE_DB=1 make test`, `golangci-lint run ./...`; web check, lint, typecheck, test, build, size; Apple build, `AaruTests`, `swiftlint --strict`; Android `spotlessCheck detekt :app:lintBetaDebug test`, with changed screenshots re-recorded and looked at.
- **Phase 1:** token generator `--check` and `brand-guard.sh` pass. Every row of "Where everything goes" is reachable on each client, old web URLs redirect, a push still opens its group. Checked in light, dark, large text and VoiceOver.
- **Phase 2:** server tests prove that with the shield on no score, clock or unwatched episode name appears in any API answer, push, Live Activity payload or share page, that clients with the new header get no veiled text, and that Reveal returns it for that one match only. By hand: search the web page's source for the score.
- **Phase 3:** tests for a match ending past midnight, missing runtime, no matches, time zones and specials. Subscribe to the feed in Apple and Google Calendar, then revoke it.
- **By hand:** the owner checks each phase on TestFlight and beta web.

## Later, and only on paper

### Public hubs (FLD-021)

A hub is a group anyone may join, tied to one show or league. It reverses "no public or discoverable
groups", so it needs, before any code: membership without friendship, a queue where reports of
strangers' posts are read and acted on, bans, rate limits on new accounts, and new answers in
`docs/privacy.md`, `docs/terms.md` and both stores' content ratings. It is announced to clients by the
server, as Sports is, and stays off until all of that works. An empty hub is worse than none, so it
also waits for enough people to fill one.

### Trial and lapsed (FLD-022)

The brief asks for 14 days of full access, then a read-only state with reading and export free
forever. Plus stays off sale until the three conditions in `BUSINESS.md` are met. Then these are open:

- "Read-only" contradicts "statistics, export and the library stay free" (2026-12-29).
- The web and Android have no way to buy.
- `entitlements` can already tell an expired account from one that never paid. Nothing else exists: no
  trial, no grace period.
- What a lapsed member of a group can still do. The brief says read, and keep the membership.

## Not in this design

Play-by-play or expected-goals statistics, a public feed, follower counts, a match percentage, club
badges from a provider, ratings for single episodes, and any bundled font.
