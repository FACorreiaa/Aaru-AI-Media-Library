import { describe, expect, it } from 'vitest'
import {
  DEFAULT_DESCRIPTION,
  addNext,
  roadmapSize,
  shareDate,
  shareDescription,
  shareImage,
  shareName,
  shouldAutoAdd,
} from './model'
import { leftOutLine, sharedSections, trackNext } from './roadmap'
import type { ListShare, SharePreview, SharedRoadmap } from './model'

const DEFAULT_IMAGE = 'https://aaruapp.com/og.jpg'

function title(extra: Partial<NonNullable<SharePreview['title']>> = {}) {
  return {
    kind: 'title',
    unavailable: false,
    title: {
      id: '00000000-0000-0000-0000-000000000001',
      type: 'movie',
      title: 'Arrival',
      year: 2016,
      isAnime: false,
      ids: { tmdb: '329865' },
      ...extra,
    },
  } satisfies SharePreview
}

function match(
  extra: Partial<NonNullable<SharePreview['sportEvent']>> = {},
): SharePreview {
  return {
    kind: 'sport_event',
    unavailable: false,
    sportEvent: {
      id: '2070001',
      sport: 'Soccer',
      name: 'Arsenal vs Chelsea',
      league: 'Premier League',
      home: { name: 'Arsenal', score: 2 },
      away: { name: 'Chelsea', score: 1 },
      day: '2026-11-14',
      status: 'finished',
      isFavorite: false,
      ...extra,
    },
  }
}

const concert: SharePreview = {
  kind: 'concert',
  unavailable: false,
  concert: {
    id: 'G5vYZ9',
    name: 'Radiohead',
    artists: ['Radiohead'],
    localDate: '2026-11-14',
    venue: 'O2 Arena',
    city: 'London',
    url: 'https://www.ticketmaster.co.uk/event/G5vYZ9',
  },
}

const gone: SharePreview = { kind: 'concert', unavailable: true }

describe('shareDescription', () => {
  it('reads a title as kind, year and byline', () => {
    expect(shareDescription(title())).toBe('Film · 2016')
    expect(
      shareDescription(
        title({
          type: 'book',
          title: 'Dune',
          year: 1965,
          byline: 'Frank Herbert',
        }),
      ),
    ).toBe('Book · 1965 · Frank Herbert')
  })

  it('puts the score up front', () => {
    expect(shareDescription(match())).toBe(
      'Arsenal 2–1 Chelsea · Premier League',
    )
    expect(shareDescription(match({ status: 'live' }))).toBe(
      'Arsenal 2–1 Chelsea · Live · Premier League',
    )
  })

  it('reads a match to come with its day', () => {
    expect(
      shareDescription(
        match({
          status: 'scheduled',
          home: { name: 'Arsenal' },
          away: { name: 'Chelsea' },
        }),
      ),
    ).toBe('Arsenal v Chelsea · Premier League · Sat 14 Nov 2026')
  })

  it('reads a card by its name', () => {
    expect(
      shareDescription(
        match({
          name: 'UFC 320',
          league: undefined,
          home: undefined,
          away: undefined,
          status: 'scheduled',
        }),
      ),
    ).toBe('UFC 320 · Sat 14 Nov 2026')
  })

  it('reads a concert as day and place', () => {
    expect(shareDescription(concert)).toBe(
      'Sat 14 Nov 2026 · O2 Arena · London',
    )
  })

  it('falls back when the provider could not give it', () => {
    expect(shareDescription(gone)).toBe(DEFAULT_DESCRIPTION)
  })
})

describe('shareImage', () => {
  it('uses the catalog image', () => {
    expect(
      shareImage(title({ posterUrl: 'https://image.tmdb.org/t/p/w500/x.jpg' })),
    ).toBe('https://image.tmdb.org/t/p/w500/x.jpg')
    expect(
      shareImage(
        match({
          home: {
            name: 'Arsenal',
            score: 2,
            badgeUrl: 'https://r2.thesportsdb.com/a.png',
          },
        }),
      ),
    ).toBe('https://r2.thesportsdb.com/a.png')
  })

  it('takes only absolute https images', () => {
    for (const imageUrl of ['http://x', '/x.jpg'])
      expect(
        shareImage({
          ...concert,
          concert: { ...concert.concert!, imageUrl },
        }),
      ).toBe(DEFAULT_IMAGE)
    expect(shareImage(gone)).toBe(DEFAULT_IMAGE)
  })
})

