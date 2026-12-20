import { queryOptions } from '@tanstack/solid-query'
import type { QueryClient } from '@tanstack/solid-query'
import { redirect } from '@tanstack/solid-router'
import { asksOnOpen } from '../ai-sharing/model'
import { getSession } from './session'
import type { Session } from './session'

// The signed-in check for app pages, once per tab instead of once per navigation and hover.
// It is only a gate: every server function still sends the cookie, and a 401 from any of
// them clears it and goes to sign-in (`guard.ts`).

export const SESSION_KEY = ['session'] as const

const sessionQuery = queryOptions({
  queryKey: SESSION_KEY,
  queryFn: () => getSession(),
  staleTime: Infinity,
})

/** The signed-in session for a `beforeLoad`, or a redirect to sign-in that carries `next`
 * (UX-011), so a push or an email link lands where it pointed once you are in. A signed-out
 * answer is never kept, so signing in is seen on the next navigation. */
export async function requireSession(
  queryClient: QueryClient,
  next?: string,
): Promise<Extract<Session, { signedIn: true }>> {
  const session = await queryClient.query(sessionQuery)
  if (!session.signedIn) {
    queryClient.removeQueries({ queryKey: SESSION_KEY })
    throw redirect({ to: '/sign-in', search: next ? { next } : {} })
  }
  return session
}

/** Pages a pending account may open: Import and one import's plan, where the first run's
 * "Bring your history instead" goes without ending the flow (DESIGN.md §0a). */
export function openWhilePending(href: string): boolean {
  const path = href.split(/[?#]/)[0]
  return path === '/app/settings/import' || /^\/app\/imports\/[^/]+$/.test(path)
}

/** The first run (ONB-001): a signed-in account that has not finished or skipped it goes to
 * `/app/welcome` first, carrying where it was headed so the flow ends there. Import is the one
 * way out it leaves open (`openWhilePending`). */
export function requireOnboarded(
  session: Extract<Session, { signedIn: true }>,
  next: string,
): void {
  if (session.onboardingPending && !openWhilePending(next))
    throw redirect({ to: '/app/welcome', search: { next } })
}

/** AI sharing (PRV-002): an account past the first run that never answered is asked once, full
 * screen, at `/app/ai-sharing`, carrying where it was headed. */
export function requireAiSharingAnswered(
  session: Extract<Session, { signedIn: true }>,
  next: string,
): void {
  if (asksOnOpen(session))
    throw redirect({ to: '/app/ai-sharing', search: { next } })
}

/** The session changed under this tab (a new name or handle): ask again on the next read. */
export function forgetSession(queryClient: QueryClient) {
  queryClient.removeQueries({ queryKey: SESSION_KEY })
}

/** Signing out, or landing on sign-in signed out: nothing of the last account stays in
 * this tab. */
export function forgetAccount(queryClient: QueryClient) {
  queryClient.clear()
}
