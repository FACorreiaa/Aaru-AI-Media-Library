import SwiftUI

/// The Field's note of the newest import (VIEWS.md `JobLedger`, collapsed): its file or source,
/// where it stands, and while it runs, the owl and how far matching has got. Opens the import.
struct LastImportCard: View {
    let job: ImportJob

    var body: some View {
        HStack(alignment: .top, spacing: AaruSpace.medium) {
            VStack(alignment: .leading, spacing: AaruSpace.xsmall) {
                Text("Last import").eyebrow()
                Text(job.filename ?? job.sourceLabel)
                    .font(.subheadline.weight(.medium))
                    .foregroundStyle(Color(.ink))
                    .lineLimit(1)
                    .truncationMode(.middle)
                Text(job.stateLabel)
                    .font(.footnote)
                    .monospacedDigit()
                    .foregroundStyle(Color(.muted))
                if job.isWorking, job.rowsTotal > 0 {
                    ProgressView(value: Double(min(job.rowsMatched, job.rowsTotal)), total: Double(job.rowsTotal))
                        .tint(Color(.accent))
                        .padding(.top, AaruSpace.xsmall)
                        .accessibilityHidden(true)
                }
            }
            Spacer(minLength: 0)
            if job.isWorking {
                AgentPresence(label: String(localized: "Aaru is matching this import"))
            } else {
                Image(systemName: "chevron.right")
                    .font(.footnote.weight(.semibold))
                    .foregroundStyle(Color(.muted))
                    .accessibilityHidden(true)
            }
        }
        .panel()
        .contentShape(.rect)
        .accessibilityElement(children: .combine)
    }
}

// MARK: Previews

#Preview("Last import") {
    VStack(spacing: AaruSpace.large) {
        LastImportCard(job: .sampleWorking)
        LastImportCard(job: .sampleDone)
    }
    .padding(AaruSpace.xlarge)
    .frame(width: 360)
}
