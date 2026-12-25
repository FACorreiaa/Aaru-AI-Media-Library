import AaruAPI
import AaruCore
import Foundation

/// What the phone's Home opens on (HOME-001, DESIGN.md §13): the titles the user is watching, as two
/// short lists, TV shows and Anime. The shelf says what is in progress and how far, so a tick shows
/// at once; `GET /v1/library/watching` adds what is left and what airs next.
struct WatchingList: Equatable {
    /// Rows a section shows; "All N" opens the Watching page past them.
    static let limit = 4
    /// How long an episode counts as new.
    static let newFor: TimeInterval = 7 * 24 * 3600

    enum SectionID: Hashable {
        case shows, anime
    }

    struct Section: Identifiable, Equatable {
        let id: SectionID
        /// Everything in it, in order.
        let rows: [Row]

        /// A film in progress sits with TV, so the heading then says both.
        var title: String {
            if id == .anime {
                String(localized: "Anime")
            } else if hasFilms {
                String(localized: "TV & films")
            } else {
                String(localized: "TV shows")
            }
        }

        var hasFilms: Bool {
            rows.contains { $0.item.kind == .film }
        }

        /// The Watching page this section's "All N" opens. With films it is every kind, since the
        /// page narrows to one.
        var route: NowGroupRoute {
            NowGroupRoute(group: .watching, kind: id == .anime ? .anime : hasFilms ? nil : .show)
        }
    }

    struct Row: Identifiable, Equatable {
        let item: NowItem
        /// Something to watch now: an aired episode, or a film. False is up to date.
        let isPlayable: Bool
        /// The newest episode left to watch aired in the last week.
        let isNew: Bool
        /// "S4 · E1 · The Arrival", "Rewatching · 3 of 9 episodes", "S2 · E3 airs Tuesday".
        let line: String
        /// "10 left".
        let left: String?
        /// The next episode's name and length, once the server has said them for this episode.
        let nextName: String?
        let nextRuntimeMinutes: Int?
        let remainingCount: Int
        fileprivate let airsAt: Date?

        var id: String {
            item.id
        }

        static func == (lhs: Row, rhs: Row) -> Bool {
            lhs.item.entry == rhs.item.entry && lhs.isPlayable == rhs.isPlayable && lhs.isNew == rhs.isNew
                && lhs.line == rhs.line && lhs.left == rhs.left
        }
    }

    /// The section watched last comes first; empty ones are left out.
    let sections: [Section]
    /// Imports never touched in Aaru (APP-019), one line under the lists.
    let backlogCount: Int

    var isEmpty: Bool {
        sections.isEmpty && backlogCount == 0
    }

    init(items: [NowItem], backlogCount: Int, facts: [String: WatchingItem], now: Date, calendar: Calendar) {
        self.backlogCount = backlogCount
        func section(_ id: SectionID, _ items: [NowItem]) -> (Section, Date)? {
            guard let newest = items.map(\.entry.recentAt).max() else { return nil }
            let rows = items.map { Row($0, facts: facts[$0.id], now: now, calendar: calendar) }
            return (Section(id: id, rows: rows.sorted(by: Row.comesFirst)), newest)
        }
        sections = [
            section(.shows, items.filter { $0.kind != .anime }),
            section(.anime, items.filter { $0.kind == .anime }),
        ]
        .compactMap(\.self)
        .sorted { $0.1 > $1.1 }
        .map(\.0)
    }
}

extension WatchingList.Row {
    init(_ item: NowItem, facts: WatchingItem?, now: Date, calendar: Calendar) {
        let rewatching = item.entry.activeRun != nil
        let playable = item.next != nil || item.kind == .film || rewatching
        // The facts were read at the last load; a tick since then has moved the show past them.
        let current = !rewatching && facts?.entry.progress?.nextEpisode == item.next ? facts : nil
        let airing = playable ? nil : facts?.nextAiring
        self.item = item
        isPlayable = playable
        isNew = item.next != nil && !rewatching && facts?.latestAiredAt.map {
            $0 <= now && now.timeIntervalSince($0) < WatchingList.newFor
        } ?? false
        nextName = current?.nextName
        nextRuntimeMinutes = current?.nextRuntimeMinutes
        airsAt = airing?.airsAt
        let progress = item.entry.progress
        remainingCount = current?.remainingCount
            ?? max(0, (progress?.airedCount ?? 0) - (progress?.watchedCount ?? 0))
        left = item.next != nil && !rewatching && remainingCount > 0
            ? String(localized: "\(String(remainingCount)) left") : nil
        if let next = item.next, !rewatching {
            line = [EpisodeCode.short(season: next.season, number: next.number), nextName]
                .compactMap(\.self).joined(separator: " · ")
        } else if let airing {
            line = Self.airs(airing, now: now, calendar: calendar)
        } else if !playable, let progress, progress.airedCount > 0 {
            line = String(localized: "Caught up")
        } else {
            line = item.label
        }
    }

