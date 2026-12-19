import { For } from 'solid-js'
import appIcon from '../assets/brand/app-icon.webp'

// The landing page's Sports section (SPT-006…009, owner 2026-12-19): what following a team gets
// you, beside a lock screen drawn in tokens. Night and on-scrim hold in both appearances, so the
// phone reads the same by day and by night. No screenshot: the score and the alert are type.

const POINTS: Array<[string, string]> = [
  [
    'Kick-off, goals, full time',
    'An alert for each, from the teams and players you follow.',
  ],
  [
    'On your lock screen',
    'On iPhone the match stays there as a Live Activity, its score moving as it goes.',
  ],
  ['League tables', 'The standings of the leagues you follow.'],
  [
    'Fight results',
    'UFC, MMA and boxing cards, fight by fight, as the results come in.',
  ],
]

function Crest(props: { code: string }) {
  return (
    <span class="grid size-11 place-items-center rounded-full bg-on-scrim/12 text-xs font-semibold tracking-wide">
      {props.code}
    </span>
  )
}

function LockScreen() {
  return (
    <div
      role="img"
      aria-label="An iPhone lock screen: a live match, Arsenal 2–1 Chelsea at 67 minutes, and an Aaru alert for the goal."
      class="mx-auto aspect-[9/18] w-full max-w-[18rem] rounded-[2.75rem] bg-night p-3 shadow-[0_30px_60px_-30px_var(--shadow)] ring-1 ring-line"
    >
      <div class="flex h-full flex-col justify-between rounded-[2.25rem] px-2 pt-8 pb-4 text-on-scrim">
        <div class="text-center" aria-hidden="true">
          <p class="text-sm font-medium opacity-75">Saturday 14 March</p>
          <p class="font-display text-6xl leading-none font-light tracking-tight tabular-nums">
            16:52
          </p>
        </div>

        <div class="flex flex-col gap-2.5">
          <div
            class="rounded-3xl bg-on-scrim/10 p-4 backdrop-blur"
            aria-hidden="true"
          >
            <div class="flex items-center justify-between gap-3">
              <Crest code="ARS" />
              <div class="text-center">
                <p class="font-display text-3xl leading-none font-semibold tabular-nums">
                  2–1
                </p>
                <p class="mt-1 text-xs opacity-75">
                  <span class="mr-1 inline-block size-1.5 rounded-full bg-gold align-middle" />
                  67′
                </p>
              </div>
              <Crest code="CHE" />
            </div>
            <p class="mt-3 text-center text-2xs font-medium tracking-[0.14em] uppercase opacity-70">
              Premier League
            </p>
          </div>

          <div
            class="flex items-start gap-3 rounded-3xl bg-on-scrim/10 p-3 backdrop-blur"
            aria-hidden="true"
          >
            <img
              src={appIcon}
              alt=""
              width="36"
              height="36"
              loading="lazy"
              class="size-9 shrink-0 rounded-[22.5%]"
            />
            <div class="min-w-0 flex-1">
              <div class="flex items-baseline justify-between gap-2">
                <p class="text-sm font-semibold">Goal · Arsenal</p>
                <p class="text-xs opacity-60">now</p>
              </div>
              <p class="truncate text-sm opacity-85">
                Arsenal 2–1 Chelsea · 67′
              </p>
            </div>
          </div>
        </div>
      </div>
    </div>
  )
}

export function SportsLive() {
  return (
    <section id="sports" class="scroll-mt-6 border-t border-line">
      <div class="mx-auto grid max-w-6xl items-center gap-14 px-5 py-20 md:grid-cols-[1.1fr_1fr] md:px-8 md:py-24">
        <div>
          <p class="inline-flex items-center gap-2 rounded-full border border-line bg-surface/70 px-3 py-1 text-xs font-medium text-muted">
            <span class="size-1.5 rounded-full bg-gold" />
            New in Aaru
          </p>
          <h2 class="mt-5 max-w-[22ch] font-display text-3xl leading-tight font-medium tracking-tight md:text-5xl">
            Your teams, live.
          </h2>
          <p class="mt-4 max-w-[48ch] text-lg leading-relaxed text-muted">
            Follow a team, a player or a promotion beside everything you watch
            and read. Aaru tells you when it matters, and stays quiet until you
            turn alerts on.
          </p>
          <dl class="mt-10 grid gap-x-8 gap-y-6 sm:grid-cols-2">
            <For each={POINTS}>
              {([title, detail]) => (
                <div class="border-l-2 border-gold/60 pl-4">
                  <dt class="font-medium">{title}</dt>
                  <dd class="mt-1 text-sm leading-relaxed text-muted">
                    {detail}
                  </dd>
                </div>
              )}
            </For>
          </dl>
        </div>
        <LockScreen />
      </div>
    </section>
  )
}
