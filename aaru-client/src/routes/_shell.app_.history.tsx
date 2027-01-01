import { createFileRoute } from '@tanstack/solid-router'
import { HistoryList } from '../components/HistoryList'
import { loadHistory } from '../lib/history/load'

// Library → History (FLD-003): the journal on a page of its own, as the Apple apps have it.
export const Route = createFileRoute('/_shell/app_/history')({
  head: () => ({ meta: [{ title: 'History · Aaru' }] }),
  loader: () => loadHistory(),
  component: HistoryPage,
})

function HistoryPage() {
  const loaded = Route.useLoaderData()
  return (
    <div class="flex-1">
      <div class="w-full min-w-0 px-4 pt-6 pb-16 md:px-8 lg:pt-8 2xl:px-12">
        <h1 class="font-display text-4xl font-medium tracking-tight">
          History
        </h1>
        <p class="mt-2 max-w-prose text-muted">
          Every change to your library, newest first: yours, an import's, or a
          connection's. Undo puts it back.
        </p>
        <div class="mt-8 max-w-3xl rounded-card border border-line bg-surface px-4 py-3">
          <HistoryList actions={loaded().actions} problem={loaded().problem} />
        </div>
      </div>
    </div>
  )
}
