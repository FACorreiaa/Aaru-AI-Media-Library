import AaruAPI
import Foundation
import Observation

typealias SportEntity = Components.Schemas.SportEntity
typealias SportEntityKind = Components.Schemas.SportEntityKind
typealias SportEvent = Components.Schemas.SportEvent
typealias SportEventStatus = Components.Schemas.SportEventStatus
typealias SportSide = Components.Schemas.SportSide
typealias SportFavorite = Components.Schemas.SportFavorite
typealias SportFavorites = Components.Schemas.SportFavorites
typealias SportSchedule = Components.Schemas.SportSchedule
typealias SportScheduleGroup = Components.Schemas.SportScheduleGroup
typealias SportScheduleScope = Components.Schemas.SportScheduleScope
typealias SportBroadcast = Components.Schemas.SportBroadcast
typealias SportEventDetail = Components.Schemas.SportEventDetail
typealias SportSettings = Components.Schemas.SportSettings
typealias SportStandings = Components.Schemas.SportStandings
typealias SportStandingsList = Components.Schemas.SportStandingsList
typealias SportStandingRow = Components.Schemas.SportStandingRow
typealias SportBout = Components.Schemas.SportBout

extension SportEntity {
    /// One follow's identity: kind and provider id ("team/133604").
    var followKey: String {
        "\(kind.rawValue)/\(id)"
    }

    /// "Team · Soccer · Arsenal": what it is, its sport, and its team or country when known.
    var detail: String {
        let kindLabel = switch kind {
        case .league: String(localized: "League")
        case .team: String(localized: "Team")
        case .player: String(localized: "Player")
        }
        return [kindLabel, sport, teamName ?? country].compactMap(\.self).filter { !$0.isEmpty }
            .joined(separator: " · ")
    }
}

/// Sports (SPT-004, SPT-012): one day bar over Favorites (the chosen day's followed events, and on
/// today each follow with what is live, next and last) and All (the day of their leagues'
/// events), then Tables. Catalog data from TheSportsDB through Aaru: never a Title, never a
/// library write, never journaled.
@MainActor
@Observable
final class SportsModel {
    enum Section: String, CaseIterable, Identifiable {
        case favorites, schedule, tables

        var id: String {
            rawValue
        }

        var label: String {
            switch self {
            case .favorites: String(localized: "Favorites")
            case .schedule: String(localized: "All")
            case .tables: String(localized: "Tables")
            }
        }
    }

    var section: Section = .favorites
    /// The day bar's strip: a month either side of the chosen day, within a year of today.
    private(set) var days: [SportDay]
    /// The chosen day, for Favorites and All. Change it with `select`.
    private(set) var day: SportDay

    private(set) var favorites: SportFavorites?
    private(set) var favoritesFailed = false
    /// Days by scope and day: "favorites|2026-12-19".
    private(set) var schedules: [String: SportSchedule] = [:]
    private(set) var failedDays: Set<String> = []
    private(set) var suggestions: [SportEntity] = []
    /// Tables (SPT-006): the followed leagues' standings and followed teams' leagues'.
    private(set) var standings: SportStandingsList?
    private(set) var standingsFailed = false
    /// True once a response said Sports are off on this server.
    private(set) var unavailable = false
    /// Follows being written, by `followKey`.
    private(set) var changing: Set<String> = []
    /// Bumped when a follow or a star changes, so the screen fetches what it shows again.
    var followRevision = 0
    /// SPT-014: stars drawn before the server answers, by event id, and the ones in flight.
    var pinOverrides: [String: Bool] = [:]
    var pinning: Set<String> = []
    var problem: String?
    /// A follow the Sports switch would alert for, waiting for the sheet on top to close before
    /// the switch is offered (`SportsAlertOffer`).
    var pendingAlertOffer: SportEntity?
    /// The offer on screen.
    var alertOffer: SportEntity?

    @ObservationIgnored var defaults: UserDefaults = .standard
    /// A follow or unfollow made here, ahead of the next search or reload.
    @ObservationIgnored private var followOverrides: [String: Bool] = [:]
    @ObservationIgnored let api: Client?

    init(api: Client?, now: Date = .now) {
        self.api = api
        let days = SportDay.strip(around: now)
        self.days = days
        day = days.first(where: \.isToday) ?? days[days.count / 2]
    }

    /// The chosen day of every followed league (All).
    var schedule: SportSchedule? {
        schedules[Self.scheduleKey(.all, day)]
    }

