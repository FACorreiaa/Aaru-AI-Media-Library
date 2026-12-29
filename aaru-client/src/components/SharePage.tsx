import { Link } from '@tanstack/solid-router'
import { Show } from 'solid-js'
import type { JSX } from 'solid-js'
import { Wordmark } from './Brand'
import { cn } from '~/lib/utils'
import type { SharePreview } from '../lib/shares/model'
import { inviterName } from '../lib/social/model'

// What the public pages of a share link (`/s/`, SHR-002) and of a shared roadmap (`/r/`, SHR-003)
// have in common.

export function SharePageFrame(props: {
  class?: string
  children: JSX.Element
}) {
  return (
    <main
      class={cn(
        'mx-auto flex min-h-[100dvh] max-w-md flex-col justify-center px-5 py-10',
        props.class,
      )}
    >
      <Wordmark class="h-9 w-auto" />
      <div class="mt-8">{props.children}</div>
      <Link
        to="/"
        class="mt-12 inline-block text-sm font-semibold text-muted hover:text-ink"
      >
        What is Aaru?
      </Link>
    </main>
  )
}

/** Who sent it, and their note: the API sends `from` to the sender's friends alone. */
export function FromFriend(props: { from: SharePreview['from'] }) {
  return (
    <Show when={props.from}>
      {(from) => (
        <div class="mb-6">
          <p class="text-sm font-semibold">From {inviterName(from().user)}</p>
          <Show when={from().note}>
            {(note) => (
              <p class="mt-1 leading-relaxed text-muted">“{note()}”</p>
            )}
          </Show>
        </div>
      )}
    </Show>
  )
}

export function InvalidLink(props: { reason?: string }) {
  return (
    <>
      <h1 class="font-display text-4xl leading-tight font-medium tracking-tight">
        This link doesn’t work.
      </h1>
      <p class="mt-4 text-lg leading-relaxed text-muted">
        {props.reason ??
          'It may have been mistyped. Ask whoever sent it for the link again.'}
      </p>
    </>
  )
}
