# Spoiler-Shield on the server (FLD-005)

Design: `docs/superpowers/specs/2027-01-01-tonight-refocus-design.md`, Phase 2. Server only; the clients are FLD-006.

## Goal

With the shield on, nothing that gives a result or an episode away leaves the server: not in an answer, a push, a Live Activity, or a share page. Hiding on screen only would still leak through a screen reader, the page's source and the lock screen.

## What is stored

| Table | Holds |
| --- | --- |
| `spoiler_shields` | One row per user: `hide_scores`, `hide_length`, `hide_episodes`. No row means all off, so nobody's app changes on the day this ships |
| `spoiler_shield_overrides` | `(user, kind, ref)` and `hide` true or false. Kind is `show` (title id), `team` or `league` (the provider's id) |
| `spoiler_reveals` | `(user, kind, ref)` and when. Kind is `match` (event id) or `episode` (title id, season, number) |

All three go with the account and are in the export. They are account data: not journaled, never shown to a friend. `docs/privacy.md` says so first.

## Rules

One package, `internal/shield`, holds every rule as pure functions. Handlers, pushes and the assistant ask it; none decides for itself.

**A match** is hidden when it has started or ended, is not revealed, and the shield says hide. The team's switch beats the league's, which beats the account's. When the two teams disagree, hide wins.

| Hidden | Left out |
| --- | --- |
| Score | Both scores, every fight's result, and a clock that tells one ("AET", "Pens") |
| Length | The clock, in play and after |
| Tables | The league's rows. Its name and season stay |

**An episode** is hidden when it is not watched, not revealed, and the shield says hide. The show's switch beats the account's. Its name, synopsis and still are left out; its number, air time and runtime stay. The episode playing now keeps its name: the user is watching it.

What was left out is marked: `hidden: true` on the event, the table or the episode. A client shows the eye-off mark from that and never guesses from a missing score.

## API

- `GET` and `PUT /v1/me/spoiler-shield`: the three switches and the overrides.
- `PUT /v1/me/spoiler-shield/overrides/{kind}/{ref}`: hide, show, or back to the account's switch.
- `POST /v1/sports/events/{id}/reveal` and `POST /v1/titles/{id}/episodes/{season}/{number}/reveal`: remember it, and answer with that one match or episode whole.
- `GET /v1/shares/{code}`: a match that has started is hidden for everyone, the sender and signed-out readers included, until `?reveal=true`. The link preview never asks for it.
- `X-Aaru-Features`: a comma list of what the client can draw, `veil` and `shield` first. The gateway reads the same list when it connects. An unknown word is ignored.

Scores, clocks and episode names are already optional in the API, so installed apps read these answers.

## Pushes and the Live Activity

- Kick-off: as now.
- A goal: not sent. That it happened is the spoiler.
- The end: "Benfica v Sporting", "Full time · Liga Portugal". No score.
- A fight's result: not sent. The card's own start is.
- An airing episode: "S2 E5 is out", without its name.
- The Live Activity has no score, carries `hidden`, and always goes at low priority, so that its timing tells nothing. It starts only on a device whose app sent `shield` when it registered its token, because older ones draw a missing score as 0–0. One already running when the shield is turned on is ended.

## Veiled messages

Today a veiled group message or Board post still carries its text. This is apart from the shield and does not wait for its switch: a client that sends `veil` gets no text, no components and no reply snippet until `POST .../reveal`. Clients without the header get what they get today, until those versions have aged out.

## Order of work

Each step is one commit with its tests, in this order:

1. `docs/privacy.md`, the migration, the queries, `internal/shield` and its table tests.
2. Settings, overrides and reveals in `openapi.yaml`, the handlers, and the export.
3. Sports: events, schedule, favorites, entity pages, tables, fights, share pages.
4. Pushes and the Live Activity, with the feature list stored beside the token.
5. Episodes: title pages, calendar, Up Next, Tonight, library cards, airing pushes, the Stremio addon.
6. The assistant, MCP and the widgets' reads, which use the same services. The assistant is told that something is hidden, never what.
7. Veiled messages in groups, on the Board and in the gateway.
8. The Swift, TypeScript and Kotlin clients are generated again. No screen changes.

## Proof

- One test walks every `GET` in `openapi.yaml` as a user with the shield on, with a made-up score, clock, episode name, synopsis and still in the data, and fails if any of them is in an answer. A new route is covered without anyone remembering to.
- The same strings are looked for in every push and Live Activity payload, and in the share page's answer.
- Revealing one match leaves the next one hidden, and the same for episodes. Another user's reveal changes nothing.
- With the shield off, every answer is what it was before, byte for byte.
- A client without the header gets a veiled message as today; one with it gets no text until Reveal.

## Calls made here

- Off for every account until the user turns it on. The first run offers it (FLD-019).
- With scores hidden, goals send no alert at all.
- A table is hidden whole, because its points give the results away.
- Turning the shield off keeps reveals and overrides, so turning it on again is not a fresh start.
- A new app on an old server works: no `hidden` means nothing is hidden.

- A shared match hides its score for everyone only in a client that sends `shield`, because another has no Reveal to offer. Until FLD-006 ships, a shared match looks as it does today.
- A finished title hides nothing, ticked or not. An import can finish a show without a tick.
- With anything hidden, a page the assistant cites goes by its site: a headline can tell a score.

## Not here

Any screen, and the "of 34" in the match diary (FLD-014).
