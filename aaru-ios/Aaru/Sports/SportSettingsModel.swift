import AaruAPI
import Foundation
import Observation

/// The "Where to watch" country and whether this server has Sports at all. The Sports tab shows
/// only when it does; Settings → Friends & privacy and an event's "Where to watch" edit the
/// country through it.
@MainActor
@Observable
final class SportSettingsModel {
    private(set) var settings: SportSettings?
    private(set) var isSaving = false
    var problem: String?

    @ObservationIgnored private let api: Client?

    init(api: Client?) {
        self.api = api
    }

    var available: Bool {
        settings?.available ?? false
    }

    var countryCode: String? {
        settings?.watchCountryCode
    }

    /// Whether this server has Sports on; nil when it could not be asked, so a failed re-check
    /// on return to the app keeps what was known.
    static func isAvailable(api: Client?) async -> Bool? {
        let model = SportSettingsModel(api: api)
        await model.load()
        return model.settings.map(\.available)
    }

    /// A failure leaves Sports hidden.
    func load() async {
        guard let api, case let .ok(response) = try? await api.getSportSettings(),
              let settings = try? response.body.json
        else { return }
        self.settings = settings
    }

    /// Saves the country, or clears it with nil. Returns whether it was saved.
    func save(_ code: String?) async -> Bool {
        guard let api else { return false }
        isSaving = true
        defer { isSaving = false }
        do {
            switch try await api.saveSportSettings(body: .json(.init(watchCountryCode: code))) {
            case let .ok(response):
                settings = try response.body.json
                problem = nil
                return true
            case let .default(_, error):
                problem = (try? error.body.json.message) ?? String(localized: "The country was not saved.")
            }
        } catch {
            problem = String(localized: "The country was not saved. Aaru could not reach the server.")
        }
        return false
    }
}
