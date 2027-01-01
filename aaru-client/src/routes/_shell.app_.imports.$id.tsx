import { Link, createFileRoute, useNavigate } from '@tanstack/solid-router'
import { BackLink } from '../components/shell/BackLink'
import { For, Show, createSignal, onCleanup, onMount } from 'solid-js'
import {
  Button,
  Checkbox,
  CheckboxControl,
  CheckboxInput,
} from '~/components/ui'
import { Poster } from '../components/Poster'
import { ResolveRowDialog } from '../components/ResolveRowDialog'
import { lastShown } from '../lib/presence'
import { offerUndo } from '../components/undo-toast'
import {
  appliedMessage,
  importSteps,
  isListens,
  isWorking,
  listensAppliedMessage,
  sourceLabel,
  stateLabel,
} from '../lib/imports/model'
import type { ImportStep } from '../lib/imports/model'
import {
  applyImport,
  discardImport,
  getImport,
  leaveOutImportRow,
  listImports,
  matchAllImportRows,
} from '../lib/imports/server'
import { undoListenImport } from '../lib/imports/listens-server'
import type { ImportDetail, ImportRow } from '../lib/imports/server'
import { kindOf } from '../lib/library/model'
import { captureHeadline } from '../lib/capture/model'

// APP-007 on the web: one import. A ledger of steps while it is matched (IMP-017), then the
// plan to approve. An unmatched row can be matched by hand, before or after approval (IMP-011).
// A capture (AG-006) is reviewed here too, as a plan card: it came from Home and goes back there.
// A listening history (MUS-004) has no rows: its counts, then Add, then Undo here.
export const Route = createFileRoute('/_shell/app_/imports/$id')({
  // Where a capture came from, for the way back (BOOK-002).
  validateSearch: (search: Record<string, unknown>): { from?: 'books' } =>
    search.from === 'books' ? { from: 'books' } : {},
  loader: ({ params }) => getImport({ data: { id: params.id } }),
  // UX-013: the tab names the import.
  head: ({ loaderData }) => ({
    meta: [
      {
        title: loaderData
          ? `${loaderData.job.filename ?? sourceLabel(loaderData.job)} · Import · Aaru`
          : 'Import · Aaru',
      },
    ],
  }),
  component: ImportPage,
})

type Outcome = ImportDetail['rows'][number]['outcome']

/** Rows drawn per section; the rest are counted (UX-078). */
const SHOWN = 200
const count = new Intl.NumberFormat('en')

