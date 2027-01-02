import { Link, useLocation, useRouter } from '@tanstack/solid-router'
import {
  For,
  Show,
  Suspense,
  createSignal,
  lazy,
  onCleanup,
  onMount,
} from 'solid-js'
import type { JSX } from 'solid-js'
import type { AiSharingState } from '../../lib/ai-sharing/model'
import { setAiSharing } from '../../lib/ai-sharing/server'
import { aiSharingAnswered } from '../../lib/ai-sharing/session'
import { requestMALPull } from '../../lib/mal/server'
import { Wordmark } from '../Brand'
import { Medallion } from '../Medallion'
import { OwlButton } from '../assistant/OwlButton'
import { getAssistantStatus } from '../../lib/assistant/server'
import { hintFor } from '../../lib/assistant/hint'
import type { Scope } from '../SearchPanel'
import {
  Button,
  Collapsible,
  CollapsibleContent,
  CollapsibleTrigger,
  Dialog,
  DialogContent,
  DialogPortal,
  Kbd,
  Sidebar,
  SidebarContent,
  SidebarFooter,
  SidebarGroup,
  SidebarHeader,
  SidebarInset,
  SidebarMenu,
  SidebarMenuButton,
  SidebarMenuItem,
  SidebarProvider,
  SidebarRail,
  SidebarTrigger,
  Toaster,
  toast,
  useSidebar,
} from '~/components/ui'
import { createFocusReturn, focusFieldOnOpen } from '../../lib/dialog-focus'
import { listGroups } from '../../lib/groups/server'
import { browserQueryClient } from '../../integrations/tanstack-query/provider'
import { sportSettingsQuery } from '../../lib/sports/query'
import { upsert } from '../../lib/library/model'
import type { LibraryEntry } from '../../lib/library/model'
import { getLibrary } from '../../lib/library/server'
import { ShellContext } from './context'
import type { AppShellContext, Previous, SearchHost } from './context'
import {
  ACCOUNT,
  TABS,
  isAt,
  readGroupsOpen,
  writeGroupsOpen,
} from '../../lib/shell/nav'
import type { NavTarget, TabPath } from '../../lib/shell/nav'
import { BarMenu } from './BarMenu'
import { SectionBar } from './SectionBar'
import {
  CalendarIcon,
  ChevronDownIcon,
  DiscoverIcon,
  HomeIcon,
  LibraryIcon,
  SearchIcon,
} from './icons'

const SearchPanel = lazy(() =>
  import('../SearchPanel').then((m) => ({ default: m.SearchPanel })),
)

// GAM-004's unlock toast and card: its own chunk, after the page, never on a first load's path.
const AssistantCard = lazy(() =>
  import('../assistant/AssistantCard').then((m) => ({
    default: m.AssistantCard,
  })),
)
// PRV-002's in-place ask: loaded the first time something needs it.
const AiSharingDialog = lazy(() =>
  import('../ai-sharing/AiSharingDialog').then((m) => ({
    default: m.AiSharingDialog,
  })),
)
const UnlockWatcher = lazy(() =>
  import('../achievements/UnlockWatcher').then((m) => ({
    default: m.UnlockWatcher,
  })),
)

type Icon = (p: { class?: string }) => JSX.Element

const ICONS: Record<TabPath, Icon> = {
  '/app': HomeIcon,
  '/app/library': LibraryIcon,
  '/app/calendar': CalendarIcon,
  '/app/discover': DiscoverIcon,
}

/** "Andor · Aaru" → "Andor"; "Account · Settings · Aaru" → "Account". */
function labelOf(title: string): string {
  const first = title.split(' · ')[0]?.trim()
  return first && first !== 'Aaru' ? first : 'Back'
}

/** A group in the rail. */
type GroupRow = {
  id: string
  name: string
  mentions: number
  defaultChannelId: string
}

export type ShellSession = {
  displayName: string | null
  handle: string | null
  avatarUrl?: string | null
  aiSharing?: AiSharingState
}

/**
 * The signed-in web app's one shell (DESIGN.md §18, UX-002): four tabs on a rail,
 * 220px wide from 1024px and icons below that, or on a bar at the foot of a phone; one Search that
 * opens in place on every page (⌘K); and a fluid `main` every `/app` page renders into.
 */
