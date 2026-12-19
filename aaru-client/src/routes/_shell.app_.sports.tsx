import { OwlEmpty } from '../components/Brand'
import { createFileRoute } from '@tanstack/solid-router'
import {
  Index,
  Match,
  Show,
  Suspense,
  Switch,
  createEffect,
  createSignal,
  lazy,
  onMount,
} from 'solid-js'
import { Alert, AlertDescription, Button, Skeleton } from '~/components/ui'
import { Segmented } from '../components/Segmented'
import { AlertOfferDialog } from '../components/sports/AlertOfferDialog'
import { DayBar } from '../components/sports/DayBar'
import { EventSheet } from '../components/sports/EventSheet'
import { FavoritesView } from '../components/sports/FavoritesView'
import { FollowDialog } from '../components/sports/FollowDialog'
import { ScheduleView } from '../components/sports/ScheduleView'
import { TablesView } from '../components/sports/TablesView'
import { localDayKey } from '../lib/calendar/model'
import { lastShown } from '../lib/presence'
import { getPushSetup } from '../lib/push/server'
import { optionalEnum, optionalString } from '../lib/search-params'
import { ALERT_OFFER_SHOWN_KEY, offersAlerts } from '../lib/sports/alert-offer'
import { followKey, inWindow } from '../lib/sports/model'
import type {
  SportEntity,
  SportEntityRef,
  SportEvent,
  SportSettings,
} from '../lib/sports/model'
import { sportSettingsQuery } from '../lib/sports/query'
import { followSport, getSportEvent, unfollowSport } from '../lib/sports/server'
import { viewerTimeZone } from '../lib/timezone'

// SPT-013: a team, player or league sheet loads on its first open.
const EntitySheet = lazy(() =>
  import('../components/sports/EntitySheet').then((m) => ({
    default: m.EntitySheet,
  })),
)

const SPORTS_DB = 'https://www.thesportsdb.com'

// SPT-003: Sports on the web, a destination of its own and the only place sports appear
// (DESIGN.md §13a). A day bar (`?date=`, SPT-011) over Favorites (that day's followed events, and
// on today the follow cards) and All (`?view=schedule`, the day of the followed leagues), then
// Tables (`?view=tables`, SPT-006, no day), an event sheet with "Where to watch", search to follow and the first-run picks. A
// sports alert opens `?event=<id>`: that event's sheet over the view (SPT-007). Scores and times depend on the
// viewer's clock and zone, so everything below the heading loads in the browser.
export const Route = createFileRoute('/_shell/app_/sports')({
  head: () => ({ meta: [{ title: 'Sports · Aaru' }] }),
  validateSearch: (
    search,
  ): { view?: 'schedule' | 'tables'; date?: string; event?: string } => {
    const date = optionalString(search.date)
    const event = optionalString(search.event)
    return {
      view: optionalEnum(search.view, ['schedule', 'tables']),
      date: date && /^\d{4}-\d{2}-\d{2}$/.test(date) ? date : undefined,
      event: event && /^\d{1,20}$/.test(event) ? event : undefined,
    }
  },
  loader: async ({ context: { queryClient } }) => ({
    // Without an answer the page says Sports are off, as the nav hides the tab.
    settings: await queryClient
      .query(sportSettingsQuery)
      .catch((): SportSettings | null => null),
  }),
  component: SportsPage,
})

type View = 'favorites' | 'schedule' | 'tables'

