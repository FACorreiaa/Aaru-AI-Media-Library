import AaruAPI
import SwiftUI

/// `DiscoverCard` (DISC-001): a poster from a public row, on Home, Discover and the kind pages.
/// Not yet on the shelf, a tap opens its catalog page (`TitlePreviewView`, LIB-006), the + on the
/// poster adds it as planned and holding the + (or the poster) offers a status or a list; on the
/// shelf, it opens the item and wears a check. A release date shows as a badge. Every stack that
/// shows these cards registers `catalogDestination`.
struct DiscoverCard: View {
    let hit: CatalogHit
    /// The caller's item for this title, when they have it.
    let libraryItemID: String?
    /// "Tomorrow", "Nov 14", "Out now": see `releaseBadge`.
    var badge: String?
    /// Lines under the title in place of the year, e.g. On air's next episode (DISC-003).
    var lines: [String]?
    /// A row's fixed card width; nil fills a grid cell (the Seasons view).
    let width: CGFloat?
    let isAdding: Bool
    let onAdd: (LibraryStatus) -> Void
    let onAddToList: () -> Void

    private var kind: MediaKind {
        MediaKind(type: hit._type, isAnime: hit.isAnime)
    }

    var body: some View {
        Group {
            if let libraryItemID {
                NavigationLink(value: libraryItemID) { card }
                    .accessibilityLabel("\(hit.title), in your library")
            } else {
                NavigationLink(value: CatalogRoute(hit: hit)) { card }
                    .contextMenu {
                        ForEach(LibraryStatus.addable) { status in
                            Button(status.label(for: kind)) { onAdd(status) }
                        }
                        Divider()
                        Button("Add to list…", systemImage: "text.badge.plus", action: onAddToList)
                    }
                    .accessibilityLabel(hit.title)
                    .accessibilityHint("Opens its page. Hold to add.")
                    // Beside the link, not in its label, so a tap on the + adds instead of opening.
                    .overlay(alignment: .topTrailing) { addMenu }
                    .disabled(isAdding)
            }
        }
        .buttonStyle(.plain)
        .modifier(HoverLift())
    }

    private var card: some View {
        VStack(alignment: .leading, spacing: 6) {
            HomeArt(url: hit.posterUrl.flatMap(URL.init(string:)), aspect: kind.posterAspect)
                .overlay(alignment: .topTrailing) {
                    if libraryItemID != nil {
                        shelfMark.padding(6)
                    }
                }
                .overlay(alignment: .topLeading) {
                    if let badge {
                        // DESIGN.md "Mindspace": text on an accent fill is on-accent, never the scrim's light text.
                        HomeChip(text: badge, tint: Color(.accent), foreground: Color(.onAccent)).padding(6)
                    }
                }
                .overlay(alignment: .bottomLeading) {
                    if let kind = kindChip {
                        HomeChip(text: kind).padding(6)
                    }
                }
                .clipShape(RoundedRectangle(cornerRadius: AaruRadius.field, style: .continuous))
            VStack(alignment: .leading, spacing: 1) {
                Text(hit.title)
                    .font(.caption.weight(.semibold))
                    .lineLimit(2)
                    .multilineTextAlignment(.leading)
                ForEach(lines ?? [detail].compactMap(\.self), id: \.self) { line in
                    Text(line)
                        .font(.caption2)
                        .foregroundStyle(Color(.muted))
                        .lineLimit(1)
                }
            }
        }
        .frame(width: width)
        .frame(maxWidth: width == nil ? .infinity : nil, alignment: .leading)
        .contentShape(Rectangle())
    }

    /// The + on a poster not yet on the shelf: a tap adds it as planned, a hold offers the other
    /// statuses and "Add to list…".
    private var addMenu: some View {
        Menu {
            ForEach(LibraryStatus.addable) { status in
                Button(status.label(for: kind)) { onAdd(status) }
            }
            Divider()
            Button("Add to list…", systemImage: "text.badge.plus", action: onAddToList)
        } label: {
            shelfMark
                // The circle stays small; the tap target is the poster's corner.
                .padding(6)
                .frame(minWidth: 44, minHeight: 44, alignment: .topTrailing)
                .contentShape(.rect)
        } primaryAction: {
            onAdd(.wishlist)
        }
        .menuIndicator(.hidden)
        .buttonStyle(.borderless)
        .fixedSize()
        .accessibilityLabel("Add \(hit.title) to your library")
        .accessibilityHint(
            "Adds it as \(LibraryStatus.wishlist.label(for: kind)). Touch and hold for a status or a list."
        )
    }

    @ViewBuilder
    private var shelfMark: some View {
        if isAdding {
            ProgressView()
                .controlSize(.small)
                .padding(6)
                .background(.thinMaterial, in: Circle())
        } else {
            Image(systemName: libraryItemID == nil ? "plus" : "checkmark")
                .font(.caption.weight(.bold))
                .foregroundStyle(libraryItemID == nil ? Color(.ink) : Color(.onAccent))
                .frame(width: 26, height: 26)
                .background(
                    libraryItemID == nil ? AnyShapeStyle(.thinMaterial) : AnyShapeStyle(Color(.accent)),
                    in: Circle()
                )
                .accessibilityHidden(true)
        }
    }

