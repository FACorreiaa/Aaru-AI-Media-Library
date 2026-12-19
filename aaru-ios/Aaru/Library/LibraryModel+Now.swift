import AaruAPI
import Foundation

/// One card in "Now" (APP-017): the entry, how far along it is, and the next step.
struct NowItem: Identifiable {
    let entry: LibraryEntry
    let kind: MediaKind
    /// 0…1 when the share done is known: episodes watched of aired, or a book's percent.
    let done: Double?
    let label: String
    /// The next episode to tick, for shows and anime.
    let next: Components.Schemas.EpisodeRef?

    var id: String {
        entry.id
    }

    init(_ entry: LibraryEntry) {
        let kind = MediaKind(type: entry.title._type, isAnime: entry.title.isAnime)
        if let active = entry.activeRun {
            self = Self.revisiting(entry, active, kind: kind)
            return
        }
        self.entry = entry
        self.kind = kind
        if let progress = entry.progress, progress.airedCount > 0 {
            done = min(1, Double(progress.watchedCount) / Double(progress.airedCount))
            label = String(localized: "\(String(progress.watchedCount)) of \(String(progress.airedCount)) episodes")
            next = progress.nextEpisode
        } else if kind == .manga {
            let chapter = entry.mangaProgress?.chapter
            done = chapter.flatMap { read in entry.title.chapterCount.map { min(1, Double(read) / Double($0)) } }
            label = entry.mangaProgressLabel ?? String(localized: "Just started")
            next = nil
        } else if let percent = entry.bookProgress?.percent {
            done = min(1, percent / 100)
            label = "\(Int(percent.rounded()))%"
            next = nil
        } else if let page = entry.bookProgress?.page {
            let pages = entry.title.pageCount
            done = pages.map { min(1, Double(page) / Double($0)) }
            label = pages.map { String(localized: "Page \(String(page)) of \(String($0))") }
                ?? String(localized: "Page \(String(page))")
            next = nil
        } else {
            done = nil
            switch kind {
            case .book:
                label = entry.title.pageCount.map { String(localized: "\(String($0)) pages") }
                    ?? String(localized: "Just started")
            case .music: label = String(localized: "Listening")
            default: label = String(localized: "Watching")
            }
            next = nil
        }
    }

    /// An open rewatch or reread (LIB-008): read from the run, never the first watch.
    private static func revisiting(
        _ entry: LibraryEntry,
        _ run: Components.Schemas.LibraryRunSummary,
        kind: MediaKind
    ) -> NowItem {
        if let progress = run.progress, progress.airedCount > 0 {
            let watched = String(progress.watchedCount)
            let aired = String(progress.airedCount)
            return NowItem(
                entry: entry, kind: kind,
                done: min(1, Double(progress.watchedCount) / Double(progress.airedCount)),
                label: String(localized: "Rewatching · \(watched) of \(aired) episodes"),
                next: progress.nextEpisode
            )
        }
        if kind == .book || kind == .manga {
            return rereading(entry, run, kind: kind)
        }
        return NowItem(entry: entry, kind: kind, done: nil, label: String(localized: "Rewatching"), next: nil)
    }

    /// A reread's page, percent or chapter.
    private static func rereading(
        _ entry: LibraryEntry,
        _ run: Components.Schemas.LibraryRunSummary,
        kind: MediaKind
    ) -> NowItem {
        if kind == .manga, let chapter = run.mangaProgress?.chapter {
            guard let total = entry.title.chapterCount else {
                return NowItem(
                    entry: entry,
                    kind: kind,
                    done: nil,
                    label: String(localized: "Rereading · Ch \(String(chapter))"),
                    next: nil
                )
            }
            return NowItem(
                entry: entry, kind: kind,
                done: min(1, Double(chapter) / Double(total)),
                label: String(localized: "Rereading · Ch \(String(chapter)) of \(String(total))"),
                next: nil
            )
        }
        if let percent = run.bookProgress?.percent {
            return NowItem(
                entry: entry,
                kind: kind,
                done: min(1, percent / 100),
                label: String(localized: "Rereading · \(Int(percent.rounded()))%"),
                next: nil
            )
        }
        if let page = run.bookProgress?.page {
            guard let pages = entry.title.pageCount else {
                return NowItem(
                    entry: entry,
                    kind: kind,
                    done: nil,
                    label: String(localized: "Rereading · Page \(String(page))"),
                    next: nil
                )
            }
            return NowItem(
                entry: entry, kind: kind,
                done: min(1, Double(page) / Double(pages)),
                label: String(localized: "Rereading · Page \(String(page)) of \(String(pages))"),
                next: nil
            )
        }
        return NowItem(entry: entry, kind: kind, done: nil, label: String(localized: "Rereading"), next: nil)
    }

