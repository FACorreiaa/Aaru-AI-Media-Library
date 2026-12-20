import { Link } from '@tanstack/solid-router'
import { createSignal, onMount } from 'solid-js'
import { buttonVariants } from '~/components/ui'
import { firstRunNext } from '../../lib/onboarding/branch'

// ONB-001: the history path's way back into the first run. A pending account reaches Settings →
// Import from "Bring your history instead" without the flow ending (`requireOnboarded` lets it in
// there and nowhere else), and this bar takes it on to favorites, AI sharing and alerts.

export function SetupBar() {
  // Read in the browser: the server render links without it, the tab then fills it in.
  const [next, setNext] = createSignal<string | undefined>()
  onMount(() => setNext(firstRunNext()))
  return (
    <div
      role="region"
      aria-label="Setting up Aaru"
      class="sticky top-0 z-30 border-b border-line bg-paper/95 backdrop-blur"
    >
      <div class="flex flex-wrap items-center justify-between gap-3 px-4 py-3 md:px-8 2xl:px-12">
        <p class="max-w-[64ch] text-sm text-muted">
          You are setting up Aaru. Approve your import's plan when it is ready,
          or go on now: it keeps matching, and nothing is added until you
          approve it.
        </p>
        <Link
          to="/app/welcome"
          search={{ from: 'import', next: next() }}
          class={buttonVariants({ size: 'sm' })}
        >
          Continue setup
        </Link>
      </div>
    </div>
  )
}