describe('shareName', () => {
  it('names what is shared, or nothing', () => {
    expect(shareName(match())).toBe('Arsenal v Chelsea')
    expect(shareName(title())).toBe('Arrival')
    expect(shareName(concert)).toBe('Radiohead')
    expect(shareName(gone)).toBeNull()
  })
})

describe('shareDate', () => {
  it('writes a day in full, and leaves anything else alone', () => {
    expect(shareDate('2026-11-14')).toBe('Sat 14 Nov 2026')
    expect(shareDate('soon')).toBe('soon')
  })
})

describe('shouldAutoAdd', () => {
  it('adds a shared title once, on return from sign-in', () => {
    expect(shouldAutoAdd({ add: true, signedIn: true, preview: title() })).toBe(
      true,
    )
  })

  it('never adds twice, signed out, unasked, or for a match', () => {
    const owned = {
      ...title(),
      libraryItemId: '00000000-0000-0000-0000-000000000009',
    }
    expect(shouldAutoAdd({ add: true, signedIn: true, preview: owned })).toBe(
      false,
    )
    expect(
      shouldAutoAdd({ add: true, signedIn: false, preview: title() }),
    ).toBe(false)
    expect(
      shouldAutoAdd({ add: false, signedIn: true, preview: title() }),
    ).toBe(false)
    expect(shouldAutoAdd({ add: true, signedIn: true, preview: match() })).toBe(
      false,
    )
  })
})

describe('addNext', () => {
  it('returns to the link with add', () => {
    expect(addNext('abc')).toBe('/s/abc?add=1')
  })
})

describe('a shared roadmap', () => {
  const list: SharedRoadmap = {
    name: 'Dune in order',
    steps: [
      {
        heading: 'Start',
        note: 'The first one.',
        items: [{ title: title().title, note: 'Slowly' }],
      },
      {
        heading: 'After',
        items: [
          {
            title: {
              ...title().title,
              id: '00000000-0000-0000-0000-000000000002',
              posterUrl: 'https://img.example/2.jpg',
            },
            optional: true,
            pair: 1,
          },
        ],
      },
    ],
  }
  const preview: SharePreview = { kind: 'list', unavailable: false, list }

  it('names itself, its size and its first cover in the link preview', () => {
    expect(shareName(preview)).toBe('Dune in order')
    expect(shareDescription(preview)).toBe('2 steps · 2 titles')
    expect(shareImage(preview)).toBe('https://img.example/2.jpg')
    expect(roadmapSize({ name: 'One', steps: [list.steps[0]] })).toBe(
      '1 step · 1 title',
    )
  })

  it('draws its steps with rows that link nowhere', () => {
    const [start, after] = sharedSections(list)
    expect(start).toMatchObject({ heading: 'Start', note: 'The first one.' })
    expect(start.entries[0]).toMatchObject({ note: 'Slowly', optional: false })
    expect(after.entries[0]).toMatchObject({ optional: true, pair: 1 })
    for (const { row } of [...start.entries, ...after.entries]) {
      expect(row.hit).toBeUndefined()
      expect(row.libraryItemId).toBeUndefined()
      expect(row.status).toBeUndefined()
    }
  })

  it('returns from sign-in to its own page, and is not saved as a title', () => {
    expect(trackNext('abc')).toBe('/r/abc?add=1')
    expect(shouldAutoAdd({ add: true, signedIn: true, preview })).toBe(false)
  })

  it('tells the owner what the page leaves out', () => {
    const link = (leftOut: number, unchecked: number): ListShare => ({
      code: 'abc',
      url: 'https://aaruapp.com/r/abc',
      updatedAt: '2026-12-29T12:00:00Z',
      current: true,
      leftOut,
      unchecked,
    })
    expect(leftOutLine(link(0, 0))).toBeNull()
    expect(leftOutLine(link(1, 0))).toBe(
      '1 title can’t be shown on a public page.',
    )
    expect(leftOutLine(link(0, 2))).toBe(
      '2 titles still being checked: update the link in a few minutes.',
    )
  })
})
