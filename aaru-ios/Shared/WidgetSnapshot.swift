import AaruCore
import Foundation

/// What the widgets render (WID-001): written by the app into the App Group after every Home load
/// and every tick, read by the widget extension. Widgets hold no library state of their own.
/// Plain values only, so the snapshot never depends on the API's generated types.
struct WidgetSnapshot: Codable, Sendable, Equatable {
    /// Continue watching: an in-progress show's next episode.
    struct NextEpisode: Codable, Sendable, Equatable, Identifiable {
        var libraryItemId: String
        var title: String
        var season: Int
        var number: Int
        var episodeName: String?
        var runtimeMinutes: Int?
        var remainingCount: Int
        var remainingMinutes: Int
        var isFinale: Bool
        var posterURL: URL?
        var backdropURL: URL?

        var id: String {
            libraryItemId
        }
    }

    /// One airing episode of a tracked show (CAL-001).
    struct Airing: Codable, Sendable, Equatable, Identifiable {
        var libraryItemId: String
        var title: String
        var season: Int
        var number: Int
        var episodeName: String?
        var airsAt: Date
        /// False: `airsAt` is midnight UTC of a date-only air date. Show the day, never a time.
        var airTimeKnown: Bool
        var network: String?
        var kind: AiringKind
        var watched: Bool

        var id: String {
            "\(libraryItemId)-\(season)-\(number)"
        }

        /// "S01E05", for the Week widget's dense cells only.
        var episodeCode: String {
            String(format: "S%02dE%02d", season, number)
        }

        /// "S1 · E5", the app's code everywhere but the week grid (UX-045). The widget target has
        /// no `EpisodeCode`, so it is spelled here.
        var shortCode: String {
            String(localized: "S\(String(season)) · E\(String(number))")
        }

        /// The day it airs: an exact time on the viewer's calendar, a date-only air date in UTC
        /// (the Calendar screen's rule).
        func day(in calendar: Calendar) -> DayKey {
            DayKey((airTimeKnown ? calendar : WidgetSnapshot.utc).dateComponents([.year, .month, .day], from: airsAt))
        }
    }

    /// MUS-001: an album the user is listening to, for the Listening widget.
    struct Album: Codable, Sendable, Equatable, Identifiable {
        var libraryItemId: String
        var title: String
        var artist: String?
        var year: Int?
        /// A square Cover Art Archive cover.
        var coverURL: URL?

        var id: String {
            libraryItemId
        }
    }

    /// A calendar day independent of time zone.
    struct DayKey: Hashable, Comparable, Sendable {
        let year: Int
        let month: Int
        let day: Int

        init(_ components: DateComponents) {
            year = components.year ?? 0
            month = components.month ?? 0
            day = components.day ?? 0
        }

        static func < (lhs: Self, rhs: Self) -> Bool {
            (lhs.year, lhs.month, lhs.day) < (rhs.year, rhs.month, rhs.day)
        }
    }

    var upNext: [NextEpisode]
    /// From the Monday of this week to two weeks out, in air order.
    var airings: [Airing]
    /// Albums in progress, most recently touched first. Optional so a snapshot written before
    /// MUS-001 still decodes; nil reads as none.
    var listening: [Album]?
    var writtenAt: Date
    /// WID-007: the streak as `/v1/me/progress` last read it. Nil before GAM-003 or before the
    /// first read; the Streak widget then asks to open the app.
    var streak: StreakState?

    static let utc: Calendar = {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = .gmt
        return calendar
    }()

    /// The viewer's calendar with Monday-first weeks, like the Calendar screen.
    static var weekCalendar: Calendar {
        var calendar = Calendar.current
        calendar.firstWeekday = 2
        return calendar
    }

    /// Unwatched episodes still to come at `now`, earliest first. An exact time counts until it
    /// airs; a date-only episode counts for its whole day.
    func upcoming(at now: Date, calendar: Calendar = WidgetSnapshot.weekCalendar) -> [Airing] {
        let today = DayKey(calendar.dateComponents([.year, .month, .day], from: now))
        return airings.filter { airing in
            guard !airing.watched else { return false }
            return airing.airTimeKnown ? airing.airsAt > now : airing.day(in: calendar) >= today
        }
    }
}

extension WidgetSnapshot {
    /// The streak in plain values: the current run as its last day and length, and the active days
    /// of the week before the write. Enough for AaruCore's `Streak` to say what any later day reads.
    struct StreakState: Codable, Sendable, Equatable {
        var current: Int
        var longest: Int
        /// The run's last local day, `yyyy-MM-dd`; nil when there is no run.
        var lastActive: String?
        /// Active local days among the last seven at the write.
        var active: [String]

        /// The days this state knows were active: the run, rebuilt back from its last day, and
        /// the week's.
        var knownDays: Set<String> {
            var days = Set(active)
            if let lastActive, current > 0 {
                days.formUnion((0 ..< current).compactMap { Streak.adding(-$0, to: lastActive) })
            }
            return days
        }

