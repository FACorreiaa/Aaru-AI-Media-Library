import AaruAPI
import Foundation

/// SPT-014: starring one match or card. It shows in Favorites on its day and, with sports
/// alerts on, alerts like a followed team's match.
extension SportsModel {
    func isPinned(_ event: SportEvent) -> Bool {
        pinOverrides[event.id] ?? event.isPinned ?? false
    }

    /// Stars or unstars at once, and puts it back if the server says no.
    func setPinned(_ event: SportEvent, _ pin: Bool) async {
        guard let api, !pinning.contains(event.id) else { return }
        pinning.insert(event.id)
        defer { pinning.remove(event.id) }
        let previous = isPinned(event)
        pinOverrides[event.id] = pin
        do {
            if pin {
                switch try await api.pinSportEvent(path: .init(eventId: event.id)) {
                case .ok:
                    followRevision += 1
                    problem = nil
                case let .default(statusCode, error):
                    pinOverrides[event.id] = previous
                    problem = Self.pinProblem(statusCode, error: try? error.body.json)
                }
            } else {
                switch try await api.unpinSportEvent(path: .init(eventId: event.id)) {
                case .noContent:
                    followRevision += 1
                    problem = nil
                case let .default(statusCode, error):
                    pinOverrides[event.id] = previous
                    problem = Self.pinProblem(statusCode, error: try? error.body.json)
                }
            }
        } catch {
            pinOverrides[event.id] = previous
            problem = String(localized: "That was not changed. Aaru could not reach the server.")
        }
    }

    static func pinProblem(_ statusCode: Int, error: Components.Schemas.ErrorResponse?) -> String {
        switch (statusCode, error?.code) {
        case (409, "too_many_pins"):
            String(localized: "You have 50 starred already. Unstar one to add another.")
        case (503, _):
            String(localized: "Sports aren't answering right now. Try again in a few minutes.")
        default:
            error?.message ?? String(localized: "That was not changed.")
        }
    }
}
