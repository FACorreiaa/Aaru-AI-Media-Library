import { Show, Suspense, createEffect, createSignal, lazy, on } from 'solid-js'
import { Button } from '~/components/ui'
import { dayStrip, inWindow } from '../../lib/sports/model'
import { Segmented } from '../Segmented'
import { CalendarIcon } from './CalendarIcon'

// The calendar and its popover are their own chunk (the route's size budget). A plain button
// stands in until it loads; a tap before then opens it as soon as it does.
const DayPicker = lazy(() =>
  import('./DayCalendar').then((m) => ({ default: m.DayPicker })),
)

/**
 * SPT-011's day bar, over Favorites and All: a strip a month either side of the chosen day
 * (Today in the accent), a calendar to any day within a year, and Today while another day is
 * chosen. The chosen day stays in view as it changes.
 */
export function DayBar(props: {
  date: string
  today: string
  onChange: (date: string) => void
}) {
  const [open, setOpen] = createSignal(false)
  let strip: HTMLDivElement | undefined

  const center = () => {
    strip
      ?.querySelector('[data-checked]')
      ?.scrollIntoView({ block: 'nearest', inline: 'center' })
  }
  createEffect(
    on(
      () => props.date,
      () => queueMicrotask(center),
    ),
  )

  // The calendar's chunk loads once someone reaches for the button (hover or a tap; never on
  // focus, which would swap the element under the keyboard), not on every visit.
  const [wanted, setWanted] = createSignal(false)
  const placeholder = () => (
    <Button
      variant="outline"
      size="sm"
      aria-label="Choose a day"
      title="Choose a day"
      onPointerEnter={() => setWanted(true)}
      onClick={() => {
        setWanted(true)
        setOpen(true)
      }}
    >
      <CalendarIcon />
    </Button>
  )

  function choose(key: string) {
    if (!inWindow(key, props.today)) return
    setOpen(false)
    props.onChange(key)
  }

  return (
    <div class="flex items-center gap-2">
      <div ref={strip} class="min-w-0 flex-1">
        <Segmented
          label="Day"
          variant="chip"
          trackClass="flex-nowrap overflow-x-auto pb-1 [scrollbar-width:none]"
          itemClass="flex-col gap-0 px-3 py-1.5 text-center leading-tight"
          options={dayStrip(props.today, props.date).map((day) => ({
            value: day.key,
            label: (
              <>
                <span
                  aria-hidden="true"
                  class={
                    day.isToday
                      ? 'text-xs font-semibold'
                      : 'text-xs font-medium'
                  }
                >
                  {day.name}
                </span>
                <span
                  aria-hidden="true"
                  class="text-2xs font-normal tabular-nums opacity-80"
                >
                  {day.date}
                </span>
                <span class="sr-only">{day.label}</span>
              </>
            ),
          }))}
          value={props.date}
          onChange={props.onChange}
        />
      </div>
      <Show when={props.date !== props.today}>
        <Button
          variant="outline"
          size="sm"
          onClick={() => props.onChange(props.today)}
        >
          Today
        </Button>
      </Show>
      <Show when={wanted()} fallback={placeholder()}>
        <Suspense fallback={placeholder()}>
          <DayPicker
            date={props.date}
            today={props.today}
            open={open()}
            onOpenChange={setOpen}
            onChoose={choose}
          />
        </Suspense>
      </Show>
    </div>
  )
}