    /// Rows mix kinds only for anime films; say "Film" there so a poster is not mistaken. An
    /// album wears its year here instead, with the artist under the name, unless a release date
    /// already says when (Coming soon, MUS-002).
    private var kindChip: String? {
        if kind == .music {
            return badge == nil ? hit.year.map(String.init) : nil
        }
        return hit.isAnime && hit._type == .movie ? String(localized: "Film") : nil
    }

    /// "2026", "2026 · James Clear" for a book, or the artist for an album.
    private var detail: String? {
        let parts = kind == .music ? [hit.byline] : [hit.year.map(String.init), hit.byline]
        let present = parts.compactMap(\.self)
        return present.isEmpty ? nil : present.joined(separator: " · ")
    }

    /// The row whose past release dates read "Out now"; elsewhere a past date shows nothing.
    nonisolated static let inTheatersRow = "movies_in_theaters"

    /// "Today", "Tomorrow", "In 3 days", "Nov 14" from a `YYYY-MM-DD` release date, and
    /// "Out now" for a past one in theaters. Nil when there is no date or it cannot be read.
    static func releaseBadge(
        _ releaseDate: String?, row: String, now: Date = .now, calendar: Calendar = .current
    ) -> String? {
        let parts = releaseDate?.split(separator: "-").compactMap { Int($0) } ?? []
        guard parts.count == 3,
              let day = calendar.date(from: DateComponents(year: parts[0], month: parts[1], day: parts[2]))
        else { return nil }
        let days = calendar.dateComponents([.day], from: calendar.startOfDay(for: now), to: day).day ?? 0
        switch days {
        case ..<0: return row == inTheatersRow ? String(localized: "Out now") : nil
        case 0: return String(localized: "Today")
        case 1: return String(localized: "Tomorrow")
        case 2 ... 6: return String(localized: "In \(days) days")
        default:
            let sameYear = calendar.component(.year, from: now) == parts[0]
            return day.formatted(sameYear ? .dateTime.month(.abbreviated).day() : .dateTime.month(.abbreviated).year())
        }
    }
}

/// The empty-library header above Discover: what Home becomes once something is tracked. The
/// same headline as Home's empty state (UX-075), with the two ways in: search, or an import. An
/// account whose library is all finished (an import of films seen) is not asked for its history
/// again, only for what comes next.
struct HomeWelcome: View {
    /// Nothing in the library at all.
    let isBlank: Bool
    let onSearch: () -> Void
    let onImport: () -> Void
    let onLibrary: () -> Void

    var body: some View {
        ViewThatFits(in: .horizontal) {
            HStack(alignment: .center, spacing: AaruSpace.medium) {
                symbol
                copy
                Spacer(minLength: AaruSpace.small)
                actions
            }
            VStack(alignment: .leading, spacing: AaruSpace.medium) {
                HStack(alignment: .top, spacing: AaruSpace.medium) {
                    symbol
                    copy
                }
                actions
            }
        }
        .padding(AaruSpace.large)
        .background(
            Color(.medallion).opacity(AaruAlpha.ghost),
            in: RoundedRectangle(cornerRadius: AaruRadius.panel, style: .continuous)
        )
        .accessibilityElement(children: .contain)
    }

    private var symbol: some View {
        Image(systemName: "sparkles.tv")
            .font(.title2)
            .foregroundStyle(Color(.accent))
            .accessibilityHidden(true)
    }

    private var copy: some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(isBlank ? HomeEmptyCopy.headline : HomeEmptyCopy.nextHeadline)
                .font(.subheadline.weight(.semibold))
                .accessibilityAddTraits(.isHeader)
            Text(
                isBlank
                    ? "Pick from the rows below, search, or bring your history from another app."
                    : "Nothing is planned or in progress. Pick from the rows below or search, and it lands here."
            )
            .font(.caption)
            .foregroundStyle(Color(.muted))
        }
        .fixedSize(horizontal: false, vertical: true)
    }

    private var actions: some View {
        HStack(spacing: AaruSpace.small) {
            Button("Search", action: onSearch)
                .buttonStyle(.borderedProminent)
            if isBlank {
                Button(HomeEmptyCopy.importAction, action: onImport)
                    .buttonStyle(.bordered)
            } else {
                Button("Your library", action: onLibrary)
                    .buttonStyle(.bordered)
            }
        }
    }
}

/// Home's one empty headline and import action, shared by the empty state and the welcome card.
enum HomeEmptyCopy {
    static let headline = String(localized: "Add something to see what's next")
    /// The library has titles, none of them planned or in progress.
    static let nextHeadline = String(localized: "What's next?")
    static let importAction = String(localized: "Bring your history")
}
