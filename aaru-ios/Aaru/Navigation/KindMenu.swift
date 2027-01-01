import SwiftUI

/// What Library and Explore can be narrowed to, in one order everywhere (FLD-002). Sports is not a
/// `MediaKind`: a match is never a title.
enum MediaChoice: String, CaseIterable, Identifiable {
    case all, show, film, anime, sports, book, manga, music

    var id: String {
        rawValue
    }

    init(_ kind: MediaKind?) {
        self = kind.flatMap { MediaChoice(rawValue: $0.rawValue) } ?? .all
    }

    /// Nil for all media, and for Sports.
    var kind: MediaKind? {
        MediaKind(rawValue: rawValue)
    }

    var label: String {
        switch self {
        case .all: String(localized: "All media")
        case .show: String(localized: "TV")
        case .sports: String(localized: "Sports")
        default: kind?.label ?? ""
        }
    }

    var symbol: String {
        switch self {
        case .all: "square.grid.2x2"
        case .sports: "sportscourt"
        default: kind?.symbol ?? ""
        }
    }
}

/// The one kind selector: a menu that reads what is chosen, on Library and on Explore.
struct KindMenu: View {
    @Binding var selection: MediaChoice
    let choices: [MediaChoice]

    var body: some View {
        Menu {
            Picker("Kind", selection: $selection) {
                ForEach(choices) { Label($0.label, systemImage: $0.symbol).tag($0) }
            }
            .pickerStyle(.inline)
            .labelsHidden()
        } label: {
            BarMenuLabel(text: selection.label)
        }
        .barMenu()
        .accessibilityLabel("Kind")
        .accessibilityValue(selection.label)
    }
}

/// A menu in the row under a tab's title: its choice and a chevron in a field's outline. Drawn 36 pt
/// tall, with a 44 pt target.
struct BarMenuLabel: View {
    let text: String

    var body: some View {
        HStack(spacing: 6) {
            Text(text)
                .font(.subheadline.weight(.medium))
                .lineLimit(1)
            Image(systemName: "chevron.down")
                .font(.caption2.weight(.semibold))
                .foregroundStyle(Color(.muted))
                .accessibilityHidden(true)
        }
        .foregroundStyle(Color(.ink))
        .padding(.horizontal, AaruSpace.medium)
        .frame(minHeight: 36)
        .background(Color(.surface), in: .rect(cornerRadius: AaruRadius.field))
        .overlay { RoundedRectangle(cornerRadius: AaruRadius.field).strokeBorder(Color(.lineStrong), lineWidth: 1) }
        .frame(minHeight: 44)
        .contentShape(.rect)
    }
}

/// The controls of such a row: side by side, or under each other at the accessibility text sizes,
/// where two menus are wider than an iPhone.
struct BarControls<Content: View>: View {
    @ViewBuilder let content: Content
    @Environment(\.dynamicTypeSize) private var typeSize

    var body: some View {
        let layout = typeSize.isAccessibilitySize
            ? AnyLayout(VStackLayout(alignment: .leading, spacing: AaruSpace.small))
            : AnyLayout(HStackLayout(spacing: AaruSpace.small))
        layout { content }
    }
}

/// An icon button in the same row: "New list", "New group", "Filters".
struct BarIcon: View {
    let symbol: String

    var body: some View {
        Image(systemName: symbol)
            .font(.body.weight(.medium))
            .foregroundStyle(Color(.accent))
            .frame(width: 44, height: 44)
            .contentShape(.rect)
    }
}

extension View {
    /// A menu drawn as its label only: the Mac would add a bezel and a second chevron.
    func barMenu() -> some View {
        menuStyle(.button)
            .buttonStyle(.plain)
            .menuIndicator(.hidden)
            .fixedSize()
    }

    /// A page's own filter field, under its title. Left to itself iPad folds it into a magnifier in
    /// the top bar, beside the avatar and a second one for Search.
    func filterField(_ text: Binding<String>, prompt: LocalizedStringKey) -> some View {
        #if os(iOS)
            searchable(text: text, placement: .navigationBarDrawer(displayMode: .automatic), prompt: prompt)
        #else
            searchable(text: text, prompt: prompt)
        #endif
    }

    /// A tab's row of controls, under its title and over what scrolls.
    func tabBarRow(@ViewBuilder _ row: () -> some View) -> some View {
        let row = row()
        return safeAreaInset(edge: .top, spacing: 0) {
            row
                .padding(.horizontal, AaruSpace.large)
                .padding(.vertical, AaruSpace.xsmall)
                .frame(maxWidth: .infinity, alignment: .leading)
                .background(Color(.paper), ignoresSafeAreaEdges: [])
        }
    }
}
