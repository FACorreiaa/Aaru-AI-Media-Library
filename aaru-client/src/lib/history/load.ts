// Apart from `HistoryList.tsx`: a route's loader ships in the entry chunk, and that file's UI must not.
import type { Action } from './model'
import { listActions } from './server'

/** What the History pages load: the journal, or why it is not here. */
export async function loadHistory(): Promise<{
  actions: Action[]
  problem: string | null
}> {
  try {
    return { actions: await listActions(), problem: null }
  } catch (error) {
    return {
      actions: [],
      problem:
        error instanceof Error
          ? error.message
          : 'Your history could not be loaded.',
    }
  }
}
