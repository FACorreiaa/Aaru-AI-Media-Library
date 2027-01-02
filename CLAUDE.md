# Aaru

Aaru is a private-first media library and tracking app for movies, TV shows, anime, manga, books, and music albums. The name comes from the Egyptian Field of Reeds: a calm place where stories live. Social features (friends, activity, encrypted DMs, watch-together), gamification, and scrobbling are planned. They are scheduled in `BACKLOG.md` phases P3–P6 and do not start until the P2 gate ("basics done") is met.

This file is the working contract for anyone — human or agent — changing the repo.

## Product rules

- Aaru is the source of truth after import. Imports and scrobbles are one-way into Aaru. Pushes to Trakt, MAL, and AniList (P3) are one-way out and are never read back as a conflict source. Do not build two-way sync or a conflict engine. The one exception is MyAnimeList (SCR-010, owner 2026-10-23): Aaru reads a connected MAL list back through the import merge (forward only, Aaru wins ties, removals only listed). No conflict engine, and no other provider is read back.
- Private by default. A new account has no visible surface. Social is opt-in per user and friends-only; there is no global feed and no public profile page. Groups are friends-only too: no invite links, no public or discoverable groups.
- Group messages are server-visible and every channel says "not end-to-end". DMs are end-to-end and the server never reads them. Never blur the two.
- The catalog offers no adult works (CAT-023, owner 2026-11-13: the App Store age rating says none). A work its provider marks adult (AniList `isAdult`, TMDB `adult`, MyAnimeList `nsfw: black`) is in no search, row, graph or tree, and an import reports it as not matched. The rule lives in `aaru-server-v2/internal/catalog/adult.go`; a title already in a library stays.
- Catalog metadata and user library are different layers. Never treat TMDB/Trakt/Open Library/AniList payloads as the user’s library row.
- Every saved title must store external IDs when known: `tmdb`, `imdb`, `trakt`, `tvdb`, `isbn`, `anilist`, `mal`, `anidb`, `musicbrainz`.
- Pogdesign CAT is a minor on-ramp (show list + optional ICS), not a first-class sync target. No CAT scraping:
  the one request Aaru makes to pogdesign.co.uk is reading the user's own iCal export link, once, when they
  paste it (owner, 2026-10-21). Every CAT show is planned as `wishlist`; CAT's watched episodes do not come across.
- Do not mention or implement the tattoo-artist product in this repo.

## Stack

