import { Index } from 'solid-js'
import {
  Button,
  Calendar,
  CalendarCell,
  CalendarCellTrigger,
  CalendarHeadCell,
  CalendarLabel,
  CalendarNav,
  CalendarTable,
  Popover,
  PopoverContent,
  PopoverPortal,
  PopoverTrigger,
} from '~/components/ui'
import { inWindow } from '../../lib/sports/model'
import { CalendarIcon } from './CalendarIcon'

const WEEKDAY = new Intl.DateTimeFormat('en-GB', { weekday: 'short' })
const LONG_WEEKDAY = new Intl.DateTimeFormat('en-GB', { weekday: 'long' })

/** A `YYYY-MM-DD` as a local midnight Date, the calendar's unit. */
function toDate(key: string): Date {
  const [y, m, d] = key.split('-').map(Number)
  return new Date(y, m - 1, d)
}

function toKey(date: Date): string {
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`
}

/**
 * The day bar's calendar button and its popover (SPT-011). Its own chunk with the popover's
 * positioning, loaded after the page settles, so the Sports route stays in budget.
 */
export function DayPicker(props: {
  date: string
  today: string
  open: boolean
  onOpenChange: (open: boolean) => void
  onChoose: (date: string) => void
}) {
  return (
    <Popover
      open={props.open}
      onOpenChange={props.onOpenChange}
      placement="bottom-end"
    >
      <PopoverTrigger
        as={Button}
        variant="outline"
        size="sm"
        aria-label="Choose a day"
        title="Choose a day"
      >
        <CalendarIcon />
      </PopoverTrigger>
      <PopoverPortal>
        <PopoverContent
          aria-label="Choose a day"
          class="w-auto rounded-panel border-line bg-paper p-3 text-ink shadow-lift"
        >
          <DayCalendar
            date={props.date}
            today={props.today}
            onChoose={props.onChoose}
          />
        </PopoverContent>
      </PopoverPortal>
    </Popover>
  )
}

/** The month calendar: any day within a year of today. */
function DayCalendar(props: {
  date: string
  today: string
  onChoose: (date: string) => void
}) {
  return (
    <Calendar
      mode="single"
      value={toDate(props.date)}
      onValueChange={(date: Date | null) => date && props.onChoose(toKey(date))}
      initialMonth={toDate(props.date)}
      required
      startOfWeek={1}
      disabled={(day: Date) => !inWindow(toKey(day), props.today)}
    >
      {(calendar) => (
        <div class="flex flex-col gap-3">
          <div class="flex items-center justify-between gap-1">
            <CalendarNav action="prev-month" aria-label="Previous month" />
            <CalendarLabel />
            <CalendarNav action="next-month" aria-label="Next month" />
          </div>
          <CalendarTable>
            <thead>
              <tr>
                <Index each={calendar.weekdays}>
                  {(weekday) => (
                    <CalendarHeadCell abbr={LONG_WEEKDAY.format(weekday())}>
                      {WEEKDAY.format(weekday()).slice(0, 2)}
                    </CalendarHeadCell>
                  )}
                </Index>
              </tr>
            </thead>
            <tbody>
              <Index each={calendar.weeks}>
                {(week) => (
                  <tr>
                    <Index each={week()}>
                      {(day) => (
                        <CalendarCell>
                          <CalendarCellTrigger day={day()}>
                            {day().getDate()}
                          </CalendarCellTrigger>
                        </CalendarCell>
                      )}
                    </Index>
                  </tr>
                )}
              </Index>
            </tbody>
          </CalendarTable>
        </div>
      )}
    </Calendar>
  )
}
