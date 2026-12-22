/** Ratings are 0–10 in half points (LIB-009). 0 is a score; a title not rated has none. */
export const RATING_MIN = 0
export const RATING_MAX = 10
export const RATING_STEP = 0.5

/** Where the slider's thumb rests on a title not rated: the middle, so it never looks like a 0. */
export const RESTING_RATING = 5

/** "8.5/10", wherever a rating shows. */
export function scoreLabel(rating: number): string {
  return `${rating}/${RATING_MAX}`
}

/** A rating for a screen reader: "8.5 of 10", or "Not rated". */
export function scoreWords(rating: number | undefined): string {
  return rating === undefined ? 'Not rated' : `${rating} of ${RATING_MAX}`
}

/**
 * When the slider saves. Each save is one journaled, undoable action, so a drag saves once, on
 * release, and key presses save once they pause for `wait` ms or the slider loses focus. The
 * slider also reports its release on blur, after a save already made: that saves nothing.
 */
export function ratingDraft(save: (rating: number) => void, wait: number) {
  let held = false
  let waiting: number | undefined
  let timer: ReturnType<typeof setTimeout> | undefined
  const flush = () => {
    clearTimeout(timer)
    const rating = waiting
    waiting = undefined
    if (rating !== undefined) save(rating)
  }
  return {
    /** The pointer went down at `rating`: letting go there saves it. */
    grab(rating: number) {
      clearTimeout(timer)
      held = true
      waiting = rating
    },
    move(rating: number) {
      clearTimeout(timer)
      waiting = rating
      if (!held) timer = setTimeout(flush, wait)
    },
    release() {
      held = false
      flush()
    },
    /** Forgets what waits: the rating was cleared. */
    cancel() {
      clearTimeout(timer)
      held = false
      waiting = undefined
    },
  }
}
