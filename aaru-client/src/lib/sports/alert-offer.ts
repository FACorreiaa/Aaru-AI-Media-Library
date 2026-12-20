import type { SportEntity } from './model'

// The Sports switch (SPT-007…009) offered once in a browser, right after the first follow it
// would alert for, while it is off. The switch itself stays in Settings → Notifications. The
// Apple apps make the same offer (`SportsAlertOffer.swift`).

/** Set once the offer was made, or was not needed because the switch was already on. */
export const ALERT_OFFER_SHOWN_KEY = 'aaru.sportsAlertOfferShown'

/** The provider's sport for UFC, WWE, MMA and boxing. */
const FIGHTING = 'Fighting'

/** A team or player alerts for its matches; a league alone sends nothing (SPT-007), except a
 * fighting promotion, whose card results go out (SPT-009). */
export function offersAlerts(entity: Pick<SportEntity, 'kind' | 'sport'>) {
  return entity.kind !== 'league' || entity.sport === FIGHTING
}

export function alertOfferTitle(entity: Pick<SportEntity, 'name' | 'sport'>) {
  return entity.sport === FIGHTING
    ? `Get ${entity.name}'s results?`
    : `Get alerts for ${entity.name}?`
}

export function alertOfferMessage(entity: Pick<SportEntity, 'sport'>) {
  return entity.sport === FIGHTING
    ? "Each fight's result as it comes in. Change it any time in Settings › Notifications."
    : 'Kick-off, goals and full time. Change it any time in Settings › Notifications.'
}
