import { createFileRoute, useNavigate } from '@tanstack/solid-router'
import { Show, createSignal, lazy, onMount } from 'solid-js'
import { RoadmapSteps } from '../components/RoadmapSteps'
import {
  FromFriend,
  InvalidLink,
  SharePageFrame,
} from '../components/SharePage'
import { Button, Toaster } from '~/components/ui'
import { roadmapSize } from '../lib/shares/model'
import type { SharedRoadmap } from '../lib/shares/model'
import { rememberAdd, takeAdd } from '../lib/shares/pending-add'
import { sharedSections, trackNext } from '../lib/shares/roadmap'
import { loadShare, trackRoadmap } from '../lib/shares/server'

const ReportDialog = lazy(() => import('../components/board/ReportPostDialog'))

// SHR-003: a shared roadmap, aaruapp.com/r/{code}. Anyone who opens it reads the list's steps;
// whose it is shows only to the owner's friends. "Track this in Aaru" makes an import to review and
// opens it; signed out, it goes through sign-in and back here with `?add=1`, which does it once and
// only in the browser that asked (`pending-add`), as on `/s/`.
export const Route = createFileRoute('/r/$code')({
  // `1`, not `true`: it must stay `?add=1`, the one form `safeNext` lets sign-in return to.
  validateSearch: (search): { add?: 1 } => ({
    add: search.add === 1 || search.add === '1' ? 1 : undefined,
  }),
  loader: ({ params }) => loadShare({ data: { code: params.code } }),
  head: ({ loaderData }) => {
    const head = loaderData?.head
    const title = head?.title ?? 'Aaru'
    const description = head?.description ?? ''
    return {
      meta: [
        { title: `${title} · Aaru` },
        { name: 'robots', content: 'noindex' },
        { name: 'description', content: description },
        { property: 'og:type', content: 'website' },
        { property: 'og:title', content: title },
        { property: 'og:description', content: description },
        ...(head ? [{ property: 'og:image', content: head.image }] : []),
        { name: 'twitter:card', content: 'summary_large_image' },
      ],
    }
  },
  component: SharedList,
})

function SharedList() {
  const page = Route.useLoaderData()
  return (
    <SharePageFrame class="max-w-2xl justify-start">
      <Show
        when={page().preview?.list}
        fallback={
          <InvalidLink reason="It may have been mistyped, or the list is no longer shared." />
        }
      >
        {(list) => (
          <>
            <FromFriend from={page().preview?.from} />
            <Roadmap list={list()} signedIn={page().signedIn} />
          </>
        )}
      </Show>
    </SharePageFrame>
  )
}

function Roadmap(props: { list: SharedRoadmap; signedIn: boolean }) {
  const params = Route.useParams()
  const search = Route.useSearch()
  const navigate = useNavigate()
  const [busy, setBusy] = createSignal(false)
  const [problem, setProblem] = createSignal<string | null>(null)
  const [reporting, setReporting] = createSignal(false)

  async function track() {
    if (busy()) return
    setBusy(true)
    setProblem(null)
    try {
      const job = await trackRoadmap({ data: { code: params().code } })
      await navigate({ to: '/app/imports/$id', params: { id: job.id } })
    } catch (error) {
      setProblem(
        error instanceof Error ? error.message : 'The list was not added.',
      )
    } finally {
      setBusy(false)
    }
  }

  onMount(async () => {
    if (!search().add) return
    // `add` runs once: the address loses it first, so Back from the review never adds again.
    await navigate({
      to: '/r/$code',
      params: { code: params().code },
      search: {},
      replace: true,
    })
    if (props.signedIn && takeAdd(params().code)) void track()
  })

  const join = () => {
    rememberAdd(params().code)
    void navigate({
      to: '/sign-in',
      search: { next: trackNext(params().code) },
    })
  }

  return (
    <>
      <h1 class="font-display text-4xl leading-tight font-medium tracking-tight text-balance">
        {props.list.name}
      </h1>
      <p class="mt-2 text-sm text-muted">{roadmapSize(props.list)}</p>
      <Button
        variant="ink"
        size="lg"
        class="mt-6 min-h-13 w-full text-base sm:w-auto sm:px-8"
        disabled={busy()}
        onClick={() => (props.signedIn ? void track() : join())}
      >
        {busy() ? 'Opening the review…' : 'Track this in Aaru'}
      </Button>
      <Show when={problem()}>
        {(message) => (
          <p role="alert" class="mt-4 text-sm text-danger">
            {message()}
          </p>
        )}
      </Show>
      <p class="mt-3 text-sm leading-relaxed text-muted">
        {props.signedIn
          ? 'You see every title before anything is added.'
          : 'Sign in or create an account, and you’ll come straight back to review it. Your library stays private.'}
      </p>
      <div class="mt-4">
        <RoadmapSteps sections={sharedSections(props.list)} />
      </div>
      {/* Anyone can read this page, so anyone can report it, signed in or not. */}
      <Button
        variant="ghost"
        size="bare"
        class="mt-10 min-h-11 text-sm text-muted"
        onClick={() => setReporting(true)}
      >
        Report this list
      </Button>
      <Show when={reporting()}>
        <ReportDialog
          open
          reported={{ kind: 'list', id: params().code }}
          onClose={() => setReporting(false)}
        />
      </Show>
      <Toaster />
    </>
  )
}
