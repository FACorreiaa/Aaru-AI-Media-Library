import { For, Show, createEffect, createSignal } from 'solid-js'
import {
  Button,
  Card,
  TextField,
  TextFieldInput,
  TextFieldLabel,
} from '~/components/ui'
import type { LibraryEntry } from '../lib/library/model'
import type { components } from '../lib/api/schema'
import { canRevisit } from '../lib/title/revisit'
import type { LibraryRun } from '../lib/title/model'

// Rewatch & reread controls and history panel for the Title room (movies, shows, anime, books,
// manga). Uses only ~/components/ui components per repo rules.

/** "Watched 2×" / "Read 3×" for titles with completed rewatch or reread runs. */
export function revisitCountLabel(
  type: components['schemas']['MediaType'],
  revisitCount: number | undefined,
): string | undefined {
  if (!revisitCount || revisitCount <= 0) return undefined
  const verb = type === 'book' || type === 'manga' ? 'Read' : 'Watched'
  return `${verb} ${revisitCount + 1}×`
}

/** "rewatch" for movies/shows/anime, "reread" for books/manga. */
export function revisitNoun(type: components['schemas']['MediaType']): string {
  return type === 'book' || type === 'manga' ? 'reread' : 'rewatch'
}

function formatRunDate(iso: string): string {
  const date = new Date(iso)
  if (Number.isNaN(date.getTime())) return iso
  return new Intl.DateTimeFormat('en-US', {
    month: 'short',
    day: 'numeric',
    year: 'numeric',
  }).format(date)
}

export function RevisitActions(props: {
  entry: LibraryEntry
  busy: boolean
  onStart: () => void
  onLog: () => void
  onFinish: () => void
  onCancel: () => void
}) {
  const type = () => props.entry.title.type
  const noun = () => revisitNoun(type())
  const isMovie = () => type() === 'movie'
  const countLabel = () => revisitCountLabel(type(), props.entry.revisitCount)

  return (
    // An open run keeps Finish and Cancel whatever the item's status has become.
    <Show when={props.entry.activeRun || canRevisit(props.entry)}>
      <Show
        when={props.entry.activeRun}
        fallback={
          <div class="flex flex-wrap items-center gap-2">
            <Show when={!isMovie()}>
              <Button
                variant="outline"
                disabled={props.busy}
                onClick={props.onStart}
              >
                Start {noun()}
              </Button>
            </Show>
            <Button
              variant={isMovie() ? 'outline' : 'quiet'}
              disabled={props.busy}
              onClick={props.onLog}
            >
              Log {noun()}
            </Button>
            <Show when={countLabel()}>
              {(label) => (
                <span class="px-1 text-sm font-medium text-muted tabular-nums">
                  {label()}
                </span>
              )}
            </Show>
          </div>
        }
      >
        <div class="flex flex-wrap items-center gap-2">
          <Button
            variant="default"
            disabled={props.busy}
            onClick={props.onFinish}
          >
            Finish {noun()}
          </Button>
          <Button
            variant="quiet"
            disabled={props.busy}
            onClick={props.onCancel}
          >
            Cancel {noun()}
          </Button>
        </div>
      </Show>
    </Show>
  )
}

