import AaruAPI
import Foundation
import Observation
import SwiftUI

/// The open Assistant card (ASK-009): where it is mounted and what the Chat turns are told.
struct AssistantPresentation: Equatable {
    /// The sheet hosting the card; nil is the root host on the tab view.
    let hostID: UUID?
    let listening: Bool
    let hint: Components.Schemas.ChatHint?
    /// A question a screen asks for the person ("Ask Aaru for more"): sent once the card is open.
    var question: String?
}

/// One place that says where the app is: the selected destination, what Settings shows, and the
/// requests the menu bar and keyboard send (⌘N, ⌘F, ⌘K, ⌘R, ⌘,). Shared by the main window and the
/// Mac Settings scene.
@MainActor
@Observable
final class AppRouter {
    /// The destination on screen. Set through `select`, which also knows the ones with no tab.
    private(set) var tab: AppTab = .home {
        didSet {
            if let host = tab.host {
                lastPage[host] = tab
            }
            accountSheet = nil
        }
    }

    /// What each tab showed last, so a tap in the bar goes back to it.
    private var lastPage: [AppTab: AppTab] = [:]

    /// The part of Explore that `.discover` shows. Groups is its own destination.
    private(set) var exploreSection: ExploreSection = .today
    /// Explore's Today narrowed to films, shows or anime. The other kinds have pages of their own.
    private(set) var exploreKind: MediaKind?
    /// Friends' two views: the Board, and Lately.
    var friendsSection: FriendsSection = .board

    /// Library's kind and status filter, here so Home's count chips can set it.
    var libraryFilter = LibraryFilter()
    /// Bumped by `openSearch`: the Search tab puts the cursor in its field.
    private(set) var searchRequest = 0
    /// The Titles view's stack in Library.
    var libraryPath = NavigationPath()
    /// The avatar's menu: a page over any tab, and a Recap to play.
    var accountSheet: AccountSheet?
    var recap: RecapPeriod?
    /// The avatar's menu asked to sign out; the app confirms first.
    var asksToSignOut = false
    /// A new list was asked for (⌘N, Home's "New list"); Lists starts one and clears it.
    var pendingNewList = false
    /// "Write about this" on a title page (BOARD-003): Friends opens on the Board and the composer
    /// takes this title once, then clears it.
    var pendingBoardTitle: BoardTitlePick?

    /// iPhone and iPad: the Settings stack (a page, an import job, History).
    var settingsPath = NavigationPath()
    /// iPhone and iPad: Settings as a sheet from the avatar's menu.
    var showsSettingsSheet = false
    /// Mac: the Settings scene's selected pane.
    var settingsPane: SettingsPage = .account
    /// Mac: Your data's pane pushes History when this is set (it clears it).
    var showsHistoryPane = false
    /// Mac: bumped to ask the main window to open the Settings scene.
    private(set) var settingsWindowRequest = 0
    /// Bumped by `closeSheets()`, which a share link (SHR-002), History and ⌘K call: the sheets the
    /// app shows from the top close, so what opens next can take their place. One sheet can't be
    /// shown over another from here.
    private(set) var closeSheetsRequest = 0

    /// The Assistant card (ASK-009); nil is closed.
    var assistant: AssistantPresentation?

    /// Bumped by ⌘R; the selected destination reloads (`refreshesOnCommand`).
    private(set) var refreshTick = 0

    /// Whether this server has Sports on (`getSportSettings`); it can be picked only then.
    var sportsAvailable = false {
        didSet {
            guard !sportsAvailable else { return }
            if tab == .sports {
                tab = .discover
            } else if lastPage[.discover] == .sports {
                lastPage[.discover] = nil
            }
        }
    }

    /// Music's view (NAV-002): its albums, Concerts or Listens. Here so Library's menu and Insights
    /// can open Listens.
    var musicPane: MusicPane = .albums

    /// The Go menu's rows, without Sports while the server has it off.
    var goMenu: [AppTab] {
        AppTab.goMenu.filter { $0 != .sports || sportsAvailable }
    }

    /// Opens Settings on a page, or on its list when `page` is nil, wherever Settings lives on
    /// this platform: the Settings scene (Mac) or a sheet.
    func openSettings(_ page: SettingsPage? = nil) {
        #if os(macOS)
            settingsPane = page?.macPane ?? settingsPane
            settingsWindowRequest += 1
        #else
            accountSheet = nil
            settingsPath = page.map { NavigationPath([SettingsRoute.page($0)]) } ?? NavigationPath()
            showsSettingsSheet = true
        #endif
    }

    /// Settings → Your data → History: every journaled action, with Undo (UX-060).
    func openHistory() {
        #if os(macOS)
            settingsPane = .data
            showsHistoryPane = true
            settingsWindowRequest += 1
        #else
            openSettings(.data)
            settingsPath.append(SettingsRoute.history)
        #endif
    }

