import Foundation
import Testing
@testable import Aaru

/// FLD-002: four tabs and Search, and every other destination inside one of them.
@MainActor
struct DestinationTests {
    /// Each destination, and the tab that lights up for it.
    @Test(arguments: [
        (AppTab.home, AppTab.home), (.library, .library), (.calendar, .calendar), (.discover, .discover),
        (.search, .search), (.lists, .library), (.worlds, .library), (.history, .library),
        (.groups, .discover), (.friends, .discover), (.books, .discover), (.manga, .discover),
        (.music, .discover), (.sports, .discover),
    ])
    func everyDestinationHasATab(destination: AppTab, tab: AppTab) {
        let router = AppRouter()
        router.sportsAvailable = true
        router.select(destination)
        #expect(router.tab == destination)
        #expect(router.selectedTab == tab)
    }

    @Test func insightsAndSettingsOpenOverTheTabOnScreen() {
        let router = AppRouter()
        router.select(.calendar)
        router.select(.insights)
        #expect(router.accountSheet == .insights)
        #expect(router.tab == .calendar)
        router.select(.settings)
        #expect(router.tab == .calendar)
        #if os(iOS)
            #expect(router.showsSettingsSheet)
            #expect(router.accountSheet == nil)
        #else
            #expect(router.settingsWindowRequest == 1)
        #endif
    }

    /// Nothing is left without a way in: the Go menu and the avatar's menu cover every case.
    @Test func noDestinationIsForgotten() {
        let reachable = Set(AppTab.goMenu + [.search, .settings])
        #expect(reachable == Set(AppTab.allCases))
    }

    @Test func aTabRemembersWhatItShowed() {
        let router = AppRouter()
        router.select(.books)
        router.selectTab(.calendar)
        router.selectTab(.discover)
        #expect(router.tab == .books)
        // A second tap on the tab on screen keeps its page.
        router.selectTab(.discover)
        #expect(router.tab == .books)
    }

    @Test func sportsLeavesWithTheServersSwitch() {
        let router = AppRouter()
        router.select(.sports)
        #expect(router.tab == .discover)
        router.sportsAvailable = true
        router.select(.sports)
        router.selectTab(.home)
        router.sportsAvailable = false
        router.selectTab(.discover)
        #expect(router.tab == .discover)
        #expect(!router.goMenu.contains(.sports))
    }

    @Test func aKindAndAPartOfExploreNeverDisagree() {
        let router = AppRouter()
        router.showExplore(kind: .anime)
        #expect(router.exploreKind == .anime)
        #expect(router.exploreSection == .today)
        router.showExplore(.onAir)
        #expect(router.exploreKind == nil)
        #expect(router.tab == .discover)
        router.showExplore(kind: .manga)
        #expect(router.tab == .manga)
        router.showExplore(.groups)
        #expect(router.tab == .groups)
        router.showExplore(kind: nil)
        #expect(router.tab == .discover)
        #expect(router.exploreSection == .today)
    }

    @Test func searchClosesWhatIsOpenAndAsksForTheField() {
        let router = AppRouter()
        router.showsSettingsSheet = true
        router.openSearch()
        #expect(router.tab == .search)
        #expect(!router.showsSettingsSheet)
        #expect(router.searchRequest == 1)
    }

    /// The server drops a screen it does not know, so the app sends only names it does.
    @Test func theChatHearsOnlyKnownScreens() {
        let known: Set = [
            "home", "discover", "library", "calendar", "lists", "friends", "groups", "books", "manga", "music",
            "sports", "insights", "title",
        ]
        #expect(Set(AppTab.allCases.compactMap(\.chatScreen)).isSubset(of: known))
        #expect(AppTab.worlds.chatScreen == "library")
        #expect(AppTab.search.chatScreen == nil)
    }

    @Test func aFilterFromHomeOpensTitlesNotWhatLibraryShowed() {
        let router = AppRouter()
        router.select(.lists)
        router.libraryPath.append("a title")
        router.showLibrary(status: .dropped)
        #expect(router.tab == .library)
        #expect(router.libraryPath.isEmpty)
        #expect(router.libraryFilter.status == .dropped)
    }

    @Test func aNewListOpensLists() {
        let router = AppRouter()
        router.showLists(startingNew: true)
        #expect(router.tab == .lists)
        #expect(router.pendingNewList)
    }

    @Test func signingOutForgetsThePlace() {
        let router = AppRouter()
        router.select(.groups)
        router.reset()
        router.selectTab(.discover)
        #expect(router.tab == .discover)
    }
}
