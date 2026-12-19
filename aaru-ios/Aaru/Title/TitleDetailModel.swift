import AaruAPI
import AaruCore
import Foundation
import Observation

typealias TitleDetail = Components.Schemas.TitleDetail
typealias LibraryItemPatch = Components.Schemas.LibraryItemPatch
typealias Episode = Components.Schemas.Episode

struct EpisodeKey: Hashable, Comparable, Identifiable {
    let season: Int
    let number: Int

    init(season: Int, number: Int) {
        self.season = season
        self.number = number
    }

    init(_ episode: Episode) {
        self.init(season: episode.season, number: episode.number)
    }

    var id: Self {
        self
    }

    static func < (lhs: Self, rhs: Self) -> Bool {
        (lhs.season, lhs.number) < (rhs.season, rhs.number)
    }
}

/// APP-005: one library item and its title. Every write is optimistic, reconciles with the
/// server's answer, and rolls back visibly when the server says no.
@MainActor
@Observable
final class TitleDetailModel {
    private(set) var entry: LibraryEntry
    private(set) var title: TitleDetail?
    private(set) var watched: Set<EpisodeKey> = []
    private(set) var runWatched: Set<EpisodeKey> = []
    var viewingOriginal = false
    private(set) var pending: Set<EpisodeKey> = []
    private(set) var isSaving = false
    private(set) var runBusy = false
    /// `GET /v1/titles/{id}` failed, so there are no seasons to show. Cleared by the next `load()`.
    private(set) var loadFailed = false
    /// The last write that failed and was rolled back. Shown until the next action.
    var problem: String?
    /// Counts the times a tap on this page made the title finished, as the server confirmed it:
    /// the page opens "From here" on each (GRAPH-005). A load or an undo never counts.
    private(set) var finishes = 0

    @ObservationIgnored let api: Client?
    @ObservationIgnored private let library: LibraryModel
    /// The undo toast, from the view's environment. Nil in previews.
    @ObservationIgnored var toasts: ToastCenter?
    /// The status the server last confirmed, so an optimistic change is not mistaken for it.
    @ObservationIgnored private var confirmedStatus: Components.Schemas.LibraryStatus

    /// `title` is for previews: the detail already loaded, nothing to fetch.
    init(entry: LibraryEntry, api: Client?, library: LibraryModel, title: TitleDetail? = nil) {
        self.entry = entry
        confirmedStatus = entry.status
        self.api = api
        self.library = library
        self.title = title
    }

    var isShow: Bool {
        entry.title._type == .show
    }

    var isReadKind: Bool {
        entry.title._type == .book || entry.title._type == .manga
    }

    var revisitNoun: String {
        isReadKind ? String(localized: "reread") : String(localized: "rewatch")
    }

    var revisitCountLabel: String? {
        guard let count = entry.revisitCount, count > 0 else { return nil }
        return isReadKind
            ? String(localized: "Read \(String(count + 1))×")
            : String(localized: "Watched \(String(count + 1))×")
    }

    var isRewatchingShow: Bool {
        isShow && entry.activeRun != nil && !viewingOriginal
    }

    var displayedWatched: Set<EpisodeKey> {
        isRewatchingShow ? runWatched : watched
    }

    var completedRuns: [Components.Schemas.LibraryRun] {
        (entry.runs ?? []).filter { $0.finishedAt != nil }
    }

    func load() async {
        guard let api else { return }
        loadFailed = false
        async let item = api.getLibraryItem(path: .init(id: entry.id))
        async let detail = api.getTitle(path: .init(id: entry.title.id))
        do {
            if case let .ok(response) = try await item {
                try apply(response.body.json)
            }
        } catch {
            problem = String(localized: "Aaru could not reach the server.")
        }
        // Without the title there is nothing to tick: say so instead of spinning.
        do {
            if case let .ok(response) = try await detail {
                title = try response.body.json
            } else {
                loadFailed = title == nil
            }
        } catch {
            loadFailed = title == nil
        }
    }

    // MARK: Seasons

    /// Seasons in order, specials (season 0) last.
    var orderedSeasons: [Components.Schemas.Season] {
        (title?.seasons ?? []).sorted {
            ($0.number == 0 ? Int.max : $0.number) < ($1.number == 0 ? Int.max : $1.number)
        }
    }

