import SwiftUI

/// The top of every page in Explore (FLD-002): its parts, then the kind selector with what the page
/// itself needs beside it. In one row where it fits, in two on a phone or in a narrow column.
struct ExploreBar<Accessory: View>: View {
    @ViewBuilder let accessory: Accessory

    @Environment(AppRouter.self) private var router
    @Environment(GroupsModel.self) private var groups: GroupsModel?

    var body: some View {
        ViewThatFits(in: .horizontal) {
            HStack(spacing: AaruSpace.medium) {
                sections.fixedSize()
                second
            }
            VStack(alignment: .leading, spacing: AaruSpace.small) {
                sections
                second
            }
        }
    }

    private var second: some View {
        HStack(spacing: AaruSpace.small) {
            if section != .groups {
                KindMenu(selection: choice, choices: choices)
            }
            accessory
        }
    }

    private var sections: some View {
        Picker("Explore", selection: Binding { section } set: { router.showExplore($0) }) {
            ForEach(ExploreSection.allCases) { section in
                Text(label(section)).tag(section)
            }
        }
        .pickerStyle(.segmented)
        .labelsHidden()
    }

    /// Groups says how many mentions wait: a segment has no badge of its own.
    private func label(_ section: ExploreSection) -> String {
        let mentions = groups?.mentionTotal ?? 0
        return section == .groups && mentions > 0 ? "\(section.label) · \(mentions.numeral)" : section.label
    }

    /// The part on screen: a kind's own page is its Today.
    private var section: ExploreSection {
        switch router.tab {
        case .groups, .friends: .groups
        case .discover: router.exploreSection
        default: .today
        }
    }

    private var choices: [MediaChoice] {
        MediaChoice.allCases.filter { $0 != .sports || router.sportsAvailable }
    }

    private var choice: Binding<MediaChoice> {
        Binding {
            router.tab == .sports ? .sports : MediaChoice(router.tab.kind ?? router.exploreKind)
        } set: { choice in
            if choice == .sports {
                router.select(.sports)
            } else {
                router.showExplore(kind: choice.kind)
            }
        }
    }
}

extension ExploreBar where Accessory == EmptyView {
    init() {
        self.init { EmptyView() }
    }
}

/// Explore's Groups: your groups, your friends and their Board.
struct SocialPicker: View {
    private enum Pane: Hashable {
        case groups, lately, board
    }

    @Environment(AppRouter.self) private var router

    var body: some View {
        Picker("Groups and friends", selection: pane) {
            Text("Groups").tag(Pane.groups)
            Text("Friends").tag(Pane.lately)
            Text("Board").tag(Pane.board)
        }
        .pickerStyle(.segmented)
        .labelsHidden()
    }

    private var pane: Binding<Pane> {
        Binding {
            guard router.tab == .friends else { return .groups }
            return router.friendsSection == .board ? .board : .lately
        } set: { pane in
            guard pane != .groups else { return router.select(.groups) }
            router.friendsSection = pane == .board ? .board : .lately
            router.select(.friends)
        }
    }
}