export function AppShell(props: {
  session: ShellSession
  defaultOpen: boolean
  children: JSX.Element
}) {
  const router = useRouter()
  const [host, setHost] = createSignal<SearchHost | null>(null)
  const [searchOpen, setSearchOpen] = createSignal(false)
  const [searchMounted, setSearchMounted] = createSignal(false)
  const [scope, setScope] = createSignal<Scope | undefined>()
  // Bumped when Search is asked for a tab, so the panel opens on it.
  const [searchKey, setSearchKey] = createSignal(0)
  const [ownEntries, setOwnEntries] = createSignal<LibraryEntry[]>([])
  const [previous, setPrevious] = createSignal<Previous | null>(null)
  const [mentions, setMentions] = createSignal(0)
  const [groups, setGroups] = createSignal<GroupRow[]>([])
  const [sportsOn, setSportsOn] = createSignal(false)
  // ASK-009: the owl shows while the server has the assistant on; the mic while voice is.
  const [assistant, setAssistant] = createSignal({
    assistant: false,
    voice: false,
  })
  const [askOpen, setAskOpen] = createSignal(false)
  const [askMounted, setAskMounted] = createSignal(false)
  const [askListening, setAskListening] = createSignal(false)
  const [askQuestion, setAskQuestion] = createSignal<string | null>(null)
  const [askTitle, setAskTitle] = createSignal<string | null>(null)
  // PRV-002: the answer this tab knows, and the in-place ask waiting on one.
  const [aiSharing, setAiSharingState] = createSignal(props.session.aiSharing)
  const [aiAsk, setAiAsk] = createSignal<{
    settle: (allowed: boolean) => void
  } | null>(null)
  const [aiAskMounted, setAiAskMounted] = createSignal(false)
  const [aiBusy, setAiBusy] = createSignal(false)
  const [aiProblem, setAiProblem] = createSignal<string | null>(null)
  const location = useLocation()
  // Esc or Done returns focus to the control that opened Search.
  const focusReturn = createFocusReturn()
  let ownRequested = false

  function loadOwnLibrary() {
    if (ownRequested) return
    ownRequested = true
    getLibrary()
      .then((library) =>
        setOwnEntries((recent) => recent.reduce(upsert, library)),
      )
      .catch(() => {
        // Search still works; only its "In your library" marks wait.
        ownRequested = false
      })
  }

  function openSearch(next?: Scope, from?: Element) {
    if (!searchOpen()) focusReturn.remember(from)
    if (next !== undefined || scope() !== undefined) {
      setScope(next)
      setSearchKey((k) => k + 1)
    }
    setSearchMounted(true)
    setSearchOpen(true)
    if (!host()) loadOwnLibrary()
  }

  function openAssistant(listen = false) {
    if (!assistant().assistant) return
    setSearchOpen(false)
    setAskListening(listen)
    setAskMounted(true)
    setAskOpen(true)
  }
  // A button on a page asks for the person: the card opens with the question already sent.
  function askAssistant(question: string) {
    if (!assistant().assistant) return
    setAskQuestion(question)
    openAssistant()
  }
  const checkAssistant = () =>
    void getAssistantStatus()
      .then(setAssistant)
      .catch(() => undefined)

  async function saveAiSharing(allowed: boolean) {
    const state = await setAiSharing({ data: { allowed } })
    setAiSharingState(state)
    aiSharingAnswered(browserQueryClient(), state)
  }
  function ensureAiSharing(): Promise<boolean> {
    if (aiSharing() === 'allowed') return Promise.resolve(true)
    // One ask at a time: a second caller is told no and can try again.
    if (aiAsk()) return Promise.resolve(false)
    setAiProblem(null)
    setAiAskMounted(true)
    return new Promise((settle) => setAiAsk({ settle }))
  }
  function answerAiAsk(allowed: boolean) {
    const ask = aiAsk()
    if (!ask) return
    if (!allowed) {
      setAiAsk(null)
      ask.settle(false)
      return
    }
    setAiBusy(true)
    setAiProblem(null)
    const save = async () => {
      try {
        await saveAiSharing(true)
        setAiAsk(null)
        ask.settle(true)
      } catch (error) {
        setAiProblem(
          error instanceof Error && error.message
            ? error.message
            : 'Your answer was not saved.',
        )
      } finally {
        setAiBusy(false)
      }
    }
    void save()
  }

  const inGroups = () => location().pathname.startsWith('/app/groups')
  const entries = () => host()?.entries() ?? ownEntries()
  function added(entry: LibraryEntry) {
    setOwnEntries((list) => upsert(list, entry))
    host()?.onAdded(entry)
  }

  async function refreshMentions() {
    try {
      const mine = await listGroups()
      setGroups(mine)
      setMentions(mine.reduce((sum, g) => sum + g.mentions, 0))
    } catch {
      // The badge is a nicety; Groups itself shows the counts.
    }
  }

  onMount(() => {
    const keydown = (event: KeyboardEvent) => {
      if (event.key.toLowerCase() === 'k' && (event.metaKey || event.ctrlKey)) {
        event.preventDefault()
        openSearch()
      }
      // ⌘J asks Aaru; with the card open it closes it, as ⌘K does for Search.
      if (event.key.toLowerCase() === 'j' && (event.metaKey || event.ctrlKey)) {
        if (!assistant().assistant) return
        event.preventDefault()
        if (askOpen()) setAskOpen(false)
        else openAssistant()
      }
    }
    // MyAnimeList changes come back on each open (SCR-010); the server ignores asks too close
    // together and accounts without MAL.
    const askMAL = () => void requestMALPull().catch(() => undefined)
    // Without an answer Sports stays out of the kinds, as Concerts do on Music. Asked again each
    // time the tab comes back, so a server that turned Sports on shows it without a reload.
    const checkSports = (fresh: boolean) =>
      void browserQueryClient()
        ?.fetchQuery(
          fresh ? { ...sportSettingsQuery, staleTime: 0 } : sportSettingsQuery,
        )
        .then((settings) => setSportsOn(settings.available))
        .catch(() => undefined)
    const visible = () => {
      if (document.visibilityState !== 'visible') return
      void refreshMentions()
      checkSports(true)
      checkAssistant()
      askMAL()
    }
    window.addEventListener('keydown', keydown)
    document.addEventListener('visibilitychange', visible)
    void refreshMentions()
    checkSports(false)
    checkAssistant()
    // A tab opened behind another is not opened yet (OBS-001): `visible` asks once it is seen.
    if (document.visibilityState === 'visible') askMAL()
    // The page you leave is the one a detail page's back link names.
    const unsubscribe = router.subscribe('onBeforeNavigate', (event) => {
      if (!event.pathChanged || !event.fromLocation) return
      setPrevious({
        href: event.fromLocation.href,
        label: labelOf(document.title),
      })
    })
    onCleanup(() => {
      window.removeEventListener('keydown', keydown)
      document.removeEventListener('visibilitychange', visible)
      unsubscribe()
    })
  })

  const shell: AppShellContext = {
    openSearch,
    setSearchHost: setHost,
    previous,
    setMentions,
    openAssistant,
    askAssistant,
    assistantAvailable: () => assistant().assistant,
    setAssistantTitle: setAskTitle,
    aiSharing,
    ensureAiSharing,
    setAiSharing: saveAiSharing,
  }

  return (
    <ShellContext.Provider value={shell}>
      <SidebarProvider defaultOpen={props.defaultOpen}>
        <a
          href="#content"
          class="sr-only z-50 rounded-full bg-ink px-4 py-2 text-sm text-paper focus:not-sr-only focus:fixed focus:top-3 focus:left-3"
        >
          Skip to content
        </a>
        <AppSidebar
          session={props.session}
          mentions={mentions()}
          groups={groups()}
          onSearch={(from) => openSearch(undefined, from)}
          onAsk={assistant().assistant ? openAssistant : undefined}
        />
        {/* A group fills the window and scrolls inside; every other page scrolls itself. */}
        <SidebarInset class={inGroups() ? 'h-dvh min-w-0' : 'min-w-0'}>
          <TopBar
            session={props.session}
            onSearch={(from) => openSearch(undefined, from)}
            onAsk={assistant().assistant ? openAssistant : undefined}
          />
          <div
            id="content"
            tabIndex={-1}
            class="flex min-h-0 min-w-0 flex-1 flex-col outline-none"
          >
            <SectionBar sports={sportsOn()} mentions={mentions()} />
            {props.children}
          </div>
          <TabBar mentions={mentions()} />
        </SidebarInset>
      </SidebarProvider>

      <Dialog open={searchOpen()} onOpenChange={setSearchOpen}>
        <DialogPortal>
          <DialogContent
            showCloseButton={false}
            aria-label="Search"
            onOpenAutoFocus={focusFieldOnOpen}
            onCloseAutoFocus={focusReturn.restore}
            class="block w-[min(40rem,calc(100vw-2rem))] gap-0 p-0 sm:max-w-none"
          >
            <Show when={searchMounted()}>
              <Suspense
                fallback={
                  <p class="px-5 py-8 text-center text-sm text-muted">
                    Loading…
                  </p>
                }
              >
                {/* A new key mounts a fresh panel on the asked-for tab. */}
                <For each={[searchKey()]}>
                  {() => (
                    <SearchPanel
                      scope={scope()}
                      entries={entries()}
                      onAdded={added}
                      onClose={() => setSearchOpen(false)}
                    />
                  )}
                </For>
              </Suspense>
            </Show>
          </DialogContent>
        </DialogPortal>
      </Dialog>
      <Show when={askMounted()}>
        <Suspense>
          <AssistantCard
            open={askOpen()}
            listen={askListening()}
            question={askQuestion()}
            onAsked={() => setAskQuestion(null)}
            voice={assistant().voice}
            hint={() => hintFor(location().pathname, askTitle())}
            onOpenChange={setAskOpen}
            onWrote={() => void router.invalidate()}
          />
        </Suspense>
      </Show>
      <Show when={aiAskMounted()}>
        <Suspense>
          <AiSharingDialog
            open={aiAsk() !== null}
            busy={aiBusy()}
            problem={aiProblem()}
            onAllow={() => answerAiAsk(true)}
            onNotNow={() => answerAiAsk(false)}
          />
        </Suspense>
      </Show>
      <Toaster />
      {/* Its own boundary, so loading it never suspends the page around it. */}
      <Suspense>
        <UnlockWatcher />
      </Suspense>
    </ShellContext.Provider>
  )
}

