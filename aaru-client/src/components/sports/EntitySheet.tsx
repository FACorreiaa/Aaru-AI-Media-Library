import {
  For,
  Match,
  Show,
  Switch,
  createEffect,
  createSignal,
  on,
} from 'solid-js'
import {
  Alert,
  AlertDescription,
  Button,
  Dialog,
  DialogContent,
  DialogPortal,
  DialogTitle,
  Skeleton,
} from '~/components/ui'
import { KIND_LABEL, entityLine } from '../../lib/sports/model'
import type {
  SportEntity,
  SportEntityPage,
  SportEntityRef,
  SportEvent,
} from '../../lib/sports/model'
import { getSportEntity } from '../../lib/sports/server'
import { EventRow } from './EventRow'
import { SportBadge } from './SportBadge'

/**
 * SPT-013's sheet for one league, team or player: badge, name, Follow, then what is live, its
 * next fixtures and its results (the provider lists a few each way). A fighter's are their
 * promotion's cards. Opened from a follow card, an event's side or a search hit. `open` false
 * keeps it on its last entity while the exit plays (WEB-011).
 */
export function EntitySheet(props: {
  entity: SportEntityRef
  open: boolean
  timeZone: string
  today: string
  isFollowing: (entity: SportEntity) => boolean
  isBusy: (entity: SportEntity) => boolean
  onToggle: (entity: SportEntity) => void
  onOpenEvent: (event: SportEvent) => void
  onClose: () => void
}) {
  const [page, setPage] = createSignal<SportEntityPage | null>(null)
  const [problem, setProblem] = createSignal<string | null>(null)
  let latest = 0
  let retry: ReturnType<typeof setTimeout> | undefined

  async function load(ref: SportEntityRef, quiet = false) {
    const request = ++latest
    clearTimeout(retry)
    if (!quiet) {
      setPage(null)
      setProblem(null)
    }
    try {
      const found = await getSportEntity({
        data: { kind: ref.kind, id: ref.id },
      })
      if (request !== latest) return
      setPage(found)
      if (found.unavailable) setProblem('Sports aren’t answering right now.')
      // Fixtures still being fetched: ask again in a few seconds.
      else if (found.pending)
        retry = setTimeout(() => void load(ref, true), 4000)
    } catch (error) {
      if (request === latest && !quiet)
        setProblem(
          error instanceof Error ? error.message : 'That could not be loaded.',
        )
    }
  }

  createEffect(
    on(
      () => (props.open ? `${props.entity.kind}/${props.entity.id}` : null),
      (key) => {
        if (key) void load(props.entity)
        else clearTimeout(retry)
      },
    ),
  )

  const loaded = () => {
    const found = page()
    return found &&
      found.entity.kind === props.entity.kind &&
      found.entity.id === props.entity.id
      ? found
      : null
  }
  const entity = () => loaded()?.entity
  const empty = () => {
    const found = loaded()
    return (
      !!found &&
      !found.pending &&
      found.live.length + found.next.length + found.previous.length === 0
    )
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
          aria-labelledby="sport-entity-title"
          class="block max-h-[90dvh] gap-0 overflow-y-auto p-0 sm:max-w-lg"
        >
          <div class="flex items-center gap-3 px-5 pt-5 pr-12">
            <SportBadge
              url={entity()?.badgeUrl ?? props.entity.badgeUrl ?? undefined}
              name={props.entity.name}
              class="size-12"
            />
            <div class="min-w-0 flex-1">
              <DialogTitle
                id="sport-entity-title"
                class="truncate font-display text-xl leading-tight font-medium"
              >
                {entity()?.name ?? props.entity.name}
              </DialogTitle>
              <Show when={entity()}>
                {(shown) => (
                  <p class="truncate text-xs text-muted">
                    {KIND_LABEL[shown().kind]} · {entityLine(shown())}
                  </p>
                )}
              </Show>
            </div>
            <Show when={entity()}>
              {(shown) => (
                <Button
                  variant={props.isFollowing(shown()) ? 'outline' : 'default'}
                  size="sm"
                  disabled={props.isBusy(shown())}
                  onClick={() => props.onToggle(shown())}
                >
                  {props.isFollowing(shown()) ? 'Following' : 'Follow'}
                </Button>
              )}
            </Show>
          </div>

          <div class="flex flex-col gap-1 px-3 pt-4 pb-6">
            <Show when={problem()}>
              {(message) => (
                <Alert variant="destructive" class="mx-2">
                  <AlertDescription>{message()}</AlertDescription>
                </Alert>
              )}
            </Show>
            <Switch>
              <Match when={!loaded() && !problem()}>
                <div class="flex flex-col gap-2 px-2" aria-label="Loading">
                  <Skeleton class="h-12 rounded-row" />
                  <Skeleton class="h-12 rounded-row" />
                  <Skeleton class="h-12 rounded-row" />
                </div>
              </Match>
              <Match when={empty()}>
                <p class="px-2 py-3 text-sm text-muted">No fixtures listed.</p>
              </Match>
              <Match when={loaded()}>
                {(found) => (
                  <>
                    <Part
                      title="Live"
                      events={found().live}
                      timeZone={props.timeZone}
                      today={props.today}
                      onOpen={props.onOpenEvent}
                    />
                    <Part
                      title="Next"
                      events={found().next}
                      timeZone={props.timeZone}
                      today={props.today}
                      onOpen={props.onOpenEvent}
                    />
                    <Part
                      title="Results"
                      events={found().previous}
                      timeZone={props.timeZone}
                      today={props.today}
                      onOpen={props.onOpenEvent}
                    />
                    <Show when={found().pending}>
                      <p class="px-2 pt-2 text-xs text-muted">
                        Fetching fixtures…
                      </p>
                    </Show>
                  </>
                )}
              </Match>
            </Switch>
          </div>
        </DialogContent>
      </DialogPortal>
    </Dialog>
  )
}

function Part(props: {
  title: string
  events: SportEvent[]
  timeZone: string
  today: string
  onOpen: (event: SportEvent) => void
}) {
  return (
    <Show when={props.events.length > 0}>
      <p class="eyebrow px-2 pt-3">{props.title}</p>
      <ul class="flex flex-col divide-y divide-line">
        <For each={props.events}>
          {(event) => (
            <li>
              <EventRow
                event={event}
                timeZone={props.timeZone}
                today={props.today}
                showDay
                onOpen={props.onOpen}
              />
            </li>
          )}
        </For>
      </ul>
    </Show>
  )
}