| Layer | Choice |
| --- | --- |
| API server | `aaru-server-v2`: Go, echo v5 (moved from v4 2026-11-06: GO-2026-6872 and 6875 are fixed only in v5); handlers generated (oapi-codegen strict server) from `aaru-server/Sources/AppAPI/openapi.yaml`. A 1:1 port of the Swift server, which is archived in `aaru-server/` (it keeps only the spec and the client generator); all server code goes in `aaru-server-v2`. Conventions in `aaru-server-v2/PORTING.md` |
| Shared code | `AaruCore` Swift package in `aaru-core/` (models, IDs, validation) for the Apple apps; the Go server holds the same rules in `aaru-server-v2/internal/core`. No HTTP client in either |
| API client (Apple) | `AaruAPI` Swift package in `aaru-api/`: the `/v1` client generated from the server's `openapi.yaml` and committed, plus session middleware. Regenerate with `scripts/generate-api-client.sh`; CI fails if stale |
| iOS + Mac | SwiftUI, one multiplatform target in `aaru-ios/`, plus one widget extension (iOS + macOS widgets, Live Activity, App Intents) |
| Android | `aaru-android/` (owner, 2026-11-24): Kotlin, Jetpack Compose on Material 3 themed on Aaru's tokens (no dynamic colour), MVVM with one-way data flow, Navigation 3, Hilt, Retrofit + OkHttp with a `/v1` client generated from `openapi.yaml` and committed (`./gradlew :core:api-generated:generateApi`; CI fails if stale), Room as a cache only. The same features and behaviour as the Apple app, built in milestones to a closed Play beta and then parity, then minimal Wear OS and Android TV apps. Signing in by email, the first run, Home, Discover, capture, Calendar, the Library tab, the pages of books, manga and music, lists, imports, search and title pages work; the plan and every `AND-` item are in `aaru-android/PLAN.md` |
| Web | `aaru-client/` — SolidJS + TanStack Start on Cloudflare Workers, a pure client of `/v1` with the same functionality as the Apple apps. Landing page + sign-in + the signed-in app in one Worker. API types generated from `openapi.yaml` (`npm run api:generate`). UI from shadcn-solid on Kobalte, every component as source in `src/components/ui` behind the `~/components/ui` barrel, themed on Aaru's tokens; animation through `motion/mini` via `src/lib/motion.ts` (DESIGN.md §17). No DB access, no business logic |
| Browser extension | `aaru-extension/` — WXT, one Manifest V3 source for Chrome and Firefox (SCR-007). Reads the player on Netflix, Disney+ and Prime Video, and YouTube videos for Now playing (SCR-009), and calls `/v1/scrobble/*` with a scrobble-only token. A client like the others: no rules of its own |
| Database | PostgreSQL through pgx and sqlc (queries in `internal/db/queries`), goose migrations after a baseline of the Swift server's 60 Fluent migrations; a StatefulSet on the `maat` cluster |
| Jobs | Workers inside the API process (`internal/httpapi/workers.go`), leasing rows with `FOR UPDATE SKIP LOCKED`: imports, hydration, sweeps, World builds |
| Catalog — video | TMDB (also trending, on the air, new shows, in theaters for Discover) |
| Catalog — anime | AniList GraphQL (with MAL ids); first-class from P1; this season + trending for Discover. While AniList is down, TMDB's Japanese animation stands in for search and Discover (CAT-021). AniDB's daily title dump adds alternate titles for matching only (CAT-022) |
| Catalog — relations | AniList `relations`, TMDB collections and Wikidata (Action API, CC0, no key, ids only) for a title's relation graph: sequels, prequels, side stories and adaptations across kinds, story order from numbered series; cached 30 days in `catalog_relations` (GRAPH-001). A World (GRAPH-007) is the same sources walked further, built by a worker and stored in `worlds`, `world_titles` and `world_keys` |
| Catalog — people | Who made a title and what else they made, for the title tree only (GRAPH-005): a film's director and a show's creator (TMDB), an anime's main studio and a manga's story author (AniList), a book's author (Open Library), an album's artist (MusicBrainz). Read by the provider's id, never by name; cached 30 days in `catalog_credits`. A film or show also names its first two billed actors (TMDB, GRAPH-006), and what else each had a part in |
| Catalog — air times | TVmaze (no key, CC BY-SA): exact air times and network for TMDB shows, and the next episode's time on Discover's On air (DISC-003); TMDB stays the episode source |
| Catalog — scores | TMDB vote average and the start of a few user reviews (films, shows), AniList average score (anime, manga), for the assistant's `title_scores` only: audience scores, credited, cached six hours in memory, never stored and never called critics' reviews (ASK-011) |
| Where to watch | TMDB `watch/providers` (JustWatch data, credited): flat-rate services per country on Discover's On air (DISC-003), and a film's or show's stream, rent and buy services on its title page (CAT-014, `GET /v1/titles/{id}/watch`, six hours in memory). The country comes from the device language, per request, never stored. Aaru links out to TMDB's page and plays nothing (owner, 2026-11-17) |
| Catalog — manga | AniList GraphQL, type MANGA (any format: manga, manhwa, manhua, one-shot, light novel), with MAL ids; no fallback while AniList is down (MNG-001, pulled forward 2026-10-23) |
| Catalog — books | Open Library (Google Books only if Open Library is insufficient); weekly trending for Discover; Classics, Science fiction, Science and Business rows from its subjects on the Books page (BOOK-002) |
| Catalog — music | MusicBrainz release groups (albums, EPs) and tracklists, Cover Art Archive covers; no key, 1 req/s with a contact User-Agent (MUS-001). ListenBrainz fresh releases + sitewide stats for Discover's New albums / Coming soon (MUS-002) |
| Catalog — sports | TheSportsDB (`THESPORTSDB_API_KEY`, premium, 100 req/min) behind `SportsListing`: leagues, teams, players, fixtures, 2-minute livescores, TV listings, league tables and card results for the Sports tab; alerts and a match Live Activity for followed teams and fighters behind the `sports` switch (SPT-006…009, owner 2026-12-14); off without the key (SPT-001) |
| Concerts | Ticketmaster Discovery API v2 (`TICKETMASTER_API_KEY`, free, 5,000 calls/day; Aaru stops at 4,500), behind `ConcertListing`; off without the key. Tickets link out (MUS-003) |
| Geocoding | Open-Meteo geocoding (no key, non-commercial) for the "Concerts near" city only (MUS-003) |
| User import — primary | Trakt OAuth; Stremio history by link code (one library read, then logout; key never stored) |
| User import — files | IMDb CSV, Letterboxd CSV, Goodreads CSV, a Kindle's `My Clippings.txt` (the books highlighted, never the highlights; BOOK-004), CAT show list / ICS file or iCal link, Netflix viewing activity CSV (one profile), TV Time export (its CSVs one at a time: Export my data or the GDPR export), MAL-format XML, anime or manga (MyAnimeList, Kitsu, AniList exports), AniList anime and manga lists by username, any other CSV read by its column names; `source=auto` detects the format |
| User import — music | Last.fm and ListenBrainz by username, Spotify extended streaming history, Google Takeout's YouTube and YouTube Music history (music only) into the listening log as import jobs undone by job (MUS-004). Never library rows, never in the import order |
| Scrobble — music | ListenBrainz's submit protocol at `/listenbrainz/1/` with music tokens only (MUS-005, owner 2026-10-21): Web Scrobbler, Pano Scrobbler, Navidrome, Jellyfin's plugin. No Spotify OAuth, no native Apple Music path |
| Scrobble (P3) | `POST /v1/scrobble/*` (Trakt-shaped, scrobble tokens only), the browser extension for Netflix / Disney+ / Prime Video (SCR-007, owner exception 2026-10-21), Plex + Jellyfin webhooks, Stremio addon (catalogs + `player`/`library` events, no `stream`; pulled forward 2026-10-19) |
| MyAnimeList sync | OAuth PKCE per user: anime progress pushed out (SCR-005) and the list read back on app open and every 6 h (SCR-010), the one two-way exception |
| Realtime | WebSocket gateway at `/v1/ws` inside `aaru-server-v2`; group envelopes first (GRP-006, pulled forward 2026-10-20), presence and DM delivery in P6. The web connects with a short-lived ticket because its session is cookie-only |
| Groups | Friends-only spaces with channels (`text`, `title`, `watch`, `shelf`) and `#general`. Server-visible messages in Postgres; `@aaru` replies through `ModelProviding` (pulled forward 2026-10-20), all in one `#ai-reply` text channel per group that the first mention makes (found by `is_agent_replies`, never by name; owner 2026-11-14) |
| Messaging (P6) | libsignal; server is a key directory + ciphertext mailbox only |
| Push | APNSwift, per-device environment; web push (VAPID, `swift-webpush`) to browsers. Airing alerts pulled into P2 (2026-10-15, web 2026-10-20); group mention and invite alerts with groups (GRP-012); the "Now watching" Live Activity pushed from scrobbles (push-to-start, update, end; SCR-008); sports alerts and the match Live Activity (SPT-007…008) |
| Deploy | API: GHCR image → promote PR in `~/Work/production/platform/infra` → ArgoCD on `maat` (`horus` namespace). Web: Wrangler to Workers. Android: Google Play (planned, AND-006) |
| Observability | Grafana Cloud through the cluster's Alloy: Prometheus `/metrics` on an internal port, logs, probes, an "Apps / Aaru" board. Sentry for errors only (server, web, Apple apps, extension; no tracing, no replay, no PII). PostHog for a few server-side product events only; no client analytics SDK. Every claim lives in `docs/privacy.md`, which changes first (owner, 2026-10-21) |
| User import — capture | Pasted text, an image, or a catalog link (TMDB, AniList, Open Library) as an import job (`source=capture`, AG-006, pulled forward 2026-10-22). Text (up to 100,000 characters, so a whole chat) and up to 5 images are read by one `ModelProviding` call and deleted once read; links are parsed by id and never fetched. `?kind=book` reads books only (BOOK-001). Text that asks for titles ("X-Men books in reading order") is answered with titles to review, and an order becomes a list on approve; the owl's `plan_title_list` makes the same job without a second model call (BOOK-003). 30 a day for every account, no monthly limit while Plus is off sale (BIL-005) |
| Agent model | Pluggable `model.Provider` in `aaru-server-v2` (`internal/model`, `internal/agent`). Anthropic default, user key supported, spend metered daily. Nothing of a user's goes to it until they allowed AI sharing (`internal/aisharing`, PRV-002): every caller asks `aisharing.Require` first |
| Transcription | The cluster's own Whisper (`http://whisper.horus.svc.cluster.local:8000/v1`, `Systran/faster-whisper-small`, auto-detected language) behind an OpenAI-compatible provider, as Norviq does; audio held in memory, never stored, no paid speech API (ASK-009) |
| Assistant | A card opened from the owl in the top bar, talk or type, on iPhone, Mac and web. A streaming chat turn in `aaru-server-v2` (`internal/agent/chat.go`) over `model.Provider`, reading only the signed-in user's own data and the catalog (and, with web search on, pages Anthropic's search returns), for films, shows, anime, manga, books, music, concerts, sport, art and the user's Aaru data (art and concerts added 2026-11-19); one item changes like a tap, a larger plan is a `PlanCard`. Free for every account; chats stored until deleted, one at a time or all, and read again from the card's History or Settings (`GET /v1/chats`, `GET`/`DELETE /v1/chats/{id}`); a chat continues for 15 minutes and New chat starts another (ASK-009, owner 2026-11-04; ASK-011, owner 2026-11-10). A roadmap, an order or a list of editions comes from what the model knows through `plan_title_list` and shows in the reply as a `RoadmapCard` (the components frame's `roadmap`), reviewed as an import before anything is added; a turn the scope gate marks as asking for a list gets more room (ASK-011). Web search through Anthropic's server tool, offered only on a turn the scope gate finds about media or art (films, shows, anime, manga, books, music, concerts, sport, art), with adult sites blocked (`catalog.AdultSites`, owner 2026-11-19), 3 a turn and 10 a day, its cited pages shown under the reply and never read aloud, and a turn that searched writes only plans (ASK-004, `ANTHROPIC_WEB_SEARCH`). Files and long pastes in the card (ASK-010, owner 2026-11-06): `POST /v1/chats/{id}/attachments`, kept an hour; pictures, PDFs and text go to the model, an export only as its format and first rows; `import_attachment` makes an import the user reviews; while a file is in the chat every write is a `PlanCard` |
| File check | `internal/upload`: every upload door (chat files, capture pictures, exports, listening histories) reads a file's bytes before anything else does. Magic numbers decide the kind; a name or Content-Type that disagrees is refused, as are programs, archives, Office containers, pictures past 40 MP, XML with a DOCTYPE, and PDFs with encryption or active content. No virus scanner (owner, 2026-11-06); `upload.Check` is where one would go (ASK-010) |
| Billing | Aaru Plus on StoreKit 2, bought in the Apple apps only (BIL-001…004, pulled forward 2026-10-22). The server verifies Apple's signed transactions and notifications itself (`internal/billing`, against Apple's root) and keeps the entitlement; the web shows it and sells nothing. No Stripe, no web checkout. Google Play Billing on Android is planned (owner, 2026-11-24; AND-094 with server work S6 in `aaru-android/PLAN.md`), built last; not started |
| Outbound agent access | App Intents in `aaru-ios`; MCP at `POST /v1/mcp` in `aaru-server-v2/internal/mcp`, with an OAuth front door (`internal/oauth`) so Claude can add Aaru as a custom connector. Not a second backend |

