import AaruAPI
import SwiftUI

/// What the library is narrowed to. Owned by the router so Home's count chips can set it.
struct LibraryFilter: Equatable {
    var kind: MediaKind?
    var status: LibraryStatus?

    var isActive: Bool {
        kind != nil || status != nil
    }
}

/// APP-003: the library's titles, one of Library's four views (`LibraryViewMenu`). Filter by kind
/// and status, poster grid or rows, readable offline. LIB-005: a
/// filter over every title by name, and 20 at a time with more on scroll.
struct LibraryView: View {
    let api: Client?
    let library: LibraryModel
    let lists: ListsModel
    @Binding var filter: LibraryFilter

    @Environment(AppRouter.self) private var router
    @AppStorage("library.layout") private var layout = LibraryLayout.grid
    /// The row whose "Add to list…" was chosen.
    @State private var listTarget: LibraryRow?
    /// The row whose "Remove from library…" waits for a yes.
    @State private var removing: LibraryRow?
    /// A failed "Now" write (APP-017) or removal.
    @State private var problem: String?
    @State private var query = ""
    @State private var shown = Paging.pageSize

    private var rows: [LibraryRow] {
        library.rows(kind: filter.kind, status: filter.status)
            .filter { Paging.matches(query, $0.title, $0.originalTitle, $0.byline) }
    }

    var body: some View {
        @Bindable var router = router
        NavigationStack(path: $router.libraryPath) {
            content
                .navigationTitle("Library")
            #if os(iOS)
                .navigationBarTitleDisplayMode(.inline)
            #endif
                .safeAreaInset(edge: .top, spacing: 0) {
                    LibraryFilterBar(
                        filter: $filter,
                        layout: $layout,
                        counts: library.statusCounts(kind: filter.kind),
                        syncProblem: library.firstSyncProblem == nil ? library.syncProblem : nil
                    )
                }
                .filterField($query, prompt: "Filter your library")
                .onChange(of: query) { shown = Paging.pageSize }
                .onChange(of: filter) { shown = Paging.pageSize }
                .accountButton()
                .assistantButton()
                .refreshable { await library.sync(api: api) }
                .refreshesOnCommand(.library) { await library.sync(api: api) }
                .task { await library.sync(api: api) }
                .navigationDestination(for: String.self) { id in
                    // A missing item (removed elsewhere) says so instead of an empty screen (UX-071).
                    LibraryEntryDestination(id: id, api: api, library: library, lists: lists)
                }
                // A related title outside the library opens its catalog page from here too.
                .catalogDestination(api: api, library: library, lists: lists)
                .navigationDestination(for: NowGroupRoute.self) { route in
                    NowGroupView(route: route, library: library, api: api)
                }
                .sheet(item: $listTarget) { row in
                    if let entry = library.entry(row.id) {
                        ListPickerSheet(
                            ref: .init(titleId: entry.title.id, _type: entry.title._type),
                            titleName: entry.title.title,
                            lists: lists
                        )
                        .closesOnSheetsRequest()
                    }
                }
                .confirmationDialog(
                    "Remove “\(removing?.title ?? "")” from your library?",
                    isPresented: $removing.isPresent,
                    titleVisibility: .visible,
                    presenting: removing
                ) { row in
                    Button("Remove from library", role: .destructive) { remove(row) }
                } message: { _ in
                    Text(TitleRemoval.message)
                }
                .safeAreaInset(edge: .bottom) {
                    VStack(spacing: 0) {
                        RemovalRibbon(title: library.lastRemoval) {
                            library.lastRemoval = nil
                            router.openHistory()
                        } onDismiss: {
                            library.lastRemoval = nil
                        }
                        ProblemBanner(message: problem) { problem = nil }
                    }
                }
                .undoToast()
                .background(Color(.paper))
        }
    }

    @ViewBuilder private var content: some View {
        if rows.isEmpty {
            emptyState
        } else if layout == .grid {
            ScrollView {
                now
                LibraryGrid(rows: Array(rows.prefix(shown))) { row in rowMenu(row) }
                LoadMore(shown: $shown, total: rows.count)
            }
        } else {
            List {
                now
                    .listRowInsets(EdgeInsets())
                    .listRowSeparator(.hidden)
                    .listRowBackground(Color.clear)
                ForEach(rows.prefix(shown)) { row in
                    NavigationLink(value: row.id) { LibraryListRow(row: row) }
                        .listRowBackground(Color.clear)
                        .contextMenu { rowMenu(row) }
                }
                LoadMore(shown: $shown, total: rows.count)
                    .listRowBackground(Color.clear)
                    .listRowSeparator(.hidden)
            }
            .listStyle(.plain)
            .scrollContentBackground(.hidden)
        }
    }

    /// Loading, a failed first sync, a new account's empty library, or filters that match
    /// nothing. Only a successful sync can say the library is empty (UX-062).
    @ViewBuilder private var emptyState: some View {
        if let failure = library.firstSyncProblem {
            LoadFailedView(title: String(localized: "Your library didn't load"), message: failure) {
                await library.sync(api: api)
            }
        } else if library.rows.isEmpty, !library.hasSynced {
            ProgressView().frame(maxWidth: .infinity, maxHeight: .infinity)
        } else if library.rows.isEmpty {
            OwlUnavailableView(
                title: "Your library is empty",
                message: "Search for a film, show, anime, book or album, or bring your history from another app."
            ) {
                Button("Search") { router.openSearch() }
                    .buttonStyle(.borderedProminent)
                Button("Bring your history") { router.openSettings(.imports) }
                    .buttonStyle(.bordered)
            }
        } else if !query.isEmpty, !filter.isActive {
            ContentUnavailableView.search(text: query)
        } else {
            ContentUnavailableView {
                Label("No titles match these filters", systemImage: "line.3.horizontal.decrease.circle")
            } actions: {
                Button("Clear filters") {
                    filter = LibraryFilter()
                    query = ""
                }
                .buttonStyle(.bordered)
            }
        }
    }

    /// Hidden while a status other than in progress is chosen: Now is the in-progress part.
    /// Hidden while filtering too: the results lead.
    @ViewBuilder private var now: some View {
        if query.isEmpty, filter.status == nil || filter.status == .inProgress {
            NowSection(library: library, api: api, kind: filter.kind) { problem = $0 }
        }
    }

    @ViewBuilder private func rowMenu(_ row: LibraryRow) -> some View {
        if let entry = library.entry(row.id) {
            MarkWatchedButton(entry: entry, api: api, library: library)
        }
        Button("Add to list…", systemImage: "text.badge.plus") { listTarget = row }
        Divider()
        Button("Remove from library…", systemImage: "trash", role: .destructive) { removing = row }
    }

    private func remove(_ row: LibraryRow) {
        Task { problem = await library.remove(row.id, api: api) }
    }
}

/// Grid of posters, or rows. The stored raw values predate the "Rows" label.
enum LibraryLayout: String {
    case grid, list
}

/// What the confirmation for removing a title says, in Library and the title room alike.
enum TitleRemoval {
    static let message = String(localized: """
    Its status, rating, notes and progress go with it. You can undo this in \
    Settings → Your data → History.
    """)
}
