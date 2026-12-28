import type { Clock, Playing } from '../lib/types'
import { deepQuery, seasonEpisode, text } from './dom'

// Disney+'s player at `/play/{id}` (also `/video/{id}`): the id is one film or one episode. The
// overlay names the film or show and, for an episode, `S2:E3 Episode title` (`T2:E3` in
// Portuguese and Spanish). The player of late 2026 uses `h3.title` and `.episode-title`
// (checked live, 2026-12-28); older ones `.title-field` and `.subtitle-field`, some inside the
// player element's shadow root.
export function readDisneyPlus(doc: Document, url: URL): Playing | null {
  const id = /^\/(?:[a-z]{2}-[a-z]{2}\/)?(?:play|video)\/([\w-]+)/i.exec(
    url.pathname,
  )?.[1]
  if (!id) return null
  const title = text(deepQuery(doc, '.title-field, h3.title'))
  if (!title) return null
  const subtitle = text(deepQuery(doc, '.subtitle-field, .episode-title'))
  const numbered = subtitle ? seasonEpisode(subtitle) : null
  if (!numbered) return { source: 'disney_plus', ref: id, type: 'movie', title }
  return {
    source: 'disney_plus',
    ref: id,
    type: 'show',
    title,
    season: numbered.season,
    episode: numbered.episode,
    episodeTitle: numbered.rest || undefined,
  }
}

/** Disney+'s progress bar, which is in the page only while the controls show: `aria-valuenow`
 * and `aria-valuemax` in seconds (`9:10 of 56:33`). Its `<video>` streams with no end and counts
 * from where this page started, so neither the position nor the length comes from the element. */
export function disneyPlusClock(doc: Document): Clock | null {
  const slider = deepQuery(doc, '.progress-bar__seekable-range[role="slider"]')
  const now = slider?.getAttribute('aria-valuenow')
  const max = slider?.getAttribute('aria-valuemax')
  if (!now || !max) return null
  const positionMs = Number(now) * 1000
  const durationMs = Number(max) * 1000
  if (!Number.isFinite(positionMs) || !(durationMs > 0)) return null
  return { positionMs, durationMs }
}