## Repo layout

```text
aaru/
  aaru-core/             # AaruCore: models, IDs, validation. Shared by the Apple apps
  aaru-api/              # AaruAPI: generated /v1 client for the Apple apps
  aaru-server-v2/        # The API (Go: echo, pgx, sqlc, goose)
  aaru-server/           # Archived Swift API: keeps openapi.yaml and the client generator only
  aaru-ios/              # SwiftUI iPhone + Mac + widget extension
  aaru-android/          # Kotlin + Jetpack Compose: phone and tablet, later Wear OS and TV (PLAN.md)
  aaru-client/           # SolidJS + TanStack Start on Workers: landing + the web app on /v1
  aaru-extension/        # Browser extension (Chrome + Firefox): scrobbles streaming sites
  README.md
  ARCHITECTURE.md
  DESIGN.md              # what Aaru feels like: surfaces, agentic rules
  VIEWS.md               # surfaces + component catalog the agent may emit
  BACKLOG.md
  BUSINESS.md            # moat + monetisation thinking. Notes, not a plan of record
  MARKETING.md           # earlier go-to-market plan; the current kit is marketing/
  marketing/             # marketing kit: strategy, features, brand, video playbook, prompts
  CLAUDE.md
```

Directory names are flat and lowercase. The Swift package inside `aaru-core/` is named
`AaruCore`; the directory is not.

Prefer one multiplatform SwiftUI app over two divergent clients. If split, they must share views through `AaruCore` + a thin UI module, not copy-paste.

## Commands

Do not invent new root targets without updating this file.

