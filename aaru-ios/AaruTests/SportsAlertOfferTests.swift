import Testing
@testable import Aaru

/// The Sports switch is offered after a follow it would alert for: a team or a player for their
/// matches, a fighting promotion for its cards, never a league on its own (SPT-007…009).
struct SportsAlertOfferTests {
    private func entity(_ kind: SportEntityKind, sport: String) -> SportEntity {
        SportEntity(kind: kind, id: "1", name: "Arsenal", sport: sport, following: true)
    }

    @Test func aTeamOrAPlayerIsOffered() {
        #expect(SportsAlertOffer.applies(to: entity(.team, sport: "Soccer")))
        #expect(SportsAlertOffer.applies(to: entity(.player, sport: "Basketball")))
        #expect(SportsAlertOffer.applies(to: entity(.player, sport: "Fighting")))
    }

    @Test func aLeagueIsOfferedOnlyWhenItIsAFightingPromotion() {
        #expect(!SportsAlertOffer.applies(to: entity(.league, sport: "Soccer")))
        #expect(SportsAlertOffer.applies(to: entity(.league, sport: "Fighting")))
    }

    @Test func aFightingFollowIsOfferedResultsNotGoals() {
        let ufc = entity(.league, sport: "Fighting")
        #expect(SportsAlertOffer.message(for: ufc).contains("result"))
        #expect(!SportsAlertOffer.message(for: entity(.team, sport: "Soccer")).contains("result"))
    }
}