    /// The first aired episode not yet watched, specials aside. Nil when caught up.
    var nextEpisode: EpisodeKey? {
        let now = Date()
        let activeWatched = displayedWatched
        return orderedSeasons.filter { $0.number > 0 }.flatMap(\.episodes)
            .first { ($0.airsAt ?? .distantPast) <= now && !activeWatched.contains(EpisodeKey($0)) }
            .map(EpisodeKey.init)
    }

    func episode(_ key: EpisodeKey) -> Episode? {
        title?.seasons?.first { $0.number == key.season }?.episodes.first { $0.number == key.number }
    }

    /// The episode `offset` steps away in season-map order, or nil past either end.
    func episode(_ key: EpisodeKey, offset: Int) -> EpisodeKey? {
        let keys = orderedSeasons.flatMap(\.episodes).map(EpisodeKey.init)
        guard let index = keys.firstIndex(of: key), keys.indices.contains(index + offset) else { return nil }
        return keys[index + offset]
    }

    /// Unaired episodes cannot be ticked; one already ticked can still be unticked.
    func canToggle(_ episode: Episode) -> Bool {
        hasAired(episode) || displayedWatched.contains(EpisodeKey(episode))
    }

    func hasAired(_ episode: Episode) -> Bool {
        (episode.airsAt ?? .distantPast) <= Date()
    }

    // MARK: Episodes

    func toggle(_ key: EpisodeKey) async {
        guard let api, !pending.contains(key) else { return }
        if isRewatchingShow, let active = entry.activeRun {
            await toggleRunEpisode(key, runID: active.id, api: api)
            return
        }
        let watch = !watched.contains(key)
        problem = nil
        // Optimistic: the tick moves now; the server's answer decides.
        if watch {
            watched.insert(key)
        } else {
            watched.remove(key)
        }
        pending.insert(key)
        defer { pending.remove(key) }
        do {
            let output = try await api.setEpisodeWatched(
                path: .init(id: entry.id, season: key.season, episode: key.number),
                body: .json(.init(watched: watch))
            )
            switch output {
            case let .ok(response):
                try commit(response.body.json)
                // The widgets' up next and week follow every tick (WID-001).
                Task { try? await WidgetSync.refresh(api: api) }
                #if os(iOS)
                    if watch {
                        await NowWatching.episodeWatched(
                            libraryItemId: entry.id, season: key.season, episode: key.number
                        )
                    }
                #endif
            case let .default(_, error):
                rollback(key, to: !watch, message: (try? error.body.json.message))
            }
        } catch {
            rollback(key, to: !watch, message: nil)
        }
    }

    #if os(iOS)
        /// Starts the "Now watching" Live Activity for one episode (WID-005).
        func startWatching(_ episode: Components.Schemas.Episode) async {
            problem = await NowWatchingStart.start(NowWatchingAttributes(
                libraryItemId: entry.id, title: entry.title.title, season: episode.season, episode: episode.number,
                episodeName: episode.name, posterURL: entry.title.posterUrl,
                runtimeMinutes: NowWatchingStart.runtime(episode.runtimeMinutes ?? title?.runtimeMinutes)
            ))
        }
    #endif

    func markSeasonWatched(_ season: Int) async {
        guard let api else { return }
        if isRewatchingShow, let active = entry.activeRun {
            await markRunSeasonWatched(season, runID: active.id, api: api)
            return
        }
        let before = watched
        let aired = airedEpisodes(in: season)
        problem = nil
        watched.formUnion(aired)
        pending.formUnion(aired)
        defer { pending.subtract(aired) }
        do {
            switch try await api.markSeasonWatched(path: .init(id: entry.id, season: season)) {
            case let .ok(response):
                try commit(response.body.json)
                #if os(iOS)
                    await NowWatching.seasonWatched(libraryItemId: entry.id, season: season)
                #endif
            case let .default(_, error):
                watched = before
                problem = (try? error.body.json.message) ??
                    String(localized: "Season \(String(season)) could not be marked. Try again.")
            }
        } catch {
            watched = before
            problem =
                String(localized: "Season \(String(season)) could not be marked. Aaru could not reach the server.")
        }
    }