/** What a tab is called aloud: the mentions wait behind Explore. */
const spoken = (tab: NavTarget, mentions?: number) =>
  mentions ? `${tab.label}, ${mentions} mentions` : tab.label

/** One row of the rail; an icon while it is folded or narrow. */
const railRow =
  'h-10 gap-3 rounded-field px-3 text-md text-muted hover:bg-stone/70 hover:text-ink rail:mx-auto rail:size-11! rail:justify-center rail:p-0! rail:[&>span:not(:first-child)]:sr-only'

function NavRow(props: { d: NavTarget; badge?: number }) {
  const location = useLocation()
  const active = () => isAt(location().pathname, props.d)
  const RowIcon = () => {
    const Glyph = ICONS[props.d.to]
    return <Glyph class="size-[1.15rem]! shrink-0" />
  }
  return (
    <SidebarMenuItem>
      <SidebarMenuButton
        as={Link}
        to={props.d.to}
        // The router would call Tonight (`/app`) current on every page under it; `isAt` decides.
        activeOptions={{ exact: true }}
        isActive={active()}
        aria-current={active() ? 'page' : undefined}
        aria-label={spoken(props.d, props.badge)}
        tooltip={props.d.label}
        size="lg"
        class={`${railRow} data-[active=true]:bg-stone data-[active=true]:font-semibold data-[active=true]:text-ink`}
      >
        <RowIcon />
        <span>{props.d.label}</span>
      </SidebarMenuButton>
      <Show when={props.badge}>
        {(count) => (
          <span class="pointer-events-none absolute top-2.5 right-2 min-w-5 rounded-full bg-accent px-1.5 text-center text-xs leading-5 font-medium text-on-accent tabular-nums rail:top-0 rail:right-1">
            {count() > 99 ? '99+' : count()}
          </span>
        )}
      </Show>
    </SidebarMenuItem>
  )
}