    /// New episodes, then what was watched last; up to date ones at the end, the next to air first.
    static func comesFirst(_ lhs: Self, _ rhs: Self) -> Bool {
        if lhs.isPlayable != rhs.isPlayable {
            return lhs.isPlayable
        }
        if lhs.isPlayable {
            if lhs.isNew != rhs.isNew {
                return lhs.isNew
            }
        } else if lhs.airsAt != rhs.airsAt {
            return (lhs.airsAt ?? .distantFuture) < (rhs.airsAt ?? .distantFuture)
        }
        return (lhs.item.entry.recentAt, rhs.id) > (rhs.item.entry.recentAt, lhs.id)
    }

    /// "S2 · E3 airs today", "airs tomorrow", "airs Tuesday", "airs Jan 9".
    static func airs(_ airing: Components.Schemas.UpcomingEpisode, now: Date, calendar: Calendar) -> String {
        let code = EpisodeCode.short(season: airing.season, number: airing.number)
        // A date-only air date is midnight UTC of that date, so it is read in UTC.
        let reader = airing.airTimeKnown ? calendar : CalendarFeed.utcCalendar
        let parts = reader.dateComponents([.year, .month, .day], from: airing.airsAt)
        let today = calendar.startOfDay(for: now)
        guard let day = calendar.date(from: DateComponents(year: parts.year, month: parts.month, day: parts.day))
        else { return code }
        var style = Date.FormatStyle(calendar: calendar, timeZone: calendar.timeZone)
        switch calendar.dateComponents([.day], from: today, to: day).day ?? 0 {
        case ..<1: return String(localized: "\(code) airs today")
        case 1: return String(localized: "\(code) airs tomorrow")
        case ..<7: style = style.weekday(.wide)
        case ..<300: style = style.month(.abbreviated).day()
        default: style = style.month(.abbreviated).day().year()
        }
        return String(localized: "\(code) airs \(day.formatted(style))")
    }
}

extension HomeModel {
    nonisolated static let staleAfter: TimeInterval = 30 * 60

    func loadIfNeeded() async {
        guard !hasLoaded else { return }
        await load()
    }

    /// Back in front after a while: episodes have aired and other devices have ticked since.
    func loadIfStale() async {
        guard let loadedAt, now().timeIntervalSince(loadedAt) > Self.staleAfter else { return }
        await load()
    }

    /// Library items playing now: Tonight, Continue watching and the phone's lists leave them out.
    var playingItemIds: Set<String> {
        Set(nowPlaying.compactMap(\.libraryItemId))
    }

    /// The phone's lists, from the shelf and the last facts.
    var watching: WatchingList {
        let shelf = previewWatching.map { items in
            (active: items.filter { !$0.entry.inBacklog }, backlog: items.filter(\.entry.inBacklog))
        } ?? library?.groupItems(.watching, kind: nil) ?? (active: [], backlog: [])
        let playing = playingItemIds
        return WatchingList(
            items: shelf.active.filter { !playing.contains($0.id) }, backlogCount: shelf.backlog.count,
            facts: watchingFacts, now: now(), calendar: calendar
        )
    }

    nonisolated static func fetchWatching(_ api: Client) async -> [WatchingItem]? {
        guard case let .ok(response) = try? await api.listWatching() else { return nil }
        return try? response.body.json.items
    }

    static func byItem(_ items: [WatchingItem]) -> [String: WatchingItem] {
        Dictionary(items.map { ($0.entry.id, $0) }, uniquingKeysWith: { first, _ in first })
    }

    #if os(iOS)
        /// Starts the "Now watching" Live Activity for the card's next episode (WID-005).
        func startWatching(_ entry: ContinueEntry) async {
            problem = await NowWatchingStart.start(NowWatchingAttributes(
                libraryItemId: entry.libraryItemId, title: entry.title.title, season: entry.next.season,
                episode: entry.next.number, episodeName: entry.nextName, posterURL: entry.title.posterUrl,
                runtimeMinutes: NowWatchingStart.runtime(entry.nextRuntimeMinutes)
            ))
        }
    #endif

    /// A row as Up Next's entry, which the "Now watching" Live Activity starts from.
    static func continueEntry(_ row: WatchingList.Row) -> ContinueEntry? {
        guard let next = row.item.next, row.item.entry.activeRun == nil else { return nil }
        return ContinueEntry(
            libraryItemId: row.id, title: row.item.entry.title, next: next, nextName: row.nextName,
            nextRuntimeMinutes: row.nextRuntimeMinutes, remainingCount: row.remainingCount, remainingMinutes: 0,
            isFinale: false
        )
    }
}
