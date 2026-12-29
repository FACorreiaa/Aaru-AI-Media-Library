import AaruAPI
import SwiftUI

typealias SharedRoadmap = Components.Schemas.SharedRoadmap

extension RoadmapSection {
    /// A shared roadmap (SHR-003) as the list screen's own steps. No row carries a library entry: a
    /// public link says nothing about anyone's library.
    static func sections(_ roadmap: SharedRoadmap) -> [RoadmapSection] {
        roadmap.steps.enumerated().map { index, step in
            RoadmapSection(
                id: index, heading: step.heading, note: step.note, missing: [],
                entries: step.items.map {
                    Entry(item: ListItem(title: $0.title), note: $0.note, optional: $0.optional ?? false, pair: $0.pair)
                }
            )
        }
    }
}

/// A shared roadmap in the share sheet: its name, then its steps, to read. Rows open nothing.
struct SharedRoadmapCard<Action: View>: View {
    let roadmap: SharedRoadmap
    /// "Track this in Aaru", above the steps so a long list never hides it.
    @ViewBuilder let action: Action

    var body: some View {
        VStack(alignment: .leading, spacing: 24) {
            Text(roadmap.name)
                .font(.aaruDisplay(.title, weight: .semibold))
                .foregroundStyle(Color(.ink))
                .fixedSize(horizontal: false, vertical: true)
            action
            ForEach(RoadmapSection.sections(roadmap)) { section in
                VStack(alignment: .leading, spacing: 12) {
                    RoadmapStepHeader(number: section.id + 1, section: section)
                        .accessibilityAddTraits(.isHeader)
                    ForEach(Array(section.entries.enumerated()), id: \.element.id) { index, entry in
                        RoadmapEntryLabel(entry: entry, pairStarts: section.pairStarts(at: index))
                            .accessibilityElement(children: .combine)
                    }
                }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}
