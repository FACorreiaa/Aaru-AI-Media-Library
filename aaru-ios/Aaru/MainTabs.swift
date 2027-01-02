import AaruAPI
import SwiftUI

/// The signed-in app: four tabs and Search, as a bar on iPhone and a sidebar on iPad and Mac
/// (DESIGN.md §18, FLD-002). Every other destination is the root page of one of the four.
struct MainTabs: View {
    let api: Client?
    let library: LibraryModel
    let lists: ListsModel
    let imports: ImportsModel
    let groups: GroupsModel
    let realtime: RealtimeClient
    let settings: SettingsContext

    /// Discover's rows, shared by Discover and the kind pages so `/v1/discover` loads once.
    @State private var discover: DiscoverModel

    @Environment(AppRouter.self) private var router
    @Environment(ProgressModel.self) private var progress: ProgressModel?
    @Environment(PlusModel.self) private var plus: PlusModel?
    @Environment(AssistantModel.self) private var assistant: AssistantModel?
    @Environment(\.scenePhase) private var scenePhase
    #if os(macOS)
        @Environment(\.openSettings) private var openSettings
    #endif
    /// A title a widget or an alert asked to open (`aaru://title/{id}`).
    @State private var linkedTitle: LinkedTitle?
    /// An agent request a notification asked to open (OUT-004).
    @State private var linkedPlan: LinkedTitle?
    /// A capture whose plan is ready, from its notification (AG-006).
    @State private var linkedImport: LinkedTitle?

    init(
        api: Client?, library: LibraryModel, lists: ListsModel, imports: ImportsModel, groups: GroupsModel,
        realtime: RealtimeClient, settings: SettingsContext
    ) {
        self.api = api
        self.library = library
        self.lists = lists
        self.imports = imports
        self.groups = groups
        self.realtime = realtime
        self.settings = settings
        _discover = State(initialValue: DiscoverModel(api: api, library: library))
    }

    var body: some View {
        @Bindable var router = router
        TabView(selection: Binding { router.selectedTab } set: { router.selectTab($0) }) {
            ForEach(AppTab.bar) { item in
                Tab(item.title, systemImage: item.symbol, value: item) {
                    screen(for: router.page(in: item))
                }
                // Groups' mentions, on the tab that holds it.
                .badge(item == .discover ? groups.mentionTotal : 0)
            }
            Tab(value: AppTab.search, role: .search) {
                SearchView(api: api, library: library, lists: lists, isTab: true)
            }
        }
        .tabViewStyle(.sidebarAdaptable)
        .tabViewSidebarFooter { SidebarGroups(groups: groups) }
        .tabViewSidebarBottomBar { AccountRow() }
        #if os(macOS)
            .frame(minWidth: 760, minHeight: 520)
        #endif
            .assistantHost(api: api, library: library, lists: lists, isSheet: false)
            .sheet(item: $linkedPlan) { link in
                if let api {
                    PlanSheet(api: api, id: link.id) { linkedPlan = nil }
                }
            }
            .sheet(item: $linkedImport) { link in
                NavigationStack {
                    ImportDetailView(id: link.id, imports: imports, library: library, lists: lists, api: api)
                        .toolbar {
                            ToolbarItem(placement: .cancellationAction) {
                                Button("Done") { linkedImport = nil }
                            }
                        }
                        .pageDestinations(api: api, library: library, lists: lists)
                }
            }
            .sheet(item: $linkedTitle) { link in
                NavigationStack {
                    LibraryEntryDestination(id: link.id, api: api, library: library, lists: lists)
                        .toolbar {
                            ToolbarItem(placement: .cancellationAction) {
                                Button("Done") { linkedTitle = nil }
                            }
                        }
                        // Related titles open inside the sheet, in the library or not.
                        .navigationDestination(for: String.self) { id in
                            LibraryEntryDestination(id: id, api: api, library: library, lists: lists)
                        }
                        .catalogDestination(api: api, library: library, lists: lists)
                }
                .assistantHost(api: api, library: library, lists: lists, isSheet: true)
            }
            .modifier(AccountPresentation(
                api: api, library: library, lists: lists, onSignOut: settings.onSignOut
            ))
            .onChange(of: router.closeSheetsRequest) {
                linkedPlan = nil
                linkedImport = nil
                linkedTitle = nil
            }
        #if os(iOS)
            .sheet(isPresented: $router.showsSettingsSheet) {
                settingsScreen(showsDone: true)
            }
        #else
            .onChange(of: router.settingsWindowRequest) { openSettings() }
        #endif
            // Screens outside the tab (a title's "Discuss in a group…") reach groups through this.
            .environment(groups)
            // A title page's "From friends" reads the friend count from here (BOARD-003).
            .environment(settings.models.social)
            .onChange(of: groups.openRequest) { _, request in
                if request != nil {
                    router.select(.groups)
                }
            }
            // The avatar's photo and name.
            .task {
                if settings.models.social.account == nil {
                    await settings.models.social.load()
                }
            }
            // The tab's mention badge needs the counts before the tab is opened.
            .task { await groups.load() }
            // Sports shows only when this server has it on. Asked again on each return to the
            // app, so a server that turned it on (or off) shows without a relaunch.
            .task(id: scenePhase) {
                guard scenePhase == .active, let available = await SportSettingsModel.isAvailable(api: api) else {
                    return
                }
                router.sportsAvailable = available
            }
            // Renewals and Ask to Buy approvals arrive while the app runs (BIL-004).
            .task { await plus?.listen() }
            // Badges earned elsewhere (an import, another device) toast on return (GAM-004).
            .task(id: scenePhase) {
                if scenePhase == .active {
                    await assistant?.refreshStatus()
                    await progress?.refresh()
                    // MyAnimeList changes come back on each open; the server spaces the reads (SCR-010).
                    await api?.reportOpened()
                }
            }
            .modifier(OptionalUnlockToast(model: progress))
            // The App Store rating ask, after a good moment and never over a badge.
            .reviewPrompt(holdWhile: progress?.holdsReviewPrompt ?? false)
            // The socket is open while the app is active, and its events keep groups current.
            .task { await groups.follow() }
            .task(id: scenePhase) {
                if scenePhase == .background {
                    realtime.stop()
                    router.closeAssistant()
                    // The change above may not run before suspension, and the mic must not outlive it.
                    assistant?.closed()
                } else {
                    realtime.start()
                }
            }
        #if os(iOS)
            // Launch already follows Live Activity tokens; signing in starts it again so the
            // current tokens go up with the new session.
            .task { LiveActivityRegistrar.current?.start() }
        #endif
            // A notification tapped before sign-in, or before the app was running, waits in
            // PushInbox; this view only exists signed in, so it reads it on appear too (UX-012).
            .onChange(of: PushInbox.shared.planID, initial: true) { _, id in
                guard let id else { return }
                router.closeAssistant()
                linkedPlan = LinkedTitle(id: id)
                PushInbox.shared.planID = nil
            }
            .onChange(of: PushInbox.shared.importID, initial: true) { _, id in
                guard let id else { return }
                router.closeAssistant()
                linkedImport = LinkedTitle(id: id)
                PushInbox.shared.importID = nil
            }
            .onChange(of: PushInbox.shared.libraryItemID, initial: true) { _, id in
                guard let id else { return }
                router.closeAssistant()
                linkedTitle = LinkedTitle(id: id)
                PushInbox.shared.libraryItemID = nil
            }
            .opensSportEventsFromPush(api: api)
            .onChange(of: PushInbox.shared.groupLink, initial: true) { _, url in
                guard let url else { return }
                openGroup(url)
                PushInbox.shared.groupLink = nil
            }
            .onOpenURL(perform: open)
    }

