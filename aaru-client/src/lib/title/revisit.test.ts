import { describe, expect, it } from 'vitest'
import { canRevisit } from './revisit'

describe('canRevisit (LIB-008)', () => {
  const show = {
    id: 't1',
    type: 'show' as const,
    title: 'Slow Horses',
    isAnime: false,
    ids: {},
  }

  it('goes by the server, which allows a caught-up show with more to come', () => {
    expect(
      canRevisit({ status: 'in_progress', canRevisit: true, title: show }),
    ).toBe(true)
    expect(
      canRevisit({ status: 'in_progress', canRevisit: false, title: show }),
    ).toBe(false)
  })

  it('goes by the status when the answer has no flag, never for an album', () => {
    expect(canRevisit({ status: 'finished', title: show })).toBe(true)
    expect(canRevisit({ status: 'in_progress', title: show })).toBe(false)
    expect(
      canRevisit({ status: 'finished', title: { ...show, type: 'album' } }),
    ).toBe(false)
  })
})