function SportsPage() {
  const loaded = Route.useLoaderData()
  const search = Route.useSearch()
  const navigate = Route.useNavigate()
  const [today, setToday] = createSignal<string | null>(null)
  const [timeZone, setTimeZone] = createSignal('UTC')
  const [searching, setSearching] = createSignal(false)
  const searched = lastShown(() => (searching() ? true : null))
  const [event, setEvent] = createSignal<SportEvent | null>(null)
  const shownEvent = lastShown(event)
  // SPT-013: one league, team or player's sheet. Only one sheet is open at a time.
  const [openedEntity, setEntity] = createSignal<SportEntityRef | null>(null)
  const shownEntity = lastShown(openedEntity)
  const openEntity = (ref: SportEntityRef) => {
    setEvent(null)
    setSearching(false)
    setEntity({
      kind: ref.kind,
      id: ref.id,
      name: ref.name,
      badgeUrl: ref.badgeUrl,
    })
  }
  const openEvent = (next: SportEvent) => {
    setEntity(null)
    setEvent(next)
  }
  const [overrides, setOverrides] = createSignal(new Map<string, boolean>())
  const [busy, setBusy] = createSignal(new Set<string>())
  const [version, setVersion] = createSignal(0)
  const [problem, setProblem] = createSignal<string | null>(null)
  // The Sports switch offered after a follow, once the follow dialog has closed.
  const [pendingOffer, setPendingOffer] = createSignal<SportEntity | null>(null)
  const [offer, setOffer] = createSignal<SportEntity | null>(null)
  const shownOffer = lastShown(offer)

  createEffect(() => {
    const waiting = pendingOffer()
    if (waiting && !searching()) {
      setPendingOffer(null)
      setOffer(waiting)
    }
  })

  onMount(() => {
    setTimeZone(viewerTimeZone())
    setToday(localDayKey(new Date()))
    const opened = search().event
    if (opened) void openFromAlert(opened)
  })

  // A tapped alert names only the event: its sheet opens once the event is known, and the
  // address drops it so a reload does not open it again.
  async function openFromAlert(id: string) {
    void navigate({
      search: (prev) => ({ ...prev, event: undefined }),
      replace: true,
    })
    try {
      const found = await getSportEvent({ data: { id } })
      setEvent(found.event)
    } catch (error) {
      setProblem(
        error instanceof Error
          ? error.message
          : 'That event could not be loaded.',
      )
    }
  }

  const available = () => loaded().settings?.available === true
  const view = (): View => search().view ?? 'favorites'
  const date = (day: string) => {
    const chosen = search().date
    return chosen && inWindow(chosen, day) ? chosen : day
  }

  const isFollowing = (entity: SportEntity) =>
    overrides().get(followKey(entity)) ?? entity.following
  const isBusy = (entity: SportEntity) => busy().has(followKey(entity))

  async function toggle(entity: SportEntity) {
    const key = followKey(entity)
    if (busy().has(key)) return
    const follow = !isFollowing(entity)
    setBusy((set) => new Set(set).add(key))
    setProblem(null)
    try {
      if (follow)
        await followSport({ data: { kind: entity.kind, id: entity.id } })
      else await unfollowSport({ data: { kind: entity.kind, id: entity.id } })
      setOverrides((map) => new Map(map).set(key, follow))
      setVersion((v) => v + 1)
      if (follow) void queueAlertOffer(entity)
    } catch (error) {
      setProblem(
        error instanceof Error
          ? error.message
          : follow
            ? 'That was not followed.'
            : 'That was not unfollowed.',
      )
    } finally {
      setBusy((set) => {
        const next = new Set(set)
        next.delete(key)
        return next
      })
    }
  }

  // Once per browser, after a follow the Sports switch would alert for, and only while it is off.
  // Already on counts as offered.
  async function queueAlertOffer(entity: SportEntity) {
    if (!offersAlerts(entity) || offerShown()) return
    try {
      const setup = await getPushSetup()
      localStorage.setItem(ALERT_OFFER_SHOWN_KEY, '1')
      if (!setup.settings.sports) setPendingOffer(entity)
    } catch {
      // No offer this time; the switch is in Settings.
    }
  }

  return (
    <div class="flex-1">
      <div class="w-full min-w-0 px-4 pt-6 pb-16 md:px-8 lg:pt-8 2xl:px-12">
        <div class="mt-6 flex flex-wrap items-end justify-between gap-4">
          <div>
            <h1 class="font-display text-4xl font-medium tracking-tight">
              Sports
            </h1>
            <p class="mt-2 text-muted">
              Live scores, fixtures and results for what you follow.
            </p>
          </div>
          <Show when={available()}>
            <Button variant="outline" onClick={() => setSearching(true)}>
              Follow
            </Button>
          </Show>
        </div>

        <Show
          when={available()}
          fallback={
            <OwlEmpty
              class="mt-12"
              pose="sleeping"
              title="Sports are off right now"
              body="Scores and fixtures are not available on this server."
            />
          }
        >
          <Segmented
            label="Sports view"
            class="mt-6"
            itemClass="px-4 py-1.5 text-sm"
            options={[
              { value: 'favorites', label: 'Favorites' },
              { value: 'schedule', label: 'All' },
              { value: 'tables', label: 'Tables' },
            ]}
            value={view()}
            onChange={(next) =>
              void navigate({
                // The chosen day stays as the view changes; Tables has none.
                search: (prev) => ({
                  view: next === 'favorites' ? undefined : next,
                  date: next === 'tables' ? undefined : prev.date,
                }),
                replace: true,
              })
            }
          />

          <Show when={problem()}>
            {(message) => (
              <Alert variant="destructive" class="mt-4">
                <AlertDescription>{message()}</AlertDescription>
              </Alert>
            )}
          </Show>

          <Show
            when={today()}
            fallback={
              <div class="mt-6 grid gap-4 md:grid-cols-2" aria-hidden="true">
                <Index each={[0, 1]}>
                  {() => <Skeleton class="h-44 rounded-card" />}
                </Index>
              </div>
            }
          >
            {(day) => (
              <>
                <Show when={view() !== 'tables'}>
                  <div class="mt-6 mb-6">
                    <DayBar
                      date={date(day())}
                      today={day()}
                      onChange={(next) =>
                        void navigate({
                          search: (prev) => ({
                            ...prev,
                            date: next === day() ? undefined : next,
                          }),
                          replace: true,
                          resetScroll: false,
                        })
                      }
                    />
                  </div>
                </Show>
                <Switch>
                  <Match when={view() === 'favorites'}>
                    <ScheduleView
                      date={date(day())}
                      today={day()}
                      timeZone={timeZone()}
                      scope="favorites"
                      version={version()}
                      onOpenEvent={openEvent}
                      onSearch={() => setSearching(true)}
                    />
                    <Show when={date(day()) === day()}>
                      <h2 class="mt-12 font-display text-xl font-medium">
                        Following
                      </h2>
                      <FavoritesView
                        timeZone={timeZone()}
                        today={day()}
                        version={version()}
                        isFollowing={isFollowing}
                        isBusy={isBusy}
                        onToggle={(entity) => void toggle(entity)}
                        onOpenEvent={openEvent}
                        onOpenEntity={openEntity}
                        onSearch={() => setSearching(true)}
                      />
                    </Show>
                  </Match>
                  <Match when={view() === 'schedule'}>
                    <ScheduleView
                      date={date(day())}
                      today={day()}
                      timeZone={timeZone()}
                      scope="all"
                      version={version()}
                      onOpenEvent={openEvent}
                      onSearch={() => setSearching(true)}
                    />
                  </Match>
                  <Match when={view() === 'tables'}>
                    <TablesView
                      version={version()}
                      onSearch={() => setSearching(true)}
                    />
                  </Match>
                </Switch>
              </>
            )}
          </Show>
        </Show>

        <footer class="mt-16 border-t border-line pt-6 text-xs text-muted">
          Data:{' '}
          <a href={SPORTS_DB} rel="noopener" class="hover:underline">
            TheSportsDB
          </a>
        </footer>
      </div>

      {/* Mounted from the first open on, so closing plays the exit (WEB-011). */}
      <Show when={searched()}>
        <FollowDialog
          open={searching()}
          isFollowing={isFollowing}
          isBusy={isBusy}
          onToggle={(entity) => void toggle(entity)}
          onOpenEntity={openEntity}
          toggleProblem={problem()}
          onClose={() => setSearching(false)}
        />
      </Show>
      <Show when={shownOffer()}>
        {(shown) => (
          <AlertOfferDialog
            entity={shown()}
            open={offer() !== null}
            onClose={() => setOffer(null)}
          />
        )}
      </Show>
      <Show when={shownEvent()}>
        {(shown) => (
          <EventSheet
            event={shown()}
            open={event() !== null}
            timeZone={timeZone()}
            today={today() ?? localDayKey(new Date())}
            onOpenEntity={openEntity}
            onPinChange={() => setVersion((v) => v + 1)}
            onClose={() => setEvent(null)}
          />
        )}
      </Show>
      <Show when={shownEntity()}>
        {(shown) => (
          <Suspense>
            <EntitySheet
              entity={shown()}
              open={openedEntity() !== null}
              timeZone={timeZone()}
              today={today() ?? localDayKey(new Date())}
              isFollowing={isFollowing}
              isBusy={isBusy}
              onToggle={(entity) => void toggle(entity)}
              onOpenEvent={openEvent}
              onClose={() => setEntity(null)}
            />
          </Suspense>
        )}
      </Show>
    </div>
  )
}

function offerShown() {
  try {
    return localStorage.getItem(ALERT_OFFER_SHOWN_KEY) !== null
  } catch {
    return true
  }
}
