import AaruAPI
import Foundation
import Testing
@testable import Aaru

/// HOME-001: what the phone's Home opens on. TV and anime apart, new episodes first, then what was
/// watched last, up to date shows at the end with their date.
struct WatchingListTests {
    private static let now = date(2026, 12, 25)

    private static var calendar: Calendar {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(identifier: "Europe/Lisbon") ?? .gmt
        return calendar
    }

    private static func date(_ year: Int, _ month: Int, _ day: Int) -> Date {
        calendar.date(from: DateComponents(year: year, month: month, day: day, hour: 12)) ?? .now
    }

    private static func daysAgo(_ days: Double) -> Date {
        now.addingTimeInterval(-days * 86400)
    }

    /// One title in progress; `watched` below `aired` leaves a next episode.
    private static func item(
        _ name: String, type: Components.Schemas.MediaType = .show, anime: Bool = false, watched: Int = 1,
        aired: Int = 3, seen: Double = 1, newest: Double? = nil, airs: Date? = nil, exact: Bool = true
    ) -> WatchingItem {
        var entry = LibraryEntry(
            id: name, title: .init(id: name, _type: type, title: name, isAnime: anime, ids: .init()),
            status: .inProgress, isOwned: false, addedAt: daysAgo(400), updatedAt: daysAgo(300), inBacklog: false
        )
        entry.lastWatchedAt = daysAgo(seen)
        if type == .show {
            entry.progress = .init(
                watchedCount: watched, airedCount: aired,
                nextEpisode: watched < aired ? .init(season: 1, number: watched + 1) : nil
            )
        }
        return WatchingItem(
            entry: entry,
            nextAiring: airs.map { .init(season: 2, number: 3, airsAt: $0, airTimeKnown: exact) },
            nextName: watched < aired ? "The Arrival" : nil,
            remainingCount: entry.progress.map { $0.airedCount - $0.watchedCount },
            latestAiredAt: newest.map(daysAgo)
        )
    }

    private static func list(_ items: [WatchingItem], backlog: Int = 0) -> WatchingList {
        WatchingList(
            items: items.map { NowItem($0.entry) }, backlogCount: backlog,
            facts: Dictionary(items.map { ($0.entry.id, $0) }, uniquingKeysWith: { first, _ in first }),
            now: now, calendar: calendar
        )
    }

    private static func names(_ section: WatchingList.Section?) -> [String] {
        section?.rows.map(\.id) ?? []
    }

    @Test func theSectionWatchedLastComesFirst() {
        let list = Self.list([
            Self.item("FROM", seen: 5), Self.item("Frieren", anime: true, seen: 1),
        ])

        #expect(list.sections.map(\.id) == [.anime, .shows])
        #expect(list.sections.map(\.title) == ["Anime", "TV shows"])
    }

    @Test func aSectionWithNothingInItIsLeftOut() {
        #expect(Self.list([Self.item("FROM")]).sections.map(\.id) == [.shows])
        #expect(Self.list([]).isEmpty)
        #expect(!Self.list([], backlog: 3).isEmpty)
    }

