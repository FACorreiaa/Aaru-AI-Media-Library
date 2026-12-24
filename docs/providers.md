# Providers (PRV-001)

Every outside service `aaru-server` or a client talks to: what it is for, whether it needs a
key, where that key lives, its rate limit, its terms, and the credit Aaru must show. Update this
file in the same PR that adds or changes a provider. The About screen (Apple) and `/about` (web)
render the **Credit** column; `/privacy` names every row that receives user data.

## Catalog (receive search text and catalog ids, never who is asking)

| Provider | Used for | Key | Secret | Rate limit (ours) | Terms | Credit Aaru shows |
| --- | --- | --- | --- | --- | --- | --- |
| TMDB | Relation graphs (GRAPH-001): a film's collection, chained by release date. Movies and shows: search (incl. `search/multi` for All), details, posters, backdrops, episodes, networks; Discover rows (trending, on the air, new shows, now playing) | v3 key | `TMDB_API_KEY` in `aaru-env` (horus) | 40/s | TMDB API terms: non-commercial on the free tier; logo + notice required, our logo must stay more prominent | TMDB logo and "This product uses the TMDB API but is not endorsed or certified by TMDB." |
| TVmaze | Exact air times and networks for TMDB shows (CAT-011); the next episode's exact time on Discover's On air (DISC-003, `shows/{id}?embed=nextepisode`, about 80 calls per 6 h) | none | — | 1.8/s (~20 per 10 s per IP) | Data CC BY-SA 4.0; free API, attribution required | "Air times from TVmaze" linking to tvmaze.com, CC BY-SA |
| JustWatch (through TMDB) | Where a show streams, per country, on Discover's On air (DISC-003): TMDB's `watch/providers`, flat-rate services only, fetched for every country at once with the same TMDB key and call. On a film's or show's title page (CAT-014), its stream, rent and buy services from `{movie\|tv}/{id}/watch/providers` | TMDB's | — | inside TMDB's 40/s; one detail call per on-air show per 6 h, and one call per opened film or show per 6 h | TMDB requires JustWatch be credited wherever the data is shown | "Where to stream from JustWatch" linking to justwatch.com |
| AniList | Relation graphs (GRAPH-001): an anime's or manga's `relations` (sequels, side stories, adaptations, the source), asked for main-chain titles only to stay inside its rate limit. Anime: search, details, banners, exact airing times, episode names from its streaming links; Discover rows (this season, trending). Manga (MNG-001): search, details, chapter and volume counts, story and art credits; MAL and AniList manga list imports (MNG-002) | none | — | 1.5/s (90/min) | AniList API terms: free under $150 of revenue a month, a commercial licence above it | "Anime data from AniList" linking to anilist.co |
| Fribb/anime-lists | AniList → TMDB/TVDB/MAL/AniDB id mappings, so mapped anime use TMDB's episodes (CAT-010). A file loaded by `aaru --anime-mappings`, monthly; no API calls at request time | none | — | one download per load | MIT | "Anime id mappings from Fribb/anime-lists" linking to github.com/Fribb/anime-lists, MIT |
| Cinemeta (Stremio) | A show's episode list, to read Stremio's watched-episode field during a Stremio history import (IMP-016) | none | — | 5/s, User-Agent | Stremio's public addon; no published terms | none |
| Open Library | Books: search, details, covers; Discover's weekly trending books | none | — | 3/s, contact User-Agent | Internet Archive terms; covers rate-limited | "Book data from Open Library" linking to openlibrary.org |
| MusicBrainz | Albums and EPs (release groups): search, details, artist credit, genres, tracklists (MUS-001) | none | — | 1/s, contact User-Agent (MusicBrainz's limit) | Core data CC0; API free, clients must identify themselves | "Music data from MusicBrainz" linking to musicbrainz.org |
| ListenBrainz | Discover's New albums and Coming soon (MUS-002): fresh releases plus this month's sitewide release-group and artist stats | none | — | 1/s, contact User-Agent; 4 calls per 6 h | Data CC0; public API | "Album rows from ListenBrainz" linking to listenbrainz.org |
| Wikidata | Relation graphs (GRAPH-001): a title's sequels, prequels, sources and adaptations across kinds, and story order from numbered series. Action API only (`haswbstatement` search, then `wbgetentities`); the SPARQL endpoint was too slow to serve a page (10–60 s, 2026-11-06). Answers cached 30 days in `catalog_relations` | none | — | 5/s burst 10, contact User-Agent; items read once per day in memory | Data CC0; Wikimedia API etiquette (identify, read gently) | "Relations from Wikidata" linking to wikidata.org, CC0 |
| Cover Art Archive | Album covers, by release-group id, referenced and never hosted (MUS-001) | none | — | none ours (clients load images directly) | Images belong to their owners; served by the Internet Archive | "Covers from the Cover Art Archive" linking to coverartarchive.org |

Commercial use of TMDB on this key is **not** allowed: any paid plan in `BUSINESS.md` needs a TMDB
commercial agreement first. AniList allows an app under $150 of revenue a month without asking, and
requires a commercial licence above that ([terms](https://docs.anilist.co/guide/terms-of-use), read
2026-12-24).

The title tree (GRAPH-005, 2026-11-11) adds two calls per title, both by id and both cached 30 days
in `catalog_credits`: who made it, then that person's works. TMDB: `movie/{id}/credits` and
`person/{id}/movie_credits` (a film's director), `tv/{id}` and `person/{id}/tv_credits` (a show's
creator). AniList: a title's main studio or story staff, then `Studio.media` or `Staff.staffMedia`.
Open Library: the work's author key, then `search.json` by `author_key`. MusicBrainz: the artist
credit, then a browse of the artist's release groups. Each goes through its provider's pacer above,
so the limits do not change, and none carries who is asking. The credits are the ones already
shown. For a film or show the tree can also name the first two billed actors (GRAPH-006): the
same `movie/{id}/credits` read, `aggregate_credits` appended to the `tv/{id}` read, and one more
`person/{id}/movie_credits` or `tv_credits` call per actor, cached the same way.

Discover rows (DISC-001, 2026-10-20) call TMDB, AniList and Open Library through one in-memory
server cache: 6 h TTL, one fetch per list however many users ask, the stale copy served (and a
5 min back-off) when a refresh fails, and no user data in the request or the cache; the
caller's `libraryItemId` marks are applied after the cache, from Aaru's own database. All
search (CAT-019) sends every query to AniList as well as TMDB, so AniList answers on a short
deadline and a miss leaves `incomplete: true`. The Discover screen (APP-012) repeats the TMDB
notice and the AniList and Open Library credits in its footer, besides About.

## Sports (SPT-001; receive a search or an id, never who is asking)

| Provider | Used for | Key | Secret | Rate limit (ours) | Terms | Credit Aaru shows |
| --- | --- | --- | --- | --- | --- | --- |
| TheSportsDB | Leagues, teams and players by name or id; next and previous events per team or league; a league's day; livescores (every 2 min: football, NFL, NBA, MLB, NHL); TV listings per event | premium key, Single Developer tier ($9/month) | `THESPORTSDB_API_KEY` in `aaru-env` | 1.5/s, burst 10 (limit 100/min); league-days 40/min for all users together (SPT-010) | Paid tier; its images are not used, Aaru draws its own symbols (SPT-016) | "Data: TheSportsDB" under the Sports tab; "Sports data from TheSportsDB" in About |

v2 calls send the key in the `X-API-KEY` header. The two calls v2 lacks (a league's events on one
day, an event's TV listings) use v1, which carries the key in the URL path; `ProviderClient`
never logs URLs. Answers live in an in-memory cache shared by every user: livescores 90 s,
events 5 min, a league's day 15 min, schedules 30 min, TV 6 h, leagues/teams/players 24 h. A
request waits at most 3 s for cold answers and returns the rest `pending`. Without the key every
Sports answer is `unavailable` and the clients hide the tab. The follow list and the "Where to
watch" country are Aaru's own rows; the provider never sees a user id or the country.

## Concerts (MUS-003; receive a place, never who is asking)

| Provider | Used for | Key | Secret | Rate limit (ours) | Terms | Credit Aaru shows |
| --- | --- | --- | --- | --- | --- | --- |
| Ticketmaster Discovery API | Music events near a point and by performer; performers by name with their MusicBrainz links | free key | `TICKETMASTER_API_KEY` in `aaru-env` | 4/s; stops at 4,500 calls a UTC day (limit 5,000) | Cache only for short periods (6 h), link to Ticketmaster for tickets, no resale of the data, disclose in the privacy policy | "Concerts from Ticketmaster" under the list and in About |
| Open-Meteo geocoding | The "Concerts near" city picker: a typed city name to a point | none | — | 2/s | Free for non-commercial use; revisit before any paid plan | "City search by Open-Meteo" in About |

Ticketmaster receives a 5-character geohash cell (about 5 km across) and a radius, never the
rounded position itself and never a user id. One-off positions ("Use my location") are rounded
to two decimals on the device, sent in a POST body, used once and never stored or logged. The
saved city is stored rounded and deleted with the account. Open-Meteo receives only the text
typed into the city search; that route's query is dropped from Aaru's request log.

## Account, sign-in and delivery (receive user data)

| Provider | Used for | Key | Secret | Data it receives |
| --- | --- | --- | --- | --- |
| Apple | Sign in with Apple; push notifications (APNs); Aaru Plus on the App Store (BIL-001…004) | Team key (APNs); a key with Sign in with Apple enabled, for revoking a deleted account's sign-in (AUTH-006); none for Plus (signed data checked against Apple's root) | `APNS_PRIVATE_KEY` in `aaru-env`, `APNS_KEY_ID` env; `APPLE_SIGNIN_PRIVATE_KEY` and `APPLE_SIGNIN_TOKEN_KEY` in `aaru-env`, `APPLE_SIGNIN_KEY_ID` env | Apple ID sign-in token; the sign-in's authorization code, and its refresh token again when the account is deleted; device push token + notification text. Plus: Aaru sends nothing; Apple sends signed transactions (product, dates, refunds, the user id set as `appAccountToken`) to `/v1/billing/apple/*` |
| Google | Sign in with Google | none (public client ids) | `GOOGLE_CLIENT_IDS` env | Google sign-in token |
| Resend | Sign-in emails (code + link) | API key | `RESEND_API_KEY` in `aaru-env` | Email address and the sign-in email |
| Stremio (optional, per user) | Importing a user's Stremio history once (IMP-016): `link.stremio.com` device-link code, `api.strem.io` library read + logout. Unofficial API | none | — | The approved link code; the session key is used for one read and never stored |
| Pogdesign CAT (optional, per user) | Reading the user's own CAT iCal export once, when they paste its link (IMP-010). No other CAT page | none | — | The link, which holds the user's CAT key; used for one GET and never stored or logged |
| Anthropic | `@aaru` replies in groups (GRP-010); reading titles from a pasted text or picture (AG-006) | API key | `ANTHROPIC_API_KEY` in `aaru-env`, `ANTHROPIC_MODEL`, `ANTHROPIC_PRICE_INPUT`/`_OUTPUT` env | A group's last 30 messages and the asker's relevant library rows; a capture's text or image, deleted from Aaru once read. No training on API data |
| MyAnimeList (optional, per user) | Pushing anime progress to the user's list (SCR-005); reading it back follows (SCR-010). MAL API v2, no published rate limit: 1/s for all users | OAuth client (PKCE `plain`; a secret only for a "web" app) | `MAL_CLIENT_ID` (+ `MAL_CLIENT_SECRET`) env, `MAL_TOKEN_KEY` in `aaru-env` | The user's MAL authorisation; each changed anime's status, watched episodes and score, per MAL entry. Tokens stored encrypted, forgotten on disconnect (MAL has no revoke). Commercial apps need MAL's written authorization: asked before anyone but the owner connects |
| Trakt (optional, per user) | Importing a user's Trakt history (IMP-002/003) | OAuth client (PKCE, no secret) | `TRAKT_CLIENT_ID` env, `TRAKT_TOKEN_KEY` in `aaru-env` | The user's Trakt authorisation; tokens stored encrypted, revoked on disconnect. Credit: "Aaru uses Trakt but is not endorsed or certified by Trakt." |

## Planned, not called yet (owner, 2026-10-23)

| Provider | Used for | Key | Secret | Data it receives |
| --- | --- | --- | --- | --- |
| AniDB | Alternate titles from the daily title dump (CAT-022); no other AniDB request | registered client name | — | Nothing about users: one download a day. Terms and credit to confirm before CAT-022 ships |

## Hosting

| Provider | Used for | Data |
| --- | --- | --- |
| Hetzner (Falkenstein, Germany) | The API server and its PostgreSQL database; encrypted daily backups on a Hetzner Storage Box | Everything in the account and library |
| Cloudflare | DNS, the web app (Workers), TLS for aaruapp.com | Requests to the web app (IP address, the session cookie in transit) |
| GitHub | Source code, CI, container images | No user data |

## Monitoring

| Provider | Used for | Data |
| --- | --- | --- |
| Grafana Cloud (via the cluster's Alloy) | Server metrics, logs and uptime probes | Request counts and timings by route template, redacted request logs (no tokens, no OAuth query strings) |
| Sentry (EU, Frankfurt) | Error and crash reports from the server, web app, Apple apps and browser extension. Errors only: no tracing, no session replay | What failed and where, device/browser type, app version, the page path without its query. Never name, email, library or message content; the extension sends a streaming site's origin only. `sendDefaultPii` off everywhere |
| PostHog (EU) | A few product events, sent by the server only | Event name, a handful of fixed words (`provider`, `source`, `kind`, `actor`, `platform`…) and the account UUID. No title, text, email or IP (`$ip` dropped), no person profiles (`$process_person_profile: false`) |

Each one is a no-op when its key is not configured. Retention: Sentry 90 days, PostHog one
year (set in each project), as `docs/privacy.md` promises.

## Not used

No advertising, attribution or client-side analytics SDKs in any client, and no session replay.