    /// Library's Lists, starting a new one when asked (⌘N).
    func showLists(startingNew: Bool = false) {
        pendingNewList = startingNew
        tab = .lists
    }

    /// Friends (SOC-003), in Explore beside Groups. From the Settings sheet, the sheet closes first.
    func showFriends() {
        showsSettingsSheet = false
        tab = .friends
    }

    /// Sports' Favorites, which Edit profile links to (SOC-001b): follows stay in Sports. From the
    /// Settings sheet, the sheet closes first.
    func showSportsFollows() {
        showsSettingsSheet = false
        select(.sports)
    }

    /// The tab that is lit.
    var selectedTab: AppTab {
        tab.host ?? .home
    }

    /// What a tab is showing, on screen or behind another one.
    func page(in host: AppTab) -> AppTab {
        tab.host == host ? tab : lastPage[host] ?? host
    }

    /// A tap in the tab bar or the sidebar: the tab shows what it showed last.
    func selectTab(_ selection: AppTab) {
        guard selection != selectedTab else { return }
        tab = page(in: selection)
    }

    /// Goes to a destination, wherever it lives.
    func select(_ destination: AppTab) {
        switch destination {
        case .lists: showLists()
        case .friends: showFriends()
        case .settings: openSettings()
        case .insights: accountSheet = .insights
        case .search: openSearch()
        // A server without Sports has no Sports page to show.
        case .sports where !sportsAvailable: tab = .discover
        default: tab = destination
        }
    }

    /// One part of Explore, for every kind.
    func showExplore(_ section: ExploreSection) {
        exploreKind = nil
        if section == .groups {
            tab = .groups
        } else {
            exploreSection = section
            tab = .discover
        }
    }

    /// Explore for one kind: Today narrowed to it, or the kind's own page. Nil is all media.
    func showExplore(kind: MediaKind?) {
        exploreSection = .today
        exploreKind = nil
        switch kind {
        case .book: tab = .books
        case .manga: tab = .manga
        case .music: tab = .music
        case .film, .show, .anime, nil:
            exploreKind = kind
            tab = .discover
        }
    }

    /// Search over the catalog (⌘F): its own tab, in front of whatever was open.
    func openSearch() {
        closeSheets()
        tab = .search
        searchRequest += 1
    }

    /// Listens (MUS-008): a view of the Music page, from Library's menu and Insights.
    func showListens() {
        musicPane = .listens
        tab = .music
    }

    func showLibrary(status: LibraryStatus?) {
        showLibrary(LibraryFilter(status: status))
    }

    /// Library, filtered: to one status (Home's count chips) or one kind (the profile's tiles).
    func showLibrary(_ filter: LibraryFilter) {
        libraryFilter = filter
        libraryPath = NavigationPath()
        tab = .library
    }

    func refresh() {
        refreshTick += 1
    }

    /// `aaru://settings` and `aaru://settings/<slug>` (UX-017). False for any other link.
    func open(_ url: URL) -> Bool {
        guard url.scheme == "aaru", url.host() == "settings" else { return false }
        let slug = url.pathComponents.first { $0 != "/" }
        // Trakt's sign-in returns to `aaru://settings/trakt`: that is Import.
        openSettings(slug == "trakt" ? .imports : slug.flatMap(SettingsPage.init(rawValue:)))
        return true
    }

    /// Closes the Assistant card, the avatar's sheets, the Settings sheet, the linked sheets MainTabs shows and
    /// every card host's sheets (`closeSheetsRequest`). The card first: whatever opens next would
    /// leave it live behind a sheet, mic and all.
    func closeSheets() {
        assistant = nil
        accountSheet = nil
        recap = nil
        showsSettingsSheet = false
        closeSheetsRequest += 1
    }

    /// Opens the Assistant card over `hostID`, telling the server where the user is. Search and
    /// Settings send no screen.
    func openAssistant(
        listening: Bool, titleID: String?, onTitlePage: Bool, hostID: UUID?, question: String? = nil
    ) {
        let hint: Components.Schemas.ChatHint? = if onTitlePage {
            .init(screen: "title", titleId: titleID)
        } else {
            tab.chatScreen.map { .init(screen: $0, titleId: titleID) }
        }
        assistant = AssistantPresentation(hostID: hostID, listening: listening, hint: hint, question: question)
    }

    func closeAssistant() {
        assistant = nil
    }

    /// Signed out: back to Tonight with nothing of the last user's place.
    func reset() {
        tab = .home
        lastPage = [:]
        libraryFilter = LibraryFilter()
        libraryPath = NavigationPath()
        exploreSection = .today
        exploreKind = nil
        friendsSection = .board
        recap = nil
        asksToSignOut = false
        musicPane = .albums
        sportsAvailable = false
        pendingNewList = false
        pendingBoardTitle = nil
        settingsPath = NavigationPath()
        showsSettingsSheet = false
        settingsPane = .account
        assistant = nil
    }
}
