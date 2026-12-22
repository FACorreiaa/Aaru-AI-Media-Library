import type { LibraryEntry } from '../library/model'

// Apart from ./model, whose chunk many routes share.

/** Whether a rewatch or reread can start: the server's rule (LIB-008), which includes a show caught
 * up with more to come. An answer without the flag goes by the status. */
export function canRevisit(
  entry: Pick<LibraryEntry, 'canRevisit' | 'status' | 'title'>,
): boolean {
  return (
    entry.canRevisit ??
    (entry.status === 'finished' && entry.title.type !== 'album')
  )
}