```bash
# Shared package
swift test --package-path aaru-core

# Apple API client (after any openapi.yaml change)
./scripts/generate-api-client.sh
swift test --package-path aaru-api

# Server (needs Postgres: cd aaru-server-v2 && docker compose up -d)
cd aaru-server-v2 && make generate        # after an openapi.yaml or query change
cd aaru-server-v2 && make test            # AARU_REQUIRE_DB=1 to fail instead of skip without Postgres
cd aaru-server-v2 && go run ./cmd/aaru
cd aaru-server-v2 && go run ./cmd/aaru --db-migrate
cd aaru-server-v2 && golangci-lint run ./...
cd aaru-server-v2 && make vuln            # known vulnerabilities in reachable code, as CI runs it
cd aaru-server-v2 && go test -run='^$' -fuzz=FuzzDetectAndParse -fuzztime=45s ./internal/imports   # fuzz one parser (one target per run)
cd aaru-server-v2 && go test -run='^$' -fuzz=FuzzCheck -fuzztime=45s ./internal/upload              # the upload file check
docker build -t aaru-server aaru-server-v2

# Web
cd aaru-client && npm run dev
cd aaru-client && npm run check && npm run lint && npm run typecheck
cd aaru-client && npm test
cd aaru-client && npm run api:generate   # after any openapi.yaml change
cd aaru-client && npm run tokens         # after any design/tokens.json change (web CSS + Apple colour sets)
cd aaru-client && npm run build && npm run size   # JS/CSS budget per route (size-budget.json)
cd aaru-client && npm run owl:stills -- <folder>   # after a change to the 3D owl's model, scene or pose; the folder holds the served .glb files

# Browser extension
cd aaru-extension && npm run check && npm run lint && npm run typecheck && npm test
cd aaru-extension && npm run build   # .output/chrome-mv3, .output/firefox-mv3; store submission by hand

# Android (JDK 21 and the Android SDK; sdk.dir in aaru-android/local.properties)
cd aaru-android && ./gradlew spotlessCheck detekt :app:lintBetaDebug test   # format, analysis, Lint, unit tests
cd aaru-android && ./gradlew :app:assembleDevDebug   # dev flavor: a local server at 10.0.2.2:8080
cd aaru-android && ./gradlew :core:api-generated:generateApi   # after any openapi.yaml change
cd aaru-android && ./gradlew spotlessApply           # rewrites files
cd aaru-android && ./scripts/update-dependencies.sh  # after any version change in libs.versions.toml: locks, checksums, licences, vulnerabilities

# Apple
xcodebuild build -project aaru-ios/Aaru.xcodeproj -scheme Aaru -destination 'generic/platform=iOS Simulator' CODE_SIGNING_ALLOWED=NO
xcodebuild test -project aaru-ios/Aaru.xcodeproj -scheme Aaru -destination 'platform=iOS Simulator,name=iPhone 17' CODE_SIGNING_ALLOWED=NO   # AaruTests: unit tests, no UI tests
cd aaru-ios && bundle exec fastlane beta   # TestFlight, iOS + macOS

# Format / lint
./scripts/lint.sh   # check only: swiftformat --lint, swiftlint, periphery (core, server, api)
swiftformat .       # rewrites files
```

Never run destructive DB commands against a non-local database.

## Release channels

One backend. **Beta is client-side only**, as in the other apps:

| Channel | Apple | Web | Android | API |
| --- | --- | --- | --- | --- |
| Beta | TestFlight, bundle id + `.beta`, scheme "Aaru Beta", fastlane `beta` on every merge to `main` | `env.staging` Worker in `wrangler.jsonc`, deployed on every merge to `main` | Play internal track, application id + `.beta`, on every merge to `main` (planned, AND-006) | production |
| Prod | App Store, fastlane `release` on manual dispatch | `wrangler.jsonc` Worker, manual dispatch | Google Play, manual dispatch (planned, AND-006) | production |

The API ships only through a merged promote PR in `~/Work/production/platform/infra`. Never
edit an app-local `*-infra/` copy. Push tokens carry their APNs environment so Beta and Prod
apps share one API. See `BACKLOG.md` REL-001…REL-006.

## Coding conventions

- Apple code: Swift 6 / strict concurrency. No unannotated escaping of `Sendable` boundaries.
- Server code: Go, `gofumpt`, `go vet` and `golangci-lint` clean; errors wrapped, never dropped; `safe.WithContext` for independent calls (a raw `errgroup` goroutine that panics takes the process down; lint refuses it).
- Rules shared by server and clients live in `AaruCore` (Apple) and `internal/core` (server); they must not diverge in meaning.
- API types are explicit `Codable` DTOs. Do not return raw TMDB/Trakt JSON to clients.
- Use structured concurrency (`async let`, task groups; `context` and `errgroup` in Go). Cancel in-flight work when the client disconnects.
- PostgreSQL access goes through one data layer (sqlc). No ad-hoc SQL in route handlers.
- Imports are jobs, not request-path work. An import endpoint enqueues and returns a job id.
- Image posters are referenced by catalog URLs. Do not download and host TMDB/Open Library artwork in MVP unless a legal/technical need appears.
- Secrets stay in environment / server config. Never commit API keys.
- **Brand** (owner, 2026-10-22): the owl poster is the standard (DESIGN.md "Brand"). Colours
  come only from `design/tokens.json` through the generated tokens (no hex, no `Color(red:)`), and
  every heading is the system sans (`--font-display`, `Font.aaruDisplay`); no serif or bundled
  faces. On a conflict with main in a brand file, take main's side. `ci-brand.yml` enforces it.
- **Owl in 3D** (BRD-011, owner 2026-11-12): an experiment on the sign-in page (beta and
  production web, owner 2026-11-12) and Welcome (every Apple build, the App Store's included, owner 2026-11-13). The landing page's hero has the owl on its books (`OWL_3D_BOOKS_MODEL_URL`), and the first run's opening screen the curious owl on every client (`OWL_3D_FIRST_RUN_MODEL_URL` on the web; production web has both since 2026-11-13). The web loads the model from `cdn.aaruapp.com` (`OWL_3D_MODEL_URL`; `docs/brand/cdn`) and
  imports `three` only inside `src/lib/owl3d/scene.ts`, lazily; the Apple app carries `Owl.usdz` in its bundle. The motion is
  `design/owl-motion.json`; the clients' copies must match it (`brand-guard.sh` checks).
- **Web UI rule** (owner, 2026-10-21): all web UI comes from shadcn-solid in
  `aaru-client/src/components/ui`, always imported through the barrel `~/components/ui`. A
  missing component is added from shadcn-solid's manual install into that folder (and the
  barrel), never hand-rolled and never a raw `button`/`input`/`select`/`textarea`/`dialog`.
  Aaru looks are variants on those components. `npm run lint` enforces it (oxlint the barrel
  import, ESLint the raw elements).

## Domain language

Use these words in code, APIs, and UI:

- **Title** — a movie, show, anime, manga, book, or album in the catalog
- **Library item** — a user’s relationship to a title
- **Status** — consumption only: `wishlist` | `in_progress` | `on_hold` | `finished` | `dropped`.
  These stored values never change; UI labels are per kind: films, shows and anime read Plan to
  watch / Watching / Watched / Dropped, books and manga Plan to read / Reading / Read / Dropped, albums
  Plan to listen / Listening / Listened / Dropped, no kind Planned / In progress / Finished /
  Dropped; `on_hold` reads On hold for every kind. On hold is paused on purpose (LIB-007, owner
  2026-10-25): left off Now, Up Next, Tonight, the week and airing alerts, counted in stats and
  status counts, and a new tick or reading position moves it back to `in_progress`. A show is
  `in_progress` only while something is left to watch or an episode has an air date ahead
  (PROG-008, owner 2026-12-25): fully watched and nothing dated is `finished`, running or not, and
  a dated new episode brings it back; a season with no episodes is not news
