# Handoff

> One section per piece of work. Edit only yours, in the same push as the work, and remove it when it is merged and nothing is left. For work on a branch, that branch has the newer copy. This repo is public: nothing private goes in here.

What to build and in what order is in `BACKLOG.md`, and in `aaru-android/PLAN.md` for Android. This file says only where a piece of work stopped and what the next session needs to know.

## Android

*Written 2026-12-30 on `feat/android-sign-out`, from `main` = `d18c50d1`.*

**Goal:** the same features and behaviour as the iPhone app. `aaru-android/docs/parity-checklist.md` lists the behaviours; `PLAN.md` §8 has the milestones and what each item still lacks.

**Where it stopped:** `feat/android-sign-out` has signing out and deleting the account (More → Account); every other Android branch is merged. M0 is done except the release workflow. M2 is built, and so are Home, Calendar, Lists and Imports from M3.

**Next, not blocked:**

- [ ] AND-016: what is left is the export that Delete account offers first on iPhone (`GET /v1/me/export`). A JSON export that failed half way still answers 200, so check that it is whole before saving it.
- [ ] AND-014, AND-015: the first run, and asking about AI sharing. A new account goes straight to the tabs today.
- [ ] AND-034, AND-035: capture, and approving plans.
- [ ] Home on a phone. Android has the layout the iPhone had before HOME-001 (2026-12-25). `BACKLOG.md` says Android's Home follows once the owner has used the new one on the iPhone, so ask them first.
- [ ] Correct `PLAN.md` where the code has moved on: AND-030 describes the old Home; first run lacks "Bring your history"; sports lacks tables, team and player pages and the match Live Activity; the push keys lack `sportEventId`; and Appendix B misses newer files.
- [ ] What M2 and M3 still lack: the "Left" notes in `PLAN.md` §8.
- [ ] Bring the AND- rows of the status table in `BACKLOG.md` up to date. They stop at AND-005.

**Blocked on the owner** (`PLAN.md` §10):

- [ ] AND-006, AND-036: a Play Console account and an upload key.
- [ ] AND-011: a Google sign-in client for the Android app.
- [ ] AND-013: an Apple Services ID.
- [ ] Push in M4: a Firebase project.

**The checklist today:** 204 rows. 94 are ticked because a test asserts them, 15 are built but unproven, and 95 are not built. The rows for Discover, Sports, Assistant, Social, Groups and widgets are coarse: read the Swift code before you build one of those.

**Never done:** a real phone, signing in against production, and a side-by-side check with an iPhone.

**Set up a laptop:** clone this repo and install JDK 21 and the Android SDK. Put `sdk.dir` in `aaru-android/local.properties`. The commands are in `CLAUDE.md`, and running against a local server is in `PLAN.md` §9. Read `PLAN.md` §4 first: it lists the traps already hit.

## Shared roadmaps, then clubs

*Written 2026-12-29 at `main` = `4e6bad56`.*

**Goal:** more people find Aaru through a public link to a list with steps (SHR-003), and later have a reason to return through clubs. The decisions are in `BACKLOG.md` (2026-12-29); the design is `docs/superpowers/specs/2026-12-29-shared-roadmaps-and-clubs-design.md`.

**Where it stopped:** SHR-003 is built and merged, with "Report this list". The API and the website run it in production; the apps have it in TestFlight. No branch is open.

**Next:**

- [ ] On a real phone: share a list with steps, open the link in a private tab, sign in for real from that page, save the list, then Stop sharing. The web flow ran only with test accounts and a session set by hand, and the Apple sheets never against a running API.
- [ ] The App Store release, by the owner. After it is out, and not before: claim `/r/*` in `aaru-client/src/lib/links/apple.ts` and its test, and deploy the website. An app from before that release claims the link and cannot open it. Until then `/r/` links open in the browser.
- [ ] Android: AND-072b.

**Blocked on the owner:** clubs. Nothing is built until a club run by hand has gone four weeks with 3 to 5 people, and at least half reach the target in week three.

**Good to know:**

- A link always points at `aaruapp.com`, also when it was made on beta. To try one on beta, change the host to `beta.aaruapp.com`.
- `internal/middleware/auth.go` keeps its own list of routes that need no sign-in. `security: []` in `openapi.yaml` does not open one.
- Reading a report and ending a link: `docs/audit/security.md`.
- `scripts/lint.sh` stops at periphery with Swift 6.4, which writes its index somewhere else. CI does not run periphery.
