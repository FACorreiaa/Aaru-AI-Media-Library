import { For, Show } from 'solid-js'
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from '~/components/ui'
import { cn } from '~/lib/utils'
import { signed, standingGroups } from '../../lib/sports/model'
import type { SportStandingRow } from '../../lib/sports/model'
import { SportBadge } from './SportBadge'

// W, D, L and GD leave on a phone; rank, team, played, points and form stay.
const WIDE = 'hidden sm:table-cell'

/**
 * SPT-006: one league's table. A group heading per conference or group when the rows name
 * one; a followed team's row carries the amber edge, as in Schedule. The provider's note
 * (promotion, relegation) sits under the team's name, muted.
 */
export function StandingsTable(props: { rows: SportStandingRow[] }) {
  return (
    <For each={standingGroups(props.rows)}>
      {(group) => (
        <div class="mt-3 first:mt-0">
          <Show when={group.name}>
            {(name) => <p class="eyebrow mb-1 px-2">{name()}</p>}
          </Show>
          <Table class="tabular-nums">
            <TableHeader>
              <TableRow class="text-xs text-muted">
                <TableHead class="w-8 text-right">#</TableHead>
                <TableHead>Team</TableHead>
                <TableHead class="text-right" title="Played">
                  P
                </TableHead>
                <TableHead class={cn(WIDE, 'text-right')} title="Won">
                  W
                </TableHead>
                <TableHead class={cn(WIDE, 'text-right')} title="Drawn">
                  D
                </TableHead>
                <TableHead class={cn(WIDE, 'text-right')} title="Lost">
                  L
                </TableHead>
                <TableHead
                  class={cn(WIDE, 'text-right')}
                  title="Goal difference"
                >
                  GD
                </TableHead>
                <TableHead class="text-right" title="Points">
                  Pts
                </TableHead>
                <TableHead class="hidden md:table-cell">Form</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              <For each={group.rows}>
                {(row) => (
                  <TableRow
                    class={cn(
                      'border-l-2',
                      row.isFavorite
                        ? 'border-l-accent'
                        : 'border-l-transparent',
                    )}
                  >
                    <TableCell class="text-right text-muted">
                      {row.rank}
                    </TableCell>
                    <TableCell class="max-w-0 min-w-32 sm:min-w-48">
                      <div class="flex items-center gap-2">
                        <SportBadge
                          url={row.team.badgeUrl}
                          name={row.team.name}
                          class="size-5"
                        />
                        <div class="min-w-0">
                          <p
                            class={cn(
                              'truncate',
                              row.isFavorite && 'font-semibold',
                            )}
                          >
                            {row.team.name}
                            <Show when={row.isFavorite}>
                              <span class="sr-only">, followed</span>
                            </Show>
                          </p>
                          <Show when={row.note}>
                            {(note) => (
                              <p class="truncate text-2xs text-muted">
                                {note()}
                              </p>
                            )}
                          </Show>
                        </div>
                      </div>
                    </TableCell>
                    <TableCell class="text-right">
                      {row.played ?? '–'}
                    </TableCell>
                    <TableCell class={cn(WIDE, 'text-right')}>
                      {row.won ?? '–'}
                    </TableCell>
                    <TableCell class={cn(WIDE, 'text-right')}>
                      {row.drawn ?? '–'}
                    </TableCell>
                    <TableCell class={cn(WIDE, 'text-right')}>
                      {row.lost ?? '–'}
                    </TableCell>
                    <TableCell class={cn(WIDE, 'text-right')}>
                      {signed(row.goalDifference)}
                    </TableCell>
                    <TableCell class="text-right font-semibold">
                      {row.points ?? '–'}
                    </TableCell>
                    <TableCell class="hidden font-mono text-xs tracking-wider text-muted md:table-cell">
                      {row.form ?? ''}
                    </TableCell>
                  </TableRow>
                )}
              </For>
            </TableBody>
          </Table>
        </div>
      )}
    </For>
  )
}
