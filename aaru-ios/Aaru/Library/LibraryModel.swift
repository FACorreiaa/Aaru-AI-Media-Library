import AaruAPI
import Algorithms
import Foundation
import Observation

/// The signed-in user's library: synced from `/v1/library/sync`, cached on disk, filtered here.
@MainActor
@Observable
final class LibraryModel {
    private(set) var rows: [LibraryRow] = []
    private(set) var isSyncing = false
    /// Set when the last sync failed; the cached shelf stays on screen.
    private(set) var syncProblem: String?
    private(set) var hasSynced = false
    /// Goes up whenever the shelf changes (a write here, or a sync that brought anything), so
    /// screens built from other endpoints, like Home, know to refetch.
    private(set) var revision = 0
    /// Items with a Now write in flight (APP-017), so a double tap sends one.
    var nowPending: Set<String> = []
    /// The title just removed from the library (UX-061): Library says so and points to History,
    /// where the removal undoes. Cleared when dismissed.
    var lastRemoval: String?
    /// Called after a write here or a sync that brought changes, so progress (points, streak,
    /// badges) is read again (GAM-001).
    @ObservationIgnored var onWrite: (@MainActor () -> Void)?

    /// Nothing has loaded yet and the first sync failed: show the error, never "empty" (UX-062).
    var firstSyncProblem: String? {
        hasSynced || !rows.isEmpty || isSyncing ? nil : syncProblem
    }

    @ObservationIgnored private var entries: [String: LibraryEntry] = [:]
    @ObservationIgnored private var token: String?
    @ObservationIgnored private var runningSync: Task<Void, Never>?
    /// A sync was asked for mid-sync; the one running may have started before the write it is for.
    @ObservationIgnored private var syncAgain = false
    /// Bumped by `reset()`. A pull or single-row write from before it stores nothing: its answer
    /// belongs to the last account, and cancelling can lose to a response already delivered.
    @ObservationIgnored private(set) var syncGeneration = 0
    @ObservationIgnored private let cache: LibraryCache
    @ObservationIgnored private var knownKeys: Set<String> = []
    /// Progress made here counts toward asking for a rating; a sync never does.
    @ObservationIgnored private let review: ReviewPrompter

    init(cache: LibraryCache = LibraryCache(), review: ReviewPrompter = .shared) {
        self.cache = cache
        self.review = review
        if let snapshot = cache.load() {
            token = snapshot.token
            entries = snapshot.entries.keyed(by: \.id)
            publish()
        }
    }

    func entry(_ id: String) -> LibraryEntry? {
        entries[id]
    }

    func entry(forTitle titleID: String) -> LibraryEntry? {
        entries.values.first { $0.title.id == titleID }
    }

    /// Every entry, in no order: what the first run's history path reads after an import.
    var allEntries: [LibraryEntry] {
        Array(entries.values)
    }

    /// Everything in progress, newest change first: what "Now" is built from.
    var inProgress: [LibraryEntry] {
        entries.values.filter { $0.status == .inProgress }.sorted { $0.updatedAt > $1.updatedAt }
    }

    /// In progress, plus finished titles with a rewatch or reread open: what "Now" lists.
    var inProgressOrRevisiting: [LibraryEntry] {
        entries.values.filter { $0.status == .inProgress || $0.activeRun != nil }
    }

    func rows(kind: MediaKind?, status: LibraryStatus?) -> [LibraryRow] {
        rows.filter { (kind == nil || $0.kind == kind) && (status == nil || $0.status == status) }
    }

    /// How many titles of one kind (every kind for nil) sit in each status: Library's status tabs
    /// (LIB-007). Read from the synced shelf, so each count matches the rows its tab shows.
    func statusCounts(kind: MediaKind?) -> [LibraryStatus: Int] {
        var counts: [LibraryStatus: Int] = [:]
        for row in rows where kind == nil || row.kind == kind {
            counts[row.status, default: 0] += 1
        }
        return counts
    }

    /// Whether a search hit is already in the library, by any shared provider id.
    func contains(_ hit: CatalogHit) -> Bool {
        !knownKeys.isDisjoint(with: hit.ids.keys)
    }

    /// The library's entry for a catalog hit: same type, any shared provider id.
    func entry(matching hit: CatalogHit) -> LibraryEntry? {
        let keys = hit.ids.keys
        guard contains(hit) else { return nil }
        return entries.values.first { $0.title._type == hit._type && !$0.title.ids.keys.isDisjoint(with: keys) }
    }

    /// Pulls what changed since the last sync (everything the first time). A call that arrives
    /// mid-sync gets one more pull and returns once it is done. Unstructured, so a pull owed to
    /// that call does not die with the first caller's cancelled task.
    func sync(api: Client?) async {
        guard let api else { return }
        if let runningSync {
            syncAgain = true
            await runningSync.value
            return
        }
        isSyncing = true
        let generation = syncGeneration
        let run = Task {
            while generation == syncGeneration {
                syncAgain = false
                await pull(api)
                if !syncAgain {
                    break
                }
            }
            // After a reset these belong to the run that started since.
            if generation == syncGeneration {
                isSyncing = false
                runningSync = nil
            }
        }
        runningSync = run
        await run.value
    }

