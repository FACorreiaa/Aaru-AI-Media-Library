# Handoff

> One section per piece of work. Edit only yours, in the same push as the work, and remove it when it is merged and nothing is left. For work on a branch, that branch has the newer copy. This repo is public: nothing private goes in here.

What to build and in what order is in `BACKLOG.md`, and in `aaru-android/PLAN.md` for Android. This file says only where a piece of work stopped and what the next session needs to know.

## Android

*Written 2026-12-30 on `feat/android-discover`, which starts from `feat/android-home-phone`.*

**Goal:** the same features and behaviour as the iPhone app. `aaru-android/docs/parity-checklist.md` lists the behaviours; `PLAN.md` §8 has the milestones and what each item still lacks.

**Where it stopped:** `feat/android-home-phone` (draft #419) gives a phone the iPhone's Home (HOME-001; the owner said yes on 2026-12-30), and has the AI sharing text name More → Your data, where Android has the switch. It is finished and waits for the owner's OK to merge. On an emulator `watching.yaml`, `capture.yaml`, `capture-pictures.yaml` and `requests.yaml` passed. `capture.yaml` found the keyboard covering the composer's Send, which is fixed.

The Discover tab (AND-050) is on `feat/android-discover` (draft #420), which contains #419, so merge #419 first. It waits for the owner's OK too, once GitHub's `android check` has passed on its last commit. `maestro/discover.yaml` passed on an emulator, with anime only, because the local server had no TMDB key: On air and the film and show rows have only been seen in tests. The parts are `Discover` in `core/data/discover`, the rules in `core/rules/Discover.kt`, the views in `feature/discover`, and `CatalogPoster` and `CardRow` in `core/shelf`, which Home uses too.

**Found on the way, in the server, not fixed:** Fall 2026 read "5,000 anime", which cannot be right. The server passes AniList's own total on as it comes (`internal/catalog/anilist_extra.go`), so every client would show it. Probably AniList caps its total there; nobody has checked. And right after a start, `/v1/discover` took over 20 seconds while ListenBrainz was not answering.

Every other Android branch is merged, agents' requests (AND-035, #417) and the AI data sharing switch (AND-093, #418) with them. M0 is done except the release workflow. M2 is built, and so are Home, Calendar, Lists, Imports, Capture and agents' requests from M3.

A phone's Home is `WatchingList` in `core/rules` (the order and what each row says), `WatchingRows.kt` in `feature/home`, and `GET /v1/library/watching`, which also brings the shelf level. `isPhoneWindow()` in `core/design` says what a phone is.

Capture is one more way to start an import: `Captures` and `CapturePictures` in `core/data/imports`, the composer and "Waiting for you" in `feature/home`, the review on the import's own page. The first run still lacks its alerts screen, which waits for push (AND-040).

**Next, not blocked:**

- [ ] Correct `PLAN.md` where the code has moved on: sports lacks tables, team and player pages and the match Live Activity; the push keys lack `sportEventId`; and Appendix B misses newer files.
- [ ] What M2 and M3 still lack: the "Left" notes in `PLAN.md` §8.

**Blocked on the owner** (`PLAN.md` §10):

- [ ] AND-006, AND-036: a Play Console account and an upload key.
- [ ] AND-011: a Google sign-in client for the Android app.
- [ ] AND-013: an Apple Services ID.
- [ ] Push in M4: a Firebase project.

**The checklist today:** 208 rows. 116 are ticked because a test asserts them, 15 are built but unproven, and 77 are not built. The rows for Sports, Assistant, Social, Groups and widgets are coarse: read the Swift code before you build one of those.

**Never done:** a real phone, signing in against production, and a side-by-side check with an iPhone.

**Set up a laptop:** clone this repo and install JDK 21 and the Android SDK. Put `sdk.dir` in `aaru-android/local.properties`. The commands are in `CLAUDE.md`, and running against a local server is in `PLAN.md` §9. Read `PLAN.md` §4 first: it lists the traps already hit.

## Shared roadmaps, then clubs

*Written 2026-12-29 at `main` = `d18c50d1`.*

**Goal:** more people find Aaru through a public link to a list with steps (SHR-003), and later have a reason to return through clubs. The decisions are in `BACKLOG.md` (2026-12-29); the design is `docs/superpowers/specs/2026-12-29-shared-roadmaps-and-clubs-design.md`.

**Where it stopped:** SHR-003 is built and merged, with "Report this list". The API and the website run it in production. Version 1.6 of the Apple apps carries it: iPhone and Mac were submitted to App Review on 2026-12-29 from `d18c50d1` (Apple Release run 52623132194), and each goes live by itself once approved.

**Next:**

- [ ] Check in App Store Connect that both were approved. Apple's note to a rejected build says what to change.
- [ ] After 1.6 is live and its phased release is done (about seven days), and not before: merge the draft #410, which claims `/r/*` for the Apple apps, and deploy the production website. An older app claims the link and shows nothing for it. Until then `/r/` links open in the browser.
- [ ] On a real phone: share a list with steps, open the link in a private tab, sign in for real from that page, save the list, then Stop sharing. In the simulator the whole flow passed against a local API, with a session set by hand.
- [ ] Android: AND-072b.

**Blocked on the owner:** clubs. Nothing is built until a club run by hand has gone four weeks with 3 to 5 people, and at least half reach the target in week three.

**Good to know:**

- A page whose rows push a title (a list, an import's review, a Now page) must be pushed by value: `aaru-ios/Aaru/Navigation/PageRoutes.swift` says why. The same fault may be left where a profile or Listens is opened from a sheet or Settings; nobody has checked.
- A link always points at `aaruapp.com`, also when it was made on beta. To try one on beta, change the host to `beta.aaruapp.com`.
- `internal/middleware/auth.go` keeps its own list of routes that need no sign-in. `security: []` in `openapi.yaml` does not open one.
- Reading a report and ending a link: `docs/audit/security.md`.
- Only one Apple Release run can wait at a time, and each merge that starts Apple CI on `main` queues a TestFlight build. That build cancels a release that is still waiting, so start a release when nothing is running or queued. The note to App Review has a limit of 4,000 characters.
- `scripts/lint.sh` stops at periphery with Swift 6.4, which writes its index somewhere else. CI does not run periphery.
