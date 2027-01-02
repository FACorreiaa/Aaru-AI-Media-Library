import { For, Show, createSignal } from 'solid-js'
import { Alert, AlertDescription, Button } from '~/components/ui'
import { actionBy, canUndo, whenLabel } from '../lib/history/model'
import type { Action } from '../lib/history/model'
import { listActions, undoAction } from '../lib/history/server'

/** Every change to the library, newest first, each with Undo while it can be: Library → History,
 * and the same list in Settings → Your data. */
export function HistoryList(props: {
  actions: Action[]
  problem: string | null
}) {
  const [actions, setActions] = createSignal<Action[]>(props.actions)
  const [busy, setBusy] = createSignal<string | null>(null)
  const [problem, setProblem] = createSignal<string | null>(props.problem)

  async function undo(action: Action) {
    if (busy()) return
    setProblem(null)
    setBusy(action.id)
    try {
      const inverse = await undoAction({ data: { id: action.id } })
      setActions([
        inverse,
        ...actions().map((a) =>
          a.id === action.id ? { ...a, undoneAt: inverse.createdAt } : a,
        ),
      ])
    } catch (error) {
      setProblem(
        error instanceof Error ? error.message : 'That could not be undone.',
      )
      // The journal may have moved on (undone elsewhere): show what it holds now.
      setActions(await listActions().catch(() => actions()))
    } finally {
      setBusy(null)
    }
  }

  return (
    <>
      <Show when={problem()}>
        {(message) => (
          <Alert variant="destructive" class="mb-3">
            <AlertDescription>{message()}</AlertDescription>
          </Alert>
        )}
      </Show>
      <Show
        when={actions().length > 0}
        fallback={<p class="text-sm text-muted">Nothing yet.</p>}
      >
        <ul class="-my-3 divide-y divide-line">
          <For each={actions()}>
            {(action) => (
              <li class="flex items-center justify-between gap-4 py-3">
                <div class="min-w-0">
                  <p
                    class="text-sm"
                    classList={{
                      'text-muted line-through': action.undoneAt !== undefined,
                    }}
                  >
                    {action.summary}
                  </p>
                  <p class="mt-0.5 text-xs text-muted">
                    {actionBy(action)} · {whenLabel(action.createdAt)}
                    <Show when={action.undoneAt}> · Undone</Show>
                  </p>
                </div>
                <Show when={canUndo(action)}>
                  <Button
                    variant="outline"
                    size="xs"
                    class="shrink-0"
                    disabled={busy() !== null}
                    aria-label={`Undo: ${action.summary}`}
                    onClick={() => void undo(action)}
                  >
                    {busy() === action.id ? 'Undoing…' : 'Undo'}
                  </Button>
                </Show>
              </li>
            )}
          </For>
        </ul>
      </Show>
    </>
  )
}