    @Test func aNewEpisodeLeadsThenWhatWasWatchedLast() {
        let list = Self.list([
            Self.item("Yesterday", seen: 1, newest: 40),
            Self.item("Last month", seen: 30, newest: 200),
            Self.item("New this week", seen: 60, newest: 6),
            Self.item("Eight days old", seen: 90, newest: 8),
        ])

        #expect(Self.names(list.sections.first) == [
            "New this week", "Yesterday", "Last month", "Eight days old",
        ])
        #expect(list.sections.first?.rows.map(\.isNew) == [true, false, false, false])
    }

    @Test func upToDateShowsGoLastWithTheirDateAndNoCheck() throws {
        let list = Self.list([
            Self.item("Undated", watched: 3, seen: 0),
            Self.item("In January", watched: 3, seen: 1, airs: Self.date(2027, 1, 9)),
            Self.item("On Tuesday", watched: 3, seen: 2, airs: Self.date(2026, 12, 29)),
            Self.item("FROM", seen: 50),
        ])
        let rows = try #require(list.sections.first?.rows)

        #expect(rows.map(\.id) == ["FROM", "On Tuesday", "In January", "Undated"])
        #expect(rows.map(\.isPlayable) == [true, false, false, false])
        #expect(rows[0].line == "S1 · E2 · The Arrival")
        #expect(rows[0].left == "2 left")
        #expect(rows[1].line.hasPrefix("S2 · E3 airs "))
        #expect(rows[1].left == nil)
        #expect(rows[3].line == "Caught up")
    }

    @Test func anAirDateReadsAsADay() {
        func line(_ date: Date, exact: Bool = true) -> String {
            WatchingList.Row.airs(
                .init(season: 2, number: 3, airsAt: date, airTimeKnown: exact), now: Self.now, calendar: Self.calendar
            )
        }

        #expect(line(Self.date(2026, 12, 25)) == "S2 · E3 airs today")
        #expect(line(Self.date(2026, 12, 26)) == "S2 · E3 airs tomorrow")
        #expect(line(Self.date(2026, 12, 29)).hasSuffix("Tuesday"))
        #expect(!line(Self.date(2027, 1, 1)).hasSuffix("Friday"))
        // A date alone is midnight UTC of that day.
        #expect(line(Date(timeIntervalSince1970: 1_798_243_200), exact: false) == "S2 · E3 airs tomorrow")
    }

    @Test func aFilmSitsWithTVAndIsCheckedAsWatched() throws {
        let section = try #require(Self.list([Self.item("Arrival", type: .movie), Self.item("FROM")]).sections.first)

        #expect(section.title == "TV & films")
        #expect(section.route.kind == nil)
        #expect(section.rows.map(\.isPlayable) == [true, true])
        #expect(Self.list([Self.item("FROM")]).sections.first?.route.kind == .show)
    }

    @Test func aTickShowsBeforeTheFactsCatchUp() throws {
        // The shelf has moved to episode 3; the facts still describe episode 2.
        let facts = Self.item("FROM", watched: 1, newest: 2)
        let ticked = Self.item("FROM", watched: 2)
        let list = WatchingList(
            items: [NowItem(ticked.entry)], backlogCount: 0, facts: ["FROM": facts], now: Self.now,
            calendar: Self.calendar
        )
        let row = try #require(list.sections.first?.rows.first)

        #expect(row.line == "S1 · E3")
        #expect(row.left == "1 left")
        #expect(row.nextName == nil)
    }

    @MainActor
    private static func shelf(_ entries: [LibraryEntry]) -> LibraryModel {
        let library = LibraryModel(cache: LibraryCache(
            url: FileManager.default.temporaryDirectory.appendingPathComponent("watching-\(UUID().uuidString).json")
        ))
        for entry in entries {
            library.upsert(entry, restore: true)
        }
        return library
    }

    /// A sync does not send a show again when an episode airs or it leaves the backlog.
    @MainActor
    @Test func freshEntriesBringANewEpisodeAndTheBacklogUpToDate() {
        var untouched = Self.item("Andor").entry
        let library = Self.shelf([Self.item("FROM", watched: 3).entry, untouched])
        let revision = library.revision
        untouched.inBacklog = true

        library.refresh([Self.item("FROM", watched: 3, aired: 4).entry, untouched, Self.item("Elsewhere").entry])
        let shelf = library.groupItems(.watching, kind: nil)

        #expect(shelf.active.map(\.id) == ["FROM"])
        #expect(shelf.active.first?.next == .init(season: 1, number: 4))
        #expect(shelf.backlog.map(\.id) == ["Andor"])
        #expect(library.revision == revision)
    }

    @MainActor
    @Test func freshEntriesNeverUndoALaterTick() {
        var ticked = Self.item("FROM", watched: 2).entry
        ticked.updatedAt = Self.now
        let library = Self.shelf([ticked])

        library.refresh([Self.item("FROM", watched: 1).entry])

        #expect(library.entry("FROM")?.progress?.watchedCount == 2)
    }

    @MainActor
    @Test func whatIsPlayingLeavesTheLists() {
        var playing = NowPlayingItem.sampleTrack
        playing.libraryItemId = "FROM"
        let home = HomeModel(
            preview: .init(upNext: .init(continueWatching: [], startWatching: []), airing: []),
            nowPlaying: [playing], watching: [Self.item("FROM"), Self.item("Andor")], now: Self.now
        )

        #expect(home.watching.sections.flatMap(\.rows).map(\.id) == ["Andor"])
    }

    /// A Home saved by an older build has no `watching`, and still opens.
    @Test func anOlderCacheStillOpens() throws {
        let old = Data(#"{"upNext":{"continueWatching":[],"startWatching":[]},"airing":[]}"#.utf8)
        let snapshot = try JSONDecoder().decode(HomeCache.Snapshot.self, from: old)

        #expect(snapshot.watching == nil)
    }
}