    /// The chosen day's followed events (Favorites, SPT-010).
    var favoritesDay: SportSchedule? {
        schedules[Self.scheduleKey(.favorites, day)]
    }

    func isFollowing(_ entity: SportEntity) -> Bool {
        followOverrides[entity.followKey] ?? entity.following
    }

    // MARK: Near-live

    /// Fetches the section on screen, then again while it matters: after about four seconds while
    /// the server is still fetching (a few times at most), and every 90 seconds while something
    /// shown is live. Returns when nothing needs it; the caller's task cancels it otherwise.
    func keepFresh() async {
        var policy = SportsRefresh()
        while !Task.isCancelled {
            let snapshot = await loadCurrent()
            guard let delay = policy.next(after: snapshot) else { return }
            do {
                try await Task.sleep(for: delay)
            } catch {
                return
            }
        }
    }

    /// Pull to refresh and ⌘R: the section on screen, once.
    func reload() async {
        await loadCurrent()
    }

    @discardableResult
    private func loadCurrent() async -> SportsRefresh.Snapshot? {
        switch section {
        case .favorites:
            let dated = await loadSchedule(day, scope: .favorites)
            // The follow cards show under today only.
            guard day.isToday else { return dated }
            return SportsRefresh.Snapshot.merged(dated, await loadFavorites())
        case .schedule: return await loadSchedule(day, scope: .all)
        case .tables: return await loadStandings()
        }
    }

    // MARK: Loading

    @discardableResult
    func loadFavorites() async -> SportsRefresh.Snapshot? {
        guard let api else { return nil }
        do {
            switch try await api.getSportFavorites() {
            case let .ok(response):
                let favorites = try response.body.json
                self.favorites = favorites
                unavailable = favorites.unavailable
                favoritesFailed = false
                return SportsRefresh.Snapshot(favorites)
            case .default:
                favoritesFailed = favorites == nil
                if favorites != nil {
                    problem = String(localized: "Favorites could not be refreshed.")
                }
            }
        } catch {
            if !Self.isCancellation(error) {
                favoritesFailed = favorites == nil
            }
        }
        return nil
    }

    @discardableResult
    func loadSchedule(_ day: SportDay, scope: SportScheduleScope = .all) async -> SportsRefresh.Snapshot? {
        guard let api else { return nil }
        let key = Self.scheduleKey(scope, day)
        let query = Operations.GetSportSchedule.Input.Query(
            date: day.key, tz: TimeZone.current.identifier, scope: scope
        )
        do {
            switch try await api.getSportSchedule(query: query) {
            case let .ok(response):
                let schedule = try response.body.json
                schedules[key] = schedule
                unavailable = schedule.unavailable
                failedDays.remove(key)
                return SportsRefresh.Snapshot(schedule)
            case .default:
                if schedules[key] == nil {
                    failedDays.insert(key)
                } else {
                    problem = String(localized: "The schedule could not be refreshed.")
                }
            }
        } catch {
            if !Self.isCancellation(error), schedules[key] == nil {
                failedDays.insert(key)
            }
        }
        return nil
    }

    /// The tables of the user's leagues (SPT-006). Tables do not move while a match is on, so only
    /// a `pending` answer is asked again.
    @discardableResult
    func loadStandings() async -> SportsRefresh.Snapshot? {
        guard let api else { return nil }
        do {
            switch try await api.getSportStandingsList() {
            case let .ok(response):
                let list = try response.body.json
                standings = list
                unavailable = list.unavailable
                standingsFailed = false
                return SportsRefresh.Snapshot(list)
            case .default:
                standingsFailed = standings == nil
                if standings != nil {
                    problem = String(localized: "Tables could not be refreshed.")
                }
            }
        } catch {
            if !Self.isCancellation(error) {
                standingsFailed = standings == nil
            }
        }
        return nil
    }

    /// One league's table, for an event's "Table"; nil when it could not be loaded.
    func standings(leagueId: String) async -> SportStandings? {
        guard let api,
              case let .ok(response) = try? await api.getSportStandings(path: .init(id: leagueId))
        else { return nil }
        return try? response.body.json
    }

    /// The fixed picks for a first visit (the same for everyone; never a recommendation).
    func loadSuggestions() async {
        guard let api, suggestions.isEmpty,
              case let .ok(response) = try? await api.getSportSuggestions(),
              let list = try? response.body.json
        else { return }
        suggestions = list.items
        unavailable = list.unavailable
    }

