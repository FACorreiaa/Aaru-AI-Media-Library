# aaru-android

The Android client of Aaru: Kotlin and Jetpack Compose, a pure client of `/v1` like the Apple
apps and the web. The plan, milestone by milestone, is in [`PLAN.md`](PLAN.md).

## Build

Needs JDK 21 and the Android SDK (platform 37.2, build-tools 37.0.0). Point Gradle at the SDK
in `local.properties` (git-ignored): `sdk.dir=/path/to/sdk`.

```bash
./gradlew :app:assembleDevDebug        # dev: talks to a server on this machine (10.0.2.2:8080)
./gradlew :app:assembleBetaDebug       # beta: production API, installs beside prod
./gradlew test                         # unit tests
./gradlew :app:verifyRoborazziDevDebug :feature:assistant:verifyRoborazziDebug :feature:calendar:verifyRoborazziDebug :feature:discover:verifyRoborazziDebug :feature:home:verifyRoborazziDebug :feature:imports:verifyRoborazziDebug :feature:library:verifyRoborazziDebug :feature:lists:verifyRoborazziDebug :feature:search:verifyRoborazziDebug :feature:settings:verifyRoborazziDebug :feature:share:verifyRoborazziDebug :feature:sports:verifyRoborazziDebug :feature:title:verifyRoborazziDebug :feature:welcome:verifyRoborazziDebug   # screenshots against src/test/screenshots (record: recordRoborazzi…)
maestro test -e APP_ID=com.fernandocorreia.aaru.beta maestro   # signs in on an emulator; the server it needs is in maestro/sign-in.yaml
./gradlew spotlessCheck detekt :app:lintBetaDebug   # format, static analysis, Android Lint
./gradlew spotlessApply                # rewrites files
./gradlew :core:api-generated:generateApi   # after any openapi.yaml change; commit the result
node ../scripts/generate-tokens.mjs    # after any design/tokens.json change
```

## Changing a dependency

Change the version in `gradle/libs.versions.toml`, then run `./scripts/update-dependencies.sh`.
It downloads everything again into an empty cache (about ten minutes) and rewrites three things,
all committed:

- `gradle.lockfile` in each module: the version of every package, the indirect ones included.
- `gradle/verification-metadata.xml`: the checksum of every file the build downloads. A file that
  does not match stops the build.
- `DEPENDENCIES.md`: licences and known vulnerabilities. The script fails when something in the
  app has a known vulnerability or a licence other than Apache, MIT or BSD.

Read the diff: a checksum is trusted the first time it is seen, so a package you did not expect
is the thing to look for. "Dependency verification failed" without a version change means the
file is not the one that was recorded; find out why before running the script.

## Modules

| Module | What it holds |
| --- | --- |
| `app` | Entry point, navigation shell, Hilt graph, flavors `dev` / `beta` / `prod` |
| `core/api-generated` | The `/v1` client generated from `openapi.yaml` (`src/generated`, committed), and the reader its enums use |
| `core/api` | The hand-written session, time zone and assistant-stream code around it |
| `core/data` | The session, signing in, the token's safe place, the shared HTTP client, the library (synced, cached in Room), Home's parts (cached too), the calendar's episodes, a title's page, catalog search, the action journal and a spoken question (microphone, upload, reading aloud) |
| `core/rules` | The AaruCore rules the clients use, in Kotlin, with the same test cases, and the library's: kinds, Now, the word filter, Tonight, Home's rows and the calendar's days and filters |
| `core/testing` | What every module's tests share: a stand-in server, the main-thread rule |
| `core/design` | `Tokens.gen.kt` and `colors.gen.xml` (generated from `design/tokens.json`), `AaruTheme`, the owl and the wordmark, shared components |
| `core/shelf` | What the tabs show and do alike with a title: the Now card, its page dialog, the actions sheet, an episode's sheet, a write with its toast and undo |
| `feature/assistant` | The card the owl opens: one chat with Aaru, typed or spoken |
| `feature/calendar` | The Calendar tab: what the user's shows air by week and by month, and what was missed |
| `feature/home` | The Home tab, "The Field": what to watch, read and listen to next, and what is out there |
| `feature/library` | The Library tab and the Now group pages |
| `feature/lists` | Every list, and one list: in order, and by step when Aaru planned it |
| `feature/search` | Search, and adding from it |
| `feature/settings` | The account menu, Settings, and History with its undo |
| `feature/share` | What a link on Aaru's site opens in the app: a friend's invite, and a shared title, match or concert |
| `feature/sports` | Sports: the days and tables of what the user follows, one match, one team, league or player, and finding them |
| `feature/title` | A library item's own page (status, rating, notes, seasons, rewatches), and the page of a title not in the library |
| `feature/welcome` | What a signed-out device shows: Welcome and email sign-in |
| `build-logic` | Convention plugins: `aaru.android.application`, `aaru.android.library`, `aaru.android.compose`, `aaru.kotlin.jvm`, `aaru.hilt`, `aaru.serialization`, `aaru.openapi`, `aaru.quality`, `aaru.coverage`, `aaru.screenshots` |

## Rules

- No rule lives here: every rule is in `aaru-server-v2`. The app shows what `/v1` says.
- Colours come only from the generated tokens (`AaruTheme.colors`, `@color/aaru_*`); no dynamic
  colour, no bundled fonts. `scripts/brand-guard.sh` refuses the rest.
- Every string a person reads is a resource. No XML layouts.
- A feature module depends on `core/*`, never on another feature (`ModuleBoundaryTest`).
- No two modules give a resource the same name: the app keeps only one of them (`ResourceNamesTest`).
- Versions are written once, in `gradle/libs.versions.toml`.
