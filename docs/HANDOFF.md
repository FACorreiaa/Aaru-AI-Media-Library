# Handoff

> One section per piece of work. Edit only yours, in the same push as the work, and remove it when it is merged and nothing is left. For work on a branch, that branch has the newer copy. This repo is public: nothing private goes in here.

What to build and in what order is in `BACKLOG.md`, and in `aaru-android/PLAN.md` for Android. This file says only where a piece of work stopped and what the next session needs to know.

## The Tonight refocus

*Written 2027-01-01 on `docs/tonight-refocus`, from `main` = `4d4358f3`.*

**Goal:** four tabs (Tonight, Library, Calendar, Explore), a Spoiler-Shield, one evening slate, a match diary, and Groups in the same style. Nothing live is removed. The design is `docs/superpowers/specs/2027-01-01-tonight-refocus-design.md`; the items are `FLD-001` to `FLD-022` in `BACKLOG.md`.

**Where it stopped:** the documents only. No code yet.

**Next:**

- [ ] FLD-001, the tokens, on a branch of its own.
- [ ] FLD-002 and FLD-003, the Apple and web shells.
- [ ] FLD-004, the Android shell, only after #431, #434, #435 and #436 are merged: they edit the same files.

**Blocked on the owner:** the end of the brief (it stops in the paywall part), and six of its eight mockup sheets: Design System, iOS onboarding, two for Android, two for the web. Each is asked for when its phase starts.

## Android

*Written 2027-01-01 on `feat/android-voice`, from `feat/android-assistant`.*

**Goal:** the same features and behaviour as the iPhone app. `aaru-android/docs/parity-checklist.md` lists the behaviours; `PLAN.md` §8 has the milestones and what each item still lacks.

