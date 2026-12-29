# Shareable roadmaps, then clubs: design

Approved by the owner on 2026-12-29. Part 1 is SHR-003. Part 2 is an outline and is not built until the club test passes.

Changed while building Part 1: the adult mark on older titles is filled by the catalog refresher, for titles on roadmaps, instead of by a command run once. Nothing has to be run by hand in production. Making and updating the link is `PUT /v1/lists/{id}/share`, beside the `GET` and `DELETE` planned here, and not `POST /v1/shares`. Titles a roadmap never found are not on the public page: an adult title an import refused is kept as one of them, with no reason, so its name would have shown.


## Context

The owner asked for one or two strong features that could make people pay for Aaru, or that improve
groups. Decided in this conversation (2026-12-29): users are still the owner's circle, so **growth
comes first and money later**, and we build **both features, roadmaps first**.

- **Why not charge now.** Plus is built but off sale. BUSINESS.md's three conditions are not met:
  outsiders returning weekly, a written TMDB price, one working test purchase.
- **What not to sell.** Trakt and StoryGraph sell deeper statistics. Aaru promised that statistics,
  export and the library stay free.
- **Why these two.** A public roadmap link ("Dune in order") gives a stranger a reason to arrive,
  with no friends needed. A club (one title, a weekly pace, spoilers hidden) gives them a reason to
  return and to invite people. Fable, asked separately, also put clubs first and said not to charge
  yet.
- **Later, for Plus:** extras for a club's organiser, such as a "story so far" catch-up. Not in this
  plan, and no code is prepared for it.

## Approaches considered

| Approach | Trade-off |
| --- | --- |
| **Both, roadmaps first (chosen)** | Brings people in and gives a reason to return. Clubs wait for a test. |
| Clubs only | Better for returning, but needs people who already have friends on Aaru. |
| Roadmaps only | Smallest build, weak reason to come back. |

---

## Part 1: Shareable roadmaps (SHR-003). Build now

### What people see

1. On a list that has steps (a roadmap): **Share**. The sheet says "Anyone with the link sees this
   list's name, steps, notes and titles. Not your statuses, ratings or name."
2. The link `aaruapp.com/r/{code}` opens a public page: name, numbered steps, posters, notes,
   Optional and side-by-side marks. One button: **Track this in Aaru**.
3. Signed out, the button goes through sign-in and back. It then opens the normal import review.
   Approving makes the list, with its steps, in one undoable action.
4. The owner can tap **Update link** (same address, current contents) or **Stop sharing** (404).

### Decisions

- **Only lists with steps.** On approval a list without steps joins the person's own list of the same
  name, so a stranger saving a shared "Favourites" would have it mixed into theirs. Roadmaps already
  get their own list (`ownRoadmapLists`, ASK-012). Plain lists can follow later.
- **A snapshot, not a live view.** Later edits stay private until "Update link". One link per list.
- **Deleting the list or the account ends the link**, because it holds the person's own words.
  Title links keep today's behaviour.
- **`/r/`, not `/s/`.** Apple apps claim `/s/*` (`aaru-client/src/lib/links/apple.ts`), and installed
  versions don't know the new kind. `/r/` opens in the browser for them; the updated app claims it.
- **Saving goes through import review.** It needs no model call and no AI sharing consent. It spends
  one of the 30 daily captures, as "Add the chain" does.
- **`noindex` stays**, as on `/s/`. Letting search engines in is a separate decision.
- **A new account sees the review before the first run.** Both clients already allow it: the web opens
  `/app/imports/{id}` while the first run waits (`openWhilePending` in `lib/session/query.ts`), and
  Apple puts the first run off when a link is opened. "Open the list" afterwards does go to the
  first run on the web, and returns to the list when it ends.
- **Up to 100 titles**; a longer list says so. The 50 limit is only in the model's extractor, and
  `CreateCapture` sets none.
- **No adult titles.** `titles` stores no adult mark, and rows from before CAT-023 (2026-11-13) were
  never checked. Add the mark and fill it once with a command that runs and exits, as
  `aaru --anime-mappings` does. Sharing leaves out marked titles and old ones not yet checked, so it
  never waits on a provider.

### Server (M)

- Migration `00027_shared_lists.sql`: `shared_lists` (`list_id` primary key, cascade from `lists`;
  `snapshot jsonb`; `updated_at`). `shares` gains `shared_list_id` (cascade) and the kind `list`;
  widen `shares_check` and `shares_kind_check`. `titles` gains a nullable adult mark.
- `aaru-server/Sources/AppAPI/openapi.yaml`:
  - `ShareKind` gains `list`; `SharePreview` gains `list` (name, steps, title summaries).
  - `GET` and `DELETE /v1/lists/{id}/share`: the current link, and stop sharing.
  - `POST /v1/shares/{code}/plan`: signed in, returns 202 and an `ImportJob`.
- `internal/shares/service.go`: `KindList` in `Create` and `Preview`. Reuse the limiters, codes and
  `mayKnowSender`. Build the snapshot from `library.Lists.Detail` and `Roadmap.Showing`.
- Save: map the snapshot to `[]capture.Title`, filling `Place` (step, heading, notes, optional,
  pair), then call `imports.CreateCapture`. Copy `PlanRelationChain` in `internal/httpapi/relations.go`.