    private func pull(_ api: Client) async {
        let generation = syncGeneration
        do {
            let output = try await api.syncLibrary(query: .init(since: token))
            guard generation == syncGeneration else { return }
            switch output {
            case let .ok(response):
                let changes = try response.body.json
                for entry in changes.items {
                    entries[entry.id] = entry
                }
                for id in changes.deleted {
                    entries[id] = nil
                }
                token = changes.token
                syncProblem = nil
                hasSynced = true
                publish()
                persist()
                if !changes.items.isEmpty || !changes.deleted.isEmpty {
                    revision += 1
                    onWrite?()
                }
            case let .default(_, error):
                syncProblem = (try? error.body.json.message) ?? String(localized: "The library could not be updated.")
            }
        } catch {
            guard generation == syncGeneration else { return }
            syncProblem = rows.isEmpty
                ? String(localized: "Aaru could not reach the server.")
                : String(localized: "Offline. Showing your library from the last sync.")
        }
    }

    /// Adds a catalog hit (Search, Discover) with a starting status. Returns what went wrong, or
    /// nil when the title is in the library.
    func add(_ hit: CatalogHit, status: LibraryStatus, api: Client?) async -> String? {
        await add(
            MediaRef(_type: hit._type, ids: hit.ids, title: hit.title, year: hit.year),
            named: hit.title,
            status: status,
            api: api
        )
    }

    /// Adds a title by reference (a list member not yet in the library, UX-072).
    func add(_ ref: MediaRef, named name: String, status: LibraryStatus, api: Client?) async -> String? {
        guard let api else { return String(localized: "Aaru could not reach the server.") }
        let generation = syncGeneration
        do {
            switch try await api.addLibraryItem(body: .json(.init(mediaRef: ref, status: status))) {
            case let .ok(response):
                let entry = try response.body.json
                // Signed out meanwhile: the next account's shelf and cache stay untouched.
                if generation == syncGeneration {
                    upsert(entry)
                }
                return nil
            case let .default(_, error):
                return (try? error.body.json.message) ?? String(localized: "\(name) could not be added.")
            }
        } catch {
            return String(localized: "Aaru could not reach the server.")
        }
    }

    /// Removes an item from the library (UX-061). The server journals it, so it undoes from
    /// Settings → Your data → History. Returns what went wrong, or nil once it is gone.
    func remove(_ id: String, api: Client?) async -> String? {
        guard let api else { return String(localized: "Aaru could not reach the server.") }
        let name = entries[id]?.title.title ?? String(localized: "The title")
        let generation = syncGeneration
        do {
            switch try await api.deleteLibraryItem(path: .init(id: id)) {
            case .noContent:
                // Signed out meanwhile: the next account's shelf and cache stay untouched.
                guard generation == syncGeneration else { return nil }
                entries[id] = nil
                publish()
                persist()
                revision += 1
                onWrite?()
                lastRemoval = name
                return nil
            case let .default(_, error):
                return (try? error.body.json.message) ?? String(localized: "\(name) was not removed.")
            }
        } catch {
            return String(localized: "\(name) was not removed. Aaru could not reach the server.")
        }
    }

    /// A write the user just made (an add from search, a tick, a status): shown at once, no
    /// refetch. Moving forward counts toward asking for a rating, and a first title finished is a
    /// milestone; a `restore` (an undo putting back what was) is not progress.
    func upsert(_ entry: LibraryEntry, restore: Bool = false) {
        let before = entries[entry.id]
        entries[entry.id] = entry
        if !restore {
            noteProgress(from: before, to: entry)
        }
        publish()
        persist()
        revision += 1
        onWrite?()
    }

    /// Entries just read from another endpoint (`GET /v1/library/watching`). A sync sends an item
    /// when its row changes, and an episode airing changes none, so what the server derives (the
    /// next episode, the backlog) goes stale here without this. Never adds an item, never puts back
    /// one older than a write made here, and leaves `revision` alone: nothing was written.
    func refresh(_ fresh: [LibraryEntry]) {
        var changed = false
        for entry in fresh {
            guard let held = entries[entry.id], held != entry, held.updatedAt <= entry.updatedAt,
                  !nowPending.contains(entry.id)
            else { continue }
            entries[entry.id] = entry
            changed = true
        }
        if changed {
            publish()
            persist()
        }
    }

    func reset() {
        entries = [:]
        token = nil
        hasSynced = false
        syncProblem = nil
        lastRemoval = nil
        syncGeneration += 1
        runningSync?.cancel()
        runningSync = nil
        isSyncing = false
        syncAgain = false
        cache.clear()
        publish()
    }

    /// The rating ask's successes (`ReviewPrompter`): every write that lands here comes from a
    /// tap, so syncs, imports and widget intents never count.
    private func noteProgress(from before: LibraryEntry?, to after: LibraryEntry) {
        if after.status == .finished, before?.status != .finished {
            review.recordSuccess()
            review.recordMilestone(once: "firstFinished")
        } else if Self.progressed(from: before, to: after) {
            review.recordSuccess()
        }
    }

    /// An episode ticked, a page or a chapter further: anything but a step back.
    private static func progressed(from before: LibraryEntry?, to after: LibraryEntry) -> Bool {
        func moved(_ value: (LibraryEntry?) -> Int?) -> Bool {
            (value(after) ?? 0) > (value(before) ?? 0)
        }
        return moved { $0?.progress?.watchedCount }
            || moved { $0?.bookProgress?.page }
            || moved { $0?.mangaProgress?.chapter }
    }

    private func publish() {
        rows = entries.values.map(LibraryRow.init).sorted { $0.updatedAt > $1.updatedAt }
        knownKeys = entries.values.reduce(into: Set<String>()) { $0.formUnion($1.title.ids.keys) }
    }

    private func persist() {
        cache.save(.init(token: token, entries: Array(entries.values)))
    }
}
