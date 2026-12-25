import AaruAPI
import SwiftUI

/// The phone's Home lists (HOME-001): a small poster, the title, the next episode and one check.
struct WatchingListView: View {
    let list: WatchingList
    let library: LibraryModel
    let api: Client?
    var onShowAll: (NowGroupRoute) -> Void
    /// Starts the "Now watching" Live Activity; nil on the Mac.
    var onStart: ((ContinueEntry) -> Void)?
    /// Shows a failed write in Home's banner.
    var onProblem: (String) -> Void

    /// Nil in previews.
    @Environment(ToastCenter.self) private var toasts: ToastCenter?

    var body: some View {
        VStack(alignment: .leading, spacing: AaruSpace.xxlarge) {
            ForEach(list.sections) { section in
                VStack(alignment: .leading, spacing: AaruSpace.small) {
                    heading(section)
                    ForEach(section.rows.prefix(WatchingList.limit)) { row in
                        WatchingRowView(row: row, isPending: library.nowPending.contains(row.id)) {
                            Task { await check(row) }
                        }
                        .markWatchedMenu(library.entry(row.id), api: api, library: library) {
                            if let onStart, let entry = HomeModel.continueEntry(row) {
                                Button("Watching now…", systemImage: "play.circle") { onStart(entry) }
                            }
                        }
                    }
                }
            }
            if list.backlogCount > 0 {
                Button {
                    onShowAll(NowGroupRoute(group: .watching, opensBacklog: true))
                } label: {
                    Label {
                        Text("Backlog · \(String(list.backlogCount))")
                    } icon: {
                        Image(systemName: "tray.full")
                    }
                    .frame(minHeight: 44)
                    .contentShape(.rect)
                }
                .buttonStyle(.plain)
                .font(.subheadline)
                .foregroundStyle(Color(.muted))
                .accessibilityHint("Titles imported as watching that you have not started here")
            }
        }
        .padding(.horizontal, AaruSpace.xlarge)
    }

    private func heading(_ section: WatchingList.Section) -> some View {
        HStack(alignment: .firstTextBaseline) {
            Text(section.title)
                .font(.aaruDisplay(.title3, weight: .semibold))
                .accessibilityAddTraits(.isHeader)
            Spacer()
            if section.rows.count > WatchingList.limit {
                HomeRowLink(
                    // With films the page behind it holds anime too, so it names no number.
                    label: section.hasFilms ? String(localized: "See all")
                        : String(localized: "All \(String(section.rows.count))")
                ) { onShowAll(section.route) }
                    .accessibilityLabel("All \(section.title)")
            }
        }
    }

    /// One tap: the next episode, or a film watched. The toast says it and offers Undo.
    private func check(_ row: WatchingList.Row) async {
        let action: NowAction = row.item.next == nil ? .finish : .tickNext
        let title = row.item.entry.title.title
        let write = await library.perform(action, on: row.item, api: api)
        if let problem = write.problem {
            onProblem(problem)
            return
        }
        #if os(iOS)
            if let next = row.item.next {
                await NowWatching.episodeWatched(libraryItemId: row.id, season: next.season, episode: next.number)
            }
        #endif
        guard let id = write.action else { return }
        let message = row.item.next.map {
            String(localized: "Marked \(EpisodeCode.short(season: $0.season, number: $0.number)) of \(title)")
        } ?? String(localized: "Marked \(title) watched")
        toasts?.show(message) { await library.undo(id, api: api) }
    }
}

private struct WatchingRowView: View {
    let row: WatchingList.Row
    let isPending: Bool
    let onCheck: () -> Void

    @Environment(\.dynamicTypeSize) private var dynamicType

    private var title: String {
        row.item.entry.title.title
    }

    var body: some View {
        HStack(spacing: AaruSpace.medium) {
            NavigationLink(value: row.id) {
                HStack(spacing: AaruSpace.medium) {
                    PosterView(url: row.item.entry.title.posterUrl.flatMap(URL.init(string:)), kind: row.item.kind)
                        .frame(width: 44)
                        .opacity(row.isPlayable ? 1 : AaruAlpha.half)
                    VStack(alignment: .leading, spacing: 2) {
                        titleLine
                        detail
                            .font(.subheadline)
                            .monospacedDigit()
                            .foregroundStyle(Color(.muted))
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                }
                .contentShape(.rect)
            }
            .buttonStyle(.plain)
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(title)
            .accessibilityValue(
                [row.isNew ? String(localized: "New") : nil, row.line, row.left].compactMap(\.self)
                    .joined(separator: ", ")
            )
            .accessibilityAddTraits(.isButton)
            if row.isPlayable {
                Button(action: onCheck) {
                    Image(systemName: isPending ? "checkmark.circle.fill" : "checkmark.circle")
                        .font(.title2)
                        .foregroundStyle(Color(.accent))
                        .frame(minWidth: 44, minHeight: 44)
                        .contentShape(.rect)
                }
                .buttonStyle(.plain)
                .disabled(isPending)
                .accessibilityLabel(checkLabel)
            }
        }
        .frame(minHeight: 66)
        .padding(.vertical, dynamicType.isAccessibilitySize ? AaruSpace.small : 0)
    }

    private var titleLine: some View {
        HStack(alignment: .firstTextBaseline, spacing: AaruSpace.small) {
            Text(title)
                .font(.body.weight(.semibold))
                // An up to date show steps back; muted ink stays readable where fading would not.
                .foregroundStyle(row.isPlayable ? Color(.ink) : Color(.muted))
                .lineLimit(dynamicType.isAccessibilitySize ? 3 : 1)
            if row.isNew {
                Text("New")
                    .font(.caption.weight(.bold))
                    .foregroundStyle(Color(.accent))
                    .fixedSize()
            }
        }
    }

    /// "S4 · E1 · The Arrival · 10 left": a long name gives way, what is left never does.
    @ViewBuilder private var detail: some View {
        if dynamicType.isAccessibilitySize {
            Text([row.line, row.left].compactMap(\.self).joined(separator: " · "))
        } else {
            HStack(spacing: 0) {
                Text(row.line).lineLimit(1)
                if let left = row.left {
                    Text(verbatim: " · \(left)").fixedSize()
                }
            }
        }
    }

    private var checkLabel: String {
        guard let next = row.item.next else { return String(localized: "Mark \(title) watched") }
        let code = EpisodeCode.short(season: next.season, number: next.number)
        return String(localized: "Mark \(title) \(code) watched")
    }
}
