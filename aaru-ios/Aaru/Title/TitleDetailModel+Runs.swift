import AaruAPI
import Foundation

// MARK: Rewatch and reread

/// A finished film, show, anime, book or manga watched or read again: one run each. The first
/// watch's ticks and position stay as they were; a show's rewatch ticks its own episodes. Every
/// write is one journaled action the toast can undo.
extension TitleDetailModel {
    var isReadKind: Bool {
        entry.title._type == .book || entry.title._type == .manga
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

    /// The ticks the season map shows: the open rewatch's, or the first watch's.
    var displayedWatched: Set<EpisodeKey> {
        isRewatchingShow ? runWatched : watched
    }

    var completedRuns: [Components.Schemas.LibraryRun] {
        (entry.runs ?? []).filter { $0.finishedAt != nil }
    }

    /// What the server answered a run write: the item and its action, or why not.
    private enum RunAnswer {
        case saved(LibraryEntry, action: String?)
        case refused(String?)
    }

    /// Whether a rewatch or reread can start: the server's rule (LIB-008), which includes a show
    /// caught up with more to come. An answer without the flag goes by the status.
    var canRevisit: Bool {
        entry.canRevisit ?? (entry.status == .finished && entry.title._type != .album)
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
    func toggleRunEpisode(_ key: EpisodeKey, runID: String, api: Client) async {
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

    func markRunSeasonWatched(_ season: Int, runID: String, api: Client) async {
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
