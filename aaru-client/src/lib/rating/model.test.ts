import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { RESTING_RATING, ratingDraft, scoreLabel, scoreWords } from './model'

describe('ratings (LIB-009)', () => {
  it('shows a rating out of ten, a 0 included', () => {
    expect(scoreLabel(8.5)).toBe('8.5/10')
    expect(scoreLabel(10)).toBe('10/10')
    expect(scoreLabel(0)).toBe('0/10')
  })

  it('says a rating in words', () => {
    expect(scoreWords(7.5)).toBe('7.5 of 10')
    expect(scoreWords(0)).toBe('0 of 10')
    expect(scoreWords(undefined)).toBe('Not rated')
  })
})

describe('the slider saves once (LIB-009)', () => {
  beforeEach(() => vi.useFakeTimers())
  afterEach(() => vi.useRealTimers())

  const draft = () => {
    const saved: number[] = []
    return { saved, draft: ratingDraft((value) => saved.push(value), 500) }
  }

  it('saves a drag on release, however long it takes', () => {
    const { saved, draft: d } = draft()
    d.grab(RESTING_RATING)
    d.move(6)
    vi.advanceTimersByTime(5000)
    d.move(7.5)
    expect(saved).toEqual([])
    d.release()
    vi.advanceTimersByTime(5000)
    expect(saved).toEqual([7.5])
  })

  it('saves the resting 5 when the thumb is pressed and let go', () => {
    const { saved, draft: d } = draft()
    d.grab(RESTING_RATING)
    d.release()
    expect(saved).toEqual([5])
  })

  it('saves key presses once they pause, and not again on blur', () => {
    const { saved, draft: d } = draft()
    d.move(5.5)
    vi.advanceTimersByTime(300)
    d.move(6)
    vi.advanceTimersByTime(499)
    expect(saved).toEqual([])
    vi.advanceTimersByTime(1)
    expect(saved).toEqual([6])
    d.release()
    expect(saved).toEqual([6])
  })

  it('saves a waiting key press at once when focus or the page goes', () => {
    const { saved, draft: d } = draft()
    d.move(0)
    d.release()
    expect(saved).toEqual([0])
  })

  it('drops what waits when the rating is cleared', () => {
    const { saved, draft: d } = draft()
    d.move(3)
    d.cancel()
    vi.advanceTimersByTime(5000)
    d.release()
    expect(saved).toEqual([])
  })
})
