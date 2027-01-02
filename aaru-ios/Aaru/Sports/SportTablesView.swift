import SwiftUI

/// Sports → Tables (SPT-006): the standings of the leagues the user follows and of their
/// followed teams' leagues, one card a league. Followed teams carry the accent edge.
struct SportTablesView: View {
    let model: SportsModel
    let onFind: () -> Void

    var body: some View {
        Group {
            if let list = model.standings {
                if list.items.isEmpty {
                    ContentUnavailableView {
                        Label("No tables yet", systemImage: "list.number")
                    } description: {
                        Text("Follow a league or a team to see its table here.")
                    } actions: {
                        Button("Find leagues and teams", action: onFind)
                            .buttonStyle(.bordered)
                    }
                } else {
                    ScrollView {
                        LazyVStack(alignment: .leading, spacing: 24) {
                            ForEach(list.items, id: \.leagueId) { standings in
                                StandingsCard(standings: standings)
                            }
                            SportsCredit()
                        }
                        .frame(maxWidth: 720, alignment: .leading)
                        .frame(maxWidth: .infinity)
                        .padding(16)
                    }
                }
            } else if model.standingsFailed {
                LoadFailedView(
                    title: String(localized: "Couldn't load the tables"),
                    message: String(localized: "Try again in a moment.")
                ) { await model.loadStandings() }
            } else {
                ProgressView()
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
    }
}

/// One league's table: its badge, name and season over the rows, by group when it has them.
struct StandingsCard: View {
    let standings: SportStandings

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(spacing: 10) {
                SportBadge(url: standings.badgeUrl, sport: standings.sport, size: 24)
                Text(standings.league ?? String(localized: "League"))
                    .font(.aaruDisplay(.headline, weight: .semibold))
                    .foregroundStyle(Color(.ink))
                if let season = standings.season {
                    Text(season)
                        .font(.subheadline)
                        .foregroundStyle(Color(.muted))
                }
                Spacer(minLength: 0)
            }
            .accessibilityElement(children: .combine)
            .accessibilityAddTraits(.isHeader)
            if standings.pending {
                HStack(spacing: 8) {
                    ProgressView().controlSize(.small)
                    QuietNote(String(localized: "Fetching the table…"))
                }
            } else if standings.rows.isEmpty {
                QuietNote(String(localized: "No table for this league."))
            } else {
                ForEach(StandingsGroups.of(standings.rows), id: \.name) { group in
                    if !group.name.isEmpty {
                        Text(group.name).eyebrow()
                    }
                    StandingsTable(rows: group.rows)
                }
            }
        }
    }
}

/// The rows as a table. Compact widths show rank, team, played, difference and points; wider
/// ones add won, drawn, lost and form. The provider's note (promotion, relegation) sits under
/// a team, quietly.
struct StandingsTable: View {
    let rows: [SportStandingRow]

    #if os(iOS)
        @Environment(\.horizontalSizeClass) private var sizeClass
        private var wide: Bool {
            sizeClass == .regular
        }
    #else
        private let wide = true
    #endif

    var body: some View {
        VStack(spacing: 0) {
            header
            ForEach(Array(rows.enumerated()), id: \.offset) { index, row in
                Divider().padding(.leading, 12)
                StandingRowView(row: row, wide: wide, notesChange: notesChange(at: index))
            }
        }
        .card()
    }

    /// A note shows on the first row that has it, so "Promotion" is said once for its places.
    private func notesChange(at index: Int) -> Bool {
        guard let note = rows[index].note, !note.isEmpty else { return false }
        return index == 0 || rows[index - 1].note != note
    }

    private var header: some View {
        HStack(spacing: 8) {
            Text("#").frame(width: 24, alignment: .trailing)
            Text("Team").frame(maxWidth: .infinity, alignment: .leading)
            StandingNumbers.header(wide: wide)
        }
        .font(.caption.weight(.semibold))
        .foregroundStyle(Color(.muted))
        .padding(.horizontal, 12)
        .padding(.vertical, 8)
        .accessibilityHidden(true)
    }
}

private struct StandingRowView: View {
    let row: SportStandingRow
    let wide: Bool
    let notesChange: Bool

    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            HStack(spacing: 8) {
                Text("\(row.rank)")
                    .monospacedDigit()
                    .foregroundStyle(Color(.muted))
                    .frame(width: 24, alignment: .trailing)
                HStack(spacing: 8) {
                    SportBadge(url: row.team.badgeUrl, size: 20)
                    Text(row.team.name)
                        .fontWeight(row.isFavorite ? .semibold : .regular)
                        .foregroundStyle(Color(.ink))
                        .lineLimit(1)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                StandingNumbers(row: row, wide: wide)
            }
            .font(.subheadline)
            if notesChange, let note = row.note {
                Text(note)
                    .font(.caption)
                    .foregroundStyle(Color(.muted))
                    .padding(.leading, 32)
            }
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 8)
        .background(row.isFavorite ? Color(.accent).opacity(AaruAlpha.tint) : .clear)
        .overlay(alignment: .leading) {
            if row.isFavorite {
                Rectangle()
                    .fill(Color(.accent))
                    .frame(width: 3)
                    .accessibilityHidden(true)
            }
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(StandingNumbers.spoken(row))
    }
}

