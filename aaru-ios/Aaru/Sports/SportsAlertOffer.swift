import AaruAPI
import Foundation

/// The Sports switch (SPT-007…009) offered once on a device, right after the first follow it would
/// alert for, while it is off. The switch itself stays in Settings → Notifications.
enum SportsAlertOffer {
    /// Set once the offer was made, or was not needed because the switch was already on.
    static let shownKey = "sportsAlertOfferShown"

    /// The provider's sport for UFC, WWE, MMA and boxing.
    static let fighting = "Fighting"

    /// A team or player alerts for its matches; a league alone sends nothing (SPT-007), except a
    /// fighting promotion, whose card results go out (SPT-009).
    static func applies(to entity: SportEntity) -> Bool {
        switch entity.kind {
        case .team, .player: true
        case .league: entity.sport == fighting
        }
    }

    static func title(for entity: SportEntity) -> String {
        entity.sport == fighting
            ? String(localized: "Get \(entity.name)'s results?")
            : String(localized: "Get alerts for \(entity.name)?")
    }

    static func message(for entity: SportEntity) -> String {
        if entity.sport == fighting {
            return String(localized: """
            Each fight's result as it comes in. Change it any time in Settings › Notifications.
            """)
        }
        return String(localized: """
        Kick-off, goals and full time, and the match on your Lock Screen while it plays. Change it \
        any time in Settings › Notifications.
        """)
    }
}

extension SportsModel {
    /// Once per device, on iPhone (the Mac takes no push): after a follow the switch would alert
    /// for, and only while it is off. Already on counts as offered.
    func queueAlertOffer(for entity: SportEntity) async {
        #if os(iOS)
            guard let api, SportsAlertOffer.applies(to: entity),
                  !defaults.bool(forKey: SportsAlertOffer.shownKey),
                  case let .ok(response) = try? await api.getNotificationSettings(),
                  let settings = try? response.body.json
            else { return }
            defaults.set(true, forKey: SportsAlertOffer.shownKey)
            guard !settings.sports else { return }
            pendingAlertOffer = entity
        #endif
    }

    /// Shows the waiting offer, once nothing covers the Sports screen.
    func revealAlertOffer() {
        guard let entity = pendingAlertOffer else { return }
        pendingAlertOffer = nil
        alertOffer = entity
    }

    /// "Turn on": the same path as Settings → Notifications, which asks the system first.
    func turnOnSportsAlerts() async {
        let notifications = NotificationsModel(api: api)
        await notifications.set(\.sports, true)
        if let message = notifications.problem {
            problem = message
        }
    }
}
