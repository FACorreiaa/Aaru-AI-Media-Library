/** The first element matching `selector` in the page or any open shadow root under it. */
export function deepQuery(root: ParentNode, selector: string): Element | null {
  const found = root.querySelector(selector)
  if (found) return found
  for (const element of root.querySelectorAll('*')) {
    if (element.shadowRoot) {
      const inner = deepQuery(element.shadowRoot, selector)
      if (inner) return inner
    }
  }
  return null
}

export const text = (element: Element | null | undefined): string =>
  element?.textContent.replace(/\s+/g, ' ').trim() ?? ''

/** `S2:E3`, `S2 E3`, `Season 2, Ep. 3`, `Season 2 Episode 3`, at the start of a subtitle; the
 * rest is the episode's title. Portuguese and Spanish players write `T2:E3` (Temporada,
 * Episódio or Episodio). */
export function seasonEpisode(
  subtitle: string,
): { season: number; episode: number; rest: string } | null {
  const match =
    /^(?:S|T|Season\s*|Temporada\s*)(\d{1,3})\s*[:,]?\s*(?:E|Ep\.?|Episode|Epis[oó]dio)\s*(\d{1,4})\s*[:.\-–—]?\s*(.*)$/i.exec(
      subtitle.trim(),
    )
  if (!match) return null
  return {
    season: Number(match[1]),
    episode: Number(match[2]),
    rest: (match[3] ?? '').trim(),
  }
}

/** The page's main video: the longest one that has loaded. Ads and previews are shorter. A
 * player that streams without an end (Disney+: `duration` is Infinity, checked live 2026-12-28)
 * has none; then it is the endless one furthest along, and the site's clock gives the length. */
export function mainVideo(root: ParentNode): HTMLVideoElement | null {
  let best: HTMLVideoElement | null = null
  const videos = [...root.querySelectorAll('video')]
  for (const video of videos) {
    if (!Number.isFinite(video.duration) || video.duration <= 0) continue
    if (!best || video.duration > best.duration) best = video
  }
  if (best) return best
  for (const video of videos) {
    if (video.duration !== Infinity) continue
    if (!best || video.currentTime > best.currentTime) best = video
  }
  return best
}
