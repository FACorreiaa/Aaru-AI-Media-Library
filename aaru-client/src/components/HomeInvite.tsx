import { Link } from '@tanstack/solid-router'
import { Show } from 'solid-js'
import { Button, buttonVariants, cardClass } from '~/components/ui'
import { cn } from '~/lib/utils'

// Home with nothing next: what to do about it, above the numbers. A new account is offered its
// history; an account whose library is all finished (an import of films seen) is not asked for
// its history again, only for what comes next.
export function HomeInvite(props: {
  /** Nothing in the library at all. */
  blank: boolean
  /** Discover's rows are below to pick from. */
  hasRows: boolean
  onSearch: () => void
}) {
  return (
    <div
      class={cn(
        cardClass,
        'mt-8 flex flex-wrap items-center justify-between gap-4 p-5',
      )}
    >
      <div>
        <h2 class="font-display text-xl font-medium">
          {props.blank ? 'Add something to see what’s next' : 'What’s next?'}
        </h2>
        <p class="mt-1 text-sm text-muted">
          <Show
            when={props.blank}
            fallback={
              props.hasRows
                ? 'Nothing is planned or in progress. Pick from the rows below or search, and it lands here.'
                : 'Nothing is planned or in progress. Search for something, and it lands here.'
            }
          >
            {props.hasRows
              ? 'Pick from the rows below, search, or bring your history from another app. What you watch and what airs next land here.'
              : 'Search, or bring your history from another app. What you watch and what airs next land here.'}
          </Show>
        </p>
      </div>
      <div class="flex flex-wrap items-center gap-2">
        <Show
          when={props.blank}
          fallback={
            <Link
              to="/app/library"
              class={buttonVariants({ variant: 'quiet', size: 'sm' })}
            >
              Your library
            </Link>
          }
        >
          <Link
            to="/app/settings/import"
            class={buttonVariants({ variant: 'quiet', size: 'sm' })}
          >
            Bring your history
          </Link>
        </Show>
        <Button variant="default" size="sm" onClick={() => props.onSearch()}>
          Search
        </Button>
      </div>
    </div>
  )
}
