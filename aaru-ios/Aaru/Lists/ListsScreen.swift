import AaruAPI
import SwiftUI

/// Lists, one of Library's views (FLD-002). Regular width: the lists beside the chosen list, a split
/// view; compact width: a stack.
struct ListsScreen: View {
    let lists: ListsModel
    let library: LibraryModel
    let api: Client?

    /// Kept above the size-class branch, so resizing the window keeps the chosen list.
    @State private var selection: String?

    #if os(iOS)
        @Environment(\.horizontalSizeClass) private var sizeClass
        private var isWide: Bool {
            sizeClass == .regular
        }
    #else
        private let isWide = true
    #endif

    var body: some View {
        if isWide {
            NavigationSplitView {
                ListsView(lists: lists, library: library, api: api, selection: $selection)
                    .navigationSplitViewColumnWidth(min: 240, ideal: 280, max: 360)
                    // The lists are this view's only way in: nothing folds them away.
                    .toolbar(removing: .sidebarToggle)
            } detail: {
                NavigationStack {
                    Group {
                        if let selection {
                            ListDetailView(listID: selection, lists: lists, library: library, api: api)
                                .id(selection)
                        } else {
                            OwlUnavailableView(
                                title: String(localized: "Choose a list"),
                                message: String(localized: "Pick one from the lists, or make a new one.")
                            )
                            .frame(maxWidth: .infinity, maxHeight: .infinity)
                            .background(Color(.paper))
                        }
                    }
                    .accountButton()
                    .assistantButton()
                }
            }
            .onChange(of: lists.lists.map(\.id)) { _, ids in
                // A deleted list leaves the detail column.
                if let selection, !ids.contains(selection) {
                    self.selection = nil
                }
            }
        } else {
            NavigationStack {
                ListsView(lists: lists, library: library, api: api)
                    .accountButton()
                    .assistantButton()
            }
        }
    }
}