- `internal/moderation`: new surface `shared_list` over the name, headings, notes and missing titles,
  and the same name in `metrics.ContentRefusalSurfaces`.
- `internal/telemetry/posthog.go`: `share_saved` with `kind` and `new_account` (yes or no), keyed by
  the sender like `share_opened`.

### Web (M)

- New route `src/routes/r.$code.tsx`, modelled on `s.$code.tsx`, including its `pending-add` return
  from sign-in. Allow `/r/{code}` in `safeNext` (`lib/oauth/model.ts`).
- Reuse `RoadmapSteps.tsx`. Its rows link into the app, so give it a read-only form.
- `ShareDialog.tsx`: the list target, "Update link" and "Stop sharing". Add Share to
  `_shell.app_.lists.$id.tsx`.
- Add `/r/*` to `src/lib/links/apple.ts`. Deploy that line only after the Apple build that handles it
  is out.

### Apple (M)

- `ListDetailView.swift`: Share in the toolbar. Extend `ShareComposerSheet`, `SharedLink` and
  `SharePreviewView` with the list, drawing steps with `RoadmapSteps.swift`.
- Android: regenerate the client only. The link opens in the browser; add the gap to
  `aaru-android/PLAN.md`.

### Docs, in the same PRs

`docs/privacy.md` first: today it says a link shows nothing from your library. Then `CLAUDE.md`
(Share link), `ARCHITECTURE.md`, `DESIGN.md`, `VIEWS.md`, `BACKLOG.md` (SHR-003 and the 2026-12-29
decisions; SHR-001, sharing any list with friends only, stays open beside it),
`docs/app-store-privacy.md` if its answers change, and the "no public surface" lines in
`marketing/strategy.md` and `marketing/features.md`. The first PR also saves this design as
`docs/superpowers/specs/2026-12-29-shared-roadmaps-and-clubs-design.md`.

### Order

Three PRs from fresh worktrees off `origin/main`: server, web, Apple. The API goes live only through
an infra promote PR, which the owner confirms.

### After launch (owner's call)

Make three or four roadmaps people really ask for, check every title by hand, and answer with them
where the question comes up. `marketing/strategy.md` says to recruit by hand until ten outsiders have
imported, so reply to people rather than announce. Watch `share_opened` against `share_saved` with
`new_account`.

### Owner, in parallel

Fable's view is that these two matter more than either feature:

1. **Prove the TV Time import on real exports.** TV Time closed in July 2026 and its users are looking
   for a home. `marketing/features.md` says the importer has never met a stranger's real export.
2. **Do one sandbox purchase of Plus, start to finish.** It is cheap and clears one of the three
   conditions for charging.

---

## Club test: owner, while Part 1 is built. No code

Run one club in an existing title channel with 3 to 5 people for four weeks. Pick a **show**: spoiler
hiding doesn't cover books or manga yet. Post the weekly target yourself and ask everyone to turn on
"Share my progress". This is also the first recorded multi-person check of groups.

**Build Part 2 only if at least half reach the target in week three.** Otherwise stop and look at why.

---

## Part 2: Clubs. Outline only, planned in full after the test

```
#severance          Club · week 2 of 5
Through S1E4 by Sunday
✓ Ana   ✓ You   ○ Rui (S1E3)
🔒 3 messages past where you are
```

- **A club is a title channel with a schedule**, not a new space. New table for milestones: a point
  in the title and a due time. An owner or admin sets it; Aaru suggests an even split.
- **Progress shows only for members who share it** (`share_progress`). Joining asks; it is never on
  by default.
- **Reminder:** one push the day before, only to members who are behind and haven't muted the group,
  behind its own switch. Follow `push.AiringNotifier` with a sent table.
- **Spoiler hiding for books and manga.** `EpisodePoint`, `AutoStamp` and `Veils` in
  `internal/groups` know only episodes. Add chapter for manga and percent for books, since pages
  differ between editions.
- **One link to join.** A friend invite can also carry a club: accepting makes you friends and seats
  you. It stays one-use and 14 days. **This changes the "groups have no invite links" rule in
  `CLAUDE.md`**, so confirm it when Part 2 is planned.
- Free for everyone, organisers included.

## Not in this plan

Selling Plus, public clubs or comments, recommendations, search indexing, and an AI "story so far".

---

## Verification (Part 1)

- **Server:** `make generate`, `AARU_REQUIRE_DB=1 make test`, `golangci-lint run ./...`. New tests:
  - a signed-out preview holds no status, rating, sender or note
  - an edit doesn't show until Update, and Update keeps the code
  - Stop sharing, deleting the list and deleting the account each give 404
  - someone else's list can't be shared
  - an adult title is left out, and a blocked word is refused
  - approving keeps the steps, undo removes the list, and a second save makes "Name (2)"
  - a list without steps is refused
- **Clients:** web check, lint, typecheck, test, build and size; the iOS build and `AaruTests`; the
  API client regenerated for Apple, web and Android.
- **By hand on the beta web, two accounts:** share a list with steps, open it in a private window,
  sign up from it as a new account, land on the review before the first run, approve, see the same
  steps, undo. Then stop sharing and reload the link.
- **On an iPhone:** tap an `/r/` link in Messages with the new TestFlight build and with the current
  App Store build, which should open the browser.