    private init(
        entry: LibraryEntry, kind: MediaKind, done: Double?, label: String, next: Components.Schemas.EpisodeRef?
    ) {
        self.entry = entry
        self.kind = kind
        self.done = done
        self.label = label
        self.next = next
    }
}

/// What one Now write came back with: a problem to show, or the journaled action
/// (`/v1/actions/{id}/undo`) an Undo takes back. Both nil when nothing was sent or nothing changed.
struct NowWrite {
    var problem: String?
    var action: String?
}

/// One of Now's groups, and the page "Show all" opens (APP-018).
enum NowGroupID: String, CaseIterable, Hashable {
    case watching, reading, listening

    var title: String {
        switch self {
        case .watching: String(localized: "Watching")
        case .reading: String(localized: "Reading")
        case .listening: String(localized: "Listening")
        }
    }

    var kinds: [MediaKind] {
        switch self {
        case .watching: [.film, .show, .anime]
        case .reading: [.book, .manga]
        case .listening: [.music]
        }
    }
}

/// "Watching" or "Reading", with its cards. Anime in the backlog are counted, not listed.
struct NowGroup: Identifiable {
    let id: NowGroupID
    let items: [NowItem]
    let backlogCount: Int

    var title: String {
        id.title
    }
}

/// How a Now group's page orders its titles (APP-018).
enum NowSort: String, CaseIterable, Identifiable {
    case recent, airsNext, title

    var id: String {
        rawValue
    }

    func label(for group: NowGroupID) -> String {
        switch self {
        case .recent:
            if group == .watching {
                String(localized: "Recently watched")
            } else {
                String(localized: "Recent")
            }
        case .airsNext: String(localized: "Airs next")
        case .title: String(localized: "A–Z")
        }
    }
}

extension LibraryEntry {
    /// When the user last moved it: their newest tick in Aaru, else the item's last change.
    var recentAt: Date {
        lastWatchedAt ?? updatedAt
    }
}

extension LibraryModel {
    /// In-progress items and active rewatches/rereads of a kind (or all), newest activity first.
    private func nowItems(kind: MediaKind?) -> [NowItem] {
        inProgressOrRevisiting
            .sorted { $0.recentAt > $1.recentAt }
            .map(NowItem.init)
            .filter { kind == nil || $0.kind == kind }
    }

    /// In-progress items grouped as the user would say it, newest first; a chosen kind keeps only
    /// that kind, and empty groups are left out. Anime the user never touched in Aaru (the
    /// server's `inBacklog`) wait on the Watching page instead.
    func nowGroups(kind: MediaKind?) -> [NowGroup] {
        let items = nowItems(kind: kind)
        return NowGroupID.allCases.map { group in
            let all = items.filter { group.kinds.contains($0.kind) }
            let active = all.filter { !$0.entry.inBacklog }
            return NowGroup(id: group, items: active, backlogCount: all.count - active.count)
        }
        .filter { !$0.items.isEmpty || $0.backlogCount > 0 }
    }

    /// One group's page: what the user keeps up with, and the anime backlog apart.
    func groupItems(_ group: NowGroupID, kind: MediaKind?) -> (active: [NowItem], backlog: [NowItem]) {
        let all = nowItems(kind: kind).filter { group.kinds.contains($0.kind) }
        return (all.filter { !$0.entry.inBacklog }, all.filter(\.entry.inBacklog))
    }

    /// Runs a card's or row's next step: a problem to show, or the action Undo takes back.
    func perform(_ action: NowAction, on item: NowItem, api: Client?) async -> NowWrite {
        switch action {
        case .tickNext: await tickNext(item, api: api)
        case let .page(page): await setPage(page, of: item, api: api)
        case let .chapter(chapter): await setChapter(chapter, of: item, api: api)
        case .finish: await finish(item, api: api)
        }
    }

