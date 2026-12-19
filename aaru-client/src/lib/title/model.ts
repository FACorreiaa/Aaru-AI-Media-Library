import type { components } from '../api/schema'

export type TitleDetail = components['schemas']['TitleDetail']
export type Season = components['schemas']['Season']
export type Episode = components['schemas']['Episode']
export type LibraryItemPatch = components['schemas']['LibraryItemPatch']
export type ShowWatched = components['schemas']['ShowWatched']
export type LibraryRun = components['schemas']['LibraryRun']
export type LibraryRunSummary = components['schemas']['LibraryRunSummary']
export type LibraryRunPatch = components['schemas']['LibraryRunPatch']

/** "Watched 2×" / "Read 3×" for titles with completed rewatch or reread runs. */
export function revisitCountLabel(
  type: components['schemas']['MediaType'],
  revisitCount: number | undefined,
): string | undefined {
  if (!revisitCount || revisitCount <= 0) return undefined
  const verb = type === 'book' || type === 'manga' ? 'Read' : 'Watched'
  return `${verb} ${revisitCount + 1}×`
}

/** "rewatch" for movies/shows/anime, "reread" for books/manga. */
export function revisitNoun(type: components['schemas']['MediaType']): string {
  return type === 'book' || type === 'manga' ? 'reread' : 'rewatch'
}

const SHOW_STATUS: Record<NonNullable<TitleDetail['status']>, string> = {
  upcoming: 'Upcoming',
  returning: 'Returning',
  ended: 'Ended',
  canceled: 'Canceled',
}

/** UX-047: the catalog's show status in the words the Apple apps use ("Returning", "Ended"). */
export function showStatusLabel(
  status: TitleDetail['status'] | undefined,
): string | undefined {
  return status ? SHOW_STATUS[status] : undefined
}

/** "S1 · E8", the one way an episode is named (UX-045); specials read "Special 2". */
export function episodeCode(season: number, number: number): string {
  return season === 0 ? `Special ${number}` : `S${season} · E${number}`
}

/** "season:number", the key a tick is stored under. */
export const episodeKey = (season: number, number: number) =>
  `${season}:${number}`

export function hasAired(episode: Episode, now: Date = new Date()): boolean {
  return !episode.airsAt || new Date(episode.airsAt) <= now
}

/** Every aired episode of one season: what "Mark watched" ticks. */
export function airedKeys(
  title: TitleDetail | undefined,
  season: number,
  now = new Date(),
) {
  const episodes =
    title?.seasons?.find((s) => s.number === season)?.episodes ?? []
  return episodes
    .filter((e) => hasAired(e, now))
    .map((e) => episodeKey(e.season, e.number))
}

const seasonRank = (n: number) => (n === 0 ? Number.MAX_SAFE_INTEGER : n)

/** Seasons in viewing order, specials (season 0) last. */
export function orderedSeasons(title: TitleDetail | undefined): Season[] {
  return [...(title?.seasons ?? [])].sort(
    (a, b) => seasonRank(a.number) - seasonRank(b.number),
  )
}

/** Five stars, two points each on the 1–10 scale. Choosing the current value clears it. */
export function nextRating(
  current: number | undefined,
  star: number,
): number | null {
  const value = star * 2
  return current === value ? null : value
}

/** The rating group's name with its value, as a screen reader reads it: "Rating, 8 of 10". */
export function ratingLabel(rating: number | undefined): string {
  return rating === undefined ? 'Rating, not rated' : `Rating, ${rating} of 10`
}

/** Every episode in viewing order: regular seasons ascending, then specials. */
export function orderedEpisodes(title: TitleDetail | undefined): Episode[] {
  return orderedSeasons(title).flatMap((season) => season.episodes)
}

/** The first aired, unwatched episode outside the specials: where the user picks up. */
export function nextEpisode(
  title: TitleDetail | undefined,
  watched: Set<string>,
  now = new Date(),
): Episode | undefined {
  return orderedEpisodes(title).find(
    (e) =>
      e.season > 0 &&
      hasAired(e, now) &&
      !watched.has(episodeKey(e.season, e.number)),
  )
}

export type CellState = 'watched' | 'next' | 'aired' | 'unaired'

/** One season map cell: watched wins, then the next episode, then whether it has aired. */
export function cellState(
  episode: Episode,
  watched: Set<string>,
  next: Episode | undefined,
  now = new Date(),
): CellState {
  if (watched.has(episodeKey(episode.season, episode.number))) return 'watched'
  if (next && next.season === episode.season && next.number === episode.number)
    return 'next'
  return hasAired(episode, now) ? 'aired' : 'unaired'
}

/** The episodes either side of one, in viewing order, for the episode sheet. */
export function neighbours(
  title: TitleDetail | undefined,
  season: number,
  number: number,
): { previous?: Episode; next?: Episode } {
  const all = orderedEpisodes(title)
  const index = all.findIndex((e) => e.season === season && e.number === number)
  if (index < 0) return {}
  return { previous: all[index - 1], next: all[index + 1] }
}

/** What a card's "Mark watched" needs to know about its item. */
export interface MarkTarget {
  type: components['schemas']['MediaType']
  status?: components['schemas']['LibraryStatus']
  progress?: components['schemas']['ShowProgress']
}

/** A running show with every aired episode ticked: it stays in progress, "Caught up". */
export function isCaughtUp(target: MarkTarget): boolean {
  const p = target.progress
  return (
    target.type === 'show' &&
    target.status === 'in_progress' &&
    !!p &&
    p.airedCount > 0 &&
    p.watchedCount === p.airedCount
  )
}

/** The card menu's mark item: "Mark show watched" for shows and anime series, "Mark watched"
 * for films; none for books and albums, a finished item, or a show with nothing left to tick. */
export function markLabel(target: MarkTarget): string | null {
  if (target.status === 'finished') return null
  if (target.type === 'movie') return 'Mark watched'
  if (target.type !== 'show') return null
  const p = target.progress
  if (p && p.airedCount > 0 && p.watchedCount === p.airedCount) return null
  return 'Mark show watched'
}

/** The toast after marking a show watched: finished, caught up on a running show, or nothing
 * to do. Only a change carries an Undo. */
export function markedMessage(result: ShowWatched, name: string): string {
  if (!result.action) return 'Already caught up'
  const count = result.episodes.toLocaleString('en')
  const noun = result.episodes === 1 ? 'episode' : 'episodes'
  return result.entry.status === 'finished'
    ? `Marked ${count} ${noun} of ${name}`
    : `Caught up on ${count} aired ${noun}`
}

/** "12 Mar 2026", plus the time only when the catalog knows it. */
export function airLabel(episode: Episode): string | undefined {
  if (!episode.airsAt) return undefined
  const date = new Date(episode.airsAt)
  return date.toLocaleString(undefined, {
    day: 'numeric',
    month: 'short',
    year: 'numeric',
    ...(episode.airTimeKnown ? { hour: 'numeric', minute: '2-digit' } : {}),
  })
}