/** Your groups, one tap away on a wide rail (FLD-003). Explore → Groups has them all at any size. */
function GroupRows(props: { groups: GroupRow[] }) {
  const location = useLocation()
  // Read after mount: the server has no storage, so it renders the group open.
  const [open, setOpen] = createSignal(true)
  onMount(() => setOpen(readGroupsOpen()))
  function toggle(next: boolean) {
    setOpen(next)
    writeGroupsOpen(next)
  }
  return (
    <Show when={props.groups.length > 0}>
      <Collapsible
        open={open()}
        onOpenChange={toggle}
        class="group/groups mt-6 rail:hidden"
      >
        <CollapsibleTrigger
          as={Button}
          variant="ghost"
          size="bare"
          class="flex h-8 w-full items-center justify-between rounded-field px-3 text-xs font-semibold text-muted hover:text-ink"
        >
          Your groups
          <ChevronDownIcon class="size-4! shrink-0 transition-transform group-data-[expanded]/groups:rotate-180 motion-reduce:transition-none" />
        </CollapsibleTrigger>
        <CollapsibleContent>
          <SidebarMenu class="gap-0.5">
            <For each={props.groups}>
              {(group) => {
                const active = () =>
                  location().pathname.startsWith(`/app/groups/${group.id}`)
                return (
                  <SidebarMenuItem>
                    <Link
                      to="/app/groups/$groupId/$channelId"
                      params={{
                        groupId: group.id,
                        channelId: group.defaultChannelId,
                      }}
                      aria-current={active() ? 'page' : undefined}
                      class="flex h-9 items-center gap-2 rounded-field px-3 text-sm hover:bg-stone/70 hover:text-ink focus-visible:outline-2 focus-visible:outline-ring"
                      classList={{
                        'bg-stone font-medium text-ink': active(),
                        'text-muted': !active(),
                      }}
                    >
                      <span class="min-w-0 flex-1 truncate">{group.name}</span>
                      <Show when={group.mentions > 0}>
                        <span class="shrink-0 text-xs font-semibold text-accent tabular-nums">
                          {group.mentions}
                          <span class="sr-only"> mentions</span>
                        </span>
                      </Show>
                    </Link>
                  </SidebarMenuItem>
                )
              }}
            </For>
          </SidebarMenu>
        </CollapsibleContent>
      </Collapsible>
    </Show>
  )
}