    /// PROG-005: Watched on a show ticks every aired episode as one action, which the toast can
    /// undo. Any show with an aired episode becomes Watched; the server moves a running one back to
    /// Watching when its next episode airs (owner, 2026-10-30). The picker settles on its answer.
    func markShowWatched() async {
        let before = (entry, watched)
        let aired = Set(
            orderedSeasons.filter { $0.number > 0 }.flatMap(\.episodes).filter(hasAired)
                .map(EpisodeKey.init)
        )
        problem = nil
        watched.formUnion(aired)
        if !aired.isEmpty {
            entry.status = .finished
        }
        pending.formUnion(aired)
        isSaving = true
        defer {
            pending.subtract(aired)
            isSaving = false
        }
        switch await library.markShowWatched(entry.id, api: api) {
        case let .success(result):
            apply(result.entry, byTap: true)
            // The toast can outlive this page: the undo runs either way, the reload only while open.
            toasts?.showWatched(result) { [weak self, library, api] actionID in
                let problem = await library.undo(actionID, api: api)
                if problem == nil {
                    await self?.load()
                }
                return problem
            }
        case let .failure(failure):
            (entry, watched) = before
            problem = failure.message
        }
    }

    /// "Caught up · next Oct 30": a running show with every aired episode watched, and its next
    /// air date when the catalog has one. Nil for anything else.
    var caughtUpLine: String? {
        guard isShow, entry.status != .finished, let progress = entry.progress, progress.airedCount > 0,
              progress.watchedCount >= progress.airedCount
        else { return nil }
        if let status = title?.status, status == .ended || status == .canceled {
            return nil
        }
        let now = Date()
        let next = orderedSeasons.filter { $0.number > 0 }.flatMap(\.episodes)
            .filter { ($0.airsAt ?? .distantPast) > now }
            .min { ($0.airsAt ?? .distantFuture) < ($1.airsAt ?? .distantFuture) }
        guard let next, let airsAt = next.airsAt else { return String(localized: "Caught up") }
        // A date-only air date is midnight UTC of that date, so it is read in UTC.
        var style = Date.FormatStyle.dateTime.month(.abbreviated).day()
        if !next.airTimeKnown {
            style.timeZone = .gmt
        }
        return String(localized: "Caught up · next \(airsAt.formatted(style))")
    }

    func airedEpisodes(in season: Int) -> Set<EpisodeKey> {
        let now = Date()
        let episodes = title?.seasons?.first { $0.number == season }?.episodes ?? []
        return Set(episodes.filter { ($0.airsAt ?? .distantPast) <= now }.map(EpisodeKey.init))
    }

    // MARK: Item fields

    func update(_ patch: LibraryItemPatch, optimistic: (inout LibraryEntry) -> Void) async {
        guard let api else { return }
        // A show set to Watched goes through the whole-show mark, so it gets an action to undo.
        if isShow, patch.status == .finished, entry.status != .finished {
            await markShowWatched()
            return
        }
        let before = entry
        problem = nil
        optimistic(&entry)
        isSaving = true
        defer { isSaving = false }
        do {
            switch try await api.updateLibraryItem(path: .init(id: entry.id), body: .json(patch)) {
            case let .ok(response):
                try commit(response.body.json)
                // An album moving in or out of Listening changes the Listening widget (MUS-001).
                if patch.status != nil, entry.title._type == .album {
                    Task { try? await WidgetSync.refresh(api: api) }
                }
            case let .default(_, error):
                entry = before
                problem = (try? error.body.json.message) ?? String(localized: "That change was not saved.")
            }
        } catch {
            entry = before
            problem = String(localized: "That change was not saved. Aaru could not reach the server.")
        }
    }

    /// Removes the item from the library (UX-061). The server journals it, so History can undo
    /// it. False, with `problem` set, when the server said no.
    func remove() async -> Bool {
        problem = nil
        if let failure = await library.remove(entry.id, api: api) {
            problem = failure
            return false
        }
        return true
    }

    // MARK: Reconcile

    /// The server's answer is the truth: it replaces the optimistic state and the shelf's row.
    private func commit(_ response: LibraryEntry) {
        apply(response, byTap: true)
        var forShelf = response
        forShelf.watchedEpisodes = nil
        forShelf.runs = nil
        library.upsert(forShelf)
    }

