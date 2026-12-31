import SwiftUI

/// Where the extension is listed. The web keeps the same two addresses in
/// `aaru-client/src/lib/agents/extension.ts`; each store sends the visitor on to their language.
enum BrowserExtensionStore: CaseIterable {
    case chrome, firefox

    /// The store's own name, the same in every language.
    var name: String {
        switch self {
        case .chrome: "Chrome Web Store"
        case .firefox: "Firefox Add-ons"
        }
    }

    var url: URL {
        let address = switch self {
        case .chrome: "https://chromewebstore.google.com/detail/oninoonapkafojhdhgcbhkimmocmmoig"
        case .firefox: "https://addons.mozilla.org/firefox/addon/aaru/"
        }
        return URL(string: address) ?? .applicationDirectory
    }
}

/// SCR-007: how to connect Aaru's browser extension. It connects from Chrome or Firefox on a
/// computer, where it opens Aaru's connect page; nothing to set up on this device.
struct BrowserExtensionView: View {
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    Text(
                        """
                        Finish an episode or a film on Netflix, Disney+ or Prime Video in your browser and it is \
                        marked watched here. A YouTube video shows in Now playing while it plays. \
                        The extension can’t read your library.
                        """
                    )
                }
                Section("On your computer") {
                    Label("Install Aaru for Chrome or Firefox.", systemImage: "1.circle")
                    Label("Click Aaru in the toolbar, then Connect.", systemImage: "2.circle")
                    Label("Approve on the page it opens.", systemImage: "3.circle")
                }
                Section {
                    ForEach(BrowserExtensionStore.allCases, id: \.self) { store in
                        Link(store.name, destination: store.url)
                    }
                } footer: {
                    VStack(alignment: .leading, spacing: 8) {
                        #if os(iOS)
                            Text("Open these on your computer. The extension doesn’t run on iPhone or iPad.")
                        #endif
                        Text("Connected browsers appear in Settings → Connections, where you can disconnect them.")
                    }
                }
            }
            .paperPage()
            .navigationTitle("Browser extension")
            #if os(iOS)
                .navigationBarTitleDisplayMode(.inline)
            #endif
                .toolbar {
                    ToolbarItem(placement: .confirmationAction) {
                        Button("Done") { dismiss() }
                    }
                }
        }
    }
}
