import { Show, createSignal, onCleanup } from 'solid-js'
import {
  Button,
  Slider,
  SliderFill,
  SliderGroup,
  SliderThumb,
  SliderTrack,
} from '~/components/ui'
import {
  RATING_MAX,
  RATING_MIN,
  RATING_STEP,
  RESTING_RATING,
  ratingDraft,
  scoreWords,
} from '../lib/rating/model'

const KEY_PAUSE_MS = 500

/**
 * A rating from 0 to 10 in half points (LIB-009), on the title page and in the Board's composer:
 * the number large, the slider under it, and Clear. Not rated shows no fill and a hollow thumb in
 * the middle, so it never reads as a 0. The number follows the thumb; `onChange` comes once, on
 * release, or with every step when `live`, for a form that saves nothing until it is posted.
 */
export function RatingSlider(props: {
  value: number | undefined
  onChange: (rating: number | undefined) => void
  live?: boolean
}) {
  const [moved, setMoved] = createSignal<number | undefined>()
  const shown = () => moved() ?? props.value
  const thumb = () => shown() ?? RESTING_RATING

  const draft = ratingDraft((rating) => {
    if (rating !== props.value) props.onChange(rating)
    setMoved(undefined)
  }, KEY_PAUSE_MS)
  onCleanup(() => draft.release())

  const move = (rating: number) => {
    if (props.live) return props.onChange(rating)
    setMoved(rating)
    draft.move(rating)
  }
  const grab = () => {
    if (props.live) return props.onChange(thumb())
    setMoved(thumb())
    draft.grab(thumb())
  }
  const clear = () => {
    draft.cancel()
    setMoved(undefined)
    props.onChange(undefined)
  }

  return (
    <div class="flex w-full flex-col">
      <div class="flex min-h-11 items-center justify-between gap-4">
        <span class="text-sm font-medium">Rating</span>
        <Show when={shown() !== undefined}>
          <Button variant="ghost" size="xs" onClick={clear}>
            Clear<span class="sr-only"> rating</span>
          </Button>
        </Show>
      </div>
      <p class="flex h-10 items-baseline gap-1" aria-hidden="true">
        <Show
          when={shown() !== undefined}
          fallback={<span class="text-base text-muted">Not rated</span>}
        >
          <span class="font-display text-4xl leading-none font-semibold text-ink tabular-nums">
            {shown()}
          </span>
          <span class="text-sm text-muted">/{RATING_MAX}</span>
        </Show>
      </p>
      <Slider
        aria-label="Rating"
        minValue={RATING_MIN}
        maxValue={RATING_MAX}
        step={RATING_STEP}
        value={[thumb()]}
        onChange={([rating]) => move(rating)}
        onChangeEnd={() => draft.release()}
        class="mt-1 px-3 py-4"
      >
        <SliderTrack
          variant="rating"
          onPointerDown={grab}
          onPointerCancel={() => draft.release()}
        >
          <SliderFill variant="rating" data-empty={shown() === undefined} />
          <SliderThumb
            variant="rating"
            aria-label="Rating"
            aria-valuetext={scoreWords(shown())}
            data-empty={shown() === undefined}
            onPointerDown={grab}
            onBlur={() => draft.release()}
          />
        </SliderTrack>
      </Slider>
      <SliderGroup
        class="-mt-1 px-3 text-2xs text-muted tabular-nums"
        aria-hidden="true"
      >
        <span>{RATING_MIN}</span>
        <span>{RATING_MAX}</span>
      </SliderGroup>
    </div>
  )
}
