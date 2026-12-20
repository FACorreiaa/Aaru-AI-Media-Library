import AaruAPI
import AaruCore
import Foundation

// ONB-001's history path ("Bring your history instead", DESIGN.md §0a): after the import, the
// favorites and the alert sample come from what the library holds.

extension OnboardingPick {
    /// A title already in the library, as the history path's favorites and alerts read it: saved,
    /// with the status the library has.
    init(entry: LibraryEntry) {
        let title = entry.title
        hit = CatalogHit(
            _type: title._type, title: title.title, originalTitle: title.originalTitle, year: title.year,
            posterUrl: title.posterUrl, byline: title.byline, isAnime: title.isAnime, ids: title.ids,
            libraryItemId: entry.id
        )
        kind = OnboardingKind(MediaKind(type: title._type, isAnime: title.isAnime))
        status = entry.status
        saved = Saved(titleID: title.id, libraryItemID: entry.id)
    }
}

extension OnboardingModel {
    /// Reads the library again for the history path, after the import screen. A sync first, so a
    /// plan approved anywhere (Home, another device) is counted; then the library holds what the
    /// imports brought.
    func readLibrary() async {
        isReadingLibrary = true
        defer { isReadingLibrary = false }
        await libraryModel.sync(api: api)
        let entries = libraryModel.allEntries
        library = entries.map {
            Onboarding.Pick(
                kind: OnboardingKind(MediaKind(type: $0.title._type, isAnime: $0.title.isAnime)),
                status: Onboarding.coreStatus($0.status)
            )
        }
        libraryFavorites = Self.importedFavorites(entries)
    }

    /// The most titles of one kind the favorites screen offers on the history path.
    static let importedFavoritesPerKind = 30

    /// The finished titles the favorites screen offers: the saved picks, or on the history path
    /// the library's, highest rated first, then the most recently finished, a few dozen a kind.
    var favoriteCandidates: [OnboardingPick] {
        switch path {
        case .picks:
            livePicks.filter { $0.status == .finished && $0.saved != nil }
        case .history:
            libraryFavorites
        }
    }

    /// An import's finished titles, best first: rated before unrated and higher before lower,
    /// then the most recently finished, then by name. `updatedAt` says nothing right after an
    /// import, so it is not used. At most `perKind` of each kind.
    static func importedFavorites(_ entries: [LibraryEntry], perKind: Int = importedFavoritesPerKind)
        -> [OnboardingPick]
    {
        let ranked = entries.filter { $0.status == .finished }.sorted { lhs, rhs in
            switch (lhs.rating, rhs.rating) {
            case let (left?, right?) where left != right: return left > right
            case (.some, nil): return true
            case (nil, .some): return false
            default: break
            }
            switch (lhs.finishedAt, rhs.finishedAt) {
            case let (left?, right?) where left != right: return left > right
            case (.some, nil): return true
            case (nil, .some): return false
            default: break
            }
            return lhs.title.title.localizedStandardCompare(rhs.title.title) == .orderedAscending
        }
        var counts: [OnboardingKind: Int] = [:]
        return ranked.map(OnboardingPick.init(entry:)).filter { pick in
            counts[pick.kind, default: 0] += 1
            return counts[pick.kind, default: 0] <= perKind
        }
    }

    /// A show or anime saved as Watching: the sample on the alerts screen. On the history path,
    /// one in the library, a show the user is following before an anime left in the backlog.
    var sampleAiring: OnboardingPick? {
        switch path {
        case .picks:
            return livePicks.first { $0.kind.airs && $0.status == .inProgress }
        case .history:
            let watching = libraryModel.inProgress.filter { OnboardingKind(MediaKind(
                type: $0.title._type, isAnime: $0.title.isAnime
            )).airs }
            return (watching.first { !$0.inBacklog } ?? watching.first).map(OnboardingPick.init(entry:))
        }
    }
}
