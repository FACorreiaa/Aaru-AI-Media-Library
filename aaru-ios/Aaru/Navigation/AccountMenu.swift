import AaruAPI
import SwiftUI

/// The avatar's menu (FLD-002): what is about you rather than about a title. The same rows open
/// from the avatar in a tab's top bar and from the account row at the foot of a sidebar.
struct AccountMenuItems: View {
    @Environment(AppRouter.self) private var router

    var body: some View {
        Button("Profile", systemImage: "person.crop.circle") { router.accountSheet = .profile }
        Button("Insights", systemImage: AppTab.insights.symbol) { router.accountSheet = .insights }
        Button("Achievements", systemImage: "rosette") { router.accountSheet = .achievements }
        Menu("Recaps", systemImage: "sparkles") {
            ForEach(RecapPeriod.shortcuts(now: .now, calendar: .aaru)) { period in
                Button(period.label) { router.recap = period }
            }
        }
        Divider()
        Button("Settings", systemImage: AppTab.settings.symbol) { router.openSettings() }
        Button("Sign out…", systemImage: "rectangle.portrait.and.arrow.right") { router.asksToSignOut = true }
    }
}

/// The foot of the sidebar on iPad and Mac: your photo and name, with the same menu.
struct AccountRow: View {
    @Environment(SocialModel.self) private var social: SocialModel?

    var body: some View {
        Menu {
            AccountMenuItems()
        } label: {
            HStack(spacing: AaruSpace.small) {
                ProfileMedallion(account: social?.account, size: 28)
                Text(name).lineLimit(1)
                Spacer(minLength: 0)
            }
            .frame(minHeight: 44)
            .contentShape(.rect)
        }
        .menuStyle(.button)
        .buttonStyle(.plain)
        .menuIndicator(.hidden)
        .accessibilityLabel("Your account")
        .accessibilityValue(name)
    }

    private var name: String {
        social?.displayName ?? social?.handle.map { "@\($0)" } ?? String(localized: "Account")
    }
}

/// "Your groups" in the sidebar: each opens on its first channel, in Explore.
struct SidebarGroups: View {
    let groups: GroupsModel
    @AppStorage("sidebar.showsGroups") private var isExpanded = true

    var body: some View {
        if !groups.groups.isEmpty {
            DisclosureGroup("Your groups", isExpanded: $isExpanded) {
                ForEach(groups.groups, id: \.id) { group in
                    Button {
                        groups.openRequest = ChannelOpenRequest(group: group.id, channel: group.defaultChannelId)
                    } label: {
                        HStack(spacing: AaruSpace.small) {
                            Monogram(text: group.monogram, size: 24)
                            Text(group.name).lineLimit(1)
                            Spacer(minLength: 4)
                            UnreadBadge(unread: group.unread, mentions: group.mentions)
                        }
                        .frame(minHeight: 36)
                        .contentShape(.rect)
                    }
                    .buttonStyle(.plain)
                }
            }
            .font(.subheadline)
        }
    }
}

/// The avatar's sheets, its Recap and its sign out, over whichever tab is on screen.
struct AccountPresentation: ViewModifier {
    let api: Client?
    let library: LibraryModel
    let lists: ListsModel
    let onSignOut: () -> Void

    @Environment(AppRouter.self) private var router
    @Environment(ProgressModel.self) private var achievements: ProgressModel?

    func body(content: Content) -> some View {
        @Bindable var router = router
        content
            .sheet(item: $router.accountSheet) { sheet in
                page(sheet)
            }
            .recapStory($router.recap, api: api)
            .confirmationDialog("Sign out of Aaru?", isPresented: $router.asksToSignOut, titleVisibility: .visible) {
                Button("Sign out", role: .destructive, action: onSignOut)
            } message: {
                Text("Your library stays in your account.")
            }
    }

    @ViewBuilder
    private func page(_ sheet: AccountSheet) -> some View {
        switch sheet {
        case .profile:
            ProfileView(api: api, library: library, lists: lists) { kind in
                router.showLibrary(LibraryFilter(kind: kind))
            }
            .presentationDetents([.large])
        case .insights:
            stack { InsightsView(api: api, library: library) }
        case .achievements:
            if let achievements {
                stack { AchievementsView(model: achievements) }
            }
        }
    }

    private func stack(@ViewBuilder _ page: () -> some View) -> some View {
        NavigationStack {
            page()
                .toolbar {
                    ToolbarItem(placement: .cancellationAction) {
                        Button("Done") { router.accountSheet = nil }
                    }
                }
                .navigationDestination(for: String.self) { id in
                    LibraryEntryDestination(id: id, api: api, library: library, lists: lists)
                }
                .catalogDestination(api: api, library: library, lists: lists)
        }
        .assistantHost(api: api, library: library, lists: lists, isSheet: true)
        #if os(macOS)
            .frame(minWidth: 560, idealWidth: 720, minHeight: 640, idealHeight: 760)
        #endif
    }
}