    /// One destination, as the root page of its tab.
    @ViewBuilder
    private func screen(for destination: AppTab) -> some View {
        switch destination {
        case .library, .lists, .worlds, .history:
            libraryScreen(for: destination)
        case .calendar:
            CalendarScreen(api: api, library: library, lists: lists)
        case .discover, .groups, .friends, .books, .manga, .music, .sports:
            exploreScreen(for: destination)
        case .home, .search, .insights, .settings:
            HomeScreen(
                api: api, library: library, lists: lists, imports: imports,
                onSelectTab: { router.select($0) },
                onShowLibrary: { router.showLibrary($0) }
            )
        }
    }

    @ViewBuilder
    private func libraryScreen(for destination: AppTab) -> some View {
        switch destination {
        case .lists:
            ListsScreen(lists: lists, library: library, api: api)
        case .worlds:
            libraryView { WorldsView(api: api) }
        case .history:
            libraryView {
                HistoryView(model: settings.models.history) { await settings.refreshLibrary() }
            }
        default:
            @Bindable var router = router
            LibraryView(api: api, library: library, lists: lists, filter: $router.libraryFilter)
        }
    }

    /// Worlds and History: pages that are also pushed elsewhere, here with the View menu over them.
    private func libraryView(@ViewBuilder _ page: () -> some View) -> some View {
        NavigationStack {
            page()
            #if os(iOS)
                .navigationBarTitleDisplayMode(.inline)
            #endif
                .tabBarRow { LibraryViewMenu() }
                .accountButton()
                .assistantButton()
        }
    }

    @ViewBuilder
    private func exploreScreen(for destination: AppTab) -> some View {
        switch destination {
        case .groups:
            GroupsScreen(groups: groups)
        case .friends:
            FriendsScreen(social: settings.models.social, board: settings.models.board)
        case .sports:
            SportsScreen(api: api)
        default:
            if let kind = destination.kind {
                KindScreen(kind: kind, api: api, library: library, lists: lists, discover: discover, imports: imports)
                    // Books, Manga and Music are the same view: each keeps its own state.
                    .id(kind)
            } else {
                DiscoverScreen(api: api, library: library, lists: lists, model: discover)
            }
        }
    }

    private func settingsScreen(showsDone: Bool) -> some View {
        SettingsView(context: settings, showsDone: showsDone)
    }

    struct LinkedTitle: Identifiable {
        let id: String
    }
}

private extension MainTabs {
    func open(_ url: URL) {
        // Whatever a link opens would otherwise cover a live card, mic and all.
        router.closeAssistant()
        // RootView opens friend invites and share links, signed in or out.
        if InviteLink(url) != nil || SharedLink(url) != nil {
            return
        }
        if let id = WidgetLink.libraryItemId(in: url) {
            linkedTitle = LinkedTitle(id: id)
        } else if let id = WidgetLink.sportEventId(in: url) {
            PushInbox.shared.sportEventID = id
        } else if !router.open(url) {
            openGroup(url)
        }
    }

    /// A group alert or link: the channel it names, or Groups (GRP-012).
    func openGroup(_ url: URL) {
        switch GroupLink(url) {
        case .groups?: router.select(.groups)
        // Groups opens itself for a channel request.
        case let .channel(request)?: groups.openRequest = request
        case nil: break
        }
    }
}

/// The unlock toast over the signed-in app, when the environment has a progress model (previews
/// have none).
private struct OptionalUnlockToast: ViewModifier {
    let model: ProgressModel?

    func body(content: Content) -> some View {
        if let model {
            content.unlockToast(model)
        } else {
            content
        }
    }
}
