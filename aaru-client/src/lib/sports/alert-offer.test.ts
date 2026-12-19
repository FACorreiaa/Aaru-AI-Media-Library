import { describe, expect, it } from 'vitest'
import { alertOfferMessage, alertOfferTitle, offersAlerts } from './alert-offer'

describe('the Sports alert offer', () => {
  it('follows a team or a player', () => {
    expect(offersAlerts({ kind: 'team', sport: 'Soccer' })).toBe(true)
    expect(offersAlerts({ kind: 'player', sport: 'Basketball' })).toBe(true)
    expect(offersAlerts({ kind: 'player', sport: 'Fighting' })).toBe(true)
  })

  it('skips a league unless it is a fighting promotion', () => {
    expect(offersAlerts({ kind: 'league', sport: 'Soccer' })).toBe(false)
    expect(offersAlerts({ kind: 'league', sport: 'Fighting' })).toBe(true)
  })

  it('offers fight results for fighting and goals for the rest', () => {
    expect(alertOfferTitle({ name: 'UFC', sport: 'Fighting' })).toBe(
      "Get UFC's results?",
    )
    expect(alertOfferMessage({ sport: 'Fighting' })).toContain('result')
    expect(alertOfferTitle({ name: 'Arsenal', sport: 'Soccer' })).toBe(
      'Get alerts for Arsenal?',
    )
    expect(alertOfferMessage({ sport: 'Soccer' })).toContain('goals')
  })
})
