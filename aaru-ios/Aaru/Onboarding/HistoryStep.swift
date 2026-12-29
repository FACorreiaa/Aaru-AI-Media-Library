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

    @State private var path: NavigationPath

    /// `opening` is an import to show first: the one the first screen led back to.
    init(
        model: OnboardingModel, imports: ImportsModel, api: Client?, library: LibraryModel, lists: ListsModel,
        opening: String? = nil,
        onBack: @escaping () -> Void, onSkip: @escaping () -> Void, onContinue: @escaping () -> Void
    ) {
        self.model = model
        self.imports = imports
        self.api = api
        self.library = library
        self.lists = lists
        self.onBack = onBack
        self.onSkip = onSkip
        self.onContinue = onContinue
        _path = State(initialValue: opening.map { NavigationPath([SettingsRoute.job($0)]) } ?? NavigationPath())
    }

    private var progress: ImportProgress {
        ImportProgress(imports.jobs)
    }

    var body: some View {
        NavigationStack(path: $path) {
            ImportPage(imports: imports) { path.append(SettingsRoute.job($0)) }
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
                .pageDestinations(api: api, library: library, lists: lists)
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

/// An import this account already has while its first run is open: someone who left before
/// approving a plan must not find the flow at its start with no word of it. The one waiting for
/// the user comes first, then one still matching, then the newest that landed. Captures, listening
/// histories and failures have nothing to go back to.
struct StartedImport: Equatable {
    enum Stands { case waiting, matching, landed }

    let id: String
    let source: String
    let stands: Stands

    init?(_ jobs: [ImportJob]) {
        let library = jobs.filter { !$0.isListens && !$0.isCapture }
        func newest(_ fits: (ImportJob) -> Bool) -> ImportJob? {
            library.filter(fits).max { $0.createdAt < $1.createdAt }
        }
        let found: (ImportJob, Stands)? = if let job = newest({ $0.state == .planned }) {
            (job, .waiting)
        } else if let job = newest(\.isWorking) {
            (job, .matching)
        } else if let job = newest({ $0.state == .succeeded || $0.state == .partial }) {
            (job, .landed)
        } else {
            nil
        }
        guard let (job, stands) = found else { return nil }
        id = job.id
        source = job.sourceLabel
        self.stands = stands
    }

    var title: String {
        switch stands {
        case .waiting: String(localized: "Your \(source) import is ready to review")
        case .matching: String(localized: "Aaru is matching your \(source) import")
        case .landed: String(localized: "Your \(source) import is in your library")
        }
    }

    var note: String {
        switch stands {
        case .waiting: String(localized: "Nothing is in your library until you approve it.")
        case .matching: String(localized: "It goes on while you do something else.")
        case .landed: String(localized: "Go on from there to finish setting up.")
        }
    }

    var action: String {
        switch stands {
        case .waiting: String(localized: "Review import")
        case .matching: String(localized: "See how far it is")
        case .landed: String(localized: "Continue setup")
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
