# Business

Strategy notes for Aaru: what could be defensible, and how it could pay.
Written 2026-09-12, pre-users. Nothing here is decided. This file records
thinking so it does not have to be redone; it is not a plan of record.

## Moat

Ranked, honest.

**1. Tracking itself — zero moat.** Trakt, Letterboxd, Goodreads, Simkl and
Serializd all exist and are free. The core loop is a commodity.

**2. Privacy — weak.** Private-first is a good positioning line. People say they
want it; few pay for it. Not a moat on its own.

**3. Cross-media unification — medium.** Books, movies and TV in one library.
Incumbents are culturally single-medium: Letterboxd will not ship books,
Goodreads will not ship TV. That gap is hard for them to cross and easy for a
new entrant to copy.

**4. Import matching quality — small but durable.** External-ID-first matching
across Trakt, IMDb, Letterboxd, Goodreads and CAT, with no bad merges. Dull
grunt work that most competitors do badly. Users notice it once and stay. Not a
moat by itself; it is a reason to switch.

**5. Agent / tool layer — the only real wedge.** Per-user scoped tokens, MCP at
`POST /v1/mcp`, App Intents, and plan-then-approve for anything larger than a
tap. No one in this category has a write-capable personal media layer an outside
assistant can reach safely. If "my media library" becomes something a user's
assistant talks to, being the default endpoint is sticky.

**6. Data gravity — slow.** Library plus the Action journal accumulates over
time. Export undoes it. Takes years to matter.

**Verdict: no strong moat. Aaru is a taste-and-execution product.** The category
is a graveyard of beautiful trackers with no revenue. Item 5 is the only
candidate that is more than a feature, and only if it is treated as the product
rather than a bolt-on.

## Monetisation

Gate what costs money to run, or what power users specifically need. Do not gate
what makes the app usable.

**Free, permanently:** manual add, status, rating, notes, TV progress, lists,
shelves.

**Paid, around £24/yr or £2.99/mo:**

- Trakt OAuth and all CSV imports (import jobs are server compute)
- Capture from text, image or URL (model spend)
- Agent tokens and MCP access
- Unlimited shelves / saved queries

Bring-your-own model key unmeters the agent features at the paid tier. The
pluggable `ModelProviding` design already allows this.

Later, if it is ever warranted: a household plan.

**Do not:** ads, data sale, or streaming affiliate links. All three contradict
the private-first claim, which is the only story Aaru has.

### A subscription for everyone except early users

Weighed 2026-12-24. Thinking, not a decision: charging stays for later.

**For:**

- Fair to the people who tried Aaru first, and a reason for others to join before the date.
- Early access needs no new table: `users.created_at` before a cutoff date is enough.
- The Apple purchase code exists (BIL-001…004), though no real purchase has been tested.
- Charging new users from their first day is easier than taking away something that was free.

**Against:**

- Every account so far would be exempt, so it earns nothing until new people arrive.
- A price at sign-up slows the one thing still unproven: whether people come back.
- The first payer brings the TMDB question: a commercial agreement, reported by third parties at
  $149 a month and not confirmed.
- Plus is sold only in the Apple apps, so new web and Android users could not pay.
- Plus unlocks nothing today: every account has the same 30 captures a day.
- Early users cost money for as long as the promise lasts.

At $2.99 a month, about $2.54 after Apple's 15% and before VAT:

| To cover | Paying users |
| --- | --- |
| TheSportsDB, $9 a month | 4 |
| TheSportsDB and TMDB at the reported $149 | 63 |

AniList requires a commercial licence above $150 of revenue a month, about 50 payers.

**If it happens:** keep the tracker free and sell Plus for what costs money to run (the assistant,
captures, sports alerts), with Plus free for accounts created before the launch date. A paywall on
the whole app is the weaker choice, because free trackers already exist. Until then, never promise
"free forever".

**Start only when all three are true:** people beyond the owner's circle return week after week
(`active_day`, OBS-001), TMDB has given a written price, and one sandbox purchase has worked from
start to finish.

## Expected size

Letterboxd Pro is about £19/yr against a very large audience. Serializd and
Simkl are small. A solo consumer tracker should expect roughly £0–300/mo unless
the agent thesis catches a different wave.

If revenue is the goal, the agent layer sold as infrastructure — "your
assistant's memory for what you watch and read" — is a larger market than the
tracker. That is a different product decision, not a pricing one.

## Open question

Aaru is worth building as an app to want to exist. As a business it needs the
agent thesis picked deliberately and built toward. That choice is not made yet,
and per the repo's own rules it should not be made before strangers have used
the current version.