    private func apply(_ response: LibraryEntry, byTap: Bool = false) {
        noteStatus(response.status, byTap: byTap)
        entry = response
        if let episodes = response.watchedEpisodes {
            watched = Set(episodes.map { EpisodeKey(season: $0.season, number: $0.number) })
        }
        // The active rewatch's ticks come with the item's runs; with no run open, the page shows
        // the first watch again.
        if let active = response.activeRun {
            if let run = response.runs?.first(where: { $0.id == active.id }) {
                runWatched = Set((run.watchedEpisodes ?? []).map { EpisodeKey(season: $0.season, number: $0.number) })
            }
        } else {
            runWatched = []
            viewingOriginal = false
        }
    }

    private func rollback(_ key: EpisodeKey, to wasWatched: Bool, message: String?) {
        if wasWatched {
            watched.insert(key)
        } else {
            watched.remove(key)
        }
        let code = EpisodeCode.short(season: key.season, number: key.number)
        problem = message ?? String(localized: "\(code) was not saved. Aaru could not reach the server.")
    }
}

// MARK: Rewatch and reread

/// A finished film, show, anime, book or manga watched or read again: one run each. The first
/// watch's ticks and position stay as they were; a show's rewatch ticks its own episodes. Every
/// write is one journaled action the toast can undo.
extension TitleDetailModel {
    /// What the server answered a run write: the item and its action, or why not.
    private enum RunAnswer {
        case saved(LibraryEntry, action: String?)
        case refused(String?)
    }

    /// A finished title that is not an album can be watched or read again.
    var canRevisit: Bool {
        entry.status == .finished && entry.title._type != .album
    }

    /// A film is logged in one tap; shows, anime, books and manga can run over days.
    var canStartRun: Bool {
        canRevisit && entry.title._type != .movie && entry.activeRun == nil
    }

    func startRun(log: Bool) async {
        let name = entry.title.title
        let message = isReadKind
            ? (log ? String(localized: "Logged a reread of \(name)") : String(localized: "Started rereading \(name)"))
            : (log ? String(localized: "Logged a rewatch of \(name)") : String(localized: "Started rewatching \(name)"))
        await runWrite(message) { [entry] api in
            switch try await api.startLibraryRun(
                path: .init(id: entry.id), body: .json(.init(mode: log ? .log : .start))
            ) {
            case let .ok(response): try .saved(response.body.json, action: response.headers.aaruAction)
            case let .default(_, error): .refused(try? error.body.json.message)
            }
        }
    }

    func finishRun() async {
        guard let active = entry.activeRun else { return }
        let name = entry.title.title
        let message = isReadKind
            ? String(localized: "Finished rereading \(name)") : String(localized: "Finished rewatching \(name)")
        await patchRun(active.id, .init(finished: true), message: message)
    }

    func saveRunPage(_ page: Int) async {
        guard let active = entry.activeRun else { return }
        await patchRun(active.id, .init(bookPage: page), message: nil)
    }

    func saveRunChapter(_ chapter: Int) async {
        guard let active = entry.activeRun else { return }
        await patchRun(active.id, .init(mangaChapter: chapter), message: nil)
    }

    /// Cancels the open run, or removes one from the history. Undo puts it back, ticks and all.
    func deleteRun(_ runID: String) async {
        let name = entry.title.title
        let open = entry.activeRun?.id == runID
        let message = switch (isReadKind, open) {
        case (true, true): String(localized: "Stopped rereading \(name)")
        case (false, true): String(localized: "Stopped rewatching \(name)")
        case (true, false): String(localized: "Removed a reread of \(name)")
        case (false, false): String(localized: "Removed a rewatch of \(name)")
        }
        await runWrite(message) { [entry] api in
            switch try await api.deleteLibraryRun(path: .init(id: entry.id, runId: runID)) {
            case let .ok(response): try .saved(response.body.json, action: response.headers.aaruAction)
            case let .default(_, error): .refused(try? error.body.json.message)
            }
        }
    }

    /// Every aired episode rewatched and the run finished, as one action.
    func markRunShowWatched() async {
        guard let active = entry.activeRun else { return }
        let message = String(localized: "Finished rewatching \(entry.title.title)")
        await runWrite(message) { [entry] api in
            switch try await api.markRunShowWatched(path: .init(id: entry.id, runId: active.id)) {
            case let .ok(response):
                let result = try response.body.json
                return .saved(result.entry, action: result.action?.id)
            case let .default(_, error):
                return .refused(try? error.body.json.message)
            }
        }
    }

