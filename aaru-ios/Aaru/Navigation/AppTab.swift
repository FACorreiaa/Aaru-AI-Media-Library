import Foundation

/// The app's destinations (DESIGN.md §18, FLD-002). Four of them and Search are tabs (`bar`); every
/// other one shows inside one of those four (`host`), as its root page: Lists, Worlds and History in
/// Library, and the kinds' pages, Groups and Friends in Explore. Insights and Settings have no tab:
/// the avatar's menu opens them. The raw values go to the server as the chat's screen, so the
/// labels changed in 2027 (Tonight, Explore) and the names did not.
enum AppTab: String, CaseIterable, Identifiable {
    case home, library, calendar, discover, search
    case lists, worlds, history
    case groups, friends, books, manga, music, sports
    case insights, settings

    var id: String {
        rawValue
    }

    var title: String {
        switch self {
        case .home: String(localized: "Tonight")
        case .library: String(localized: "Library")
        case .calendar: String(localized: "Calendar")
        case .discover: String(localized: "Explore")
        case .search: String(localized: "Search")
        case .lists: String(localized: "Lists")
        case .worlds: String(localized: "Worlds")
        case .history: String(localized: "History")
        case .groups: String(localized: "Groups")
        case .friends: String(localized: "Friends")
        case .books: String(localized: "Books")
        case .manga: String(localized: "Manga")
        case .music: String(localized: "Music")
        case .sports: String(localized: "Sports")
        case .insights: String(localized: "Insights")
        case .settings: String(localized: "Settings")
        }
    }

    var symbol: String {
        switch self {
        case .home: "house"
        case .library: "books.vertical"
        case .calendar: "calendar"
        case .discover: "binoculars"
        case .search: "magnifyingglass"
        case .lists: "list.bullet.rectangle"
        case .worlds: "point.3.filled.connected.trianglepath.dotted"
        case .history: "clock.arrow.circlepath"
        case .groups: "bubble.left.and.bubble.right"
        case .friends: "person.2"
        case .books: "book"
        case .manga: "book.pages"
        case .music: "music.note"
        case .sports: "sportscourt"
        case .insights: "chart.bar"
        case .settings: "gearshape"
        }
    }

    /// The kind a kind page shows (NAV-002): Books, Manga and Music. Nil for every other tab.
    var kind: MediaKind? {
        switch self {
        case .books: .book
        case .manga: .manga
        case .music: .music
        default: nil
        }
    }

    /// The tab a destination shows in. Nil for the two the avatar's menu opens over any tab.
    var host: AppTab? {
        switch self {
        case .home, .library, .calendar, .discover, .search: self
        case .lists, .worlds, .history: .library
        case .groups, .friends, .books, .manga, .music, .sports: .discover
        case .insights, .settings: nil
        }
    }

    /// What the server is told about where the user is (`ChatHint.screen`): only names it knows.
    var chatScreen: String? {
        switch self {
        case .search, .settings: nil
        case .worlds, .history: AppTab.library.rawValue
        default: rawValue
        }
    }

    /// The tabs, in order, on every device. Search draws itself as the system's search tab.
    static let bar: [AppTab] = [.home, .library, .calendar, .discover]

    /// Library's View menu.
    static let libraryViews: [AppTab] = [.library, .lists, .worlds, .history]

    /// The Go menu, tabs first; ⌘1…⌘9 go to the first nine.
    static let goMenu: [AppTab] = bar + [
        .lists, .groups, .friends, .books, .manga, .music, .sports, .worlds, .history, .insights,
    ]
}

/// Explore's parts: the switch at the top of every page in that tab. Groups holds Friends too.
enum ExploreSection: String, CaseIterable, Identifiable {
    case today, onAir, seasons, groups

    var id: String {
        rawValue
    }

    var label: String {
        switch self {
        case .today: String(localized: "Today")
        case .onAir: String(localized: "On air")
        case .seasons: String(localized: "Seasons")
        case .groups: String(localized: "Groups")
        }
    }
}

/// What the avatar's menu opens as a sheet over any tab.
enum AccountSheet: String, Identifiable {
    case profile, achievements, insights

    var id: String {
        rawValue
    }
}
