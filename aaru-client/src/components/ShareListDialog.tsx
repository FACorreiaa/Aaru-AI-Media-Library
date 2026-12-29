import { Match, Show, Switch, createEffect, createSignal, on } from 'solid-js'
import {
  Button,
  Dialog,
  DialogContent,
  DialogPortal,
  DialogTitle,
} from '~/components/ui'
import type { ListShare } from '../lib/shares/model'
import { leftOutLine } from '../lib/shares/roadmap'
import { getListShare, shareList, stopSharingList } from '../lib/shares/server'
import { ShareLinkBox } from './ShareLinkBox'

/**
 * SHR-003: a roadmap's public link. Says what the link shows before one is made; then the link,
 * Update link when the list has changed since, and Stop sharing, which asks first because the
 * address never works again. The caller keeps it mounted and passes `open`, so the exit plays.
 */
export function ShareListDialog(props: {
  open: boolean
  listId: string
  name: string
  onClose: () => void
}) {
  /** undefined while it loads, null while the list is not shared. */
  const [link, setLink] = createSignal<ListShare | null | undefined>()
  const [busy, setBusy] = createSignal(false)
  const [stopping, setStopping] = createSignal(false)
  const [problem, setProblem] = createSignal<string | null>(null)
  let asked = 0

  /** Runs one call; an answer that comes after the dialog was opened again is dropped. */
  async function run(work: () => Promise<ListShare | null>, fallback: string) {
    if (busy()) return
    const mine = asked
    setBusy(true)
    setProblem(null)
    try {
      const next = await work()
      if (mine === asked) setLink(next)
    } catch (error) {
      if (mine === asked)
        setProblem(error instanceof Error ? error.message : fallback)
    } finally {
      if (mine === asked) {
        setBusy(false)
        setStopping(false)
      }
    }
  }

  const load = () =>
    run(
      () => getListShare({ data: { id: props.listId } }),
      'The link was not loaded.',
    )
  const make = () =>
    run(
      () => shareList({ data: { id: props.listId } }),
      'The link was not made.',
    )
  const stop = () =>
    run(async () => {
      await stopSharingList({ data: { id: props.listId } })
      return null
    }, 'The list is still shared. Try again.')

  createEffect(
    on(
      () => props.open,
      (open) => {
        if (!open) return
        asked += 1
        setLink(undefined)
        setBusy(false)
        setStopping(false)
        void load()
      },
    ),
  )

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
          class="block w-[min(28rem,calc(100vw-2rem))] gap-0 p-0 sm:max-w-none"
        >
          <div class="flex items-center justify-between gap-4 border-b border-line px-5 py-4">
            <DialogTitle class="min-w-0 truncate text-xl">
              Share {props.name}
            </DialogTitle>
            <Button
              variant="ghost"
              size="bare"
              class="text-sm"
              onClick={() => props.onClose()}
            >
              Done
            </Button>
          </div>
          <div class="px-5 py-4">
            <p class="text-sm leading-relaxed text-muted">
              Anyone with the link sees this list’s name, steps, notes and
              titles. Not your statuses, ratings or name. Your friends also see
              it’s from you.
            </p>
            <Switch>
              <Match when={link() === undefined && !problem()}>
                <p class="mt-5 text-sm text-muted">Loading…</p>
              </Match>
              <Match when={link() === undefined}>
                <Button
                  variant="outline"
                  class="mt-5 w-full"
                  disabled={busy()}
                  onClick={() => void load()}
                >
                  Try again
                </Button>
              </Match>
              <Match when={link() === null}>
                <Button
                  class="mt-5 w-full"
                  disabled={busy()}
                  onClick={() => void make()}
                >
                  {busy() ? 'Making the link…' : 'Create link'}
                </Button>
              </Match>
              <Match when={link()}>
                {(made) => (
                  <>
                    <div class="mt-5">
                      <ShareLinkBox url={made().url} name={props.name} />
                    </div>
                    <Show when={leftOutLine(made())}>
                      {(line) => (
                        <p class="mt-4 text-sm leading-relaxed text-muted">
                          {line()}
                        </p>
                      )}
                    </Show>
                    <Show when={!made().current}>
                      <div class="mt-4 flex items-center justify-between gap-4 rounded-panel bg-surface px-4 py-3">
                        <p class="text-sm">
                          The link still shows the older version.
                        </p>
                        <Button
                          size="sm"
                          class="shrink-0"
                          disabled={busy()}
                          onClick={() => void make()}
                        >
                          Update link
                        </Button>
                      </div>
                    </Show>
                    <Show
                      when={stopping()}
                      fallback={
                        <Button
                          variant="ghost"
                          size="bare"
                          class="mt-5 min-h-9 text-sm hover:text-danger"
                          onClick={() => setStopping(true)}
                        >
                          Stop sharing
                        </Button>
                      }
                    >
                      <div class="mt-5">
                        <p class="text-sm leading-relaxed">
                          The link stops working for everyone, and sharing again
                          makes a new one.
                        </p>
                        <div class="mt-3 flex gap-2">
                          <Button
                            variant="outline"
                            class="flex-1"
                            disabled={busy()}
                            onClick={() => setStopping(false)}
                          >
                            Keep sharing
                          </Button>
                          <Button
                            variant="destructive"
                            class="flex-1"
                            disabled={busy()}
                            onClick={() => void stop()}
                          >
                            Stop sharing
                          </Button>
                        </div>
                      </div>
                    </Show>
                  </>
                )}
              </Match>
            </Switch>
            <Show when={problem()}>
              {(message) => (
                <p role="alert" class="mt-3 text-sm text-danger">
                  {message()}
                </p>
              )}
            </Show>
          </div>
        </DialogContent>
      </DialogPortal>
    </Dialog>
  )
}