function AppSidebar(props: {
  session: ShellSession
  mentions: number
  groups: GroupRow[]
  onSearch: (from: Element) => void
  onAsk?: (listen: boolean) => void
}) {
  const sidebar = useSidebar()
  return (
    <Sidebar collapsible="icon" aria-label="Aaru">
      <SidebarHeader class="gap-3 px-3 pt-4">
        <div class="flex min-h-9 items-center justify-between gap-2 rail:justify-center">
          <div class="pl-1 rail:hidden">
            <Wordmark to="/app" class="h-7 w-auto" />
          </div>
          <SidebarTrigger
            aria-label={sidebar.open() ? 'Collapse sidebar' : 'Expand sidebar'}
            class="hidden size-9 rounded-full text-muted hover:text-ink lg:inline-flex"
          />
        </div>
        <SidebarMenu>
          <SidebarMenuItem>
            <SidebarMenuButton
              onClick={(event: MouseEvent & { currentTarget: Element }) =>
                props.onSearch(event.currentTarget)
              }
              tooltip="Search (⌘K)"
              aria-label="Search"
              aria-keyshortcuts="Meta+K Control+K"
              size="lg"
              class={`${railRow} border border-line bg-paper rail:border-0 rail:bg-transparent`}
            >
              <SearchIcon class="size-[1.15rem]! shrink-0" />
              <span class="flex-1">Search</span>
              <Kbd class="bg-surface rail:hidden">⌘K</Kbd>
            </SidebarMenuButton>
          </SidebarMenuItem>
          <Show when={props.onAsk}>
            {(ask) => (
              <SidebarMenuItem>
                <OwlButton
                  label
                  onAsk={ask()}
                  class={`${railRow} w-full justify-start px-1.5`}
                >
                  <Kbd class="bg-surface rail:hidden">⌘J</Kbd>
                </OwlButton>
              </SidebarMenuItem>
            )}
          </Show>
        </SidebarMenu>
      </SidebarHeader>

      <SidebarContent class="px-1">
        <SidebarGroup>
          <nav aria-label="Main">
            <SidebarMenu class="gap-0.5">
              <For each={TABS}>
                {(d) => (
                  <NavRow
                    d={d}
                    badge={
                      d.to === '/app/discover' ? props.mentions : undefined
                    }
                  />
                )}
              </For>
            </SidebarMenu>
          </nav>
          <GroupRows groups={props.groups} />
        </SidebarGroup>
      </SidebarContent>

      <SidebarFooter class="border-t border-line px-3 py-3">
        <AccountMenu
          session={props.session}
          placement="top-start"
          class="flex h-12 w-full items-center justify-start gap-3 rounded-field px-1.5 text-left hover:bg-stone/70 rail:mx-auto rail:size-11 rail:justify-center rail:p-0"
          named
        />
      </SidebarFooter>
      <SidebarRail class="max-lg:hidden" />
    </Sidebar>
  )
}

