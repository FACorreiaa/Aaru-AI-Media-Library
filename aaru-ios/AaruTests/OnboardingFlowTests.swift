import AaruAPI
import Foundation
import HTTPTypes
import OpenAPIRuntime
import Testing
@testable import Aaru

/// ONB-001: the first run's history path (DESIGN.md §0a). "Bring your history instead" is a branch:
/// kinds → import → favorites from what landed → AI sharing → alerts → finish, and
/// `PUT /v1/me/onboarding` goes out once whichever way the flow ends.
@MainActor
struct OnboardingFlowTests {
    // MARK: Screens

    @Test func theImportComesBackToFavoritesThenAISharingThenAlerts() async {
        let fixture = Fixture(entries: [
            .entry(type: "movie", status: "finished", rating: 9),
            .entry(type: "show", status: "in_progress"),
        ])
        let model = fixture.model(asksAISharing: true)
        model.path = .history

        #expect(model.screen(after: .step(.kinds)) == .step(.history))
        await model.readLibrary()
        #expect(model.screen(after: .step(.history)) == .step(.favorites))
        #expect(model.screen(after: .step(.favorites)) == .aiSharing)
        if OnboardingModel.pushSupported {
            #expect(model.screen(after: .aiSharing) == .step(.notifications))
            #expect(model.screen(after: .step(.notifications)) == nil)
        } else {
            #expect(model.screen(after: .aiSharing) == nil)
        }
        // Back from favorites is the import again, then the kinds.
        #expect(model.screen(before: .step(.favorites)) == .step(.history))
        #expect(model.screen(before: .step(.history)) == .step(.kinds))
        // No pickers and no related titles on this path.
        #expect(!model.screens.contains { if case .step(.pick) = $0 { true } else { false } })
        #expect(!model.screens.contains(.step(.related)))
    }

    @Test func anImportStillMatchingLeavesFavoritesOut() async {
        // Nothing is written before the plan is approved: the library is empty when the flow goes on.
        let model = Fixture(entries: []).model(asksAISharing: true)
        model.path = .history
        await model.readLibrary()

        #expect(model.screen(after: .step(.history)) == .aiSharing)
        #expect(model.screen(after: .aiSharing) == nil)
        #expect(model.favoriteCandidates.isEmpty)
    }

    @Test func kindsChosenBeforeTheImportGetNoPicker() async {
        let model = Fixture(entries: []).model()
        model.kinds = [.film, .book]
        model.path = .history
        await model.readLibrary()
        #expect(model.screens == [.step(.kinds), .step(.history)])

        // Back on the first screen, Continue takes the pickers' path again.
        model.path = .picks
        #expect(model.screens == [.step(.kinds), .step(.pick(.film)), .step(.pick(.book))])
    }

    @Test func theAlertSampleOnTheHistoryPathIsAShowBeingFollowed() async {
        let fixture = Fixture(entries: [
            .entry(type: "show", status: "in_progress", title: "Backlog", isAnime: true, inBacklog: true),
            .entry(type: "show", status: "in_progress", title: "Severance"),
            .entry(type: "book", status: "in_progress", title: "Dune"),
        ])
        let model = fixture.model()
        model.path = .history
        await model.readLibrary()
        #expect(model.sampleAiring?.hit.title == "Severance")
    }

    // MARK: Finishing

    @Test func finishSendsThePutOnceWhicheverWayTheFlowEnds() async {
        let fixture = Fixture(entries: [])
        let model = fixture.model()
        let first = model.finish(skipped: false)
        let second = model.finish(skipped: true)
        await first?.value
        await second?.value

        #expect(first != nil)
        #expect(second == nil)
        #expect(model.hasFinished)
        #expect(fixture.transport.count(of: "/v1/me/onboarding") == 1)
    }

    // MARK: Favorites from an import

