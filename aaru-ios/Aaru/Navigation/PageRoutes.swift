import AaruAPI
import SwiftUI

/// An import's review, pushed on a stack.
struct ImportRoute: Hashable {
    let id: String
}

extension View {
    /// The pages whose own rows push a title: a list, and an import's review, which opens its list.
    /// A stack opens them by value, never with a destination link or a bound item: SwiftUI keeps
    /// those above everything pushed by value, so the title would open underneath the page.
    func pageDestinations(
        api: Client?, library: LibraryModel, lists: ListsModel, imports: ImportsModel? = nil
    ) -> some View {
        navigationDestination(for: ListRoute.self) { route in
            ListDetailView(listID: route.id, lists: lists, library: library, api: api)
        }
        .navigationDestination(for: ImportRoute.self) { route in
            if let imports {
                ImportDetailView(id: route.id, imports: imports, library: library, lists: lists, api: api)
            }
        }
    }
}