/** Your photo or initials, and behind it your pages, Settings and Sign out. */
function AccountMenu(props: {
  session: ShellSession
  placement: 'top-start' | 'bottom-end'
  class?: string
  /** Your name beside the photo, as the rail has room for. */
  named?: boolean
}) {
  const router = useRouter()
  const name = () =>
    props.session.displayName ??
    (props.session.handle ? `@${props.session.handle}` : 'Your account')
  const signOut = () =>
    void import('../../lib/session/leave')
      .then((m) => m.leave(router))
      .catch(() => toast.error('You were not signed out. Try again.'))

  return (
    <BarMenu
      label={`Account: ${name()}`}
      placement={props.placement}
      class={props.class}
      items={[
        ...ACCOUNT.map((page) => ({
          value: page.to,
          label: page.label,
          separated: page.to === '/app/settings',
          onSelect: () => void router.navigate({ to: page.to }),
        })),
        { value: 'sign-out', label: 'Sign out', onSelect: signOut },
      ]}
    >
      <Medallion person={props.session} class="size-8 shrink-0 text-sm" />
      <Show when={props.named}>
        <span class="flex min-w-0 flex-1 flex-col leading-tight rail:hidden">
          <span class="truncate text-sm font-semibold text-ink">{name()}</span>
          <Show when={props.session.handle && props.session.displayName}>
            <span class="truncate text-xs font-normal text-muted">
              @{props.session.handle}
            </span>
          </Show>
        </span>
      </Show>
    </BarMenu>
  )
}

/** The top of a phone: the wordmark, Search, then the owl and you, as on every tab. */
function TopBar(props: {
  session: ShellSession
  onSearch: (from: Element) => void
  onAsk?: (listen: boolean) => void
}) {
  return (
    <header class="sticky top-0 z-30 flex h-14 shrink-0 items-center gap-2 border-b border-line bg-paper/95 px-4 backdrop-blur-sm sm:hidden">
      <Wordmark to="/app" class="h-7 w-auto" />
      <div class="ml-auto flex items-center gap-1">
        <Button
          variant="ghost"
          size="icon"
          aria-label="Search"
          onClick={(event) => props.onSearch(event.currentTarget)}
          class="size-10 text-ink"
        >
          <SearchIcon class="size-5" />
        </Button>
        <Show when={props.onAsk}>
          {(ask) => <OwlButton onAsk={ask()} class="size-10 rounded-full" />}
        </Show>
        <AccountMenu
          session={props.session}
          placement="bottom-end"
          class="grid size-10 place-items-center rounded-full"
        />
      </div>
    </header>
  )
}

/** The foot of a phone: the four tabs, under the thumb. */
function TabBar(props: { mentions: number }) {
  const location = useLocation()
  return (
    <nav
      aria-label="Main"
      class="sticky bottom-0 z-30 flex shrink-0 border-t border-line bg-paper/95 pb-[env(safe-area-inset-bottom)] backdrop-blur-sm sm:hidden"
    >
      <For each={TABS}>
        {(tab) => {
          const Glyph = ICONS[tab.to]
          const active = () => isAt(location().pathname, tab)
          const badge = () => (tab.to === '/app/discover' ? props.mentions : 0)
          return (
            <Link
              to={tab.to}
              activeOptions={{ exact: true }}
              aria-label={spoken(tab, badge())}
              aria-current={active() ? 'page' : undefined}
              class="relative flex h-14 flex-1 flex-col items-center justify-center gap-0.5 text-xs focus-visible:outline-2 focus-visible:-outline-offset-2 focus-visible:outline-ring"
              classList={{
                'font-semibold text-accent': active(),
                'font-medium text-muted': !active(),
              }}
            >
              <Glyph class="size-5.5" />
              <span>{tab.label}</span>
              <Show when={badge() > 0}>
                <span
                  aria-hidden="true"
                  class="absolute top-2 left-1/2 ml-3 size-2 rounded-full bg-accent"
                />
              </Show>
            </Link>
          )
        }}
      </For>
    </nav>
  )
}