    @Test func importedFavoritesAreFinishedTitlesBestRatedThenMostRecent() {
        let entries: [LibraryEntry] = [
            .decoded(.entry(
                type: "movie", status: "finished", title: "Unrated old", finishedAt: "2020-01-01T00:00:00Z"
            )),
            .decoded(.entry(type: "movie", status: "finished", title: "Seven", rating: 7)),
            .decoded(.entry(type: "movie", status: "finished", title: "Nine", rating: 9)),
            .decoded(.entry(type: "movie", status: "wishlist", title: "Planned", rating: 10)),
            .decoded(.entry(
                type: "movie", status: "finished", title: "Unrated new", finishedAt: "2026-01-01T00:00:00Z"
            )),
            .decoded(.entry(type: "book", status: "finished", title: "A book", rating: 8)),
        ]
        let picks = OnboardingModel.importedFavorites(entries)
        #expect(picks.map(\.hit.title) == ["Nine", "A book", "Seven", "Unrated new", "Unrated old"])
        #expect(picks.allSatisfy { $0.saved != nil && $0.status == .finished })
        #expect(picks.first { $0.hit.title == "A book" }?.kind == .book)
    }

    @Test func importedFavoritesAreCappedPerKind() {
        let films = (0 ..< 5).map {
            LibraryEntry.decoded(.entry(type: "movie", status: "finished", title: "Film \($0)"))
        }
        let book = LibraryEntry.decoded(.entry(type: "book", status: "finished", title: "Book"))
        let picks = OnboardingModel.importedFavorites(films + [book], perKind: 2)
        #expect(picks.count(where: { $0.kind == .film }) == 2)
        #expect(picks.count(where: { $0.kind == .book }) == 1)
    }

    // MARK: The import screen's footer

    @Test func theFooterSaysWhereTheImportsStand() throws {
        #expect(ImportProgress([]) == .none)
        #expect(try ImportProgress([.job(state: "failed")]) == .none)
        #expect(try ImportProgress([.job(state: "succeeded"), .job(state: "running")]) == .matching)
        #expect(try ImportProgress([.job(state: "succeeded"), .job(state: "planned")]) == .waiting)
        #expect(try ImportProgress([.job(state: "partial")]) == .landed)
        // A listening history or a capture fills no library.
        #expect(try ImportProgress([.job(state: "running", source: "lastfm")]) == .none)
        #expect(try ImportProgress([.job(state: "planned", source: "capture")]) == .none)

        #expect(ImportProgress.none.continueLabel == "Skip import")
        #expect(ImportProgress.matching.continueLabel == "Continue")
        #expect(ImportProgress.matching.note != nil)
        #expect(ImportProgress.waiting.note != nil)
        #expect(ImportProgress.landed.note == nil)
    }

    // MARK: The first screen, on a later visit

    @Test func theFirstScreenLeadsBackToAnImportAlreadyStarted() throws {
        #expect(StartedImport([]) == nil)
        #expect(try StartedImport([.job(state: "failed")]) == nil)
        #expect(try StartedImport([.job(state: "planned", source: "capture")]) == nil)
        #expect(try StartedImport([.job(state: "planned", source: "lastfm")]) == nil)

        // The one waiting for a yes comes before one matching, and that before one that landed.
        let waiting = try ImportJob.job(state: "planned")
        let jobs = try [ImportJob.job(state: "succeeded"), .job(state: "running"), waiting]
        #expect(StartedImport(jobs)?.id == waiting.id)
        #expect(StartedImport(jobs)?.stands == .waiting)
        #expect(StartedImport(Array(jobs.prefix(2)))?.stands == .matching)
        #expect(StartedImport(Array(jobs.prefix(1)))?.stands == .landed)
        #expect(StartedImport(jobs)?.title == "Your Letterboxd import is ready to review")
    }

    @Test func everyImportSourceIsListedOnce() {
        let groups = [
            HistorySource.screen, HistorySource.books, HistorySource.animeAndManga, HistorySource.anythingElse,
            HistorySource.music,
        ].flatMap(\.self)
        #expect(Set(groups).count == groups.count)
        // `csv` is what `auto` finds, never a source to pick.
        for file in ImportFileSource.allCases where file != .csv {
            #expect(groups.contains(.file(file)))
        }
    }
}