- **Album** — one MusicBrainz release group of type Album or EP: the tracked unit of music.
  Status, rating and notes only; its tracklist is catalog data, never ticked
- **Manga** — one AniList work of type MANGA (manga, manhwa, manhua, one-shot, light novel):
  `MediaType.manga`, never a book and never anime. Progress is the last chapter and volume read.
  MyAnimeList numbers manga apart from anime, so a MAL id is unique per kind
- **Concert** — one music event from the concert provider, near a place or by an artist of the
  user's albums (matched by MusicBrainz artist id, never by name). Catalog data linked out for
  tickets; Aaru sells nothing and stores no event past the cache. A position used to find
  concerts is rounded to two decimals and never stored; the saved "Concerts near" city is the
  only place kept, and the user removes it in Settings
- **Sport follow** — a league (or promotion: UFC, WWE), team or player a user follows in the
  Sports tab, by the provider's id (`sport_follows`). Sports-only: never the social sense of
  follow (there is none), never a Favorite, never shown to friends
- **Sport event** — one match, game or card from the sports provider. Catalog data for the Sports
  tab, kept no longer than the cache: never a Title, never a library item, never journaled. A
  pinned event's id and snapshot are the one exception, kept until 7 days after it starts; a match
  logged in the match diary (FLD-014) will be the second
- **Sport pin** — one sport event a user starred (SPT-014, owner 2026-12-19), by the provider's
  event id with a snapshot the server takes (name, league, sport, start), in
  `sport_event_pins`, 50 at most. It shows in Favorites on its day and alerts like a followed
  team's match or a followed promotion's card. Deleted 7 days after the event. The UI shows a
  star; never a Favorite (FAV-001), never shown to friends
- **Spoiler-Shield** — a user's choice to have scores, match length and unwatched episodes' names and
  stills held back (FLD-005, planned, owner 2027-01-01), for the account or for one show, team or
  league. The server leaves them out; a client never hides what it was sent. *Reveal* returns one
  match or episode. Not the veil on a friend's message, which the author's progress decides
- **Match diary** — the matches a user logged (FLD-014, planned): on TV or there, a rating, a note. Each
  entry keeps its own copy of the match, is an Action, and is never a library item or shown to friends
- **Slate** — today's followed matches and episodes on Tonight, with one title that fits after the match
  by its runtime (FLD-007, planned). Worked out from facts, never by the model
- **Quick Log** — the one card on Tonight for what waits on a yes: a capture, an import, a connection's
  request (FLD-011, planned). A label; the things in it keep their names
- **AI sharing** — a user's yes or no to Aaru sending their data to its AI provider (PRV-002,
  owner 2026-11-12): `unanswered` | `allowed` | `declined`, with when it was decided. Unanswered
  counts as no. The server refuses every path that would send a user's data to the model without
  it (403 `ai_sharing_required`: the assistant, chat files, a spoken question, a capture of text
  or pictures, tagging `@aaru`); in a group only the messages of members who allowed are sent,
  and nobody is shown who has or has not. The UI says "AI data sharing". Account data: not
  journaled, in the export
- **First run** — the once-only flow a new account sees before Home (ONB-001): kinds, picks with
  a status, favorites, the picks' related titles, AI sharing, alerts. "Bring your history instead"
  swaps the picks and related titles for the import, then favorites from what it landed. Skippable on every screen. Its picks
  are history (journal kind `onboarding`: undated, no points), and its suggestions are relation
  data, never recommendations
- **Rating** — 0 to 10 in half points, on a library item or a post (LIB-009, owner 2026-12-22). 0 is
  a score; not rated is no rating (null), and a source's 0 imports as not rated. Shown as "8.5/10",
  never as stars
- **Owned** — separate `isOwned` flag; do not overload status
- **Avatar** — a user's own photo, one square JPEG the device made (SOC-001b). It shows wherever
  their name shows to a signed-in account, with the monogram as the fallback; never on a route a
  signed-out caller reads, never across a block. Profile data: not journaled
- **Favorite** — one title in a user's ordered top 10 for a kind (film, show, anime, manga,
  book, album), any catalog title. Profile data shown on the profile: not a library write, not
  journaled, not a List
- **Progress** — episode ticks for TV; page/percentage optional for books
- **Run** — one rewatch or reread of a finished title, or of one in progress only because more is to
  come (LIB-008, owner 2026-12-19 and 2026-12-22): started and
  ticked over days, or logged in one tap. Never a status: the item's own never moves, and its first
  watch's ticks and position never change. A show's rewatch ticks its own episodes. The UI says
  "Rewatch" (films, shows, anime) or "Reread" (books, manga); albums have none
- **List** — user-curated collection of library items, stored as membership rows. A list the owl
  planned in stages carries *steps* (a roadmap, GRAPH-003, `list_roadmaps`): a heading and note per
  step, a note, Optional and a side-by-side pair per title, and the titles Aaru could not find as
  text. Steps sit beside membership, never in `list_items`; the list's order still rules inside a step
- **Shelf** — a *saved query* over library items (`saved_queries`), not membership. Shares a
  renderer with List; never shares a table. Users "pin a shelf" and "add to a list"
- **Backlog** — a film, show or anime in progress the user never touched in Aaru: status from an
  import (not set by hand) and no live tick (every Watching kind since APP-019, owner 2026-12-25;
  "Anime backlog" before). It stays `in_progress` but leaves Now, Up Next and Tonight for its group
  page. Not one: a show they had begun whose next episode aired after it was added, or is to come. Derived on the server (`inBacklog`), never stored, never a status (APP-018)
- **Action** — one journaled, undoable library write, whether the user or the agent made it
- **Import job** — one run of Trakt or a CSV/list ingest
- **Chat file** — one file attached to a chat with Aaru (ASK-010), or a paste too long to be a
  question. Kept an hour (`chat_attachments`), never a library write: `import_attachment` turns it
  into an import or a capture the user reviews. While one is in the chat, every write is a plan
- **Capture** — one-shot intake of pasted text, an image, or a URL, or a list Aaru named in a chat.
  It is an *import source*, not a subsystem: it produces a `MatchTable` then a `PlanCard`, and never
  writes unplanned
