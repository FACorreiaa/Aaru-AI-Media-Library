import type { AnyRouter } from '@tanstack/solid-router'
import { forgetTonight } from '../home/tonight-cache'
import { forgetAccount } from './query'
import { signOut } from './session'

/** Signs this browser out and forgets what it held, then opens the landing page. The account menu
 * and Settings → Account both end here. */
export async function leave(router: AnyRouter) {
  await signOut()
  forgetAccount(router.options.context.queryClient)
  forgetTonight()
  await router.invalidate()
  await router.navigate({ to: '/' })
}
