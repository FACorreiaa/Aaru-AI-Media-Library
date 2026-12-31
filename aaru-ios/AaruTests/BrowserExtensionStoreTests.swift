import Foundation
import Testing
@testable import Aaru

/// The browser extension's store links (SCR-007): the same addresses the web app gives.
struct BrowserExtensionStoreTests {
    @Test func eachStoreOpensAarusOwnListing() {
        #expect(BrowserExtensionStore.allCases.map(\.url.absoluteString) == [
            "https://chromewebstore.google.com/detail/oninoonapkafojhdhgcbhkimmocmmoig",
            "https://addons.mozilla.org/firefox/addon/aaru/",
        ])
    }
}