// MARK: Fixtures

/// A model over a stub server: `GET /v1/library/sync` answers with the given entries, and every
/// request is counted by path.
@MainActor
private struct Fixture {
    let transport: StubTransport
    let library: LibraryModel
    let api: Client

    init(entries: [String]) {
        let items = entries.joined(separator: ",")
        transport = StubTransport(libraryJSON: "{\"items\":[\(items)],\"deleted\":[],\"token\":\"t\"}")
        let cache = LibraryCache(
            url: FileManager.default.temporaryDirectory.appendingPathComponent("onboarding-\(UUID().uuidString).json")
        )
        library = LibraryModel(cache: cache)
        api = Client(serverURL: URL(string: "https://aaru.test")!, transport: transport)
    }

    func model(asksAISharing: Bool = false) -> OnboardingModel {
        OnboardingModel(api: api, library: library, asksAISharing: asksAISharing)
    }
}

private final class StubTransport: ClientTransport, @unchecked Sendable {
    private let libraryJSON: String
    private let lock = NSLock()
    private var paths: [String] = []

    init(libraryJSON: String) {
        self.libraryJSON = libraryJSON
    }

    func count(of path: String) -> Int {
        lock.withLock { paths.count { $0 == path } }
    }

    func send(
        _ request: HTTPRequest, body _: HTTPBody?, baseURL _: URL, operationID _: String
    ) async throws -> (HTTPResponse, HTTPBody?) {
        let path = request.path.map { String($0.split(separator: "?").first ?? "") } ?? ""
        lock.withLock { paths.append(path) }
        if path == "/v1/library/sync" {
            var response = HTTPResponse(status: .ok)
            response.headerFields[.contentType] = "application/json"
            return (response, HTTPBody(libraryJSON))
        }
        return (HTTPResponse(status: .noContent), nil)
    }
}

private extension String {
    static func entry(
        type: String, status: String, title: String = "A title", isAnime: Bool = false, inBacklog: Bool = false,
        rating: Double? = nil, finishedAt: String? = nil
    ) -> String {
        let id = UUID().uuidString.lowercased()
        let titleID = UUID().uuidString.lowercased()
        var fields = [
            "\"id\":\"\(id)\"",
            "\"title\":{\"id\":\"\(titleID)\",\"type\":\"\(type)\",\"title\":\"\(title)\","
                + "\"isAnime\":\(isAnime),\"ids\":{\"tmdb\":\"\(titleID)\"}}",
            "\"status\":\"\(status)\"",
            "\"isOwned\":false",
            "\"addedAt\":\"2026-01-01T00:00:00Z\"",
            "\"updatedAt\":\"2026-01-01T00:00:00Z\"",
            "\"inBacklog\":\(inBacklog)",
        ]
        if let rating {
            fields.append("\"rating\":\(rating)")
        }
        if let finishedAt {
            fields.append("\"finishedAt\":\"\(finishedAt)\"")
        }
        return "{\(fields.joined(separator: ","))}"
    }
}

private extension LibraryEntry {
    static func decoded(_ json: String) -> LibraryEntry {
        let decoder = JSONDecoder()
        decoder.dateDecodingStrategy = .iso8601
        // swiftlint:disable:next force_try
        return try! decoder.decode(LibraryEntry.self, from: Data(json.utf8))
    }
}

private extension ImportJob {
    static func job(state: String, source: String = "letterboxd_csv") throws -> ImportJob {
        let json = """
        {"id":"\(UUID().uuidString.lowercased())","source":"\(source)","state":"\(state)",
        "stats":{"created":0,"updated":0,"skipped":0,"unmatched":0},
        "createdAt":"2026-01-01T00:00:00Z","updatedAt":"2026-01-01T00:00:00Z","rowsTotal":0,"rowsMatched":0}
        """
        let decoder = JSONDecoder()
        decoder.dateDecodingStrategy = .iso8601
        return try decoder.decode(ImportJob.self, from: Data(json.utf8))
    }
}
