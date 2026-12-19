import { Link } from '@tanstack/solid-router'
import { For, Show, createEffect, createSignal, on } from 'solid-js'
import {
  Button,
  Collapsible,
  CollapsibleContent,
  CollapsibleTrigger,
  Dialog,
  DialogContent,
  DialogPortal,
  Skeleton,
} from '~/components/ui'
import { cn } from '~/lib/utils'
import { countryName } from '../../lib/sports/countries'
import {
  boutDetail,
  boutLine,
  boutSegments,
  clockLabel,
  eventTitle,
  groupBroadcasts,
  hasScore,
  isCard,
  placeLine,
  statusLabel,
  whenLine,
} from '../../lib/sports/model'
import type {
  SportBout,
  SportBroadcast,
  SportEvent,
  SportEntityRef,
  SportEventDetail,
  SportSide,
  SportStandings,
} from '../../lib/sports/model'
import {
  getSportEvent,
  getSportStandings,
  pinSportEvent,
  unpinSportEvent,
} from '../../lib/sports/server'
import { ShareDialog } from '../ShareDialog'
import { SportBadge } from './SportBadge'
import { StandingsTable } from './StandingsTable'

/**
 * SPT-003's event sheet: the sides with badges, the score or the kick-off, status, venue and
 * round, then "Where to watch": the chosen country's channels first, a pointer to Sports
 * settings when no country is chosen, and "Other countries" folded, grouped by country. `open`
 * false keeps it on its last event while the exit plays (WEB-011).
 */