    /// Leagues, teams and players for what was typed; nil when the search failed.
    func search(_ text: String, kind: SportEntityKind?) async -> [SportEntity]? {
        guard let api else { return [] }
        do {
            switch try await api.searchSports(query: .init(q: text, kind: kind)) {
            case let .ok(response):
                let list = try response.body.json
                unavailable = list.unavailable
                return list.items
            case .default:
                return nil
            }
        } catch {
            return nil
        }
    }

    /// One event with where to watch it; nil when it could not be loaded.
    func event(_ id: String) async -> SportEventDetail? {
        guard let api,
              case let .ok(response) = try? await api.getSportEvent(path: .init(id: id))
        else { return nil }
        return try? response.body.json
    }

    /// The "Where to watch" setting on the same server, for an event's country picker.
    func makeSettings() -> SportSettingsModel {
        SportSettingsModel(api: api)
    }

    // MARK: Following

    /// Follows or unfollows at once, and puts it back if the server says no.
    func setFollowing(_ entity: SportEntity, _ follow: Bool) async {
        let key = entity.followKey
        guard let api, !changing.contains(key) else { return }
        changing.insert(key)
        defer { changing.remove(key) }
        let previous = isFollowing(entity)
        followOverrides[key] = follow
        do {
            if follow {
                switch try await api.followSport(path: .init(kind: entity.kind, providerId: entity.id)) {
                case .ok:
                    followRevision += 1
                    problem = nil
                    await queueAlertOffer(for: entity)
                case let .default(statusCode, error):
                    followOverrides[key] = previous
                    problem = Self.followProblem(statusCode, error: try? error.body.json, name: entity.name)
                }
            } else {
                switch try await api.unfollowSport(path: .init(kind: entity.kind, providerId: entity.id)) {
                case .noContent:
                    favorites?.items.removeAll { $0.entity.followKey == key }
                    followRevision += 1
                    problem = nil
                case let .default(statusCode, error):
                    followOverrides[key] = previous
                    problem = Self.followProblem(statusCode, error: try? error.body.json, name: entity.name)
                }
            }
        } catch {
            followOverrides[key] = previous
            problem = String(localized: "\(entity.name) was not changed. Aaru could not reach the server.")
        }
    }

    static func followProblem(_ statusCode: Int, error: Components.Schemas.ErrorResponse?, name: String) -> String {
        switch (statusCode, error?.code) {
        case (409, "too_many_follows"):
            String(localized: "You follow 100 already. Unfollow one to add \(name).")
        case (503, _):
            String(localized: "Sports aren't answering right now. Try again in a few minutes.")
        default:
            error?.message ?? String(localized: "\(name) was not changed.")
        }
    }

    /// A newer request (another day, the view leaving) cancels the one in flight: not a failure.
    private static func isCancellation(_ error: any Error) -> Bool {
        Task.isCancelled || error is CancellationError || (error as? URLError)?.code == .cancelled
    }
}

// MARK: Days

extension SportsModel {
    func failed(_ scope: SportScheduleScope) -> Bool {
        failedDays.contains(Self.scheduleKey(scope, day))
    }

    static func scheduleKey(_ scope: SportScheduleScope, _ day: SportDay) -> String {
        "\(scope.rawValue)|\(day.key)"
    }

    /// Chooses a day; the strip follows it.
    func select(_ chosen: SportDay, now: Date = .now) {
        let fresh = SportDay.strip(around: now, center: chosen.date)
        days = fresh
        day = fresh.first(where: { $0.key == chosen.key }) ?? chosen
    }

    /// Chooses the day `date` falls on, if the schedule answers it.
    func select(date: Date, now: Date = .now) {
        let fresh = SportDay.strip(around: now, center: date, span: 0)
        if let chosen = fresh.first {
            select(chosen, now: now)
        }
    }

    /// The next (1) or previous (-1) day, if there is one.
    func move(by step: Int, now: Date = .now) {
        guard let index = days.firstIndex(of: day), days.indices.contains(index + step) else { return }
        select(days[index + step], now: now)
    }

    func selectToday(now: Date = .now) {
        select(date: now, now: now)
    }

    /// After midnight the strip is named again: today is today, on the same chosen day.
    func rollDays(now: Date = .now) {
        let fresh = SportDay.strip(around: now, center: day.date)
        guard fresh.first(where: \.isToday)?.key != days.first(where: \.isToday)?.key
            || fresh.first?.key != days.first?.key
        else { return }
        days = fresh
        day = fresh.first(where: { $0.key == day.key }) ?? fresh.first(where: \.isToday) ?? day
    }
}