**Where it stopped:** `main` has every Android branch up to files for a question (#441). In progress: past chats (#443). M0 is done except the release workflow. M2 is built, and so are Home, Calendar, Lists, Imports, Capture and agents' requests from M3, the Discover tab and the kind pages from M5, and the AI data sharing switch from M9.

**Relations:** the grouping is `core/rules/Relations.kt` and where cards and lines go is `GraphPlan.kt`; the reads are `core/data/relations`; `RelatedPanel` (both title pages) and `GraphRoute` (a title's graph or a list's) are in `feature/title`, over one `GraphReader`. Relations are asked for by the title's id, not the library item's. A page opened over Search needs an entry in `fromSearch` (`AaruNavigation.kt`), or opening it closes the app. GitHub's check passes, pictures, Lint and builds included. `maestro/relations.yaml` is a draft that has never been run. Not checked: an emulator, TalkBack, a real phone, real providers.

**The title tree:** what may be shown is `core/rules/TitleTrees.kt` and where it goes `TreePlan.kt`; `TreePanel` is under Related on a library title's page and `TreeSheet` opens once after a tap there finishes the title. A page opened from search has no tree, as on the iPhone. A read that fails shows nothing, on purpose. GitHub's check passes. Not checked: an emulator, TalkBack, a real phone, real providers.

**Worlds:** the rules are `core/rules/Worlds.kt` and the layout `WorldPlan.kt`, the reads `core/data/worlds`, and the strip, the map's page, the list and the picture to share are in `feature/title` (`WorldStrip`, `WorldRoute`, `WorldsRoute`, `WorldCard`). The picture is drawn on the phone, kept in the cache and handed to the system's share sheet through a `FileProvider`; nothing is uploaded. GitHub's check passes. Not checked: an emulator, TalkBack, a real phone, real providers.

**The assistant:** the chat (AND-060) is in `core/api`: `ChatThread` keeps one chat and its rules, `ChatTurns` reads an answer as it is written, and `ChatReply` is what the answer looks like so far. `ask` is a flow: to stop collecting it hangs up, which ends the server's work too. An answer is waited for 45 seconds at a time (`SlowRoutes`), because the server may say nothing for 15. GitHub's check passes for it. The card (AND-061) is `feature/assistant`, a bottom sheet over the whole app; `AssistantHost` is around the screens in `AaruNavigation`, and `Assistant` in `core/data` holds the turns, so turning the phone loses nothing. A screen gets its owl with `AskAaruButton` in its bar, which is not there while the server has the assistant off. What a reply brings with its words (AND-062) is `TurnParts`. Unit tests pass, and the pictures are recorded and looked at. **Not checked:** nothing of it was opened on an emulator or a phone, and the real model never answered it. The keeper holds what was answered and undone, so a turned phone cannot do either twice.

**Voice** (AND-063): `core/data/voice` is all of it but the buttons: `VoiceEar` records until the quiet and sends, `ReplyReader` reads the answer aloud, and `VoiceKeeper` runs both as one job, so a cancel lets go of the microphone and the speaker together. The recording is a file in the cache, deleted before its words come back, and a crash's leftover goes at the next start. Of the phone's voices only those marked as needing no network are used; `docs/privacy.md` says so. Leaving the app stops both. Unit tests pass, some of them on Robolectric's stand-in for a phone, and the pictures are recorded and looked at. While the app does not know the answer about AI sharing yet, it can record and send, and the server refuses it. **Not checked:** it has never met a real microphone, a real speech service or the real Whisper. Look first at when a question counts as ended: `SilenceDetector` was tuned on the iPhone's average level, and Android gives a peak, which `VoiceLevel` lowers by 11 dB, and `VoiceEar` skips the first 0.3 seconds.

**Files for a question** (AND-064): `ChatFilesKeeper` in `core/data/assistant` sends each file as soon as it is picked, one at a time, and holds them until the question takes them; nothing is opened or sent after a no to AI sharing or before an answer. `ChatAttachments` in `core/api` starts the chat when there is none. The buttons and the chips are `ComposerFiles`, the pickers and dragging in `FilePicking`. Unit tests pass on GitHub. The pictures are the ones GitHub drew (its `screenshot-differences` artifact, `…_actual.png`), looked at and then committed. **Not checked:** the system's pickers, dragging from another app, a real file, an emulator, TalkBack, the real model.

**Past chats:** `feat/android-chat-history` (AND-065, #443). `ChatsKeeper` in `core/data/assistant` holds the one list that the card and Your data both show, and tells `AssistantKeeper` to show a chat or to empty the card. The card's list is `ChatsPanel`; the two pages that Your data leads to are in `feature/assistant` too, because features do not import each other, and the app wires them in `AccountPages.kt`. A stored answer is never "working", or the card would wait for it for ever. The server sends a plan as it is now, but not whether a change was undone. Unit tests pass on GitHub, and every picture is drawn and looked at. **Not checked:** an emulator, TalkBack, a phone, the real server. Next: "Ask Aaru" in Search and Discover (AND-098).

**In progress: links** (AND-070, `feat/android-links`, from `main`). Only the rules are written: `InviteLinkCode` beside `ShareLinkCode`, and `Handle`, in `core/rules`, with tests. They passed ktlint and detekt; the tests ran nowhere but in the pull request's check. Nothing in the app uses them yet, so no link opens anything new. What is left, in order, and the traps:

- `AppLink` gets a sport event, a place inside the signed-in app like a title. Invites and shares are the root's. `AaruNavigation` calls `links.done()` after its `when`, so an empty branch there for an invite would swallow it: `AaruRoot` keeps invites and shares in its own saved state, above the session's `when`.
- The manifest claims `/i/` and `/s/` on the three hosts, not `/r/` (AND-072b). Each `aaru://` host is its own filter, never the bare scheme or a bare `settings`, which would also catch Trakt's return to `ReturnActivity`. `MainActivity` has no launch mode: see first whether a link from another app makes a second one. A test that each link resolves to exactly one activity goes beside `PermissionsTest`.
- As in the iPhone's `RootView`: a share opens signed in or out, an invite waits for sign-in, and either goes before a pending first run. `FirstRun` needs a way to put it off for this session only, which the server is not told. Signing out drops an open or waiting share. Saving the title after sign-in comes only from a tap in the sheet, never from the link.
- `CallResult.Refused` has no HTTP status, and `ShareLoadFailure.after` needs the 404. The iPhone's invite sheet says "not valid anymore" when it is only offline; Android should not.
- The sheets go in a new `feature` module with the dependencies and lockfile of `feature/sports`, added to `settings.gradle.kts`, the app, `ci-android.yml` and the README. `EventHeader` and `ConcertRow` are internal to their features, so the app passes them in. A share can be a roadmap (`list`): say something, not a blank. No avatar on these pages.
- S3, `assetlinks.json`, needs the signing certificates' fingerprints from the owner (for Play, the app signing key's). Until then Android 12 and later open the https links in the browser.

**Sports:** `feature/sports` over `core/data/sports` and `core/rules/Sport*.kt`, from More while the server has it. A match, a team and the search are pages over each other, not sheets. Follows and stars are one holder for the app (`SportMarkKeeper`), so every page shows what another changed. Left, because what they need is not built: Share (AND-072), the offer of alerts (AND-041) and the country in Settings (AND-093); it is changed and removed from a match's page until then. `maestro/sports.yaml` passes on emulators with Android 10 and 14 against a stand-in for TheSportsDB; the Android 14 run was on the build before the last fix (after the first follow, the page starts from its top). Dark and 200% text were checked by hand on Android 14. Not checked: TalkBack, a real phone, and real data, so a provider's odd names or empty answers were only seen in tests. A list row's key must say what kind of row it is: a league once stood twice in Favorites, as a heading and as a league to follow, and that closed the app.

**Listens:** Recent and Top are Music's third view, `ListensPane` in `feature/discover`, over `core/data/listens` and `core/rules/Listens.kt`. An album is found in the library by its MusicBrainz id. Nothing is kept on the phone. `maestro/listens.yaml` passes on emulators with Android 10 and 14; it needs plays on the server, put there by `maestro/tools/play-music.py`. The Android 14 run was on the build before the last fix (a note above the log's first row was out of sight); the Android 10 run was on the final one, where pulling down with and without a network was also checked by hand. Dark and 200% text were checked by hand on Android 14. Not checked: TalkBack, a real phone, and plays from a real scrobbler.

