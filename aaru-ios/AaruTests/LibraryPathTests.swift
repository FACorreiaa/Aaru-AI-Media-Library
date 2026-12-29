import Testing
@testable import Aaru

/// Lists on iPhone is a page on Library's own stack, so a list opened from it lands above it.
@MainActor
struct LibraryPathTests {
    @Test func listsReplacesWhateverLibraryShowed() {
        let router = AppRouter()
        router.isCompact = true
        router.libraryPath.append(LibraryPage.worlds)
        router.showLists()
        #expect(router.tab == .library)
        #expect(router.libraryPath.count == 1)
        router.libraryPath.append(ListRoute(id: "a"))
        #expect(router.libraryPath.count == 2)
    }

    @Test func aSidebarHasItsOwnListsPage() {
        let router = AppRouter()
        router.isCompact = false
        router.showLists()
        #expect(router.tab == .lists)
        #expect(router.libraryPath.isEmpty)
    }
}
