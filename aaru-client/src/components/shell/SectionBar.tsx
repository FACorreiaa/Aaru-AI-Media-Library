import { Link, useLocation, useNavigate } from '@tanstack/solid-router'
import { Match, Show, Switch } from 'solid-js'
import {
  KIND_PAGES,
  LIBRARY_VIEWS,
  MEDIA,
  barFor,
  isMediaKind,
} from '../../lib/shell/nav'
import type { Bar, Media } from '../../lib/shell/nav'
import { BarMenu } from './BarMenu'
import { ChevronDownIcon } from './icons'

const menuButton =
  'inline-flex min-h-9 items-center gap-1.5 rounded-field border border-line bg-surface px-3 text-sm font-medium text-ink hover:border-line-strong'

/** A row of links drawn as the segmented control: each part is a page, so each is a link. */
const track = 'flex w-fit rounded-field bg-stone p-0.5'
const part =
  'inline-flex min-h-8 items-center rounded-row px-3 text-sm font-medium text-muted transition-colors hover:text-ink focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ring aria-[current=page]:bg-surface aria-[current=page]:text-ink aria-[current=page]:shadow-xs sm:px-4 dark:aria-[current=page]:bg-medallion'
// The router marks a link current on any page under it; only the part on screen is.
const exact = { exact: true }
const here = (is: boolean) => (is ? 'page' : false)

/**
 * The row above Library's and Explore's own pages (FLD-003): Library's View menu and its kind;
 * Explore's four parts, with the kind on Today and Groups, Friends and Board on Groups. Every
 * choice is an address, so back and a reload keep it.
 */
export function SectionBar(props: { sports: boolean; mentions: number }) {
  const location = useLocation()
  const bar = () => barFor(location().pathname, location().search)
  const explore = () => {
    const at = bar()
    return at?.tab === 'explore' ? at : null
  }
  return (
    <Show when={bar()}>
      <nav
        aria-label={explore() ? 'Explore' : 'Library'}
        class="flex flex-wrap items-center gap-2 px-4 pt-4 md:px-8 2xl:px-12"
      >
        <Switch>
          <Match when={explore()}>
            {(at) => (
              <ExploreControls
                at={at()}
                sports={props.sports}
                mentions={props.mentions}
              />
            )}
          </Match>
          <Match when={bar()?.tab === 'library'}>
            <LibraryControls />
          </Match>
        </Switch>
      </nav>
    </Show>
  )
}

function LibraryControls() {
  const location = useLocation()
  const navigate = useNavigate()
  const view = () =>
    LIBRARY_VIEWS.find(
      (v) => v.to === location().pathname.replace(/\/+$/, ''),
    ) ?? LIBRARY_VIEWS[0]
  const kind = (): Media => {
    const asked = (location().search as { kind?: unknown }).kind
    return MEDIA.find((m) => m.value === asked)?.value ?? 'all'
  }
  return (
    <>
      <BarMenu
        label={`View: ${view().label}`}
        value={view().to}
        class={menuButton}
        items={LIBRARY_VIEWS.map((v) => ({
          value: v.to,
          label: v.label,
          onSelect: () => void navigate({ to: v.to }),
        }))}
      >
        {view().label}
        <ChevronDownIcon class="size-4 text-muted" />
      </BarMenu>
      <Show when={view().to === '/app/library'}>
        <KindMenu
          value={kind()}
          // Matches have no shelf until the diary (FLD-012, FLD-014).
          options={MEDIA.filter((m) => m.value !== 'sports')}
          onChange={(next) =>
            void navigate({
              to: '/app/library',
              search: (prev) => ({
                ...prev,
                kind: isMediaKind(next) ? next : undefined,
                page: undefined,
              }),
              replace: true,
            })
          }
        />
      </Show>
    </>
  )
}

function ExploreControls(props: {
  at: Extract<Bar, { tab: 'explore' }>
  sports: boolean
  mentions: number
}) {
  const navigate = useNavigate()
  function narrow(media: Media) {
    const page = KIND_PAGES[media]
    if (page) void navigate({ to: page })
    else
      void navigate({
        to: '/app/discover',
        search:
          media === 'show' || media === 'film' || media === 'anime'
            ? { media }
            : {},
      })
  }
  return (
    <>
      <div class={track}>
        <Link
          to="/app/discover"
          activeOptions={exact}
          class={part}
          aria-current={here(props.at.section === 'today')}
        >
          Today
        </Link>
        <Link
          to="/app/discover"
          search={{ view: 'on-air' }}
          activeOptions={exact}
          class={part}
          aria-current={here(props.at.section === 'on-air')}
        >
          On air
        </Link>
        <Link
          to="/app/discover"
          search={{ view: 'seasons' }}
          activeOptions={exact}
          class={part}
          aria-current={here(props.at.section === 'seasons')}
        >
          Seasons
        </Link>
        <Link
          to="/app/groups"
          activeOptions={exact}
          class={part}
          aria-current={here(props.at.section === 'groups')}
        >
          Groups
          <Show when={props.mentions > 0}>
            <span class="ml-1.5 tabular-nums">{props.mentions}</span>
            <span class="sr-only"> mentions</span>
          </Show>
        </Link>
      </div>
      <Switch>
        <Match when={props.at.section === 'today'}>
          <KindMenu
            value={props.at.media}
            options={MEDIA.filter((m) => m.value !== 'sports' || props.sports)}
            onChange={narrow}
          />
        </Match>
        <Match when={props.at.section === 'groups'}>
          <SocialSwitch />
        </Match>
      </Switch>
    </>
  )
}

/** Explore's Groups: your groups, your friends and their Board. */
function SocialSwitch() {
  const location = useLocation()
  const pane = () => {
    if (location().pathname.startsWith('/app/groups')) return 'groups'
    return (location().search as { view?: unknown }).view === 'lately'
      ? 'friends'
      : 'board'
  }
  return (
    <div class={track}>
      <Link
        to="/app/groups"
        activeOptions={exact}
        class={part}
        aria-current={here(pane() === 'groups')}
      >
        Groups
      </Link>
      <Link
        to="/app/friends"
        search={{ view: 'lately' }}
        activeOptions={exact}
        class={part}
        aria-current={here(pane() === 'friends')}
      >
        Friends
      </Link>
      <Link
        to="/app/friends"
        activeOptions={exact}
        class={part}
        aria-current={here(pane() === 'board')}
      >
        Board
      </Link>
    </div>
  )
}

/** One kind selector, the same words in the same order wherever it stands. */
function KindMenu(props: {
  value: Media
  options: ReadonlyArray<(typeof MEDIA)[number]>
  onChange: (next: Media) => void
}) {
  const label = () =>
    MEDIA.find((m) => m.value === props.value)?.label ?? MEDIA[0].label
  return (
    <BarMenu
      label={`Kind: ${label()}`}
      value={props.value}
      class={menuButton}
      items={props.options.map((m) => ({
        value: m.value,
        label: m.label,
        onSelect: () => props.onChange(m.value),
      }))}
    >
      {label()}
      <ChevronDownIcon class="size-4 text-muted" />
    </BarMenu>
  )
}