- **Assistant card** — the floating card the owl opens over the current screen: one chat with Aaru, typed or spoken, replies written (and read aloud after a spoken question). App chrome; the agent fills it with catalog components but never emits the card itself
- **Relation** — how one title stands to another in the catalog (GRAPH-001): `prequel` | `sequel` |
  `side_story` | `spin_off` | `adaptation` | `source` | `alternative` | `summary` | `parent` |
  `other`. Catalog data from AniList, TMDB collections and Wikidata, joined by id, never by name;
  never a library write and never a recommendation. The *main chain* is prequels and sequels in one
  medium; "Start here" is its first title the user has not finished or dropped
- **World** — one story universe across every kind (GRAPH-007, owner 2026-11-17): the titles the
  relation graph joins through sequels, side stories, spin-offs and adaptations, never another
  version, a recap or "other". Up to 60 titles within 4 hops of its first-released title, which
  names it; a larger universe is cut nearest that title and says so. Drawn with a *lane* per kind
  (book, manga, film, show, anime, album), the user's own marks on it, and a count that includes
  side titles. Built in the background and stored; a title related to nothing has no World. This
  one surface supersedes "never the whole franchise" (2026-11-06), which still bounds the title
  page's graph. Catalog data like a Relation, joined by id and never by name: never a library
  write, never a recommendation, never "for you"
- **Title tree** — where one title leads (GRAPH-005, owner 2026-11-11): the title as the root and
  up to three *branches* of up to five titles: the person who made it (director, creator, studio,
  author, artist), the series, and its adaptations. A film or show has two more person branches,
  its lead and second actor by the provider's billing (GRAPH-006), and the clients narrow the
  person rows with chips; an iPhone shows one person's row at a time. A person's branch is what they made next, then their two *best
  known* by the provider's own count, the same for every user. The UI says "From here". Catalog
  data like a Relation: never a library write, never a recommendation, never "for you"