function ImportPage() {
  const loaded = Route.useLoaderData()
  const navigate = useNavigate()
  const [detail, setDetail] = createSignal<ImportDetail>(loaded())
  const [applying, setApplying] = createSignal(false)
  const [problem, setProblem] = createSignal<string | null>(null)
  const [finding, setFinding] = createSignal<ImportRow | null>(null)
  const shownRow = lastShown(finding)
  const job = () => detail().job
  const capture = () => job().source === 'capture'
  const listens = () => isListens(job())
  const [notice, setNotice] = createSignal<string | null>(null)
  const search = Route.useSearch()
  const fromBooks = () => capture() && search().from === 'books'
  const home = () =>
    fromBooks() ? '/app/books' : capture() ? '/app' : '/app/settings/import'
  const planned = () => job().state === 'planned'
  const resolvable = () =>
    planned() || job().state === 'partial' || job().state === 'succeeded'

  // Polls every two seconds while the server is still matching. The job list carries the
  // progress without the rows (a 2,000-entry export is a big payload); the rows are read once,
  // when the plan is ready.
  onMount(() => {
    const timer = setInterval(async () => {
      if (!isWorking(job())) return clearInterval(timer)
      try {
        const fresh = (await listImports()).find((j) => j.id === job().id)
        if (!fresh) return
        if (isWorking(fresh)) setDetail({ ...detail(), job: fresh })
        else setDetail(await getImport({ data: { id: fresh.id } }))
      } catch {
        // A missed poll is retried on the next tick.
      }
    }, 2000)
    onCleanup(() => clearInterval(timer))
  })

  async function apply() {
    setApplying(true)
    setProblem(null)
    try {
      const applied = await applyImport({ data: { id: job().id } })
      setDetail(await getImport({ data: { id: job().id } }))
      if (listens()) setNotice(listensAppliedMessage(applied.stats))
      // The whole import is one action, so the toast offers Undo.
      if (applied.actionId) {
        offerUndo(appliedMessage(applied.stats), applied.actionId, () => {
          void getImport({ data: { id: applied.id } }).then(setDetail)
        })
      }
    } catch (error) {
      setProblem(
        error instanceof Error ? error.message : 'The import was not applied.',
      )
    } finally {
      setApplying(false)
    }
  }

  async function discard() {
    setProblem(null)
    try {
      await discardImport({ data: { id: job().id } })
      await navigate({ to: home() })
    } catch (error) {
      setProblem(
        error instanceof Error
          ? error.message
          : 'The import was not discarded.',
      )
    }
  }

  async function undoListens() {
    setProblem(null)
    try {
      await undoListenImport({ data: { id: job().id } })
      await navigate({ to: home() })
    } catch (error) {
      setProblem(
        error instanceof Error ? error.message : 'The import was not undone.',
      )
    }
  }

  function resolved(next: { job: ImportDetail['job']; row: ImportRow }) {
    if (next.job.state === 'planned') {
      // Before approval the plan is decided again as a whole: rows for the same title merge.
      void getImport({ data: { id: next.job.id } }).then(setDetail, () =>
        setDetail({ ...detail(), job: next.job }),
      )
    }
    setDetail({
      job: next.job,
      rows: detail().rows.map((r) =>
        r.index === next.row.index ? next.row : r,
      ),
    })
  }

  const rows = (outcome: Outcome) =>
    detail().rows.filter((r) => r.outcome === outcome)

  /** BOOK-001: a planned capture is chosen row by row, so its rows come before Approve. */
  const choosing = () => capture() && planned()
  const tickable = (outcome: Outcome) =>
    choosing() && (outcome === 'create' || outcome === 'update')
  /** A guess is always the person's to check, whatever the import (IMP-021). */
  const rowTickable = (row: ImportRow) =>
    tickable(row.outcome) ||
    (planned() &&
      row.guess !== undefined &&
      (row.outcome === 'create' || row.outcome === 'update'))
  const everyRowLeftOut = () => {
    const chosen = detail().rows.filter(rowTickable)
    return chosen.length > 0 && chosen.every((r) => r.leftOut)
  }

  /** IMP-021: one call does what fits in a few seconds, so ask again while the count falls. */
  const [matching, setMatching] = createSignal<{
    done: number
    total: number
  } | null>(null)
  const guessable = () => rows('unmatched').filter((r) => r.guessable).length

  async function matchAll() {
    const total = guessable()
    setProblem(null)
    setNotice(null)
    setMatching({ done: 0, total })
    try {
      let left = total
      while (left > 0) {
        const answer = await matchAllImportRows({ data: { id: job().id } })
        const changed = new Map(answer.rows.map((r) => [r.index, r]))
        setDetail({
          job: answer.job,
          rows: detail().rows.map((r) => changed.get(r.index) ?? r),
        })
        setMatching({ done: total - answer.remaining, total })
        if (answer.remaining >= left) {
          setProblem('The catalog did not answer. Try again in a moment.')
          break
        }
        left = answer.remaining
      }
      const unfound = rows('unmatched').length
      setNotice(
        unfound > 0
          ? `Check the guesses below. ${count.format(unfound)} still need Find it.`
          : 'Check the guesses below.',
      )
    } catch (error) {
      setProblem(
        error instanceof Error ? error.message : 'Match all did not finish.',
      )
    } finally {
      setMatching(null)
    }
  }

  async function setLeftOut(row: ImportRow, leftOut: boolean) {
    setProblem(null)
    try {
      resolved(
        await leaveOutImportRow({
          data: { id: job().id, index: row.index, leftOut },
        }),
      )
    } catch (error) {
      setProblem(
        error instanceof Error
          ? error.message
          : 'That row could not be changed.',
      )
    }
  }
  const stat = (label: string, value: number) => (
    <div class="rounded-panel bg-surface px-4 py-3">
      <div class="text-2xl font-medium tabular-nums">{value}</div>
      <div class="text-sm text-muted">{label}</div>
    </div>
  )

  // Only an approved import saved anything: a failed or discarded one made no list.
  const applied = () => job().state === 'succeeded' || job().state === 'partial'

  // BOOK-003: a capture that asked for an order saves one list.
  const orderList = () =>
    detail().rows.find((row) => row.lists?.length)?.lists?.[0]

  const rowLists = () => (
    <>
      <Show when={planned() || applied() ? orderList() : undefined}>
        {(list) => (
          <p class="mt-10 max-w-[56rem] text-sm text-muted">
            {planned()
              ? `Approve also saves these in order as the list “${list()}”.`
              : `Saved in order as the list “${list()}”.`}
            <Show when={detail().listId}>
              {(id) => (
                <>
                  {' '}
                  <Link
                    to="/app/lists/$id"
                    params={{ id: id() }}
                    class="font-medium text-accent underline"
                  >
                    Open the list
                  </Link>
                </>
              )}
            </Show>
          </p>
        )}
      </Show>
      <For
        each={
          [
            ['unmatched', 'Not matched'],
            ['create', planned() ? 'Will be added' : 'Added'],
            ['update', planned() ? 'Will be filled in' : 'Filled in'],
          ] as Array<[Outcome, string]>
        }
      >
        {([outcome, title]) => (
          <Show when={!isWorking(job()) && rows(outcome).length > 0}>
            <section class="mt-10">
              <div class="flex max-w-[56rem] items-center justify-between gap-4">
                <h2 class="font-display text-xl font-medium">
                  {title} ({rows(outcome).filter((r) => !r.leftOut).length})
                </h2>
                <Show
                  when={outcome === 'unmatched' && planned() && guessable() > 0}
                >
                  <Button
                    variant="outline"
                    size="sm"
                    class="shrink-0 tabular-nums"
                    disabled={matching() !== null}
                    onClick={() => void matchAll()}
                  >
                    {matching()
                      ? `Matching ${matching()?.done} of ${matching()?.total}`
                      : 'Match all'}
                  </Button>
                </Show>
              </div>
              <ul class="mt-3 max-w-[56rem] divide-y divide-line">
                <For each={rows(outcome).slice(0, SHOWN)}>
                  {(row, index) => (
                    <>
                      <Show when={stepHeading(row, rows(outcome)[index() - 1])}>
                        {(heading) => (
                          <li class="pt-5 pb-1.5 eyebrow">{heading()}</li>
                        )}
                      </Show>
                      <li class="flex items-start gap-3 py-2.5">
                        <Show when={rowTickable(row)}>
                          <Checkbox
                            class="mt-1 shrink-0"
                            checked={!row.leftOut}
                            onChange={(on: boolean) =>
                              void setLeftOut(row, !on)
                            }
                          >
                            <CheckboxInput
                              aria-label={
                                row.leftOut
                                  ? `Add ${row.title}`
                                  : `Leave out ${row.title}`
                              }
                            />
                            <CheckboxControl />
                          </Checkbox>
                        </Show>
                        <Show when={row.guess}>
                          <div class="w-10 shrink-0">
                            <Poster
                              url={row.guess?.posterUrl}
                              kind={kindOf(row.type, false)}
                              radius="thumb"
                            />
                          </div>
                        </Show>
                        <div class="min-w-0 flex-1">
                          <Show
                            when={row.guess}
                            fallback={
                              <p
                                class="font-medium"
                                classList={{
                                  'text-muted': row.leftOut === true,
                                }}
                              >
                                {row.title}
                                {row.year ? ` (${row.year})` : ''}
                              </p>
                            }
                          >
                            {(guess) => (
                              <>
                                <p
                                  class="font-medium"
                                  classList={{
                                    'text-muted': row.leftOut === true,
                                  }}
                                >
                                  {guess().title}
                                </p>
                                <Show when={guess().byline}>
                                  <p class="text-sm text-muted">
                                    {guess().byline}
                                  </p>
                                </Show>
                                <p class="text-sm text-muted">
                                  Best guess for “{row.title}”
                                </p>
                              </>
                            )}
                          </Show>
                          <Show
                            when={tickable(outcome) && !row.guess && row.author}
                          >
                            <p class="text-sm text-muted">{row.author}</p>
                          </Show>
                          <Show when={row.reason}>
                            <p class="text-sm text-muted">{row.reason}</p>
                          </Show>
                          <Show when={row.roadmap}>
                            {(place) => (
                              <p class="text-sm text-muted">
                                {roadmapLine(place())}
                              </p>
                            )}
                          </Show>
                        </div>
                        <Show when={outcome === 'unmatched' && resolvable()}>
                          <Button
                            variant="quiet"
                            size="sm"
                            class="shrink-0"
                            onClick={() => setFinding(row)}
                          >
                            Find it
                          </Button>
                        </Show>
                        <Show when={planned() && row.guess}>
                          <Button
                            variant="quiet"
                            size="sm"
                            class="shrink-0"
                            onClick={() => setFinding(row)}
                          >
                            Change
                          </Button>
                        </Show>
                      </li>
                    </>
                  )}
                </For>
              </ul>
              <Show when={rows(outcome).some(rowTickable)}>
                <p class="mt-3 text-sm text-muted">
                  Untick anything you don't want.
                </p>
              </Show>
              <Show when={rows(outcome).length > SHOWN}>
                <p class="mt-3 text-sm text-muted tabular-nums">
                  Showing {count.format(SHOWN)} of{' '}
                  {count.format(rows(outcome).length)}
                </p>
              </Show>
            </section>
          </Show>
        )}
      </For>
    </>
  )

  return (
    <div class="flex-1">
      <div class="w-full min-w-0 px-4 pt-6 pb-16 md:px-8 lg:pt-8 2xl:px-12">
        <BackLink
          to={home()}
          label={fromBooks() ? 'Books' : capture() ? 'Tonight' : 'Import'}
          class="-ml-1"
        />
        <h1 class="mt-4 font-display text-3xl font-medium tracking-tight">
          {capture() ? 'Your capture' : (job().filename ?? sourceLabel(job()))}
        </h1>
        <p class="mt-2 text-muted" aria-live="polite">
          {(capture() && captureHeadline(job())) ||
            `${sourceLabel(job())} · ${stateLabel(job())}`}
        </p>
        <Show when={importSteps(job()).length > 0}>
          <Ledger steps={importSteps(job())} />
          <p class="mt-6 max-w-prose text-sm text-muted">
            You can leave this page: the plan waits{' '}
            {capture()
              ? 'on Tonight under Waiting for you'
              : 'under Settings → Import'}
            , and nothing reaches your {listens() ? 'Music log' : 'library'}{' '}
            until you approve it.
          </p>
          <Show when={job().state === 'queued'}>
            <Button
              variant="ghost"
              size="bare"
              onClick={discard}
              class="mt-3 min-h-9 text-sm hover:text-danger"
            >
              Cancel this import
            </Button>
          </Show>
        </Show>
        <Show when={job().state === 'failed'}>
          <Show when={job().errorSummary}>
            <p class="mt-3 text-sm text-danger">{job().errorSummary}</p>
          </Show>
          {/* UX-078: a failed import is not kept forever. */}
          <Button variant="outline" size="sm" class="mt-4" onClick={discard}>
            Remove this import
          </Button>
        </Show>
        <Show when={problem()}>
          {(message) => (
            <p role="alert" class="mt-3 text-sm text-danger">
              {message()}
            </p>
          )}
        </Show>

        <Show when={notice()}>
          {(message) => (
            <p role="status" class="mt-3 text-sm">
              {message()}
            </p>
          )}
        </Show>

        <Show when={listens() && !isWorking(job()) && job().state !== 'failed'}>
          <div class="mt-6 grid max-w-[56rem] grid-cols-[repeat(auto-fill,minmax(9rem,1fr))] gap-3">
            {stat(planned() ? 'New listens' : 'Added', job().stats.created)}
            {stat('Already in your log', job().stats.skipped)}
            {stat('Left out', job().stats.ignored ?? 0)}
          </div>
          <Show when={planned()}>
            <div class="mt-6 flex flex-wrap items-center gap-3">
              <Button
                variant="default"
                size="lg"
                disabled={applying() || job().stats.created === 0}
                onClick={apply}
              >
                {applying()
                  ? 'Adding…'
                  : `Add ${count.format(job().stats.created)} listens`}
              </Button>
              <Button
                variant="ghost"
                size="bare"
                onClick={discard}
                class="min-h-9 text-sm hover:text-danger"
              >
                Discard
              </Button>
              <span class="text-sm text-muted">
                Each listen counts on the day you played it. Left out: podcasts,
                plays under 30 s and videos that are not music.
              </span>
            </div>
          </Show>
          <Show when={job().state === 'succeeded'}>
            <p class="mt-6 text-sm text-muted">
              These listens are in your{' '}
              <Link
                to="/app/music"
                class="font-medium text-accent hover:underline"
              >
                Music
              </Link>{' '}
              log.
            </p>
            <Button
              variant="outline"
              size="sm"
              class="mt-3"
              onClick={undoListens}
            >
              Undo this import
            </Button>
          </Show>
        </Show>

        <Show
          when={!listens() && !isWorking(job()) && job().state !== 'failed'}
        >
          <div class="mt-6 grid max-w-[56rem] grid-cols-[repeat(auto-fill,minmax(9rem,1fr))] gap-3">
            {stat(
              planned() ? 'New in your library' : 'Added',
              job().stats.created,
            )}
            {stat(planned() ? 'Filled in' : 'Updated', job().stats.updated)}
            {stat('Already there', job().stats.skipped)}
            {stat('Not matched', job().stats.unmatched)}
          </div>
        </Show>

        <Show when={choosing()}>{rowLists()}</Show>

        <Show when={!listens() && planned()}>
          <div class="mt-6 flex flex-wrap items-center gap-3">
            <Button
              variant="default"
              size="lg"
              disabled={applying() || everyRowLeftOut()}
              onClick={apply}
            >
              {applying()
                ? 'Adding…'
                : capture()
                  ? 'Approve'
                  : 'Approve and import'}
            </Button>
            <Button
              variant="ghost"
              size="bare"
              onClick={discard}
              class="min-h-9 text-sm hover:text-danger"
            >
              {capture() ? 'Not this' : 'Discard'}
            </Button>
            <span class="text-sm text-muted">
              Lands in your history as one action you can undo.
            </span>
          </div>
        </Show>
        {/* UX-060: an applied import is one action in History, undone from there. */}
        <Show
          when={
            !listens() &&
            (job().state === 'succeeded' || job().state === 'partial')
          }
        >
          <p class="mt-6 text-sm text-muted">
            This import is one action in your history.{' '}
            <Link
              to="/app/settings/data"
              hash="history"
              class="font-medium text-accent hover:underline"
            >
              Undo it from History
            </Link>
          </p>
        </Show>

        <Show when={!choosing()}>{rowLists()}</Show>
        <Show when={shownRow()}>
          {(row) => (
            <ResolveRowDialog
              open={finding() !== null}
              jobId={job().id}
              row={row()}
              onResolved={resolved}
              onClose={() => setFinding(null)}
            />
          )}
        </Show>
      </div>
    </div>
  )
}