export function EventSheet(props: {
  event: SportEvent
  open: boolean
  timeZone: string
  today: string
  /** SPT-013: a side's own sheet. */
  onOpenEntity?: (entity: SportEntityRef) => void
  /** SPT-014: a star or unstar landed; Favorites reloads. */
  onPinChange?: () => void
  onClose: () => void
}) {
  const [detail, setDetail] = createSignal<SportEventDetail | null>(null)
  const [problem, setProblem] = createSignal<string | null>(null)
  let latest = 0

  async function load(id: string) {
    const request = ++latest
    setDetail(null)
    setProblem(null)
    try {
      const found = await getSportEvent({ data: { id } })
      if (request === latest) setDetail(found)
    } catch (error) {
      if (request === latest)
        setProblem(
          error instanceof Error
            ? error.message
            : 'That event could not be loaded.',
        )
    }
  }

  createEffect(
    on(
      () => (props.open ? props.event.id : null),
      (id) => {
        if (id) void load(id)
      },
    ),
  )

  // The row's own copy draws at once; the detail's fresher line replaces it when it lands.
  const event = () => {
    const fresh = detail()?.event
    return fresh && fresh.id === props.event.id ? fresh : props.event
  }
  const live = () => event().status === 'live'
  const place = () => placeLine(event())
  // SPT-014: the star, drawn at once and put back if the server refuses it.
  const [pinned, setPinned] = createSignal<boolean | null>(null)
  const [pinning, setPinning] = createSignal(false)
  const [pinProblem, setPinProblem] = createSignal<string | null>(null)
  createEffect(
    on(
      () => props.event.id,
      () => setPinned(null),
    ),
  )
  const isPinned = () => pinned() ?? event().isPinned ?? false
  async function togglePin() {
    if (pinning()) return
    const next = !isPinned()
    setPinned(next)
    setPinning(true)
    setPinProblem(null)
    try {
      await (next ? pinSportEvent : unpinSportEvent)({
        data: { id: props.event.id },
      })
      props.onPinChange?.()
    } catch (error) {
      setPinned(!next)
      setPinProblem(
        error instanceof Error ? error.message : 'That was not starred.',
      )
    } finally {
      setPinning(false)
    }
  }
  const [sharing, setSharing] = createSignal(false)
  // Mounted on first open, then kept, so closing plays the exit (WEB-011).
  const [sharedOnce, setSharedOnce] = createSignal(false)
  const share = () => {
    setSharedOnce(true)
    setSharing(true)
  }

  return (
    <Dialog
      open={props.open}
      onOpenChange={(open) => {
        if (!open) props.onClose()
      }}
    >
      <DialogPortal>
        <DialogContent
          placement="sheet"
          showCloseButton={false}
          aria-labelledby="sport-event-title"
          class="block max-h-[90dvh] gap-0 overflow-y-auto p-0 sm:max-w-lg"
        >
          <div class="flex items-start justify-between gap-4 px-5 pt-5">
            <div class="flex min-w-0 items-center gap-2">
              <Show when={event().league}>
                {(league) => (
                  <>
                    <SportBadge
                      url={event().leagueBadgeUrl}
                      name={league()}
                      class="size-5"
                    />
                    <p class="eyebrow truncate">{league()}</p>
                  </>
                )}
              </Show>
            </div>
            <div class="flex shrink-0 items-center gap-4">
              <Button
                variant="ghost"
                size="bare"
                class="text-sm"
                aria-pressed={isPinned()}
                disabled={pinning()}
                title={
                  isPinned()
                    ? 'Starred: in Favorites on its day, with alerts'
                    : 'Star: show it in Favorites on its day, with alerts'
                }
                onClick={() => void togglePin()}
              >
                {isPinned() ? '★ Starred' : '☆ Star'}
              </Button>
              <Button
                variant="ghost"
                size="bare"
                class="text-sm"
                onClick={share}
              >
                Share
              </Button>
              <Button
                variant="ghost"
                size="bare"
                class="text-sm"
                onClick={() => props.onClose()}
              >
                Done
              </Button>
            </div>
          </div>

          <Show when={pinProblem()}>
            {(message) => (
              <p role="alert" class="px-5 pt-2 text-sm text-danger">
                {message()}
              </p>
            )}
          </Show>

          <h2 id="sport-event-title" class="sr-only">
            {eventTitle(event())}
          </h2>

          <Show
            when={!isCard(event())}
            fallback={
              <div class="px-5 pt-3">
                <Show when={event().imageUrl}>
                  {(src) => (
                    <img
                      src={src()}
                      alt=""
                      referrerpolicy="no-referrer"
                      class="aspect-video w-full rounded-panel bg-surface object-cover"
                    />
                  )}
                </Show>
                <p
                  aria-hidden="true"
                  class="mt-3 font-display text-2xl leading-tight font-medium"
                >
                  {event().name}
                </p>
              </div>
            }
          >
            <div
              aria-hidden="true"
              class="grid grid-cols-[1fr_auto_1fr] items-start gap-3 px-5 pt-5"
            >
              <SideBlock side={event().home} onOpen={props.onOpenEntity} />
              <div class="flex min-w-24 flex-col items-center pt-3 text-center">
                <Show
                  when={hasScore(event())}
                  fallback={
                    <span class="font-display text-2xl font-medium tabular-nums">
                      {event().status === 'scheduled'
                        ? statusLabel(event(), props.timeZone)
                        : 'v'}
                    </span>
                  }
                >
                  <span
                    class={cn(
                      'font-display text-4xl font-medium tabular-nums',
                      live() && 'text-accent',
                    )}
                  >
                    {event().home?.score}–{event().away?.score}
                  </span>
                </Show>
              </div>
              <SideBlock side={event().away} onOpen={props.onOpenEntity} />
            </div>
          </Show>

          <div class="mt-4 flex flex-col items-center gap-1 px-5 text-center text-sm">
            <Show
              when={live()}
              fallback={
                <p
                  class={cn(
                    'font-medium',
                    (event().status === 'postponed' ||
                      event().status === 'cancelled') &&
                      'text-danger',
                  )}
                >
                  {event().status === 'scheduled'
                    ? whenLine(event(), props.today, props.timeZone)
                    : statusLabel(event(), props.timeZone)}
                </p>
              }
            >
              <p class="flex items-center gap-1.5 font-semibold text-accent">
                <span
                  aria-hidden="true"
                  class="size-2 rounded-full bg-accent"
                />
                Live
                <Show when={clockLabel(event().progress)}>
                  {(clock) => <span>· {clock()}</span>}
                </Show>
              </p>
            </Show>
            <Show when={place()}>
              {(line) => <p class="text-muted">{line()}</p>}
            </Show>
          </div>

          <Show when={isCard(event()) && detail()}>
            {(found) => (
              <CardResults
                bouts={found().bouts ?? []}
                started={event().status !== 'scheduled'}
              />
            )}
          </Show>

          {/* Keyed: another match's league starts its own folded table. */}
          <Show keyed when={!isCard(event()) ? event().leagueId : undefined}>
            {(leagueId) => (
              <LeagueTable leagueId={leagueId} league={event().league} />
            )}
          </Show>

          <section
            aria-labelledby="where-to-watch"
            class="mt-6 border-t border-line px-5 pt-4 pb-6"
          >
            <h3 id="where-to-watch" class="font-display text-lg font-medium">
              Where to watch
            </h3>
            <Show
              when={detail()}
              fallback={
                <Show
                  when={problem()}
                  fallback={
                    <div class="mt-3 flex flex-col gap-2" aria-hidden="true">
                      <Skeleton class="h-5 w-40 rounded-row" />
                      <Skeleton class="h-5 w-32 rounded-row" />
                    </div>
                  }
                >
                  {(message) => (
                    <p role="alert" class="mt-2 text-sm text-danger">
                      {message()}
                    </p>
                  )}
                </Show>
              }
            >
              {(found) => <WhereToWatch detail={found()} />}
            </Show>
          </section>
          <Show when={sharedOnce()}>
            <ShareDialog
              open={sharing()}
              target={{ kind: 'sport_event', id: event().id }}
              name={eventTitle(event())}
              onClose={() => setSharing(false)}
            />
          </Show>
        </DialogContent>
      </DialogPortal>
    </Dialog>
  )
}