    private func patchRun(_ runID: String, _ patch: Components.Schemas.LibraryRunPatch, message: String?) async {
        await runWrite(message) { [entry] api in
            switch try await api.updateLibraryRun(path: .init(id: entry.id, runId: runID), body: .json(patch)) {
            case let .ok(response): try .saved(response.body.json, action: response.headers.aaruAction)
            case let .default(_, error): .refused(try? error.body.json.message)
            }
        }
    }

    /// One run write: busy while it runs, the server's answer applied, the toast's undo offered
    /// when there is a message to show.
    private func runWrite(_ message: String?, _ call: (Client) async throws -> RunAnswer) async {
        guard let api, !runBusy else { return }
        problem = nil
        runBusy = true
        defer { runBusy = false }
        do {
            switch try await call(api) {
            case let .saved(response, action):
                commit(response)
                if let message, let action {
                    offerUndo(message, action: action)
                }
            case let .refused(message):
                problem = message ?? String(localized: "That change was not saved.")
            }
        } catch {
            problem = String(localized: "That change was not saved. Aaru could not reach the server.")
        }
    }

    private func offerUndo(_ message: String, action: String) {
        toasts?.show(message) { [weak self, library, api] in
            let problem = await library.undo(action, api: api)
            if problem == nil {
                await self?.load()
            }
            return problem
        }
    }

    /// One episode ticked or unticked in the open rewatch. Ticking the last aired one finishes
    /// the run on the server, in the same action: the toast says so and can undo both.
    private func toggleRunEpisode(_ key: EpisodeKey, runID: String, api: Client) async {
        let watch = !runWatched.contains(key)
        problem = nil
        if watch {
            runWatched.insert(key)
        } else {
            runWatched.remove(key)
        }
        pending.insert(key)
        defer { pending.remove(key) }
        do {
            switch try await api.setRunEpisodeWatched(
                path: .init(id: entry.id, runId: runID, season: key.season, episode: key.number),
                body: .json(.init(watched: watch))
            ) {
            case let .ok(response):
                try commit(response.body.json)
                noteRunFinished(action: response.headers.aaruAction)
            case let .default(_, error):
                rollbackRun(key, to: !watch, message: try? error.body.json.message)
            }
        } catch {
            rollbackRun(key, to: !watch, message: nil)
        }
    }

    private func markRunSeasonWatched(_ season: Int, runID: String, api: Client) async {
        let before = runWatched
        let aired = airedEpisodes(in: season)
        problem = nil
        runWatched.formUnion(aired)
        pending.formUnion(aired)
        defer { pending.subtract(aired) }
        do {
            switch try await api.markRunSeasonWatched(path: .init(id: entry.id, runId: runID, season: season)) {
            case let .ok(response):
                try commit(response.body.json)
                noteRunFinished(action: response.headers.aaruAction)
            case let .default(_, error):
                runWatched = before
                problem = (try? error.body.json.message) ??
                    String(localized: "Season \(String(season)) could not be marked. Try again.")
            }
        } catch {
            runWatched = before
            problem =
                String(localized: "Season \(String(season)) could not be marked. Aaru could not reach the server.")
        }
    }

    /// A tick that closed the rewatch says so, with the undo for the tick and the finish together.
    private func noteRunFinished(action: String?) {
        guard entry.activeRun == nil, let action else { return }
        offerUndo(String(localized: "Finished rewatching \(entry.title.title)"), action: action)
    }

    private func rollbackRun(_ key: EpisodeKey, to wasWatched: Bool, message: String?) {
        if wasWatched {
            runWatched.insert(key)
        } else {
            runWatched.remove(key)
        }
        let code = EpisodeCode.short(season: key.season, number: key.number)
        problem = message ?? String(localized: "\(code) was not saved. Aaru could not reach the server.")
    }
}

private extension TitleDetailModel {
    /// Remembers the status the server confirmed, and counts a tap that made the title finished.
    func noteStatus(_ status: LibraryStatus, byTap: Bool) {
        if byTap, status == .finished, confirmedStatus != .finished {
            finishes += 1
        }
        confirmedStatus = status
    }
}
