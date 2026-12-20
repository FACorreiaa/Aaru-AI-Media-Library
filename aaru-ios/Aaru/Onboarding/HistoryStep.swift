import AaruAPI
import SwiftUI

/// Bring your history (DESIGN.md §0a, the history path): Settings' Import inside the first run, in
/// place of the pickers. Pick a source, watch it match, approve its plan; Continue then goes on to
/// favorites from what landed, AI sharing and alerts. An import still matching keeps going behind
/// the flow, and its plan waits on Home: nothing is written before it is approved.
struct HistoryStep: View {
    let model: OnboardingModel
    let imports: ImportsModel
    let api: Client?
    let library: LibraryModel
    let lists: ListsModel
    let onBack: () -> Void
    let onSkip: () -> Void
    let onContinue: () -> Void

    @State private var path: [SettingsRoute] = []

    private var progress: ImportProgress {
        ImportProgress(imports.jobs)
    }

    var body: some View {
        NavigationStack(path: $path) {
            ImportPage(imports: imports) { path.append(.job($0)) }
                .toolbar {
                    ToolbarItem(placement: .navigation) {
                        Button("Back", systemImage: "chevron.backward", action: onBack)
                            .labelStyle(.titleAndIcon)
                    }
                    skipItem
                }
                .navigationDestination(for: SettingsRoute.self) { route in
                    if case let .job(id) = route {
                        ImportDetailView(id: id, imports: imports, library: library, lists: lists, api: api)
                            .hidingHistoryLink()
                            .toolbar { skipItem }
                    }
                }
        }
        .safeAreaInset(edge: .bottom, spacing: 0) { footer }
        // The list shows each job's state; while one matches with no plan open, it is read again.
        .task(id: progress == .matching && path.isEmpty) {
            while progress == .matching, path.isEmpty, !Task.isCancelled {
                try? await Task.sleep(for: .seconds(3))
                await imports.load()
            }
        }
    }

    private var skipItem: some ToolbarContent {
        ToolbarItem(placement: .primaryAction) {
            Button("Skip", action: onSkip)
                .disabled(model.isBusy)
                .accessibilityHint("Ends setup. What you saved stays.")
        }
    }

    private var footer: some View {
        VStack(spacing: AaruSpace.medium) {
            if let note = progress.note {
                Text(note)
                    .font(.footnote)
                    .foregroundStyle(Color(.muted))
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .fixedSize(horizontal: false, vertical: true)
            }
            OnboardingPill(label: progress.continueLabel, isBusy: model.isBusy, action: onContinue)
        }
        .frame(maxWidth: 520)
        .padding(.horizontal, 20)
        .padding(.top, AaruSpace.medium)
        .padding(.bottom, AaruSpace.small)
        .frame(maxWidth: .infinity)
        .background(Color(.paper))
    }
}

/// Where the account's imports stand, for the import screen's footer: what Continue says and the
/// line over it. Listening histories and captures fill no library, so they do not count.
enum ImportProgress: Equatable {
    /// No import yet, or only failed ones.
    case none
    /// One is still being read or matched.
    case matching
    /// One has a plan waiting for approval.
    case waiting
    /// One was approved: its titles are in the library.
    case landed

    init(_ jobs: [ImportJob]) {
        let library = jobs.filter { !$0.isListens && !$0.isCapture }
        if library.contains(where: \.isWorking) {
            self = .matching
        } else if library.contains(where: { $0.state == .planned }) {
            self = .waiting
        } else if library.contains(where: { $0.state == .succeeded || $0.state == .partial }) {
            self = .landed
        } else {
            self = .none
        }
    }

    var continueLabel: String {
        self == .none ? String(localized: "Skip import") : String(localized: "Continue")
    }

    /// Said plainly before going on: an import not yet approved has added nothing, so favorites
    /// cannot come from it yet.
    var note: String? {
        switch self {
        case .none, .landed: nil
        case .matching:
            String(localized: """
            Aaru keeps matching while you go on. The plan waits on Home, and nothing is added \
            until you approve it.
            """)
        case .waiting:
            String(localized: "Your plan waits on Home. Nothing is added until you approve it.")
        }
    }
}

extension ImportDetailView {
    /// The first run's copy (ONB-001): History would open over an app not shown yet.
    func hidingHistoryLink() -> Self {
        var copy = self
        copy.showsHistoryLink = false
        return copy
    }
}