        /// What the streak reads on a later local day, by the shared rule: a run whose last day is
        /// before yesterday has ended.
        func summary(on today: String) -> StreakSummary {
            let days = knownDays.map { StreakDay(date: $0, timeZone: "", firstAt: .distantPast) }
            var summary = Streak.summarize(days, today: today)
            summary.longest = max(summary.longest, longest)
            return summary
        }

        /// The seven days ending `today`, oldest first, and whether each was active.
        func week(ending today: String) -> [(date: String, active: Bool)] {
            let known = knownDays
            return (0 ..< 7).reversed().compactMap { back in
                Streak.adding(-back, to: today).map { ($0, known.contains($0)) }
            }
        }
    }

    /// The Streak widget's kind, so the app can reload just it after a progress read.
    static let streakWidgetKind = "AaruStreak"
}

/// CAL-001's episode kind, for badges and colours.
enum AiringKind: String, Codable, Sendable {
    case premiere, finale, regular
}

/// The snapshot file in the App Group container. Missing or unreadable means "not set up yet".
enum WidgetSnapshotStore {
    private static var url: URL? {
        FileManager.default
            .containerURL(forSecurityApplicationGroupIdentifier: AppGroup.identifier)?
            .appendingPathComponent("widget-snapshot.json")
    }

    static func load() -> WidgetSnapshot? {
        guard let url, let data = try? Data(contentsOf: url) else { return nil }
        let decoder = JSONDecoder()
        decoder.dateDecodingStrategy = .iso8601
        return try? decoder.decode(WidgetSnapshot.self, from: data)
    }

    static func save(_ snapshot: WidgetSnapshot) {
        guard let url else { return }
        let encoder = JSONEncoder()
        encoder.dateEncodingStrategy = .iso8601
        guard let data = try? encoder.encode(snapshot) else { return }
        try? data.write(to: url, options: .atomic)
    }

    /// Sign-out: widgets must not keep showing the last user's shows.
    static func clear() {
        guard let url else { return }
        try? FileManager.default.removeItem(at: url)
    }

    /// A progress read (GAM-003): the streak changes alone, the rest of the snapshot stays.
    static func setStreak(_ streak: WidgetSnapshot.StreakState) {
        guard var snapshot = load(), snapshot.streak != streak else { return }
        snapshot.streak = streak
        save(snapshot)
    }

    /// A tick made elsewhere, applied wherever the episode appears so widgets agree with the app
    /// before the next full write.
    static func setWatched(libraryItemId: String, season: Int, number: Int, watched: Bool) {
        guard var snapshot = load() else { return }
        for index in snapshot.airings.indices {
            let airing = snapshot.airings[index]
            if airing.libraryItemId == libraryItemId, airing.season == season, airing.number == number {
                snapshot.airings[index].watched = watched
            }
        }
        save(snapshot)
    }

    /// The Up Next widget's optimistic step: the row moves to the next episode in the season, or
    /// drops out when that was the last one left. Returns the snapshot before, to restore.
    @discardableResult
    static func advance(libraryItemId: String) -> WidgetSnapshot? {
        guard let before = load(),
              let index = before.upNext.firstIndex(where: { $0.libraryItemId == libraryItemId })
        else { return nil }
        var snapshot = before
        var row = snapshot.upNext[index]
        if row.remainingCount <= 1 {
            snapshot.upNext.remove(at: index)
        } else {
            row.remainingMinutes = max(0, row.remainingMinutes - (row.runtimeMinutes ?? 0))
            row.remainingCount -= 1
            row.number += 1
            row.episodeName = nil
            row.isFinale = false
            snapshot.upNext[index] = row
        }
        save(snapshot)
        return before
    }
}

/// Deep links from widgets into the app: `aaru://title/{libraryItemId}`.
enum WidgetLink {
    static let scheme = "aaru"

    static func title(_ libraryItemId: String) -> URL? {
        URL(string: "\(scheme)://title/\(libraryItemId)")
    }

    /// A sport event's link (SPT-008): the match Live Activity opens its event in Sports.
    static func sportEvent(_ id: String) -> URL? {
        URL(string: "\(scheme)://sport/\(id)")
    }

    /// The event id in a sport event link, or nil for any other URL.
    static func sportEventId(in url: URL) -> String? {
        guard url.scheme == scheme, url.host() == "sport",
              let id = url.pathComponents.dropFirst().first, !id.isEmpty
        else { return nil }
        return id
    }

    /// The library item id in a title link, or nil for any other URL.
    static func libraryItemId(in url: URL) -> String? {
        guard url.scheme == scheme, url.host() == "title",
              let id = url.pathComponents.dropFirst().first, !id.isEmpty
        else { return nil }
        return id
    }
}
