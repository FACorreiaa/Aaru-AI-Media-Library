import SwiftUI

/// A card's results, fight by fight, as the provider has posted them (SPT-009): by part of the
/// card, winner first, then how and when. Results arrive at the provider's pace, so a card under
/// way says so while none are in.
struct CardResults: View {
    let bouts: [SportBout]
    let status: SportEventStatus

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text("Results")
                .font(.aaruDisplay(.title3, weight: .semibold))
                .foregroundStyle(Color(.ink))
                .accessibilityAddTraits(.isHeader)
            if bouts.isEmpty {
                QuietNote(
                    status == .finished
                        ? String(localized: "No results are posted for this card yet.")
                        : String(localized: "Results appear here as they are posted, fight by fight.")
                )
            } else {
                ForEach(BoutSegments.of(bouts), id: \.name) { segment in
                    if !segment.name.isEmpty {
                        Text(segment.name).eyebrow()
                    }
                    VStack(spacing: 0) {
                        ForEach(Array(segment.bouts.enumerated()), id: \.offset) { index, bout in
                            if index > 0 {
                                Divider().padding(.leading, 12)
                            }
                            BoutRow(bout: bout)
                        }
                    }
                    .card()
                }
            }
        }
    }
}

private struct BoutRow: View {
    let bout: SportBout

    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            if let weight = bout.weightClass {
                Text(weight)
                    .font(.caption)
                    .foregroundStyle(Color(.muted))
            }
            Text(BoutText.headline(bout))
                .font(.body.weight(.semibold))
                .foregroundStyle(Color(.ink))
            if let detail = BoutText.detail(bout) {
                Text(detail)
                    .font(.subheadline)
                    .foregroundStyle(Color(.muted))
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.horizontal, 12)
        .padding(.vertical, 10)
        .accessibilityElement(children: .combine)
    }
}

/// How a fight reads: "Lopes def. Oliveira", then "KO (punches) · R1 · 0:58".
enum BoutText {
    static func headline(_ bout: SportBout) -> String {
        switch bout.outcome {
        case .win: String(localized: "\(bout.winner) def. \(bout.loser)")
        case .draw: String(localized: "\(bout.winner) and \(bout.loser) drew")
        case .noContest: String(localized: "\(bout.winner) vs. \(bout.loser): no contest")
        }
    }

    static func detail(_ bout: SportBout) -> String? {
        var parts: [String] = []
        if let method = bout.method, !method.isEmpty {
            parts.append(method)
        }
        if let round = bout.round {
            parts.append(String(localized: "R\(round)"))
        }
        if let time = bout.time {
            parts.append(time)
        }
        return parts.isEmpty ? nil : parts.joined(separator: " · ")
    }
}

/// A card's fights by part (main card, prelims), in card order.
enum BoutSegments {
    struct Segment {
        let name: String
        let bouts: [SportBout]
    }

    static func of(_ bouts: [SportBout]) -> [Segment] {
        var order: [String] = []
        var byName: [String: [SportBout]] = [:]
        for bout in bouts {
            let name = bout.segment ?? ""
            if byName[name] == nil {
                order.append(name)
            }
            byName[name, default: []].append(bout)
        }
        return order.map { Segment(name: $0, bouts: byName[$0] ?? []) }
    }
}
