# Aaru views

Surfaces and the component catalog. `DESIGN.md` says what Aaru should feel like; this file
says what gets built, what each surface is allowed to emit, and which server routes back it.

Rules from `CLAUDE.md` bound everything here: private by default, catalog layer and library
layer stay separate, no vendor JSON across the API boundary, imports are one-way jobs. Social
surfaces are opt-in, friends-only, and wait for the Phase 2 gate, except where `BACKLOG.md`
records an owner's exception (groups, 2026-10-20).

---

> **Changing (owner, 2027-01-01).** The Tonight refocus (`FLD-001…022`, design in
> `docs/superpowers/specs/2027-01-01-tonight-refocus-design.md`) replaces the surfaces' places and adds
> the Slate, Quick Log, the Spoiler-Shield, the match diary and the calendar link.
> What is below is what is built today. Each item rewrites its part here when it lands.

## Surface map

Phases are the ones in `BACKLOG.md`: 0 Rails, 1 Basics, 2 Clients + widgets + imports,
3 Tracking, 4 Social, 5 Gamification, 6 Realtime / DMs / rooms, 7 Agent.

| Surface | Emits | Server routes | Phase · milestone |
| --- | --- | --- | --- |
| The Field (home) | iPhone and Android phone: `WatchingList`, `CalendarRow`, Reading and Listening rows, `NowPlayingCard` (HOME-001, `GET /v1/library/watching`). Wider and web: `ContinueRow`, `StartRow`, `CalendarRow`, `DiscoverRow`, Listening row (albums in progress, MUS-001), `NowPlayingCard`, `Shelf`, `JobLedger`, `UndoRibbon`; last-7-days strip (GAM-006d), status count chips, `UnfinishedRow`, list chips (2026-10-20), `TonightStrip` (server-ranked, client fallback, 2026-10-23) and the last import as a collapsed `JobLedger` (2026-10-21) (+ the agent's `TonightStrip` in 7, `StreakBar` in 5, `FriendStories` in 4) | `GET /v1/up-next` (with `counts`, `unfinished`), `GET /v1/calendar`, `GET /v1/discover`, `GET /v1/library/items`, `GET /v1/imports`, `GET /v1/me/stats?span=last7`, `GET /v1/lists`, `GET /v1/me/now-playing` (SCR-008), `GET /v1/tonight`, `POST /v1/tonight/{id}/feedback` | 2 · M7, DISC-001, APP-013 |
| Discover | Today: `DiscoverRow` per DISC-001 row, add with status or to a list; a filter turns the rows into one grid of matching titles, 20 to a page (LIB-005; Android draws what shows). On air: `OnAirGuide` (DISC-003). Seasons: `SeasonBrowser` (DISC-002). Shows, films and anime rows only (DISC-004) | `GET /v1/discover`, `GET /v1/discover/on-air`, `GET /v1/discover/season`, `POST /v1/library/items`, `POST /v1/lists/{id}/items` | 2 · DISC-001 / APP-012 (pulled forward 2026-10-20), DISC-002, MUS-003 (2026-10-21), MUS-010 (2026-10-24) |
| Books · Manga · Music | `KindPage` (web) / `KindScreen` (Apple): the kind's shelf (in progress, planned) then its `DiscoverRow`s by `kind`. Music adds Concerts: `ConcertList` (MUS-003, MUS-010) and Listens (Recent \| Top). Android: `KindScreen`, from More, with Concerts (`ConcertsPane`, no map) and Listens (`ListensPane`) | `GET /v1/library/items`, `GET /v1/discover`, `POST /v1/concerts/near`, `POST /v1/concerts/search`, `POST /v1/concerts/performers`, `GET /v1/concerts/artists`, `GET /v1/me/concert-place`, `GET /v1/me/listens`, `GET /v1/me/listens/top`, `POST /v1/library/items`, `POST /v1/lists/{id}/items` | 2 · NAV-001…002, DISC-004 (owner 2026-10-25) |
| Sports | none — a day bar (a month either side, a calendar to any day within a year, Today; SPT-011…012) over Favorites (the day's followed events by league, and on today each follow: live, next, last) and All (the day of the followed leagues by league, followed teams and fighters highlighted), then Tables (the followed leagues' standings, followed teams marked; SPT-006), event sheet with Where to watch, a team, player or league sheet (live, next, results, Follow; SPT-013), Star on the event (SPT-014), the match's league table folded, a card's results fight by fight (SPT-009), search to follow, first-run picks, the Sports switch offered once after the first follow that would alert (iPhone, web). On Android these are pages over More, without Share and the offer of alerts yet (AND-054). Sports only; the agent emits nothing here (SPT-003…004) | `GET /v1/sports/favorites`, `GET /v1/sports/schedule`, `GET /v1/sports/standings`, `GET /v1/sports/leagues/{id}/standings`, `GET /v1/sports/events/{id}`, `GET /v1/sports/entities/{kind}/{id}`, `GET /v1/sports/search`, `GET /v1/sports/suggested`, `/v1/me/sport-follows`, `/v1/me/sport-pins`, `/v1/me/sport-settings`, `GET`/`PUT /v1/me/notifications` | 2 · SPT (pulled forward 2026-10-24; tables and results 2026-12-14) |
| Insights | `StatsPanel` (7 days / 30 days / month / year / all time), then Music when the period has `stats.music`: listens and hours with their change, the top five artists / tracks / albums, "All listens" (MUS-008). A sidebar destination at the bottom on web, iPad and Mac; on iPhone from Home's Last 7 days and Library's More menu (DESIGN.md §18) | `GET /v1/me/stats?year&month` or `?span=all|last7|last30`, `GET /v1/me/listens/top?by&limit=5` | 2 · GAM-006c (pulled forward 2026-10-20), GAM-006d (2026-10-21), MUS-008 |
| Listens | none — Recent (listens under day headings: cover, track, artist · album, time; load more) and Top (7 days / 30 days / Year / all time × artists / tracks / albums, top 20). Side by side when wide, a Recent \| Top switch on a phone. An album row opens its title page when it can: on the web when the album is in the catalog, on Apple when it is in the library. Titled "Listens" (never "Music", the albums kind). From Library's More menu and Insights' "All listens" on both clients, and the last listen in Settings → Connections → Music. Not a destination (DESIGN.md §18) | `GET /v1/me/listens?before&limit`, `GET /v1/me/listens/top?by&span|year&tz&limit` | 2 · MUS-008 (owner exception 2026-10-21) |
| Lists | `Shelf` rendering a list's items: show status, next airing, library status and progress (LST-003). A list with steps (GRAPH-003) opens on `RoadmapSteps`, with Order (the editable list) a switch away. The index and each list have a filter and show 20 at a time (LIB-005) | `GET /v1/lists`, `GET /v1/lists/{id}` (`items`), `POST /v1/lists/{id}/items`, `POST /v1/library/items` (Add on a member not in the library) | 2 · APP-015: sidebar on web, iPad and Mac; on iPhone inside Library (a Lists row and toolbar button). Apple: a split view at regular width (DESIGN.md §18) |
| Week grid (Calendar's Week mode) | `WeekGrid` | `GET /v1/calendar?from&to`, `PUT .../episodes/{s}/{e}` | 2 · M7 |
| Composer | none — produces intent | agent tool layer | 7 · M13 |
| Intent preview | `PlanCard` | `POST .../plan` (dry run) | 7 · M13 |
| Work ledger | `JobLedger` | `GET /v1/imports/{id}` | 2 · M8 |
| Title page (not in the library) | none — poster, facts, synopsis, season count or tracklist, Add and Add to list (LIB-006), and `RelatedRow` (GRAPH-002). Opened from search and list members, and from a Discover card's quick look ("All details", web); a title in the library opens its Title room instead | `POST /v1/titles/resolve`, `POST /v1/library/items`, `POST /v1/lists/{id}/items` | 2 · LIB-006 (owner, 2026-10-24) |
| Title room | `TitleCard`, `SeasonMap`, episode sheet (+ friends watching in 4), `WhereToWatch` for a film, show or anime (CAT-014), `WorldStrip` opening `WorldMap` (GRAPH-007), `RelatedRow` with Graph opening `RelationGraph` (GRAPH-002), then `TitleTree` ("From here", GRAPH-005); for an album, a square cover and the tracklist instead of the season map (MUS-001); for a manga, chapter and volume in place of the season map (MNG-001); More menu: Discuss in a group…, Remove from library… (confirmed, undoable in History, UX-061); for a finished or caught-up title, Rewatch / Reread with its runs (LIB-008) | `GET /v1/titles/{id}`, `POST /v1/library/items/{id}/runs` (and `…/runs/{runId}` writes), `GET /v1/titles/{id}/watch`, `GET /v1/titles/{id}/world`, `GET /v1/titles/{id}/relations`, `GET /v1/titles/{id}/tree`, `PATCH /v1/library/items/{id}`, `DELETE /v1/library/items/{id}` | 2 · M7 |
| Tonight | `TonightStrip` | `GET /v1/tonight`, `POST /v1/tonight/{id}/feedback`, `PUT .../episodes/{s}/{e}`, `POST .../seasons/{s}/watched` | 7 · M13 (on the Field since 2026-10-21; server-ranked with a client fallback since 2026-10-23; season tick PROG-006, DESIGN.md §5; Mark watched and Open shown, the rest in "…" since 2026-10-28) |
| Shelf | `Shelf`; Remove from library in the item's context menu on Apple | `GET /v1/library/items` + saved query, `DELETE /v1/library/items/{id}` | 1–2 · M6 / M7 |
| Worlds | none — every World the user has a title in (GRAPH-007), those with something left first: a poster, the name, "5 of 11", the kinds, a bar, and what is next. A row opens `WorldMap` with its header, legend, `WorldShareCard` and "Add the rest". Opened from Library's More menu (Apple), the More tab (Android) and a Worlds link on Library (web, `/app/worlds`, map at `/app/world/$titleId`) | `GET /v1/me/worlds`, `GET /v1/titles/{id}/world`, `POST /v1/titles/{id}/world/plan` | 2 · GRAPH-007 (owner, 2026-11-17) |
| Library · Now | `NowCard` (Library, and Home's Reading row for books and manga; manga in Reading with "Read ch. N", MNG-001; the agent does not emit it — `TonightStrip` is its agent counterpart). Under the filters; the newest six per group with "Show all N" to the group's page (APP-018), anime backlog left out with a count line; hidden while a status is chosen (DESIGN.md, 2026-10-22) | the synced shelf; `PUT .../episodes/{s}/{e}`, `PATCH /v1/library/items/{id}` | 2 · APP-017 |
| Library · status tabs | none — `StatusTabs` under the kind chips: All · Watching · Plan to watch · On hold · Watched · Dropped, worded for the kind, each with its count; scrolls sideways on a phone. `?status=` on the web, `LibraryFilter.status` on Apple (LIB-007) | the synced shelf (`GET /v1/library/sync`): counts are taken from it, so they follow the kind and every mark | 2 · LIB-007 (owner, 2026-10-25) |
| Library · Now group | `NowCard` (Grid) and `NowRow` (List) with the Watching facts; "Keeping up", then the collapsed Backlog (untouched imports of every Watching kind, APP-019). Sort Recent / Airs next / A–Z, kind chips; Library only, the agent does not emit it | the synced shelf, `GET /v1/library/watching`; the same writes as Now | 2 · APP-018 |
| Catch-up calendar | `CalendarMonth` + agenda, the episode sheet, and Missed (aired, unwatched, last 4 weeks) | `GET /v1/calendar?from&to` (≤ 42 days), `PUT .../episodes/{s}/{e}` | 2 · M7, CAL-002 |
| Import studio | `MatchTable`, `PlanCard`, `JobLedger` | `POST /v1/imports/*`, unmatched triage (`POST /v1/imports/{id}/rows/{index}/resolve`) | 2 · M9 |
| Capture | `JobLedger`, `MatchTable`, `PlanCard` | `POST /v1/imports/capture` | 7 · M13; built 2026-10-23 on web, iPhone, iPad and Mac (AG-006): the Field's composer, the review on the import page, "Your capture" in Waiting for you |
| Aaru Plus | none — the paywall sheet (Apple) and Settings → Account's Plus section (both). The agent never opens it | `GET /v1/me/entitlement`, `POST /v1/billing/apple/transactions` | 7 · BIL-003/004, pulled forward 2026-10-22 (DESIGN.md §1) |
| Undo ribbon | `UndoRibbon` | action journal + undo endpoint | 1 · M4 |
| History (Settings → Your data) | none — journaled actions newest first, by whom (you, an import, a connection), Undo; an applied import or request links here (UX-060) | `GET /v1/actions`, `POST /v1/actions/{id}/undo` | 2 · DESIGN.md §9, §18 (2026-10-21) |
| Mac companion | sidebar + inspector over the same components; menu bar New List (⌘N), Search Titles (⌘F), Refresh (⌘R), Go ⌘1…⌘9, Settings scene panes (DESIGN.md §10) | same `/v1` | 2 · M7 |
| Web (`aaru-client`) | same components as SolidJS views | same `/v1` | 2 · WEB-001 |
| Widgets + Live Activity | widget renderings of `ContinueRow`, `CalendarRow`, `WeekGrid`, `NowPlayingCard`, Listening (MUS-001) (+ `StreakBar` in 5) | App Group snapshot; writes via App Intent → same `/v1` route as a tap. Android (AND-043): Glance widgets over what Home and the library keep, without `NowPlayingCard` (AND-086) | 2 · WID-* |
| Now playing | `NowPlayingCard` | check-in (2), `POST /v1/scrobble/*` (3); Stremio `player` events fill `watch_events`; `GET /v1/me/now-playing` reads them back, top of the Field (SCR-008, 2026-10-21); with tracks (`playing_now`) and YouTube videos, up to three items (SCR-009, 2026-10-22) | 2–3 |
| Settings | none — eight pages in this order: Account (photo, names, handle and email, favorites, sign-in, appearance on this device, sign out), Friends & privacy (handle, the way to Friends, Show my library to friends, Location: concerts near), Notifications, Import (Trakt, the history sources in `CLAUDE.md` order, the jobs), Connections (your AI assistant and the browser extension, Stremio addon, MyAnimeList, music scrobblers; on iPhone and iPad its row says "Ask your AI assistant about your library"), Your data (recaps, History, export), About, Delete account. Web `/app/settings/{account,friends,notifications,import,connections,data,about,delete}` with a sub-nav; iPhone and iPad a list of pages, opened on iPhone from the account button; Mac the Settings scene's seven panes, Delete account inside Account (DESIGN.md §18, supersedes the five groups of 2026-10-21) | `GET /v1/me`, `/v1/me/notifications`, `/v1/me/concert-place` (Concerts near, MUS-003), `/v1/concerts/places`, `/v1/imports`, `/v1/agent/tokens`, `/v1/actions`, `/v1/me/export`, `GET /v1/me/favorites`, `PUT /v1/me/favorites/{kind}` (FAV-001) | 2 · APP-007 |
| MyAnimeList (Settings) | none — a section of Settings → Connections, after Stremio: connect (web redirect, Apple `ASWebAuthenticationSession` to `aaru://settings/myanimelist`), three lines on what goes over, "Connected as … · since …" with "Last read …", "Removed on MyAnimeList" (entries MAL no longer lists, kept in Aaru) when any, Disconnect with a confirm, and a destructive notice with Reconnect when `needsReconnect`. Every client asks for a read-back when it opens or comes back to the front | `GET`/`DELETE /v1/connections/mal`, `POST /v1/connections/mal/connect`, `POST /v1/connections/mal/pull` | 3 · SCR-005, SCR-010 (owner 2026-10-23) |
| Stremio addon (Settings) | none — a section of Settings → Connections: connect, one-time install links, live links with last use, disconnect, and "Import your Stremio history" → Import (UX-025) | `GET`/`POST /v1/agent/tokens?for=stremio`, `DELETE /v1/agent/tokens/{id}` | 3 · SCR-003 (owner un-deferred 2026-10-19) |
| Agents (Settings) | none — a section of Settings → Connections titled "Connect your AI assistant": three example questions ("What can it do?", each a read-only tool) and a link to `/mcp`, then pick an agent (Claude, Muse, Claude Code, Codex, Hermes, Gemini CLI, other) or the browser extension, its setup steps, create a token shown once with the steps filled in (the extension connects itself), live connections with last use, disconnect (UX-024). Muse is setup only: its message (no token) to copy, or on Apple to send to a computer, and its token made as `other` and shown on its own (2026-12-17) | `GET`/`POST /v1/agent/tokens?for=mcp`, `?for=scrobble`, `GET /v1/agent/setup/{kind}`, `DELETE /v1/agent/tokens/{id}` | 7 · OUT-001/004 (owner pulled forward 2026-10-20); SCR-007 (2026-10-21) |
| Connect your AI assistant (public, web `/mcp`) | none — a static page: the Muse message, Claude's custom connector steps (OAuth, no token), the any-MCP-client URL + Bearer header block, links to Settings → Connections; linked from the landing page's footer and FAQ. No session, no tool counts | none | OUT-004 (2026-12-17) |
| Music scrobblers (Settings) | none — a section of Settings → Connections: the last listen, pick a scrobbler (Web Scrobbler, Pano Scrobbler, Navidrome, Jellyfin, other), connect, its steps from the server with values to copy and the token shown once, a wait for the first listen, live scrobblers with last use, disconnect | `GET`/`POST /v1/agent/tokens?for=music` (`scrobbler`), `GET /v1/me/listens?limit=1`, `DELETE /v1/agent/tokens/{id}` | 2 · MUS-007 (owner exception 2026-10-21) |
| Invite (the Friends section) | none — "Invite a friend" (optionally with a title picked from search), the share sheet, open invites with time left and Revoke | `GET`/`POST /v1/social/invites`, `DELETE /v1/social/invites/{code}`, `GET /v1/search` | 4 · SOC-002 (owner pulled forward 2026-10-21) |
| Invite letter | none — web `/i/{code}`, an `InviteSheet` in the apps (`feature/share` on Android): who sent it, the title it carries with an "Add to my Plan to watch" switch, a handle field when the friend has none, Join Aaru (signed out) or Add as a friend | `GET /v1/invites/{code}` (public), `POST /v1/social/invites/{code}/redeem`, `PUT /v1/me/profile` | 4 · SOC-002 (2026-10-21) |
| Share link page | none — web `/s/{code}`, a `SharePreviewView` sheet in the apps (`feature/share` on Android): one card per kind (title, match with the score up front, concert), "From {Name}" and the note only for the sender's friends, Add to Plan to watch / In your library · Open, Open in Sports, Tickets, "Add to my Aaru" through sign-in and back (`?add=1`), What is Aaru? | `GET /v1/shares/{code}` (public), `POST /v1/library/items` | SHR-002 (2026-10-28) |
| Share (sheet) | none — `ShareComposerSheet` in the apps; from a title, the catalog preview, a sports event sheet and a concert row: an optional note ("Only your friends see this note", 140 characters), Create link, then Share and Copy link | `POST /v1/shares` | SHR-002 (2026-10-28) |
| Shared roadmap page | none — web `/r/{code}`, `SharePreviewView` in the apps: a list's name and numbered steps with posters, notes, Optional and side-by-side marks, "From {Name}" for the owner's friends, one action "Track this in Aaru" (the import review; through sign-in and back, `?add=1`), Report this list (anyone, signed in or not), What is Aaru? | `GET /v1/shares/{code}` (public), `POST /v1/shares/{code}/plan`, `POST /v1/shares/{code}/report` (public) | SHR-003 (2026-12-29; built, unverified on a device) |
| Share a list (sheet) | none — on a list with steps only: what the link shows, Create link, Share, Copy link, Update link when the list changed, Stop sharing, how many titles are left out | `GET`/`PUT`/`DELETE /v1/lists/{id}/share` | SHR-003 (2026-12-29; built, unverified on a device) |
| Friends (`/app/friends` on the web; in Explore beside Groups on every client but Android, DESIGN.md §18) | none — opens on Board; `Board \| Lately`. On Apple it gains Board and the post screen (BOARD-003). Lately: friends' last two weeks, Invite, requests, friends, blocks | `GET /v1/activity`, `/v1/social/*` | 4 · SOC-003 minimal (owner 2026-10-21) |
| Board (the default view of Friends) | `PostComposer`, `PostCard` — Recent / Top this week, "Show older", owl empty states | `GET /v1/board`, `POST /v1/board/posts`, `PUT`/`DELETE …/upvote` | BOARD-002 (2026-10-23) |
| Post page (`/app/friends/posts/$postId`) | `PostCard` (standalone, with upvoter names), `CommentThread` — one level of replies, Reply, Edit / Delete / Report; Report and Block on someone else's post or comment | `GET`/`PATCH`/`DELETE /v1/board/posts/{id}`, `…/comments[/{cid}]` | BOARD-002 (2026-10-23) |
| From friends (on a title page) | `PostCard` ×5, "Write about this" opens Friends with `?title=` | `GET /v1/titles/{id}/posts` | BOARD-002 (2026-10-23) |
| Recommend | none — a sheet from a title (pick friends) or a friend's profile (find a title), with a note of up to 140 characters; the friend's "For you from friends" at the top of Friends adds it to Plan to watch or dismisses it | `POST /v1/social/recommendations`, `GET /v1/me/recommendations`, `POST …/{id}/add`, `DELETE …/{id}` | 4 · SOC-006 (2026-10-21) |
| Friend profile | none — shelf first: header with counts, Watching, You both (both want, both finished, they loved), Recently finished, `FavoritesRow` (FAV-001); only a name when they hide their library | `GET /v1/social/friends/{userId}/profile` | 4 · SOC-001/003 (2026-10-21) |
| Friend stories | `FriendStories` | friend activity route | 4 · SOC-003 |
| Recap | `RecapStory` | `GET /v1/me/stats` | 2 · GAM-006a (pulled forward 2026-10-16) |
| Profile and stats | `ProfilePanel`, `FavoritesRow` (FAV-001). From the medallion on Home (iOS sheet, web `/app/profile`) | `GET /v1/me/profile/stats`, `GET /v1/me/favorites` | 2 · GAM-006b (pulled forward 2026-10-22); 5 · GAM-004 |
| Edit profile | none — photo, first and last name, handle, email and "Friends can see my email", rows to Favorites and to Sports' Favorites. Web: Settings → Account's profile section; iPhone and Mac: a screen from the profile's "Edit profile" and Settings → Account | `GET /v1/me`, `PUT /v1/me/profile`, `PUT`/`DELETE /v1/me/avatar`, `PUT /v1/me/social-settings` | 4 · SOC-001b (pulled forward 2026-10-27) |
| Achievements (web `/app/achievements`; pushed on Apple from Home, Friends and Insights) | `StreakBar`, `BadgeShelf` — level, streak, badges by family with progress, hidden ones as "???", the points ledger | `GET /v1/me/progress`, `GET /v1/me/badges`, `POST /v1/me/badges/seen`, `GET /v1/me/points` | 5 · GAM-001…004 (owner pulled forward 2026-10-22) |
| Leaderboard (on Friends, "This week") | `Shelf`-like ranked list, friends only, opt-in | `GET /v1/social/leaderboard` | 5 · GAM-005 (2026-10-22) |
| Groups | `GroupRail`, `ChannelList`, `MessageList`, `MemberList`, `SpoilerVeil` (a `shelf` channel reads "List" and a Room "Watch party" in the UI); agent replies inside `MessageList` carry `TitleCard`, `CalendarRow`, `Shelf` | `/v1/groups/*`, `/v1/group-invites/*`, `/v1/realtime/ticket`, `/v1/ws` | 4 · GRP-001…GRP-012 (pulled forward 2026-10-20) |
| Watch channel | `WatchPanel` above the channel's `MessageList` | `/v1/groups/{id}/channels/{cid}/party` (`/ready`, `/start`, `/end`, `/watched`) + `/v1/ws` | 4 · GRP-009 (absorbs ROOM-001), ROOM-005 |
| Conversations | `ConversationView` | ciphertext message routes + `/v1/ws` | 6 · DM-* |
| Approvals | `PlanCard`, pinned at the top of Home ("Waiting for you") until The Field exists; a push opens one | `GET /v1/plans`, `GET /v1/plans/{id}`, `POST /v1/plans/{id}/approve`, `/deny` | 7 · OUT-004 (built 2026-10-20) |
| Shortcuts / App Intents | `TitleCard`, `TonightStrip` as intent snippets | agent tool layer | 7 · M14 |
| MCP | none — headless, no rendering | `POST /v1/mcp` | 7 · OUT-004 (built 2026-10-20) |
| Extension connect (web only) | none — "Connect {browser} to Aaru?", what it may do, Approve (enabled once the extension answers) / Not now; Connected / Not connected / not installed, with the store buttons | `POST /v1/agent/tokens` (`kind = browser`), `DELETE …/{id}` when the extension never took it | 3 · SCR-007 (2026-10-21) |
| OAuth consent (web only) | none — the app's name, the host it returns to, a name, Allow changes, Allow / Not now | `GET /v1/oauth/requests/{id}`, `POST …/approve`, `POST …/deny` | 7 · OUT-004 (built 2026-10-20) |

No surface gets a private endpoint. If a view needs data no route returns, add the route,
not a view-shaped one.

---

## Component catalog

The agent returns **component names and props only**. It never returns layout, HTML, or
markdown tables of library rows. If the model wants something outside this table, the host
refuses and substitutes the nearest catalog piece.

| Component | Job | Props (shape, not final signature) |
| --- | --- | --- |
| `TitleCard` | Add / status / owned / rating | `titleId` or `MediaRef`, `status`, `isOwned`, `rating` (0–10 in half points; none is not rated) |
| `SeasonMap` | Episode heat + bulk tick | `libraryItemId`, seasons (episode number, name, still, air time), watched set, `nextEpisode` |
| `PlanCard` | Preview of a mutation | `planId`, summary counts, per-op diff, autonomy setting |
| `JobLedger` | Import or bulk progress | `importJobId`, step rows (done / current / to do), `state`, `stats`, `rowsMatched` of `rowsTotal` on the matching step, unmatched count |
| `TonightStrip` | 1–3 next actions | ordered `libraryItemId` + reason + est. minutes |
| `Shelf` | Filtered library page | `shelfId` or inline query, result page, `isPinned` |
| `CalendarMonth` | Your airings, Stremio-style | month, Monday-start weeks, day → poster thumbs (two and "+N" on phones, three wider), selected day (a sheet on phones), agenda by date (or by channel, CAL-005) with poster rows that open the episode sheet (still, synopsis, network · time, badge, watched toggle, open show), filters (hide watched, premieres/finales, shows/anime); agent highlight string later |
| `MatchTable` | Import reconciliation | `importJobId`, three buckets: matched / needs eyes / unknown |
| `RoadmapSteps` | A list's steps (GRAPH-003), with Graph opening the list as a `RelationGraph` (GRAPH-004, `GET /v1/lists/{id}/graph`) | list id; numbered steps (heading, note), each title with its note, Optional, "Read side by side" for a pair, the caller's status and "Start here" (the first title not finished or dropped, optional ones skipped); the titles Aaru could not find as text under their step; titles added by hand last. Read-only: editing is the Order view's |
| `RoadmapCard` | A list Aaru planned in a chat, before review (ASK-011) | the components frame's `roadmap`: `listName`, steps (heading, note), each title as Aaru named it (title, type, year, author, note, Optional, pair) and `importId`. Read-only, with one action, "Review and save", which opens the import's `MatchTable`. It shows what was asked to be reviewed, never library state: no status, no Add button |
| `ChatSources` | The web pages a chat reply cites (ASK-004) | the components frame's `sources`: up to five, each `url` and `title`, in the order first cited. Read-only links out (http/https only), under the reply's words; never read aloud. The agent does not emit it: the server fills it from the answer's citations |
| `WhereToWatch` | Where a film, show or anime is watched in the device's country (CAT-014) | `titleId`, region from the device language; Stream, Rent and Buy groups of services (logo, name) in the provider's order, "All options" opening TMDB's page, the JustWatch credit. Absent when there is nothing to show or the read failed. App chrome: it links out and plays nothing, and the agent does not emit it |
| `RelatedRow` | A title's direct relations (GRAPH-002) | `titleId`; groups (Before, After, Based on, Adaptations, Main story, Side stories, Spin-offs, Other versions, Recaps, Related) of related titles, each with poster, name, year · format, the caller's status, "Start here"; Graph opens `RelationGraph`. Absent when nothing is related; a failed read says so with Try again. "Ask Aaru for more" opens the Assistant card with the question asked (app chrome, not catalog data) |
| `RelationGraph` | A title's relation graph, placed by the server (GRAPH-002) | `titleId`, `order` (release / story, the toggle only when `storyOrderAvailable`); nodes at `rank` (column) × `lane` (row, 0 the main chain), the main chain drawn solid in the accent, other relations dashed and labelled, the centre ringed, "Start here"; a title opens its page, Centre walks out from it; `partial` says some titles are still being found |
| `WorldStrip` | The World a title is part of (GRAPH-007), on its page | `titleId`; the World's name, "5 of 11", its kinds and a bar, opening `WorldMap`. Absent until the World is built and for a title with none. App chrome: the agent does not emit it |
| `WorldMap` | One story universe across every kind (GRAPH-007, `GET /v1/titles/{id}/world`) | the World as the server laid it out: a row per lane (books, manga, films, shows, anime, albums) with its own count, each lane's titles in order on a rail that is lit between two finished titles, a dashed rung where a link crosses lanes; a finished title is ticked, the one to go to says "Start here" and is ringed, each lane's next says "Next", a title not in the library is quieter, a side title smaller. A title opens its page. VoiceOver reads lane by lane, in order. Catalog data and the user's own marks: never a recommendation. App chrome |
| `WorldShareCard` | The user's path through a World as an image (GRAPH-007) | rendered on the device, 1080×1350: the World's name, the count, a row of dots per lane filled where finished. No posters, nothing uploaded, no link |
| `TitleTree` | "From here": where a title leads (GRAPH-005, `GET /v1/titles/{id}/tree`). App chrome for now: the agent does not emit it | `titleId`; the root and up to three branches (`director`, `creator`, `studio`, `author` or `artist`, then `series`, then `adaptation`), or five for a film or show, with `lead_actor` and `second_actor` after the person who made it and chips to narrow the person rows (GRAPH-006; one person's row at a time on iPhone), each a label and up to five titles with poster, year, the caller's status and `pick` (`next`, `best_known` with a star, `series`, `adaptation`); right-angle connectors; finished lit, in the library with its status, not in the library dimmed; a title opens its page; `partial` reads once more. Absent when there is no branch. Also opens in a dialog or sheet when a tap on the title page finishes the title |
| `UndoRibbon` | Last agent write | `actionId`, human summary, expiry, `isUndoable` |
| `WeekGrid` | Seven-day airing grid, check in place | week start, day → episode cells (`libraryItemId`, `EpisodeKey`, name, synopsis, network, local time or none when `airTimeKnown` is false, banner URL = `backdropUrl` → poster → tint, state: watched / premiere / new season / finale / today); Monday start; grouped by channel (CAL-005), one section per channel over the week with day · time on each row |
| `ContinueRow` | In-progress titles | ordered `libraryItemId`, next `EpisodeKey`, time left, remaining count + duration, `isFinale` |
| `WatchingList` | A phone's Home (HOME-001): what the user is watching, TV and anime apart | per section: ordered `libraryItemId`, next `EpisodeKey` and name, episodes left, new this week, next airing when up to date; `backlogCount` |
| `StartRow` | Wishlist titles you can start | ordered `libraryItemId`, runtime |
| `CalendarRow` | Next airings | episode refs + relative badge (`today` / `new` / `in N hours` / `in N days`) |
| `DiscoverRow` | Public catalog rows on Home and Discover (DISC-001) | row id + title, `CatalogHit`s (a `MediaRef` each) with `libraryItemId` when on the shelf, kind badge, date badge; each a `DiscoverCard` (poster, add or open; a title not on the shelf opens its catalog page, LIB-006; on Apple a tap on the + adds as planned, holding it offers a status or a list, DISC-005) |
| `ConcertList` | Concerts on Discover (MUS-003) | "Your artists on tour" and "Near <city>": ticket-stub date block, act, venue · city, distance · time, "Tickets ↗" out; radius 25/50/100 km, "Use my location", "Show more"; List/Map on Apple; "Search an artist" with Near <city> \| Anywhere, a performer to pick first or "All events matching …" (MUS-010) |
| `OnAirGuide` | This week's shows by channel on Discover (DISC-003) | channel name + "N shows", `CatalogHit` row with `libraryItemId`; per card the next episode ("S2 E5 · Thu 9:00 PM", day only when the time is unknown) and "Also on …" for the viewer's region with TMDB's watch link; `DiscoverCard` per show |
| `SeasonBrowser` | One season of public catalog titles on Discover (DISC-002) | season + year with steps either side, kind (anime, new shows, returning, movies), `CatalogHit` grid with `libraryItemId`, "Show more"; `DiscoverCard` per hit |
| `NowPlayingCard` | What plays now | Up to three `NowPlayingItem`s: kind (episode / movie / track / video), name, subtitle, service, art, progress, started at, ends at, `libraryItemId` for library titles. Rendered on iOS as the "Now playing" Live Activity (`NowPlayingActivityAttributes`, SCR-009); a check-in by hand still uses "Now watching" (`NowWatchingAttributes`, WID-005) |
| `UnfinishedRow` | Dropped or stalled items | ordered `libraryItemId`, reason (`dropped` / `stalled`), since, next `EpisodeKey` for shows |
| `StreakBar` | Streak and week ticks | current streak, longest, last 7 days (date, active), today done; level and points to next level beside it on Home |
| `FriendStories` | Friends' watches today | friend ids, per-friend ordered watch events |
| `BadgeShelf` | Badges, earned and in progress | badge ids, tier and max tier, earned at, hidden, progress (current / target); on a friend's profile earned only, never private ones |
| `ProfilePanel` | Profile | all-time time in days and hours, episodes, pages read, tiles per kind, time by kind, top eight genres, three most watched, networks, mean score and ratings histogram; undated ticks included; static (GAM-006b) |
| `CardMenu` | Library, Home cards (web) | ⋯, right-click or long press: "Mark show watched" / "Mark watched", Open. iOS uses the card's context menu (PROG-005) |
| `FilterField` / `PageControls` | Library, Lists, a list, Discover (app chrome; the agent does not emit them) | A filter over every item the screen holds, and 20 at a time: ‹ 1 2 3 … › on the web, more on scroll on Apple (LIB-005) |
| `StatusTabs` | Library (app chrome; the agent does not emit it) | All plus the five statuses in tab order (in progress, planned, on hold, finished, dropped), the kind's words, a count each, the chosen one filled. Web: shadcn-solid's SegmentedControl through `Segmented` as a sideways strip; Apple: capsule chips in a horizontal scroll (LIB-007) |
| `UndoToast` | Anywhere a bulk tap writes | "Marked N episodes · Undo", about six seconds, through `/v1/actions/{id}/undo` (PROG-005) |
| `FavoritesRow` | Profile, friend profile | a person's top 10 per kind (FAV-001): one numbered cover row per kind with titles, in library kind order; on your own, "Edit" to Settings → Account |
| `StatsPanel` | Insights | span (`last7` / `last30` / `month` / `year` / `all`), totals with an absolute change against `prior` on rolling spans, buckets, by kind, top titles, ratings distribution (10 bins, 1 to 10, and one for 0 before them when anything is rated 0), longest run; static. All-time numbers with undated ticks live on `ProfilePanel`. Music (MUS-008) sits under it on Insights |
| `RecapStory` | A month or year as a story | `year`, optional `month`; the deck is built on the device from `/v1/me/stats`. A year adds biggest day, genres, kinds and persona cards (GAM-006e); "On repeat" (top artist, plays · hours, top three tracks) after the top five when the period has listens (MUS-008) |
| `GroupRail` | The groups you are in | group ids, names, monogram, unread flag, mention count, selected group |
| `ChannelList` | A group's channels | group id, channels by kind (`text` / `title` / `watch` / `shelf`) with name, title poster for `title`, unread flag, mention count; `#general` first |
| `MessageList` | A channel's conversation and its composer | channel id, kind, "not end-to-end" label, messages (author or Aaru, body, `components`, reply, mentions, spoiler stamp, edited / deleted / from a blocked member), last-read marker, typing names; composer with `@` suggestions |
| `MemberList` | Who is in a group | members by role, Aaru as a member with its medallion, `share_progress` per member |
| `SpoilerVeil` | Hides a message the reader is not caught up to | message id, stamped `EpisodeKey`, reader's progress; tap to reveal |
| `WatchPanel` | Watch-together or read-together session in a `watch` channel (was `RoomPanel`) | channel id, title / episode, episode, chapter or page, joined members + drift, the "Mark it for me" switch, countdown from server time, reactions, state, what was marked with Undo, "Mark watched for me" for a member who switched it off (ROOM-005) |
| `ConversationView` | E2E conversation | `conversationId`, participants; message bodies decrypt on device only |

`PlanCard`, `JobLedger`, `MatchTable`, and `UndoRibbon` are the four that make agent writes
safe. None of them is optional decoration.

**`AgentPresence` is chrome, not a catalog component (2026-10-21).** The owl's head, breathing
slowly, beside a request waiting for the user or an import that is matching. The client shows
it from state it already has; the agent never emits it. Web `src/components/AgentPresence.tsx`,
Apple `Design/AgentPresence.swift`.

**The owl's empty state is chrome too (2026-10-23).** `OwlEmpty` (web, `components/Brand.tsx`)
and `OwlUnavailableView` (Apple, `Design/Owl.swift`) wrap a screen's existing empty copy and
actions with the idling owl. The agent never emits them.

**The first run is chrome too (ONB-001, 2026-11-09).** The kind cards, the poster pickers, the
favorites, "More from what you picked", the AI sharing question and the alerts screen
(DESIGN.md §0a) belong to the flow a new account sees once. The agent never emits them.

**The AI sharing disclosure is chrome too (PRV-002, 2026-11-12).** One component per client
(`AiSharingDisclosure` on the web, `AISharingDisclosure` on Apple) holds what Aaru sends its AI
provider and to whom. It is reused by the first-run screen, the in-place ask on the owl's card, capture and a group composer, and the
"AI data sharing" row under Settings → Your data (DESIGN.md "AI data sharing"). The agent never
emits it, and no agent or outside caller can answer it: the answer is the user's own tap.

**The catalog grows from nine to twenty, said out loud here (2026-10-09).** Phase 1.5 did not
grow it, and Capture, remote approval, Shortcuts, and MCP still render on the original nine.
The eleven new components add product, not agent reach, and each has a reason:

- `WeekGrid` (Phase 2) — the CAT week schedule is the one view users of that site ask for by
  name; `CalendarMonth` cannot show seven dense days.
- `ContinueRow`, `StartRow`, `CalendarRow` (Phase 2) — the Field needs concrete rows that work
  without the agent; these are Trakt's proven shapes.
- `NowPlayingCard` (Phase 2) — the same data drives the Live Activity; one renderer for both.
- `FriendStories` (Phase 4) — the only social read surface on Home.
- `StreakBar`, `BadgeShelf`, `StatsPanel` (Phase 5; the first two pulled forward 2026-10-22) —
  gamification has no home in the nine. The unlock toast and the top-tier card are chrome, not
  catalog components: the agent never emits them.
- `RoomPanel`, `ConversationView` (Phase 6) — realtime and E2E messaging are new objects.
  `RoomPanel` became `WatchPanel` on 2026-10-20, when rooms moved into groups.
- `RecapStory` (GAM-006a, the twenty-first, added 2026-10-16) — the Recap is a full-screen,
  tap-through story with a share image; no grid or row of the twenty can play a sequence. It is
  read-only, so the agent may open it ("show me my October") but it writes nothing.
- `DiscoverRow` (DISC-001, the twenty-second, added 2026-10-20) — a new account's Home had
  nothing to show; these are public catalog rows (trending, this season), the same for
  everyone. It is the only row of catalog hits rather than library items, so each card carries
  a `MediaRef` and adds through the same `POST /v1/library/items` a search hit uses (rule 6
  below); a hit the caller already has carries `libraryItemId` and opens the item. Home renders
  the rows, and the Discover tab/page (APP-012) shows the same rows as a destination; the agent
  does not emit them, since it would be recommending.
- `SeasonBrowser` (DISC-002, added 2026-10-21) — browsing a season by name needs steps through
  time and a kind switch, which a row of cards has no place for. The same public `CatalogHit`s
  and the same add path as `DiscoverRow`; the agent does not emit it either.
- `ConcertList` (MUS-003, added 2026-10-21) — concerts are dated events with a venue and a ticket
  link, not titles, so no title renderer fits. Read-only, linked out; the agent does not emit it.
- `UnfinishedRow` (2026-10-20, the twenty-third) — Unfinished business (`DESIGN.md` §1) had no
  renderer. It is `ContinueRow`'s shape over `dropped` and 30-day-stalled items. `StatsPanel`
  is pulled forward from Phase 5 as Insights (GAM-006c), with no new component.

- `GroupRail`, `ChannelList`, `MessageList`, `MemberList`, `SpoilerVeil` (GRP-004/005/007, the
  twenty-fourth to twenty-eighth, added 2026-10-20) — groups are a new object: a place where
  friends talk, with channels. No existing piece can hold a conversation (`ConversationView` is
  E2E and one-to-one), and a spoiler guard needs its own renderer so every surface veils the
  same way. The composer lives inside `MessageList`; it is not the agent's Composer surface.
  These are app chrome: the agent never emits them.

The agent may emit the read-only social components. It posts in a group channel only as a
reply to an explicit `@aaru` mention, and only with catalog components whose buttons are the
viewer's own taps. It never starts a thread, never sends a DM, and never sends a friend request,
an invite link, a group invite, a room invite, a reaction or a recommendation: those are user
acts with no agent write path. A
twenty-ninth component still needs a paragraph here.

---

## Shelf is not a List

These are different objects. Code must not collapse them.

| | **List** (`AaruList`) | **Shelf** (saved query) |
| --- | --- | --- |
| Domain term | Yes — `CLAUDE.md` domain language | View concept, not a domain noun |
| What it stores | Explicit membership rows | A query, no membership |
| Table | `lists`, `list_items` | `saved_queries` |
| Membership changes when | The user adds or removes an item | The library changes underneath it |
| Order | User-curated, stable | Derived from sort, unstable by design |
| Example | "Films to show Dad" | "Movies with no rating" |
| Routes | `/v1/lists`, `/v1/lists/{id}/items` | `GET /v1/library/items` + a stored filter |

`Shelf` (the component) can render either: a shelf's query result, or a list's items. That
shared renderer is exactly why the underlying objects must stay distinct in the model layer.

Rules:

- The agent must never write `list_items` when the user asked for a shelf. "Make a shelf of
  X" creates a saved query. "Make a list of X" creates an `AaruList` and materializes rows.
- Converting one to the other is a mutation. It needs a `PlanCard` first.
- A shelf is deterministic: same library state, same query, same rows. No agent ranking
  inside a shelf. Ranking belongs to `TonightStrip`, which is explicitly a suggestion.
- A shelf is not a filter preset in the UI layer. It is a named, persisted, pinnable artifact
  the agent can create and the user can rename or delete.

Wording that follows from this: the user "pins a shelf", "adds to a list". Do not write
"add to shelf" anywhere in UI copy or route names.

---

## Board components (app chrome)

`PostCard`, `PostComposer` and `CommentThread` (BOARD-002; `PostRow`, `PostComposer` and `CommentThread` on Apple, BOARD-003) are app chrome, like `Poster` or
`SpoilerVeil`'s host rows. They are not in the catalog above and the agent never emits them: a
Board post is written by a person, and `@aaru` on the Board waits for BOARD-004.

## Assistant card (app chrome)

The assistant card (ASK-009) and its owl entry, mic, composer, file chips (ASK-010), undo ribbon, New chat button and history list (ASK-011), and the "Ask Aaru" row in Search and Discover's filter (ASK-012) are app chrome,
like the Board components above. They are not in the catalog and the agent never emits them:
the chrome is the host's, and an answer fills the card only with components from the catalog
(`TitleCard`, `Shelf`, `PlanCard` and the rest). Android has the card, its owl and New chat (AND-061); a reply's
parts too (AND-062), and the microphone, the mute and holding the owl (AND-063), files (AND-064) and
the history list (AND-065).

## The owl in 3D (app chrome)

`Owl3D` on the web and `Owl3DView` on Apple (BRD-011) draw the 3D owl on the web's sign-in page and,
on Apple, on the Welcome screen. On the web's landing page `Owl3D` also draws the
owl on its books in the hero (`onBooks`). On the first run's opening screen both draw
the curious owl (`state="curious"`, `pose: .curious`). On the web the still under it (`OwlStill`) is
the model's own first frame, from `npm run owl:stills`. They are app chrome, like the assistant card: not
in the catalog and never emitted by the agent. The App Store build has them too (owner, 2026-11-13).

## Agent emission rules

1. **Catalog only.** Names from the component table above. Unknown name → host refuses.
2. **No invisible writes.** Any mutation crossing more than one library item goes through a
   `PlanCard`. First-run imports always do, regardless of size.
3. **Every write is journaled and undoable.** See `AUD-001` / `AUD-002` in `BACKLOG.md`.
4. **No bulk text.** More than ~10 titles in an answer is a `Shelf`, never prose or a table.
5. **Autonomy is a setting, not a vibe.** `ask me` / `fill empty only` / `overwrite if newer`
   is read from user config and shown on the `PlanCard`. The model does not choose it.
6. **Catalog data stays catalog data.** A `TitleCard` for a search hit carries a `MediaRef`,
   not a `libraryItemId`, until the user adds it.
7. **An outside caller is not a privileged caller.** An agent reaching Aaru over App Intents
   or MCP emits nothing — it gets tool results. Anything it wants to *change* beyond a single
   item becomes a `PlanCard` the user approves inside Aaru, labelled with the calling token's
   name. There is no route by which a caller approves its own plan. See X-009.

---

## Build order

Client work follows the server, per `CLAUDE.md`: table, then DTO, then screen.

0. **Phase 0 · Rails** — no views. CI, Xcode project, release lanes, infra.
1. **Phase 1 · M4** — action journal + undo endpoint land with library mutations, not after
   them.
2. **Phase 1 · M6** — `saved_queries` alongside lists, so the Shelf/List split exists in the
   schema from the start. `CAL-001` and `UPN-001` give the rows and the grid their data.
3. **Phase 2 · M7** — `TitleCard`, `SeasonMap`, `Shelf`, `UndoRibbon`, `ContinueRow`,
   `StartRow`, `CalendarRow`, `WeekGrid`, `NowPlayingCard` as plain SwiftUI views driven by
   direct user input, the same set in `aaru-client` (SolidJS), then widgets from the same
   snapshot. No agent yet. This proves the components before the model touches them.
4. **Phase 2 · M8/M9** — `JobLedger`, `MatchTable`, `CalendarMonth` with real import data.
   **Gate:** basics done. Nothing below starts before it.
5. **Phase 3** — `NowPlayingCard` fed by scrobbles. No new component.
6. **Phase 4** — `FriendStories`, friends watching on the Title room. Groups (pulled forward
   2026-10-20): `GroupRail`, `ChannelList`, `MessageList`, `MemberList` by hand first, then
   `SpoilerVeil` and `WatchPanel` with the channel kinds, then `@aaru` replies rendering
   `TitleCard`, `CalendarRow` and `Shelf` in `MessageList`.
7. **Phase 5** — `StreakBar`, `BadgeShelf`, streak widget (`StatsPanel` came early as
   Insights, 2026-10-20; Phase 5 adds genres and the profile).
8. **Phase 6** — `ConversationView` on the WebSocket gateway (`WatchPanel` shipped with groups).
9. **Phase 7 · M13** — composer, `PlanCard`, `TonightStrip`, and the tool layer
   (`search_titles`, `read_library`, `plan_import`, `apply_library_patch`, `list_airs`) on top
   of components that already work by hand. Then Capture, which is an import source reusing
   `JobLedger` / `MatchTable` / `PlanCard`, and the model provider behind it.
10. **Phase 7 · M14** — the outbound transports on the finished tool layer: App Intents first
    (no server work), then MCP with agent tokens and remote approval. `Approvals` renders a
    `PlanCard` a caller proposed; nothing new is drawn.

The order matters: every component must be usable without the agent before the agent is
allowed to emit it. That is what keeps a failed model call from producing a dead screen.

---

## Open

- ~~**Four tabs.**~~ Closed 2027-01-01 by the owner: DESIGN.md §18. Tonight · Library · Calendar ·
  Explore on every client, the rest inside them or the account menu. Supersedes the next entry's
  sidebar and tab bar.
- ~~**Navigation and Settings.**~~ Closed 2026-10-21 by the owner: DESIGN.md §18. Sidebar
  Home · Discover · Library · Calendar · Lists · Groups, then Insights and Settings; the iPhone
  tab bar keeps five (Lists moves into Library there); Settings in eight pages.
- ~~**M7 shell.**~~ Closed 2026-10-20, superseded 2026-10-21 by the entry above. The Field stays a vertical Home the composer lands on
  in M13, and the iPhone tab bar is capped at five destinations: Home · Discover · Library ·
  Calendar · Lists (sidebar on iPad and Mac, header links on web). Insights opens from Home's
  stats strip and next to Recap; it is not a tab. These are destinations, not the media-type
  tabs `DESIGN.md` "Do not" rules out.
- **Where `saved_queries` live.** Server-side (syncs across devices, agent can create them)
  vs client-side. Recommendation: server, because the agent creates them.
