// The shell's destinations (DESIGN.md §18, FLD-003): the pure part, with no icons, so which tab is
// lit and what each bar offers can be tested without a DOM. Four tabs, the same four on a rail and
// on a phone's bar; every other page belongs to one of them or to the account menu.

import type { MediaKind } from '../library/model'

export type TabPath =
  '/app' | '/app/library' | '/app/calendar' | '/app/discover'

export type NavTarget = {
  to: TabPath
  label: string
  /** Other paths that belong to this tab. */
  also: string[]
}

// The addresses did not change with the names (2027-01-01): links, pushes and bookmarks still work.
export const TABS: NavTarget[] = [
  { to: '/app', label: 'Tonight', also: ['/app/plans'] },
  {
    to: '/app/library',
    label: 'Library',
    also: [
      '/app/title',
      '/app/graph',
      '/app/lists',
      '/app/worlds',
      '/app/world',
      '/app/history',
    ],
  },
  { to: '/app/calendar', label: 'Calendar', also: ['/app/week'] },
  {
    to: '/app/discover',
    label: 'Explore',
    also: [
      '/app/catalog',
      '/app/groups',
      '/app/friends',
      '/app/books',
      '/app/manga',
      '/app/music',
      '/app/sports',
    ],
  },
]

export function isAt(
  path: string,
  tab: Pick<NavTarget, 'to' | 'also'>,
): boolean {
  const under = (base: string) => path === base || path.startsWith(`${base}/`)
  // Every page is under /app, so Tonight is that address alone.
  const own =
    tab.to === '/app' ? path === '/app' || path === '/app/' : under(tab.to)
  return own || tab.also.some(under)
}

/** The account menu, in order. Sign out follows it. */
export const ACCOUNT = [
  { to: '/app/profile', label: 'Profile' },
  { to: '/app/insights', label: 'Insights' },
  { to: '/app/achievements', label: 'Achievements' },
  { to: '/app/recap', label: 'Recap' },
  { to: '/app/settings', label: 'Settings' },
] as const

/** Library's views, each a page of its own. */
export const LIBRARY_VIEWS = [
  { to: '/app/library', label: 'Titles' },
  { to: '/app/lists', label: 'Lists' },
  { to: '/app/worlds', label: 'Worlds' },
  { to: '/app/history', label: 'History' },
] as const

/** Explore's parts. */
export const EXPLORE_SECTIONS = [
  'today',
  'on-air',
  'seasons',
  'groups',
] as const
export type ExploreSection = (typeof EXPLORE_SECTIONS)[number]

/** What Library and Explore can be narrowed to, in one order everywhere. Sports is not a
 * `MediaKind`: a match is never a title. */
export const MEDIA = [
  { value: 'all', label: 'All media' },
  { value: 'show', label: 'TV' },
  { value: 'film', label: 'Films' },
  { value: 'anime', label: 'Anime' },
  { value: 'sports', label: 'Sports' },
  { value: 'book', label: 'Books' },
  { value: 'manga', label: 'Manga' },
  { value: 'album', label: 'Music' },
] as const
export type Media = (typeof MEDIA)[number]['value']

/** The choices that are a title's kind: not "All media", not Sports. */
export const isMediaKind = (media: Media): media is MediaKind =>
  media !== 'all' && media !== 'sports'

/** The kinds with a page of their own in Explore; the others narrow its Today. */
export const KIND_PAGES: Partial<
  Record<Media, '/app/sports' | '/app/books' | '/app/manga' | '/app/music'>
> = {
  sports: '/app/sports',
  book: '/app/books',
  manga: '/app/manga',
  album: '/app/music',
}

export type Bar =
  { tab: 'library' } | { tab: 'explore'; section: ExploreSection; media: Media }

const GROUPS_KEY = 'shell.groups.open'

/** Whether "Your groups" was left open in the rail, in this browser only. Open until folded. */
export function readGroupsOpen(): boolean {
  try {
    return localStorage.getItem(GROUPS_KEY) !== 'false'
  } catch {
    return true
  }
}

export function writeGroupsOpen(open: boolean) {
  try {
    localStorage.setItem(GROUPS_KEY, String(open))
  } catch {
    // Private windows may refuse storage; the choice just does not stick.
  }
}

type BarSearch = { view?: unknown; media?: unknown }

/** The row under the top of a tab's own pages. Nothing on a page opened from one of them, which has
 * its own way back. */
export function barFor(path: string, search: BarSearch): Bar | null {
  const at = path.replace(/\/+$/, '')
  if (LIBRARY_VIEWS.some((v) => v.to === at)) return { tab: 'library' }
  if (at === '/app/groups' || at === '/app/friends')
    return { tab: 'explore', section: 'groups', media: 'all' }
  const page = MEDIA.find((m) => KIND_PAGES[m.value] === at)
  if (page) return { tab: 'explore', section: 'today', media: page.value }
  if (at !== '/app/discover') return null
  const section = EXPLORE_SECTIONS.find((s) => s === search.view) ?? 'today'
  const media = MEDIA.find((m) => m.value === search.media)?.value ?? 'all'
  return {
    tab: 'explore',
    section,
    media: section === 'today' ? media : 'all',
  }
}