**Concerts:** the list, one artist's dates and the city picker are built and tested; the map is not started. `maestro/concerts.yaml` passes on an Android 14 emulator against a stand-in for Ticketmaster; Tickets and dark at 200% text were checked by hand there. On Android 10 without Google's services it passes until the location is allowed, which that image cannot give: Aaru says so and a city still works. Not checked: TalkBack, a real phone, and the real Ticketmaster. On an ordinary phone 360 dp wide, the message about the location covers "Choose a city" and "Use my location" until the page is scrolled or the message closed: the owner decides whether that stays. The rules are `core/rules/Concerts.kt`, the reads and the one rough location are in `core/data/concerts`, and the pane and the city picker are in `feature/discover` (`ConcertsPane`, `PlaceSheet`). There is no map: an Android map needs a provider and a key from the owner, and `docs/privacy.md` must name it first. To see it without a Ticketmaster key, build the server with `go build -overlay`, `TicketmasterBaseURL` pointing at a stand-in.

The widgets: what they show is `Widgets` in `core/data/widgets`, drawn from what Home and the library keep; the rules are `core/rules/Widgets.kt`; the Glance code, the workers and `WidgetUpdates` are in `widgets`. A title tapped on a widget waits in `LinkInbox` (`app`) until the app is there to open it: push taps (AND-041) and web links (AND-070) belong there too. `PLAN.md` §4 has the Glance traps already hit.

The checksums, licences and known vulnerabilities of Glance and WorkManager are recorded, and the script that does it also ran every unit test, detekt, Lint and the release build. The pictures of most modules are compared only by CI. Walked on an Android 10 emulator on 2026-12-31, all of it with the app closed where that matters: the five on the home screen, an episode marked and a title opened, a save on a network that hangs, a double tap, the countdown reaching "Out now", midnight, another time zone, dark, larger text, a change made in the app, a restart, signing out and in again. On Android 14: the five placed, the countdown, the check, a title and dark mode, also with the app closed.

The kind pages: the rules are in `core/rules/KindPage.kt`, the page is `KindScreen` in `feature/discover`, beside Discover because both show the server's rows (`RowsReader`, `CatalogRow`). Discover's On air and its film and show rows have only been seen in tests: the local server had no TMDB key.

**Found on the way, in the server, not fixed:** Fall 2026 read "5,000 anime", which cannot be right. The server passes AniList's own total on as it comes (`internal/catalog/anilist_extra.go`), so every client would show it. Probably AniList caps its total there; nobody has checked. And right after a start, `/v1/discover` took over 20 seconds while ListenBrainz was not answering.

A phone's Home is `WatchingList` in `core/rules` (the order and what each row says), `WatchingRows.kt` in `feature/home`, and `GET /v1/library/watching`, which also brings the shelf level. `isPhoneWindow()` in `core/design` says what a phone is.

Capture is one more way to start an import: `Captures` and `CapturePictures` in `core/data/imports`, the composer in `core/shelf`, "Waiting for you" in `feature/home`, the review on the import's own page. The first run still lacks its alerts screen, which waits for push (AND-040).

**Next, not blocked:**

- [ ] What M2 and M3 still lack: the "Left" notes in `PLAN.md` §8.
- [ ] Widgets on a real phone: midnight and the hourly read while it sleeps, its own launcher, TalkBack.
- [ ] Merge voice (#439), on the owner's yes.
- [ ] Voice on a real phone: a quiet and a noisy room, a call in the middle, a second language, TalkBack.

**Blocked on the owner** (`PLAN.md` §10):

- [ ] AND-006, AND-036: a Play Console account and an upload key.
- [ ] AND-011: a Google sign-in client for the Android app.
- [ ] AND-013: an Apple Services ID.
- [ ] Push in M4: a Firebase project.
- [ ] The concerts map in AND-052: a Google Maps key for the Android app. The owner chose Google Maps on 2026-12-31. `docs/privacy.md` names it before the map is built.

**The checklist today:** 213 rows. 126 are ticked because a named test or flow asserts them, 15 are built but unproven, and 72 are not built or only partly. The rows for Assistant, Social and Groups are coarse: read the Swift code before you build one of those.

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
