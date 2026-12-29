# Handoff

> One section per piece of work. Edit only yours, in the same push as the work, and remove it when it is merged and nothing is left. For work on a branch, that branch has the newer copy. This repo is public: nothing private goes in here.

What to build and in what order is in `BACKLOG.md`, and in `aaru-android/PLAN.md` for Android. This file says only where a piece of work stopped and what the next session needs to know.

## Android

*Written 2026-12-29 at `main` = `67e15209`.*

**Goal:** the same features and behaviour as the iPhone app. `aaru-android/docs/parity-checklist.md` lists the behaviours; `PLAN.md` §8 has the milestones and what each item still lacks.

**Where it stopped:** every Android branch is merged. M0 is done except the release workflow. M2 is built, and so are Home, Calendar, Lists and Imports from M3.

**Next, not blocked:**

- [ ] AND-016: sign out and delete account. Until then there is no way to sign out of the app.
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

**The checklist today:** 204 rows. 93 are ticked because a test asserts them, 15 are built but unproven, and 96 are not built. The rows for Discover, Sports, Assistant, Social, Groups and widgets are coarse: read the Swift code before you build one of those.

**Never done:** a real phone, signing in against production, and a side-by-side check with an iPhone.

**Set up a laptop:** clone this repo and install JDK 21 and the Android SDK. Put `sdk.dir` in `aaru-android/local.properties`. The commands are in `CLAUDE.md`, and running against a local server is in `PLAN.md` §9. Read `PLAN.md` §4 first: it lists the traps already hit.
