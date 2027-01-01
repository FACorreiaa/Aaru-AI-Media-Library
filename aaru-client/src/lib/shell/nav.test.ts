import { describe, expect, it } from 'vitest'
import {
  ACCOUNT,
  KIND_PAGES,
  LIBRARY_VIEWS,
  MEDIA,
  TABS,
  barFor,
  isAt,
} from './nav'

/** The tabs that light up on a path. */
const litOn = (path: string) =>
  TABS.filter((tab) => isAt(path, tab)).map((tab) => tab.label)

describe('tabs', () => {
  it('are the same four, in the same order, as the Apple apps', () => {
    expect(TABS.map((tab) => tab.label)).toEqual([
      'Tonight',
      'Library',
      'Calendar',
      'Explore',
    ])
  })

  it.each([
    ['/app', 'Tonight'],
    ['/app/', 'Tonight'],
    ['/app/plans/p1', 'Tonight'],
    ['/app/library', 'Library'],
    ['/app/library/now/show', 'Library'],
    ['/app/title/t1', 'Library'],
    ['/app/lists/l1', 'Library'],
    ['/app/worlds', 'Library'],
    ['/app/world/t1', 'Library'],
    ['/app/history', 'Library'],
    ['/app/calendar', 'Calendar'],
    ['/app/discover', 'Explore'],
    ['/app/groups/g1/c1', 'Explore'],
    ['/app/friends/ana', 'Explore'],
    ['/app/books', 'Explore'],
    ['/app/manga', 'Explore'],
    ['/app/music', 'Explore'],
    ['/app/sports', 'Explore'],
  ])('%s lights only %s', (path, tab) => {
    expect(litOn(path)).toEqual([tab])
  })

  it('leaves the account pages to the account menu', () => {
    for (const page of ACCOUNT) expect(litOn(page.to)).toEqual([])
    expect(litOn('/app/imports/i1')).toEqual([])
  })
})

describe('barFor', () => {
  it('shows the View menu on each of Library’s views', () => {
    for (const view of LIBRARY_VIEWS)
      expect(barFor(view.to, {})).toEqual({ tab: 'library' })
  })

  it('names the part of Explore and the kind on screen', () => {
    expect(barFor('/app/discover', {})).toEqual({
      tab: 'explore',
      section: 'today',
      media: 'all',
    })
    expect(barFor('/app/discover', { media: 'film' })).toMatchObject({
      section: 'today',
      media: 'film',
    })
    expect(barFor('/app/discover', { view: 'on-air' })).toMatchObject({
      section: 'on-air',
    })
    expect(barFor('/app/music', { view: 'listens' })).toMatchObject({
      section: 'today',
      media: 'album',
    })
    expect(barFor('/app/friends/', { view: 'lately' })).toMatchObject({
      section: 'groups',
    })
  })

  it('never claims a kind On air and Seasons do not narrow to', () => {
    expect(
      barFor('/app/discover', { view: 'seasons', media: 'film' }),
    ).toMatchObject({ section: 'seasons', media: 'all' })
  })

  it('stays off a page opened from one of them', () => {
    for (const path of [
      '/app',
      '/app/calendar',
      '/app/title/t1',
      '/app/lists/l1',
      '/app/groups/g1/c1',
      '/app/friends/ana',
      '/app/settings/account',
    ])
      expect(barFor(path, {})).toBeNull()
  })

  it('gives every kind a way in', () => {
    const narrows = new Set<string>(['all', 'show', 'film', 'anime'])
    for (const { value } of MEDIA)
      expect(value in KIND_PAGES || narrows.has(value)).toBe(true)
  })
})