/** DESIGN §3: a working import is a timeline of steps, not a spinner. Nothing loops; the bar
 * only moves when the count does. */
function Ledger(props: { steps: ImportStep[] }) {
  return (
    <ol class="mt-8" aria-label="Import progress">
      <For each={props.steps}>
        {(step, index) => (
          <li
            class="relative flex gap-4 pb-6 last:pb-0"
            aria-current={step.state === 'current' ? 'step' : undefined}
          >
            <Show when={index() < props.steps.length - 1}>
              <span
                aria-hidden="true"
                class={`absolute top-6 bottom-0 left-[11px] w-px ${
                  step.state === 'done' ? 'bg-accent' : 'bg-line'
                }`}
              />
            </Show>
            <span
              aria-hidden="true"
              class={`relative mt-0.5 grid h-6 w-6 shrink-0 place-items-center rounded-full text-xs ${
                step.state === 'done'
                  ? 'bg-accent text-on-accent'
                  : step.state === 'current'
                    ? 'border-2 border-accent bg-paper'
                    : 'border border-line bg-paper'
              }`}
            >
              {step.state === 'done' ? '✓' : ''}
            </span>
            <div class="min-w-0 flex-1">
              <p
                class={
                  step.state === 'todo' ? 'text-muted' : 'font-medium text-ink'
                }
              >
                {step.label}
                <span class="sr-only">
                  {step.state === 'done'
                    ? ' (done)'
                    : step.state === 'current'
                      ? ' (in progress)'
                      : ''}
                </span>
              </p>
              <Show when={step.detail}>
                <p class="mt-0.5 text-sm text-muted tabular-nums">
                  {step.detail}
                </p>
              </Show>
              <Show when={step.progress !== undefined}>
                <div
                  role="progressbar"
                  aria-label={step.label}
                  aria-valuemin={0}
                  aria-valuemax={100}
                  aria-valuenow={Math.round((step.progress ?? 0) * 100)}
                  class="mt-2 h-1.5 max-w-sm overflow-hidden rounded-full bg-line"
                >
                  <div
                    class="h-full rounded-full bg-accent transition-[width] duration-500 motion-reduce:transition-none"
                    style={{ width: `${(step.progress ?? 0) * 100}%` }}
                  />
                </div>
              </Show>
            </div>
          </li>
        )}
      </For>
    </ol>
  )
}

/** ASK-011: a row that starts a new step of its roadmap gets that step's heading above it, so
 * each group of the review reads in its steps. Null for a row in the same step as the one before. */
function stepHeading(
  row: ImportRow,
  before: ImportRow | undefined,
): string | null {
  const place = row.roadmap
  if (!place || place.step <= 0 || !place.heading) return null
  if (before?.roadmap?.step === place.step) return null
  return `${place.step}. ${place.heading}`
}

/** GRAPH-003: what the roadmap says of a row under its step's heading ("FF #1-5 · Optional"). A
 * step with no heading keeps its number here. */
function roadmapLine(place: NonNullable<ImportRow['roadmap']>): string {
  return [
    place.step > 0 && !place.heading ? `Step ${place.step}` : null,
    place.note,
    place.optional ? 'Optional: joins the list only' : null,
    place.pair ? 'Read side by side' : null,
  ]
    .filter(Boolean)
    .join(' · ')
}
