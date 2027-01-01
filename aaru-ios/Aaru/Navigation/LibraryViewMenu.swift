import SwiftUI

/// Library's View menu (FLD-002): Titles, Lists, Worlds or History, and the titles' layout.
struct LibraryViewMenu: View {
    /// The titles' grid or rows. Nil on the other views.
    var layout: Binding<LibraryLayout>?

    @Environment(AppRouter.self) private var router

    private var shown: AppTab {
        router.page(in: .library)
    }

    var body: some View {
        Menu {
            Picker("View", selection: Binding { shown } set: { router.select($0) }) {
                ForEach(AppTab.libraryViews) { Label(Self.label($0), systemImage: $0.symbol).tag($0) }
            }
            .pickerStyle(.inline)
            .labelsHidden()
            if let layout {
                Picker("Layout", selection: layout) {
                    Label("Grid", systemImage: "square.grid.2x2").tag(LibraryLayout.grid)
                    Label("Rows", systemImage: "list.bullet").tag(LibraryLayout.list)
                }
                .pickerStyle(.inline)
            }
        } label: {
            BarMenuLabel(text: Self.label(shown))
        }
        .barMenu()
        .accessibilityLabel("View")
        .accessibilityValue(Self.label(shown))
    }

    private static func label(_ view: AppTab) -> String {
        view == .library ? String(localized: "Titles") : view.title
    }
}