export function ActiveRunBanner(props: {
  entry: LibraryEntry
  busy: boolean
  viewingOriginal: boolean
  onToggleView?: () => void
  onSaveBookPage: (page: number) => void
  onSaveManga: (chapter?: number, volume?: number) => void
  onMarkShowFinished?: () => void
}) {
  const run = () => props.entry.activeRun
  const type = () => props.entry.title.type
  const isRead = () => type() === 'book' || type() === 'manga'
  const heading = () => (isRead() ? 'Rereading' : 'Rewatching')

  const [pageText, setPageText] = createSignal('')
  const [chapterText, setChapterText] = createSignal('')
  const [volumeText, setVolumeText] = createSignal('')

  createEffect(() => {
    const ar = run()
    setPageText(ar?.bookProgress?.page?.toString() ?? '')
    setChapterText(ar?.mangaProgress?.chapter?.toString() ?? '')
    setVolumeText(ar?.mangaProgress?.volume?.toString() ?? '')
  })

  return (
    <Show when={run()}>
      {(active) => (
        <Card class="flex flex-col gap-3 border-accent/30 p-5">
          <div class="flex flex-wrap items-center justify-between gap-2">
            <div>
              <p class="eyebrow text-accent">{heading()}</p>
              <p class="mt-0.5 text-sm text-muted">
                Started {formatRunDate(active().startedAt)}
                <Show when={type() === 'show' && active().progress}>
                  {(p) => (
                    <span class="tabular-nums">
                      {' '}
                      · {p().watchedCount} of {p().airedCount} episodes
                    </span>
                  )}
                </Show>
              </p>
            </div>
            <Show when={type() === 'show' && props.onToggleView}>
              <Button variant="outline" size="sm" onClick={props.onToggleView}>
                {props.viewingOriginal
                  ? 'Back to rewatch ticks'
                  : 'View first watch'}
              </Button>
            </Show>
          </div>
          <Show when={type() === 'book'}>
            <form
              class="flex flex-wrap items-center justify-between gap-3 text-sm font-medium"
              onSubmit={(e) => {
                e.preventDefault()
                const page = Number.parseInt(pageText(), 10)
                if (Number.isFinite(page) && page >= 0) {
                  props.onSaveBookPage(page)
                }
              }}
            >
              <TextField
                class="flex w-auto flex-row items-center gap-3"
                value={pageText()}
                onChange={setPageText}
              >
                <TextFieldLabel>Reread page</TextFieldLabel>
                <TextFieldInput
                  inputmode="numeric"
                  class="min-h-9 w-24 rounded-full border-0 bg-paper px-4 py-1.5 text-right text-sm"
                />
              </TextField>
              <Button
                variant="outline"
                size="sm"
                type="submit"
                disabled={props.busy}
              >
                Save page
              </Button>
            </form>
          </Show>
          <Show when={type() === 'manga'}>
            <form
              class="flex flex-wrap items-center gap-3 text-sm font-medium"
              onSubmit={(e) => {
                e.preventDefault()
                const chapter = Number.parseInt(chapterText(), 10)
                const volume = Number.parseInt(volumeText(), 10)
                props.onSaveManga(
                  Number.isFinite(chapter) && chapter >= 0
                    ? chapter
                    : undefined,
                  Number.isFinite(volume) && volume >= 0 ? volume : undefined,
                )
              }}
            >
              <TextField
                class="flex w-auto flex-row items-center gap-2"
                value={chapterText()}
                onChange={setChapterText}
              >
                <TextFieldLabel>Chapter</TextFieldLabel>
                <TextFieldInput
                  inputmode="numeric"
                  class="min-h-9 w-20 rounded-full border-0 bg-paper px-3 py-1.5 text-right text-sm"
                />
              </TextField>
              <TextField
                class="flex w-auto flex-row items-center gap-2"
                value={volumeText()}
                onChange={setVolumeText}
              >
                <TextFieldLabel>Volume</TextFieldLabel>
                <TextFieldInput
                  inputmode="numeric"
                  class="min-h-9 w-20 rounded-full border-0 bg-paper px-3 py-1.5 text-right text-sm"
                />
              </TextField>
              <Button
                variant="outline"
                size="sm"
                type="submit"
                disabled={props.busy}
              >
                Save progress
              </Button>
            </form>
          </Show>
          <Show when={type() === 'show' && props.onMarkShowFinished}>
            <div>
              <Button
                variant="outline"
                size="sm"
                disabled={props.busy}
                onClick={props.onMarkShowFinished}
              >
                Mark all episodes rewatched
              </Button>
            </div>
          </Show>
        </Card>
      )}
    </Show>
  )
}

export function RevisitHistory(props: {
  entry: LibraryEntry
  busy: boolean
  onDelete: (run: LibraryRun) => void
}) {
  const completedRuns = () =>
    (props.entry.runs ?? []).filter((r) => Boolean(r.finishedAt))
  const noun = () => revisitNoun(props.entry.title.type)
  const heading = () =>
    props.entry.title.type === 'book' || props.entry.title.type === 'manga'
      ? 'Reading history'
      : 'Watch history'

  return (
    <Show when={completedRuns().length > 0}>
      <section aria-labelledby="revisit-history">
        <div class="flex items-baseline justify-between gap-2">
          <h2 id="revisit-history" class="eyebrow">
            {heading()}
          </h2>
          <span class="text-xs text-muted tabular-nums">
            {revisitCountLabel(
              props.entry.title.type,
              props.entry.revisitCount,
            )}
          </span>
        </div>
        <ul class="mt-3 divide-y divide-line">
          <For each={completedRuns()}>
            {(run, index) => (
              <li class="flex items-center justify-between gap-3 py-2.5 text-sm">
                <div class="min-w-0">
                  <p class="font-medium capitalize">
                    {noun()} #{completedRuns().length - index()}
                  </p>
                  <p class="text-xs text-muted tabular-nums">
                    {formatRunDate(run.finishedAt ?? run.startedAt)}
                  </p>
                  <Show when={run.notes}>
                    {(note) => (
                      <p class="mt-1 truncate text-xs text-muted">{note()}</p>
                    )}
                  </Show>
                </div>
                <Button
                  variant="ghost"
                  size="xs"
                  disabled={props.busy}
                  onClick={() => props.onDelete(run)}
                >
                  Remove
                </Button>
              </li>
            )}
          </For>
        </ul>
      </section>
    </Show>
  )
}
