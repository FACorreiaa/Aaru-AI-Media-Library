import AaruAPI
import SwiftUI

/// The Sports destination (SPT-004): a sidebar tab on iPad and Mac. On iPhone it sits under
/// More (NAV-002), whose navigation controller already holds `SportsView`, so it skips this stack.
struct SportsScreen: View {
    let api: Client?

    var body: some View {
        NavigationStack {
            SportsView(api: api)
        }
    }
}

/// Sports: a day bar (SPT-012) over Favorites (the day's followed events, and on today each follow
/// with what is live, next and last) and All (the day of the followed leagues), then Tables (their
/// standings, SPT-006). On iPhone a swipe across the list moves a day. Near-live while the app is
/// active: fetched again every 90 seconds while something shown is live, and after a few seconds
/// while the server is still fetching. Lives only here: no Home rows, no library, no widgets.
struct SportsView: View {
    @State private var model: SportsModel
    @State private var showsSearch = false
    @State private var openEvent: SportEventLink?
    @Environment(\.scenePhase) private var scenePhase

    init(api: Client?) {
        _model = State(initialValue: SportsModel(api: api))
    }

    /// What the near-live task follows: a change restarts it (and fetches at once).
    private struct RefreshKey: Equatable {
        let section: SportsModel.Section
        let day: String
        let active: Bool
        let revision: Int
    }

    private var refreshKey: RefreshKey {
        RefreshKey(
            section: model.section, day: model.day.key, active: scenePhase == .active,
            revision: model.followRevision
        )
    }

    var body: some View {
        Group {
            if model.unavailable {
                ContentUnavailableView(
                    "Sports are off right now",
                    systemImage: "sportscourt",
                    description: Text("This server has Sports turned off.")
                )
            } else if model.section == .tables {
                SportTablesView(model: model, onFind: { showsSearch = true })
            } else {
                VStack(spacing: 0) {
                    SportDayBar(model: model)
                    Divider()
                    Group {
                        if model.section == .favorites {
                            SportFavoritesView(model: model, onFind: { showsSearch = true }, onOpen: open)
                        } else {
                            SportScheduleView(model: model, onFind: { showsSearch = true }, onOpen: open)
                        }
                    }
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                    #if os(iOS)
                        .simultaneousGesture(daySwipe)
                    #endif
                }
            }
        }
        .navigationTitle("Sports")
        #if os(iOS)
            // Inline, as Calendar: a large title lands under the picker, and a `.bar` background
            // runs up behind the navigation bar and covers it.
            .navigationBarTitleDisplayMode(.inline)
            .safeAreaInset(edge: .top, spacing: 0) {
                sectionPicker
                    .padding(.horizontal, 16)
                    .padding(.vertical, 8)
                    .background(Color(.paper), ignoresSafeAreaEdges: [])
            }
        #endif
            .toolbar {
                #if os(macOS)
                    ToolbarItem(placement: .principal) { sectionPicker.fixedSize() }
                #endif
                ToolbarItem(placement: .primaryAction) {
                    Button("Find leagues and teams", systemImage: "magnifyingglass") { showsSearch = true }
                }
            }
            .assistantButton()
            .task(id: refreshKey) {
                guard refreshKey.active else { return }
                model.rollDays()
                await model.keepFresh()
            }
            .refreshable { await model.reload() }
            .refreshesOnCommand(.sports) { await model.reload() }
            .sheet(isPresented: $showsSearch, onDismiss: { model.revealAlertOffer() }, content: {
                SportsSearchView(model: model)
                    .closesOnSheetsRequest()
            })
            .sheet(item: $openEvent) { link in
                SportEventDetailView(model: model, id: link.id)
                    .closesOnSheetsRequest()
            }
            .onChange(of: model.pendingAlertOffer?.followKey) {
                if !showsSearch, openEvent == nil { model.revealAlertOffer() }
            }
            .alert(
                model.alertOffer.map(SportsAlertOffer.title(for:)) ?? "",
                isPresented: alertOfferShown,
                presenting: model.alertOffer
            ) { _ in
                Button("Turn on") { Task { await model.turnOnSportsAlerts() } }
                Button("Not now", role: .cancel) {}
            } message: { entity in
                Text(SportsAlertOffer.message(for: entity))
            }
            .safeAreaInset(edge: .bottom) {
                ProblemBanner(message: model.problem) { model.problem = nil }
            }
            .background(Color(.paper))
    }

    private var alertOfferShown: Binding<Bool> {
        Binding(
            get: { model.alertOffer != nil },
            set: { if !$0 { model.alertOffer = nil } }
        )
    }

    #if os(iOS)
        /// A mostly sideways swipe across the list moves to the next or previous day.
        private var daySwipe: some Gesture {
            DragGesture(minimumDistance: 40)
                .onEnded { value in
                    let across = value.translation.width
                    guard abs(across) > 80, abs(across) > abs(value.translation.height) * 2 else { return }
                    model.move(by: across < 0 ? 1 : -1)
                }
        }
    #endif

    private func open(_ event: SportEvent) {
        openEvent = SportEventLink(id: event.id)
    }

    private var sectionPicker: some View {
        Picker("Sports", selection: $model.section) {
            ForEach(SportsModel.Section.allCases) { section in
                Text(section.label).tag(section)
            }
        }
        .pickerStyle(.segmented)
        .labelsHidden()
    }
}

struct SportEventLink: Identifiable, Hashable {
    let id: String
}

// MARK: Previews

#Preview("Sports") {
    SportsScreen(api: nil)
        .environment(AppRouter())
}