- **Discover** — provider-curated public rows (DISC-001: trending, on the air, new shows, in
  theaters, this season's anime, trending books; MUS-002: new albums, albums coming soon), the
  same for every user, plus the On air view (DISC-003): the week's airings by channel. Each row
  says its kind (DISC-004): the Discover page shows shows, films and anime; the Books, Manga and
  Music pages show their own rows under the user's shelf, and Music holds Concerts. Home shows
  three rows, picked by the kinds the user keeps (2026-10-28), never a row marked `kindPageOnly`
  (Books' subject rows, BOOK-002). Catalog data like search, never a
  recommendation
- **Agent token** — a per-user, scoped, revocable credential an outside agent uses to reach
  Aaru's tool layer. Not an API key for a third-party developer
- **Approval** — the user's yes to a plan an agent proposed. Approval happens inside Aaru; no
  caller approves its own plan
- **Watch event** — one scrobble (start/pause/stop with progress) from a player. A matched one
  makes its film or show Watching (added, or moved from Plan to watch or On hold; never from
  Watched or Dropped; SCR-012, owner 2026-12-28); only a stop at 80% or more ticks progress
- **Play** — a track (a scrobbler's `playing_now`) or a YouTube video a player reports that is
  not a Title (SCR-009). It lives only while it plays, is never a watch event, and never ticks
  anything. It exists for Now playing. A music video (a `- Topic` channel's) heard past half or
  4 minutes also makes one listen (SCR-011); the play itself is still never stored
- **Listen** — one play of a track a music scrobbler sent (MUS-005) or a history import brought
  in (MUS-004). Append-only and never a library write; the same play sent twice is kept once. An
  imported listen counts on its own day in Insights and the Recap, earns no points, and counts
  toward music badges
- **Friend** — a mutual, accepted connection. There is no one-way follow
- **Invite** — a one-use link (`aaruapp.com/i/{code}`, 14 days) that makes whoever opens it the
  sender's friend, optionally carrying one title to watch together. Friend invites only: groups
  have no invite links
- **Share link** — a public, reusable link (`aaruapp.com/s/{code}`) to one title, sport event or
  concert (SHR-002). Anyone can open it; only the sender's friends see who sent it and the note.
  Not an Invite (no friendship) and not a Recommendation (no inbox)
- **Shared roadmap** — a public link (`aaruapp.com/r/{code}`) to a copy of one list with steps
  (SHR-003, owner 2026-12-29): its name, steps, notes and titles, never a status, a rating or, except
  to the owner's friends, whose it is. One link per list; edits stay private until the owner updates it;
  it ends with the list or the account. Only lists with steps, at most 100 titles, and only titles
  known not to be adult. "Track this in Aaru" makes a Capture to review, never a live copy
- **Recommendation** — one title a user sends friends, with an optional note; it waits until the
  friend adds it to Plan to watch or dismisses it
- **Reaction** — one of six emoji a friend leaves on an activity row (a person's title on one day)
- **Points event** — one row in the append-only points ledger, idempotent by dedupe key.
  Never a counter
- **Streak** — consecutive local days with at least one live progress write. A day is a
  *streak day* in UI and code; "check-in" stays the Live Activity's word
- **Level** — a pure function of total points (`50·L·(L−1)` to reach L). Never stored as truth
- **Badge** — an award defined in code, tiered 1–4. Milestone badges read library facts (imports
  count); activity badges read points events and streak days (live only). About 15% are hidden
  until earned
- **Recap** — a read-only summary of one month or year (`/v1/me/stats`), played as a story.
  Derived only from the user's own library; imported or restored ticks, and seasons or whole
  shows marked watched, are not activity
- **Group** — a friends-only space a user creates and invites friends into. It holds channels
  and always has `#general`
- **Channel** — one place to talk inside a group. Kind: `text` | `title` (one title, with a
  spoiler guard) | `watch` (a watch-together session) | `shelf` (a list the group edits). The
  UI calls a `shelf` channel a "List" (owner, 2026-10-21: a label only; the stored kind stays)
- **Member** — a user's place in a group. Role: `owner` | `admin` | `member`
- **Group message** — one post in a channel, by a member or by Aaru. Server-visible. Never call
  it a Message, which is the encrypted DM
- **Mention** — `@handle` or `@aaru` inside a group message. Mentioning `@aaru` is the only way
  the agent posts in a group
- **Room** — a watch-together or read-together session: invite, countdown, reactions, shared
  check-off. Aaru does not control anyone's player and shares no screen, video or sound (owner,
  2026-11-10). Since 2026-10-20 it lives in a `watch` channel. The UI word is "Watch party", or
  "Reading session" for a book or manga (owner, 2026-10-21: a label only; code keeps Room).
  A member *joins* by saying they are ready (`watch_ready`). When the host ends a session whose
  countdown started, the server marks the title for every joined member who left "Mark it for
  me" on (ROOM-005, owner 2026-11-10): each write is that member's own journaled, undoable
  Action, never moves progress backward and never touches a `dropped` item. This is the one
  place another person's tap writes to your library, and only because you joined
- **Board** — the friends-only stream of posts. A query, not a table. No public page, no global
  feed
- **Post** — one Board entry by a user: free text, or one title with a rating and a spoiler
  stamp. Not a Group message
- **Comment** — a reply on a post, one level of nesting. Can be by Aaru
- **Upvote** — one per user per post
- **Chat roadmap** — the list a chat turn planned, as Aaru named it and before any title is
  matched (ASK-011): shown in the reply and kept with the turn. Not a List and not a list's
  *steps*: those exist only once the user approves the import it came with
- **Chat** / **Chat turn** — a one-to-one thread with Aaru, and one user or Aaru entry in it.
  Never "Conversation" or "Message": those are the encrypted DM terms
- **Conversation / Message** — an end-to-end encrypted DM thread. The server only ever holds
  ciphertext
- **Device** — one installed client, the unit for push tokens and Signal keys

Do not use “portfolio”, “watchlist-only”, or vendor names as the primary domain terms. Vendor names belong on `ExternalID` and import sources.

## Basics (P0–P2, build this first)

1. Rails: root CI, Xcode project with Beta/Release, fastlane, API on `maat`, Workers beta/prod.
2. Auth: Sign in with Apple + email/password (or magic link). Sessions/JWT as implemented in `aaru-server-v2`.
3. Search titles via TMDB / AniList / Open Library.
4. Add to library, set status, rating, notes.
5. TV and anime progress by season/episode; calendar and Up Next.
6. Manual lists.
7. iOS + Mac clients on the JSON API: home rows, week grid, widgets, Live Activity.
8. Web client (`aaru-client`) on the same API.
9. Trakt OAuth import; Stremio history by link code; CSV import for IMDb, Letterboxd, Goodreads; CAT list + ICS; TV Time export CSVs, MAL, AniList.

## Later phases (after the P2 gate, see `BACKLOG.md`)

- P3 Tracking: scrobble ingest, Plex/Jellyfin webhooks, Stremio addon (catalogs + `player`/`library` events), one-way push to Trakt/MAL/AniList
- P4 Social: profiles, friends, blocks, invites, friend activity and "Today" stories, push, shared lists, groups
- P5 Gamification: points ledger, levels, streaks, badges, friends-only leaderboard, stats
- P6 Realtime: presence, libsignal DMs, SharePlay (the gateway and watch channels ship with groups)
- P7 Agent surfaces (M13/M14)

Do not write code for a later phase before the P2 gate, and do not add empty abstractions for it.
Owner's exceptions are recorded in `BACKLOG.md` decisions (Recap 2026-10-16; Stremio tokens,
scrobble service and addon 2026-10-19; Discover rows (DISC-001), the Discover tab, Insights
and Home stats 2026-10-20; agent connections, MCP, the Claude connector and remote approval
2026-10-20; groups, with minimal friends, the groups gateway and a minimal model provider,
2026-10-20; Seasons on Discover (DISC-002) and music as a fifth kind with new albums and
concerts (MUS-001…003), 2026-10-21; friend invite links, profiles and basic social, 2026-10-21;
profile stats without badges (GAM-006b) and the whole show marked watched (PROG-005), 2026-10-22;
the points ledger, levels, streaks, badges, the friends leaderboard and the streak widget
(GAM-001…005, WID-007) and Boards, 2026-10-22; manga as a sixth kind with MAL and AniList manga
imports (MNG-001…002) and profile favorites (FAV-001), 2026-10-23; the Sports tab (SPT-001…005),
2026-10-24; its tables, alerts, match Live Activity and fight results (SPT-006…009), 2026-12-14; faster friend finding (opt-in email, Trakt and AniList discovery, suggestions), a
Friends tab, and group reactions, replies, images and presence (SOC-008…011, NAV-004,
GRP-013…017), 2026-10-27; the Aaru assistant, a one-to-one chat with voice (ASK-009), 2026-11-04; relation graphs and
roadmap lists (GRAPH-001…004), 2026-11-06; the title tree, with a provider's "best known" count
(GRAPH-005), and its cast branches (GRAPH-006), 2026-11-11; Worlds (GRAPH-007), 2026-11-17; the Tonight
refocus: four tabs, the Spoiler-Shield, the match diary and a calendar link (FLD-001…020), 2027-01-01).

## Out of scope (do not add unless asked)

- Two-way sync with any provider, or a conflict engine (MyAnimeList's read-back, SCR-010, is the one exception)
- A documented public API with third-party clients, quotas, and a deprecation policy
- Recommendations engine. Provider-curated public rows on Home and the Discover tab
  (trending, this season, DISC-001) are allowed, as is the title tree's "best known" (a provider's
  count, GRAPH-005), and For You (FLD-013, planned), which names the stored fact that links a title to one
  of the user's and shows no score; anything else personalised is not. Asking is the
  exception: suggestions in the assistant, and titles a pasted request asks for (BOOK-003, owner
  2026-11-05), always reviewed before anything is added
- A global or public activity feed; public profile pages indexed by search engines
- Serializd / SIMKL integrations
- Phone-number matching (deferred 2026-10-27: verifying a number needs paid SMS) and
  friends-of-friends suggestions
- Comics and games before the P2 gate (they are planned after it; see `BACKLOG.md`
  decisions 2026-10-15). Music albums (MUS-001…003, 2026-10-21) and manga (MNG-001…002,
  2026-10-23) were pulled forward by the owner
- Scraping Pogdesign, IMDb pages, AniDB, or any site without an official export/API. The owner
  exceptions are SCR-007's browser extension reading the player page the user is watching, in
  their own browser (2026-10-21), and the same extension reading `youtube.com/watch` for Now
  playing (SCR-009, 2026-10-22); Aaru's server fetches nothing from those sites
- Any Stremio `stream` resource or stream source

## Import order (product + matching code)

When implementing multi-source import for one account, apply in this order and skip sources the user did not connect:

1. Trakt
2. Stremio history (link code)
3. IMDb CSV
4. Letterboxd CSV
5. Goodreads CSV
6. Kindle highlights (`My Clippings.txt`)
7. CAT show list / ICS
8. Netflix viewing activity
9. TV Time export
10. MyAnimeList XML
11. AniList list
12. Any other CSV (generic, by column names): fills gaps only

Capture is **not** in this order. It is a user-triggered one-shot, applied when the user asks
and never as part of reconciling an account's connected sources.

Scrobbles are not in this order either: they are live events, applied as they arrive.
Listening-history imports (MUS-004) are not in it either: they fill the listening log, never the
library.

Matching key: external IDs first, then normalized title + year + type. Never merge two titles that only share a similar name. A book with an author and neither id nor year goes by title + author instead: same author always, same title or the one such book by that author (BOOK-001). Match all's best guesses (IMP-021) are looser, and only ever a proposal the user sees before approving.

Merging sources (owner, 2026-10-20): an import fills empty fields and adds missing ticks, and may
move a status forward (`wishlist` → `in_progress` → `finished`). It never moves one backward, never
out of `dropped`, and never past a status the user chose themselves (`library_items.status_by_hand`).
`on_hold` ranks with `in_progress`: a row that says on hold pauses an item in progress, and only a
source that has on hold (MAL, AniList) resumes one (LIB-007).
Anime from MAL or AniList resolves to the TMDB show through `anime_mappings` (by AniList id, else MAL
id); entries for later seasons tick the TMDB season they map to and merge into one row.

## Architecture

Read `ARCHITECTURE.md` before changing boundaries between `AaruCore`, `aaru-server-v2`, and apps.
Read `DESIGN.md` and `VIEWS.md` before adding or changing a client surface. The agent emits
only components from the `VIEWS.md` catalog; it gets no write path a user tap does not have.

<!-- ui-rules:shared -->

## UI/UX rules

These rules override default template patterns and win over this repo's `DESIGN.md`, except where a rule allows the repo's own choice. Prefer calm, restrained, utility-first interfaces over decorative chrome.

- **Tokens only:** Use semantic design tokens for color, spacing and type. NEVER hardcode hex values, arbitrary paddings or unapproved font weights in components.
- **No starter-kit look:** Do NOT default to purple-pink/blue gradients, Inter/Roboto/Manrope/DM Sans unless configured by this repo, or one corner radius on every element. Define distinct surface, border and interactive radii.
- **Stop boxing everything:** NEVER nest bordered boxes inside bordered cards. Use whitespace, typography and hairline dividers first. Keep thick single-sided colored borders for real alerts and callouts.
- **Cut badge and icon noise:** No decorative tinted pills, static "LIVE" dots, or "NEW"/"BETA"/"AI" chips on headings. No icons in translucent tinted squares on every row or card. No emojis in headings, nav labels or buttons.
- **Typography discipline:** Use sentence case for headings, buttons and tabs. NEVER add tiny all-caps eyebrow labels above headings, monospace fonts on non-developer labels, or bold sans headlines with one italic serif accent word.
- **Tight, specific copy:** Use concrete verbs on buttons ("Save invoice", "Delete account"), never "Submit" or "Continue". No subtitles under obvious nav items, no paragraphs explaining self-evident charts or tables, no strings of `·` separators.
- **No gratuitous gamification:** No confetti, streak shaming, points or celebratory banners unless explicitly requested.
- **Contrast:** At least 4.5:1 for normal text and 3:1 for large text, icons and control borders, in every theme the app has.

Before finishing UI work:

- Confirm no new hardcoded colors, arbitrary spacing or mixed-era APIs.
- Confirm empty, loading, error, offline (mobile) and long-text states exist.
- Confirm icon-only controls have accessibility labels and targets meet the platform minimum.
- Report which states and breakpoints you could not verify visually.

<!-- /ui-rules:shared -->

## Handoff

Any laptop or session must be able to continue from GitHub alone. Nothing may depend on resuming an old chat.

**When you start:** run `git fetch`, read `docs/HANDOFF.md`, then look for work that is not on `main` yet: `gh pr list` (drafts are included) and `git branch -r --sort=-committerdate | head`. For work on a branch, that branch's `docs/HANDOFF.md` is newer than the one on `main`.

**While you work:**

- Push your branch after each finished step, and update your section of `docs/HANDOFF.md` in the same push. Do not leave it for the end: a session can stop without warning.
- Open a draft pull request at the first push, so the next session finds the branch.
- You may push your own feature branch and open its draft pull request without asking (owner, 2026-12-29). That covers nothing else: never force-push, never push to `main`, and ask before you merge, release or deploy.
- Unfinished work is pushed too. Say in the handoff what is unfinished and which tests did not run.
- Edit only your own section. Remove it once the work is merged and nothing is left.
- This repo is public: no secrets, personal details or private infrastructure.

**Android parity:** `aaru-android/docs/parity-checklist.md` lists what the iPhone app does. Tick a row only when a named test or flow asserts it, or a recorded side-by-side check with the iPhone passed. A change to the iPhone app that someone would notice adds a row or opens one again. Order, milestones and status stay in `aaru-android/PLAN.md` and `BACKLOG.md`.

## Agent working style

- Change the smallest surface that implements the request.
- If a task needs a new table, DTO, and client screen, do them in that order so the API stays the source of behavior.
- Update this file and `ARCHITECTURE.md` when you add a source, status, or client. Adding or
  renaming a surface or component updates `DESIGN.md` and `VIEWS.md` too.
- Do not introduce Vapor, a Node server, or a second backend; do not add code to the archived `aaru-server`. MCP, the Stremio addon, scrobble
  webhooks, and the WebSocket gateway are transports inside `aaru-server-v2`, not services. The
  web Worker is a client: it holds the session in an HttpOnly cookie and forwards `/v1` calls
  with it, nothing else. Every rule lives in `aaru-server-v2`.
- Third-party agent access is per-user and token-scoped, over the same tool layer a tap uses.
  An outside caller gets no capability a signed-in session lacks: single-item writes behave
  like a tap, anything larger becomes a plan the user approves inside Aaru. See X-009 in
  `BACKLOG.md` and `ARCHITECTURE.md` §"Outbound agent surfaces".
- Phased work belongs in docs, not unused protocols.
