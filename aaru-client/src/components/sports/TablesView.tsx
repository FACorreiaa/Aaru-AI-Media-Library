import {
  For,
  Index,
  Match,
  Show,
  Switch,
  createEffect,
  createSignal,
  on,
  onMount,
} from 'solid-js'
import {
  Alert,
  AlertDescription,
  Button,
  Card,
  Skeleton,
} from '~/components/ui'
import { standingsState } from '../../lib/sports/model'
import type { LiveState, SportStandingsList } from '../../lib/sports/model'
import { createNearLive } from '../../lib/sports/near-live'
import { getSportStandingsList } from '../../lib/sports/server'
import { SportBadge } from './SportBadge'
import { StandingsTable } from './StandingsTable'

const UNAVAILABLE = 'Sports aren’t answering right now.'

/**
 * SPT-006's Tables: the current table of each league the user follows, then of their followed
 * teams' leagues, at most ten, in follow order. Cards (UFC, WWE) have none. A table still
 * being fetched is asked for again a few seconds later.
 */
export function TablesView(props: { version: number; onSearch: () => void }) {
  const [list, setList] = createSignal<SportStandingsList | null>(null)
  const [problem, setProblem] = createSignal<string | null>(null)
  let latest = 0

  async function load(quiet: boolean): Promise<LiveState | null> {
    const request = ++latest
    if (!quiet) setProblem(null)
    try {
      const found = await getSportStandingsList()
      if (request !== latest) return null
      setList(found)
      setProblem(found.unavailable ? UNAVAILABLE : null)
      return standingsState(found)
    } catch (error) {
      if (request !== latest) return null
      const shown = list()
      if (!quiet || !shown)
        setProblem(
          error instanceof Error
            ? error.message
            : 'The tables could not be loaded.',
        )
      return shown ? standingsState(shown) : null
    }
  }

  const nearLive = createNearLive(() => load(true))
  onMount(() => void load(false).then(nearLive.plan))
  createEffect(
    on(
      () => props.version,
      () => {
        nearLive.reset()
        void load(true).then(nearLive.plan)
      },
      { defer: true },
    ),
  )

  return (
    <div class="mt-6">
      <Show when={problem()}>
        {(message) => (
          <Alert variant="destructive" class="mb-4">
            <AlertDescription>{message()}</AlertDescription>
          </Alert>
        )}
      </Show>
      <Switch>
        <Match when={list() === null && !problem()}>
          <div class="flex flex-col gap-4" aria-hidden="true">
            <Index each={[0, 1]}>
              {() => <Skeleton class="h-64 rounded-card" />}
            </Index>
          </div>
        </Match>
        <Match when={list() && list()!.items.length === 0}>
          <div class="max-w-prose py-8">
            <p class="font-display text-lg font-medium">No tables yet</p>
            <p class="mt-1 text-sm text-muted">
              Tables show for the leagues you follow and your teams’ leagues.
              Fight cards have none.
            </p>
            <Button
              variant="outline"
              class="mt-4"
              onClick={() => props.onSearch()}
            >
              Follow a league or team
            </Button>
          </div>
        </Match>
        <Match when={list() && list()!.items.length > 0}>
          <div class="flex flex-col gap-6">
            <For each={list()!.items}>
              {(table) => (
                <Card
                  class="gap-0 py-4"
                  aria-label={table.league ?? 'League table'}
                >
                  <div class="flex items-center gap-2 px-4">
                    <SportBadge
                      url={table.badgeUrl}
                      name={table.league ?? '?'}
                      class="size-7"
                    />
                    <h2 class="truncate font-display text-lg font-medium">
                      {table.league ?? 'League'}
                    </h2>
                    <Show when={table.season}>
                      {(season) => (
                        <span class="text-xs text-muted">{season()}</span>
                      )}
                    </Show>
                  </div>
                  <div class="mt-3 px-2">
                    <Switch>
                      <Match when={table.pending && table.rows.length === 0}>
                        <Skeleton class="mx-2 h-40 rounded-row" />
                      </Match>
                      <Match when={table.rows.length === 0}>
                        <p class="px-2 text-sm text-muted">
                          No table is listed for this league.
                        </p>
                      </Match>
                      <Match when={table.rows.length > 0}>
                        <StandingsTable rows={table.rows} />
                      </Match>
                    </Switch>
                  </div>
                </Card>
              )}
            </For>
          </div>
        </Match>
      </Switch>
    </div>
  )
}