function SideBlock(props: {
  side?: SportSide
  onOpen?: (entity: SportEntityRef) => void
}) {
  const body = () => (
    <>
      <SportBadge
        url={props.side?.badgeUrl}
        name={props.side?.name ?? '?'}
        class="size-14"
      />
      <span class="line-clamp-2 text-sm font-semibold">
        {props.side?.name ?? 'To be decided'}
      </span>
    </>
  )
  const team = () => {
    const side = props.side
    return side?.id && props.onOpen
      ? {
          kind: 'team' as const,
          id: side.id,
          name: side.name,
          badgeUrl: side.badgeUrl,
        }
      : null
  }
  return (
    <Show
      when={team()}
      fallback={
        <div class="flex min-w-0 flex-col items-center gap-2 text-center">
          {body()}
        </div>
      }
    >
      {(ref) => (
        <Button
          variant="ghost"
          class="h-auto min-w-0 flex-col items-center gap-2 p-1 text-center text-ink"
          aria-label={`Open ${ref().name}`}
          onClick={() => props.onOpen?.(ref())}
        >
          {body()}
        </Button>
      )}
    </Show>
  )
}

function WhereToWatch(props: { detail: SportEventDetail }) {
  const groups = () => groupBroadcasts(props.detail.elsewhere)
  const code = () => props.detail.watchCountryCode
  const none = () =>
    props.detail.inYourCountry.length === 0 && groups().length === 0
  return (
    <Show
      when={!none()}
      fallback={
        <p class="mt-2 text-sm text-muted">
          No channels are listed for this event.
        </p>
      }
    >
      <Show
        when={props.detail.inYourCountry.length > 0}
        fallback={
          <Show
            when={code()}
            fallback={
              <p class="mt-2 text-sm text-muted">
                Choose your country in{' '}
                <Link
                  to="/app/settings/friends"
                  hash="sports"
                  class="font-medium text-accent hover:underline"
                >
                  Sports settings
                </Link>{' '}
                to see its channels first.
              </p>
            }
          >
            {(country) => (
              <p class="mt-2 text-sm text-muted">
                No channels listed in {countryName(country())}.
              </p>
            )}
          </Show>
        }
      >
        <Show when={code()}>
          {(country) => <p class="eyebrow mt-3">{countryName(country())}</p>}
        </Show>
        <Channels channels={props.detail.inYourCountry} />
      </Show>

      <Show when={groups().length > 0}>
        <Collapsible class="group mt-4 rounded-panel border border-line">
          <CollapsibleTrigger class="flex w-full cursor-pointer items-center justify-between gap-4 rounded-panel px-4 py-3 text-left text-sm font-semibold">
            Other countries
            <span
              aria-hidden="true"
              class="text-lg leading-none text-muted transition-transform group-data-[expanded]:rotate-45"
            >
              +
            </span>
          </CollapsibleTrigger>
          <CollapsibleContent class="px-4 pb-4">
            <For each={groups()}>
              {(group) => (
                <div class="mt-3 first:mt-0">
                  <p class="eyebrow">{group.country}</p>
                  <Channels channels={group.channels} />
                </div>
              )}
            </For>
          </CollapsibleContent>
        </Collapsible>
      </Show>
    </Show>
  )
}

