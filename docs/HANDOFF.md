# Handoff

> One section per piece of work. Edit only yours, in the same push as the work, and remove it when it is merged and nothing is left. For work on a branch, that branch has the newer copy. This repo is public: nothing private goes in here.

What to build and in what order is in `BACKLOG.md`, and in `aaru-android/PLAN.md` for Android. This file says only where a piece of work stopped and what the next session needs to know.

## Android

*Written 2026-12-31 on `feat/android-widgets`, from `main` = `d468f9c4`.*

**Goal:** the same features and behaviour as the iPhone app. `aaru-android/docs/parity-checklist.md` lists the behaviours; `PLAN.md` §8 has the milestones and what each item still lacks.

**Where it stopped:** `main` has every Android branch up to the plan's correction (#422). `feat/android-widgets` adds the home screen widgets (AND-042, AND-043). M0 is done except the release workflow. M2 is built, and so are Home, Calendar, Lists, Imports, Capture and agents' requests from M3, the Discover tab and the kind pages from M5, and the AI data sharing switch from M9.

The widgets: what they show is `Widgets` in `core/data/widgets`, drawn from what Home and the library keep; the rules are `core/rules/Widgets.kt`; the Glance code, the workers and `WidgetUpdates` are in `widgets`. A title tapped on a widget waits in `LinkInbox` (`app`) until the app is there to open it: push taps (AND-041) and web links (AND-070) belong there too. `PLAN.md` §4 has the Glance traps already hit.

The checksums, licences and known vulnerabilities of Glance and WorkManager are recorded, and the script that does it also ran every unit test, detekt, Lint and the release build. The pictures of most modules are compared only by CI. Walked on an Android 10 emulator on 2026-12-31, all of it with the app closed where that matters: the five on the home screen, an episode marked and a title opened, a save on a network that hangs, a double tap, the countdown reaching "Out now", midnight, another time zone, dark, larger text, a change made in the app, a restart, signing out and in again. On Android 14: the five placed, the countdown, the check, a title and dark mode, also with the app closed.

The kind pages: the rules are in `core/rules/KindPage.kt`, the page is `KindScreen` in `feature/discover`, beside Discover because both show the server's rows (`RowsReader`, `CatalogRow`). Discover's On air and its film and show rows have only been seen in tests: the local server had no TMDB key.

**Found on the way, in the server, not fixed:** Fall 2026 read "5,000 anime", which cannot be right. The server passes AniList's own total on as it comes (`internal/catalog/anilist_extra.go`), so every client would show it. Probably AniList caps its total there; nobody has checked. And right after a start, `/v1/discover` took over 20 seconds while ListenBrainz was not answering.

A phone's Home is `WatchingList` in `core/rules` (the order and what each row says), `WatchingRows.kt` in `feature/home`, and `GET /v1/library/watching`, which also brings the shelf level. `isPhoneWindow()` in `core/design` says what a phone is.

Capture is one more way to start an import: `Captures` and `CapturePictures` in `core/data/imports`, the composer in `core/shelf`, "Waiting for you" in `feature/home`, the review on the import's own page. The first run still lacks its alerts screen, which waits for push (AND-040).

**Next, not blocked:**

- [ ] What M2 and M3 still lack: the "Left" notes in `PLAN.md` §8.
- [ ] Widgets on a real phone: midnight and the hourly read while it sleeps, its own launcher, TalkBack.
- [ ] The rest of M5: concerts, listens, sports, the graph, the title tree and Worlds (AND-052 to AND-057).

**Blocked on the owner** (`PLAN.md` §10):

- [ ] AND-006, AND-036: a Play Console account and an upload key.
- [ ] AND-011: a Google sign-in client for the Android app.
- [ ] AND-013: an Apple Services ID.
- [ ] Push in M4: a Firebase project.

**The checklist today:** 208 rows. 120 are ticked because a named test or flow asserts them, 15 are built but unproven, and 73 are not built. The rows for Sports, Assistant, Social and Groups are coarse: read the Swift code before you build one of those.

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

## The web's first owl, and the extension's store links

*Written 2026-12-31 on `fix/owl-first-paint-extension-links`, from `main` = `9f348796`.*

**Goal:** aaruapp.com shows the 3D owl from the first paint, and links the browser extension, which is public in both stores.

**Where it stopped:** built, with a pull request open. Checked on a local production build with the model held back three seconds, on the landing page, sign-in and the first run, phone and desktop, light and dark, and with reduced motion and the model refused. The signed-in pages ran against a stub API.

**Next, each with the owner's yes:**

- [ ] Merge, which deploys beta.
- [ ] Run Web Deploy with `deploy_production` ticked. Only that changes aaruapp.com.
- [ ] With the next App Store release: the two leftovers in `docs/extension-store.md`.
