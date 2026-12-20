import { safeNext } from '../oauth/model'

// ONB-001's history path on the web: the first run leaves for Settings → Import without ending,
// so where the visit was headed (`next`) waits in this tab until "Continue setup" brings it back.
const KEY = 'aaru.firstRunNext'

export function rememberFirstRunNext(next: string) {
  try {
    sessionStorage.setItem(KEY, safeNext(next))
  } catch {
    // Storage blocked: the flow ends at /app.
  }
}

/** Where the first run was headed before it left for Import; undefined when unknown. */
export function firstRunNext(): string | undefined {
  try {
    const next = sessionStorage.getItem(KEY)
    return next ? safeNext(next) : undefined
  } catch {
    return undefined
  }
}
