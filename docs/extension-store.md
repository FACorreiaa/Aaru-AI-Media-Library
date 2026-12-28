# Browser extension: store listings (SCR-007)

_Written 14 December 2026 against `aaru-extension/` and `docs/privacy.md`._

A fill-in sheet for the Chrome Web Store and Firefox Add-ons (AMO), in the order each site asks.
`docs/privacy.md` is the source of truth; when the extension starts reading or sending something
new, change it first, then this sheet, then both listings. The owner holds both developer
accounts and submits; nothing here is automated.

## Before submitting

| Step | Status |
| --- | --- |
| Netflix checked live: the badge shows ✓, an episode past 80% ticks once | Done, owner 2026-12-14/15 (Fool Night S1·E4 matched; owner reported it works) |
| YouTube checked live: the video shows in Now playing | Owner reported it works, 2026-12-15 |
| Disney+ and Prime Video checked live | **Not checked.** Readers built from fixtures only |
| `POST https://api.aaruapp.com/v1/scrobble/start` answers 401 without a token | Checked 2026-12-14 |
| `https://aaruapp.com/connect/extension` served in production | Checked 2026-12-14 (redirects to sign-in) |
| Screenshots taken (below) | Owner |

Build the packages from a clean `main`:

```bash
cd aaru-extension
npm ci
WXT_SENTRY_RELEASE=$(git rev-parse HEAD) npm run zip
# .output/aaru-extension-<version>-chrome.zip    → Chrome Web Store
# .output/aaru-extension-<version>-firefox.zip   → AMO
# .output/aaru-extension-<version>-sources.zip   → AMO's "source code" upload
```

AMO asks for source code because the build bundles and minifies. Upload the sources zip and
paste the build steps above into "Notes to reviewer" (Node 24, `npm ci`, `npm run zip`).

## Listing (both stores)

**Name:** Aaru

**Summary** (Chrome ≤ 132 characters; the manifest's description, 118):
Marks what you finish on Netflix, Disney+ and Prime Video as watched in Aaru, and shows your YouTube video as playing.

**Category:** Chrome: Productivity → Tools. AMO: "Social & Communication" does not fit; use
"Other". **Language:** English.

**Description:**

> Aaru keeps your films, shows, anime, books and music in one calm library. This extension
> connects it to the browser you watch in.
>
> Watch an episode on Netflix, Disney+ or Prime Video and Aaru marks it watched when you finish
> it, the same as ticking it yourself, and undoable the same way. A film works the same. What
> is playing shows on Aaru's Home and on your iPhone's Lock Screen while it plays. YouTube
> videos show as playing too, and a song from an artist's own channel counts as a listen.
>
> How it works: the extension reads the title and episode the player shows, and the video's
> position. It reads nothing else on those sites (no account, profile or history), changes
> nothing on the page, and never controls the player. It reports to Aaru with a token that can
> only report playback; revoke it any time in Aaru's Settings, Connections.
>
> You need an Aaru account: aaruapp.com, or the app on iPhone, iPad and Mac.

**Homepage:** `https://aaruapp.com` **Support:** `https://aaruapp.com/support`
**Privacy policy:** `https://aaruapp.com/privacy` (renders `docs/privacy.md`; the
"Browser extension" paragraph covers it).

**Icon:** `aaru-extension/public/icon/128.png`.

**Screenshots** (Chrome: 1280×800 or 640×400, at least one; AMO: any size). Take them during the
live test, with nothing personal in frame:

1. The popup over a Netflix episode, showing it playing and matched.
2. The popup's Recent list after an episode ticked.
3. Aaru's Home on the web with the Now playing card from the extension.

## Chrome Web Store: Privacy practices tab

**Single purpose:** Report what the user plays on Netflix, Disney+, Prime Video and YouTube to
their own Aaru library, so finished episodes and films are marked watched and the current one
shows as playing.

**Permission justifications:**

| Permission | Justification |
| --- | --- |
| `storage` | Keeps the token that connects the extension to the user's Aaru account, what is playing and the last few plays for the popup, and reports that could not be sent yet so they are retried |
| `alarms` | Retries a report that failed to send (every 15 minutes, for up to a day) after the service worker has stopped |
| Host `https://api.aaruapp.com/*` | Aaru's API, the only place the extension sends anything: start, pause and stop of what is playing |
| Content scripts on `netflix.com`, `disneyplus.com`, `primevideo.com`, `amazon.*/gp/video/*`, `youtube.com` | Read the title and episode the player shows and the main video's position and length. Nothing else on the page is read or changed |
| Content script on `aaruapp.com/connect/extension` | Aaru's own page that hands the extension its token after the user approves |

**Remote code:** No. All code ships in the package; nothing is fetched and run.

**Data usage** (tick these, nothing else):

| Chrome's category | Ticked | Why |
| --- | --- | --- |
| Website content | **Yes** | The title, season, episode and position read from the player |
| Web history | **Yes** | The player page address and the YouTube video id are sent while the user watches. Declared to be safe; Aaru keeps a session only while it plays (`docs/privacy.md`, Now playing) |
| Authentication information | No | The extension holds a token Aaru issued for Aaru; it collects no credential for another service and asks for no password |
| Personally identifiable information, Health, Financial, Personal communications, Location, User activity | No | Not read |

Certify all three: not sold to third parties; not used or transferred for purposes unrelated to
the single purpose; not used to determine creditworthiness or for lending.

## AMO: data collection

The manifest already declares it (`wxt.config.ts`, `data_collection_permissions`): required
`none`, optional `technicalAndInteraction` (error reports to Sentry, sent only once the user
allows it). AMO shows this at install. Answer the listing's privacy question with the policy URL
above.

## Once a listing is live

Both listings were submitted on 2026-12-28 and their links are already in
`aaru-client/src/lib/agents/extension.ts` (`EXTENSION_LISTINGS`): Chrome
`https://chromewebstore.google.com/detail/oninoonapkafojhdhgcbhkimmocmmoig`, Firefox
`https://addons.mozilla.org/firefox/addon/aaru/`. Each stays hidden until its `live` is on. On the
day a store approves:

1. `extension.ts`: set that listing's `live: true`. Settings, Connections, the landing page's apps
   section and its FAQ then show it; nothing else in the web needs to change.
2. `marketing/features.md`: the extension row names the store, and leaves "do not present as
   installable".
3. App Store description (`aaru-ios/fastlane/metadata/en-US/description.txt`): one line under
   tracking. It ships with the next App Store release.
4. BACKLOG SCR-007: status Done with the store URLs.