/// The numbers at the end of a row, and their header.
struct StandingNumbers: View {
    let row: SportStandingRow
    let wide: Bool

    var body: some View {
        HStack(spacing: 8) {
            cell(row.played)
            if wide {
                cell(row.won)
                cell(row.drawn)
                cell(row.lost)
            }
            cell(row.goalDifference, signed: true)
            cell(row.points)
                .fontWeight(.semibold)
                .foregroundStyle(Color(.ink))
            if wide {
                Text(row.form.map(Self.lastFive) ?? "")
                    .font(.caption.monospaced())
                    .foregroundStyle(Color(.muted))
                    .frame(width: 56, alignment: .trailing)
            }
        }
        .monospacedDigit()
        .foregroundStyle(Color(.ink))
    }

    private func cell(_ value: Int?, signed: Bool = false) -> some View {
        Text(value.map { signed && $0 > 0 ? "+\($0)" : "\($0)" } ?? "–")
            .frame(width: 30, alignment: .trailing)
    }

    static func header(wide: Bool) -> some View {
        HStack(spacing: 8) {
            column(String(localized: "P"))
            if wide {
                column(String(localized: "W"))
                column(String(localized: "D"))
                column(String(localized: "L"))
            }
            column(String(localized: "GD"))
            column(String(localized: "Pts"))
            if wide {
                Text("Form").frame(width: 56, alignment: .trailing)
            }
        }
    }

    private static func column(_ title: String) -> some View {
        Text(title).frame(width: 30, alignment: .trailing)
    }

    /// The last five results, newest last.
    static func lastFive(_ form: String) -> String {
        String(form.suffix(5))
    }

    /// "1st, Arsenal, 85 points from 38 played, goal difference plus 44".
    static func spoken(_ row: SportStandingRow) -> String {
        var parts = [row.rank.formatted(.number), row.team.name]
        if let points = row.points {
            parts.append(String(localized: "\(points) points"))
        }
        if let played = row.played {
            parts.append(String(localized: "\(played) played"))
        }
        if let difference = row.goalDifference {
            parts.append(String(localized: "goal difference \(difference)"))
        }
        if row.isFavorite {
            parts.append(String(localized: "You follow this team"))
        }
        return parts.joined(separator: ", ")
    }
}

/// A table's rows by the provider's group (a conference), in table order; one unnamed group
/// when the league has none.
enum StandingsGroups {
    struct Group {
        let name: String
        let rows: [SportStandingRow]
    }

    static func of(_ rows: [SportStandingRow]) -> [Group] {
        var order: [String] = []
        var byName: [String: [SportStandingRow]] = [:]
        for row in rows {
            let name = row.group ?? ""
            if byName[name] == nil {
                order.append(name)
            }
            byName[name, default: []].append(row)
        }
        return order.map { Group(name: $0, rows: byName[$0] ?? []) }
    }
}

/// One league's table as a sheet, from an event's "Table".
struct LeagueTableSheet: View {
    let model: SportsModel
    let leagueId: String

    @State private var standings: SportStandings?
    @State private var failed = false
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            Group {
                if let standings {
                    ScrollView {
                        VStack(alignment: .leading, spacing: 16) {
                            StandingsCard(standings: standings)
                            SportsCredit()
                        }
                        .frame(maxWidth: 720, alignment: .leading)
                        .frame(maxWidth: .infinity)
                        .padding(16)
                    }
                } else if failed {
                    LoadFailedView(
                        title: String(localized: "Couldn't load the table"),
                        message: String(localized: "Try again in a moment.")
                    ) { await load() }
                } else {
                    ProgressView().frame(maxWidth: .infinity, maxHeight: .infinity)
                }
            }
            .background(Color(.paper))
            .navigationTitle(standings?.league ?? String(localized: "Table"))
            #if os(iOS)
                .navigationBarTitleDisplayMode(.inline)
            #endif
                .toolbar {
                    ToolbarItem(placement: .confirmationAction) {
                        Button("Done") { dismiss() }
                    }
                }
                .task { await load() }
        }
        #if os(macOS)
        .frame(minWidth: 480, minHeight: 520)
        #endif
    }

    /// Fetches, and again a few times while the server is still fetching.
    private func load() async {
        for _ in 0 ... SportsRefresh.pendingRetries {
            if let fresh = await model.standings(leagueId: leagueId) {
                standings = fresh
                failed = false
                guard fresh.pending else { return }
            } else if standings == nil, !Task.isCancelled {
                failed = true
                return
            }
            do {
                try await Task.sleep(for: SportsRefresh.pendingDelay)
            } catch {
                return
            }
        }
    }
}