function Channels(props: { channels: SportBroadcast[] }) {
  return (
    <ul class="mt-1.5 flex flex-col gap-1.5">
      <For each={props.channels}>
        {(broadcast) => (
          <li class="flex items-center gap-2 text-sm">
            <Show when={broadcast.logoUrl}>
              {(src) => (
                <img
                  src={src()}
                  alt=""
                  loading="lazy"
                  referrerpolicy="no-referrer"
                  class="h-5 w-8 shrink-0 object-contain"
                />
              )}
            </Show>
            <span>{broadcast.channel}</span>
          </li>
        )}
      </For>
    </ul>
  )
}

/**
 * SPT-009: a card's results, fight by fight, under its segments, as the provider has posted
 * them so far. The provider posts results as the card goes or after it, never live.
 */
function CardResults(props: { bouts: SportBout[]; started: boolean }) {
  return (
    <section
      aria-labelledby="card-results"
      class="mt-6 border-t border-line px-5 pt-4"
    >
      <h3 id="card-results" class="font-display text-lg font-medium">
        Results
      </h3>
      <Show
        when={props.bouts.length > 0}
        fallback={
          <p class="mt-2 text-sm text-muted">
            {props.started
              ? 'Results show here as they are posted, fight by fight.'
              : 'Results show here once the card starts.'}
          </p>
        }
      >
        <For each={boutSegments(props.bouts)}>
          {(segment) => (
            <div class="mt-3">
              <Show when={segment.name}>
                {(name) => <p class="eyebrow">{name()}</p>}
              </Show>
              <ul class="mt-1.5 flex flex-col divide-y divide-line">
                <For each={segment.bouts}>
                  {(bout) => (
                    <li class="py-2 text-sm">
                      <p class="font-medium">{boutLine(bout)}</p>
                      <p class="text-xs text-muted">
                        {[bout.weightClass, boutDetail(bout)]
                          .filter(Boolean)
                          .join(' · ')}
                      </p>
                    </li>
                  )}
                </For>
              </ul>
            </div>
          )}
        </For>
      </Show>
    </section>
  )
}

/** SPT-006: the match's league table, folded, fetched on the first open. */
function LeagueTable(props: { leagueId: string; league?: string }) {
  const [table, setTable] = createSignal<SportStandings | null>(null)
  const [problem, setProblem] = createSignal<string | null>(null)
  let asked = false

  async function load() {
    if (asked) return
    asked = true
    try {
      setTable(await getSportStandings({ data: { id: props.leagueId } }))
    } catch (error) {
      asked = false
      setProblem(
        error instanceof Error
          ? error.message
          : 'That table could not be loaded.',
      )
    }
  }

  return (
    <div class="mt-6 border-t border-line px-5 pt-4">
      <Collapsible
        class="group rounded-panel border border-line"
        onOpenChange={(open) => {
          if (open) void load()
        }}
      >
        <CollapsibleTrigger class="flex w-full cursor-pointer items-center justify-between gap-4 rounded-panel px-4 py-3 text-left text-sm font-semibold">
          {props.league ? `${props.league} table` : 'League table'}
          <span
            aria-hidden="true"
            class="text-lg leading-none text-muted transition-transform group-data-[expanded]:rotate-45"
          >
            +
          </span>
        </CollapsibleTrigger>
        <CollapsibleContent class="px-2 pb-3">
          <Show
            when={table()}
            fallback={
              <Show
                when={problem()}
                fallback={<Skeleton class="mx-2 h-32 rounded-row" />}
              >
                {(message) => (
                  <p role="alert" class="px-2 text-sm text-danger">
                    {message()}
                  </p>
                )}
              </Show>
            }
          >
            {(found) => (
              <Show
                when={found().rows.length > 0}
                fallback={
                  <p class="px-2 text-sm text-muted">
                    No table is listed for this league.
                  </p>
                }
              >
                <StandingsTable rows={found().rows} />
              </Show>
            )}
          </Show>
        </CollapsibleContent>
      </Collapsible>
    </div>
  )
}