    /// Ticks the next episode (into the active rewatch run when rewatching).
    func tickNext(_ item: NowItem, api: Client?) async -> NowWrite {
        guard let next = item.next else { return NowWrite() }
        if let active = item.entry.activeRun {
            return await write(item, api: api) { client in
                switch try await client.setRunEpisodeWatched(
                    path: .init(id: item.entry.id, runId: active.id, season: next.season, episode: next.number),
                    body: .json(.init(watched: true))
                ) {
                case let .ok(response): return try .success(response.body.json, action: response.headers.aaruAction)
                case let .default(_, error):
                    return .failure((try? error.body.json.message) ?? String(localized: "That episode was not saved."))
                }
            }
        }
        return await write(item, api: api) { client in
            switch try await client.setEpisodeWatched(
                path: .init(id: item.entry.id, season: next.season, episode: next.number),
                body: .json(.init(watched: true))
            ) {
            case let .ok(response): return try .success(response.body.json, action: response.headers.aaruAction)
            case let .default(
                _,
                error
            ): return .failure((try? error.body.json.message) ?? String(localized: "That episode was not saved."))
            }
        }
    }

    func setPage(_ page: Int, of item: NowItem, api: Client?) async -> NowWrite {
        if let active = item.entry.activeRun {
            return await patchRun(item, runID: active.id, .init(bookPage: page), api: api)
        }
        return await patch(item, .init(bookPage: page), api: api)
    }

    func setChapter(_ chapter: Int, of item: NowItem, api: Client?) async -> NowWrite {
        if let active = item.entry.activeRun {
            return await patchRun(item, runID: active.id, .init(mangaChapter: chapter), api: api)
        }
        return await patch(item, .init(mangaChapter: chapter), api: api)
    }

    func finish(_ item: NowItem, api: Client?) async -> NowWrite {
        if let active = item.entry.activeRun {
            return await patchRun(item, runID: active.id, .init(finished: true), api: api)
        }
        return await patch(item, .init(status: .finished), api: api)
    }

    private func patchRun(
        _ item: NowItem,
        runID: String,
        _ body: Components.Schemas.LibraryRunPatch,
        api: Client?
    ) async -> NowWrite {
        await write(item, api: api) { client in
            switch try await client.updateLibraryRun(
                path: .init(id: item.entry.id, runId: runID),
                body: .json(body)
            ) {
            case let .ok(response): return try .success(response.body.json, action: response.headers.aaruAction)
            case let .default(_, error):
                return .failure((try? error.body.json.message) ?? String(localized: "That change was not saved."))
            }
        }
    }

    private func patch(
        _ item: NowItem,
        _ body: Components.Schemas.LibraryItemPatch,
        api: Client?
    ) async -> NowWrite {
        await write(item, api: api) { client in
            switch try await client.updateLibraryItem(path: .init(id: item.entry.id), body: .json(body)) {
            case let .ok(response): return try .success(response.body.json, action: response.headers.aaruAction)
            case let .default(_, error):
                return .failure((try? error.body.json.message) ?? String(localized: "That change was not saved."))
            }
        }
    }

    private enum Outcome {
        case success(LibraryEntry, action: String?)
        case failure(String)
    }

    /// One write per item at a time; the server's entry replaces the shelf's.
    private func write(
        _ item: NowItem,
        api: Client?,
        _ send: (Client) async throws -> Outcome
    ) async -> NowWrite {
        guard let api else { return NowWrite(problem: String(localized: "Aaru could not reach the server.")) }
        guard !nowPending.contains(item.id) else { return NowWrite() }
        nowPending.insert(item.id)
        defer { nowPending.remove(item.id) }
        do {
            switch try await send(api) {
            case .success(var entry, let action):
                entry.watchedEpisodes = nil
                upsert(entry)
                return NowWrite(action: action)
            case let .failure(message):
                return NowWrite(problem: message)
            }
        } catch {
            return NowWrite(problem: String(localized: "Aaru could not reach the server."))
        }
    }
}
