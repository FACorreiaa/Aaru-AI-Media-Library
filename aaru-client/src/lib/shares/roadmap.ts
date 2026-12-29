import { kindOf } from '../library/model'
import type { RoadmapSection } from '../lists/roadmap'
import { count } from './model'
import type { ListShare, SharedRoadmap } from './model'

// SHR-003 on the web: a shared roadmap's page and its owner's sheet. Apart from `model.ts`, which
// every share link's page loads.

/**
 * A shared roadmap as `RoadmapSteps` draws it. A row carries no `hit` and no library id, so it is
 * plain: nothing on a public page links into the app.
 */
export function sharedSections(list: SharedRoadmap): RoadmapSection[] {
  return list.steps.map((step) => ({
    heading: step.heading,
    note: step.note,
    missing: [],
    entries: step.items.map((item) => ({
      row: {
        titleId: item.title.id,
        title: item.title.title,
        year: item.title.year,
        posterUrl: item.title.posterUrl,
        kind: kindOf(item.title.type, item.title.isAnime),
      },
      note: item.note,
      optional: item.optional ?? false,
      pair: item.pair,
    })),
  }))
}

/** Where sign-in returns to, so "Track this in Aaru" goes on by itself. */
export function trackNext(code: string): string {
  return `/r/${code}?add=1`
}

/** What a list's public page leaves out, for its owner; null when it shows everything. */
export function leftOutLine(link: ListShare): string | null {
  const lines: string[] = []
  if (link.leftOut > 0)
    lines.push(
      `${count(link.leftOut, 'title')} can’t be shown on a public page.`,
    )
  if (link.unchecked > 0)
    lines.push(
      `${count(link.unchecked, 'title')} still being checked: update the link in a few minutes.`,
    )
  return lines.join(' ') || null
}
