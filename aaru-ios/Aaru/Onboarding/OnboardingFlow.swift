import AaruAPI
import SwiftUI

/// ONB-001: a new account's first screens, once, before Home (DESIGN.md §0a). RootView shows it
/// in place of `MainTabs` (a branch, not a cover, so the Mac shows it too). Skip on every screen
/// ends the whole flow and keeps what was already saved. "Bring your history instead" is a branch:
/// the import, then back to favorites, AI sharing and alerts.
struct OnboardingFlow: View {
    let notifications: NotificationsModel
    /// AI sharing (PRV-002): asked on its own screen unless this account has already answered.
    let aiSharing: AISharingModel
    /// The history path's import screen: Settings' Import, inside the flow.
    let imports: ImportsModel
    let library: LibraryModel
    let lists: ListsModel
    /// The flow has ended, finished or skipped; `PUT /v1/me/onboarding` has gone out once.
    let onFinished: () -> Void

    @State private var model: OnboardingModel
    @State private var step: OnboardingScreen = .step(.kinds)
    /// Which way the last move went, so the next screen comes in from that side.
    @State private var forward = true
    /// The import the history screen opens on, when the first screen led back to one.
    @State private var opening: String?
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    init(
        api: Client?, library: LibraryModel, lists: ListsModel, imports: ImportsModel,
        notifications: NotificationsModel, aiSharing: AISharingModel,
        onFinished: @escaping () -> Void
    ) {
        self.notifications = notifications
        self.aiSharing = aiSharing
        self.imports = imports
        self.library = library
        self.lists = lists
        self.onFinished = onFinished
        _model = State(initialValue: OnboardingModel(
            api: api, library: library, asksAISharing: aiSharing.state == .unanswered
        ))
    }

    var body: some View {
        ZStack {
            screen
                .id(step)
                .transition(transition)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(Color(.paper).ignoresSafeArea())
        #if os(macOS)
            .frame(minWidth: 760, minHeight: 520)
        #endif
            // An import from an earlier visit is said on the first screen.
            .task { await imports.load() }
    }

    /// The screens slide in from the side they come from; with Reduce Motion they fade.
    private var transition: AnyTransition {
        reduceMotion ? .opacity : .push(from: forward ? .trailing : .leading)
    }

    @ViewBuilder private var screen: some View {
        switch step {
        case .step(.kinds):
            KindsStep(
                model: model,
                started: StartedImport(imports.jobs),
                onSkip: skip,
                onContinue: {
                    model.path = .picks
                    advance()
                },
                onImport: {
                    opening = nil
                    model.path = .history
                    advance()
                },
                onResume: resume
            )
        case .step(.history):
            HistoryStep(
                model: model, imports: imports, api: model.api, library: library, lists: lists,
                opening: opening, onBack: back, onSkip: skip, onContinue: { advance() }
            )
        case let .step(.pick(kind)):
            PickerStep(model: model, kind: kind, onBack: back, onSkip: skip) {
                Task {
                    if await model.save(kind) {
                        await move()
                    }
                }
            }
        case .step(.favorites):
            FavoritesStep(model: model, onBack: back, onSkip: skip) { advance() }
        case .step(.related):
            RelatedStep(model: model, onBack: back, onSkip: skip) {
                Task {
                    if await model.saveRelated() {
                        await move()
                    }
                }
            }
        case .aiSharing:
            AISharingStep(model: aiSharing, onBack: back, onSkip: skip) { advance() }
        case .step(.notifications):
            NotificationsStep(
                sample: model.sampleAiring, notifications: notifications,
                onBack: back, onSkip: skip, onDone: { advance() }
            )
        }
    }

    private func advance() {
        Task { await move() }
    }

    /// The first screen's way back to an import already started: its plan (or its progress), or,
    /// once it is in the library, on to the screens that follow the import.
    private func resume(_ started: StartedImport) {
        model.path = .history
        if started.stands == .landed {
            Task { await move(from: .step(.history)) }
        } else {
            opening = started.id
            advance()
        }
    }

    /// To the next screen, or out at the end. The related screen and what comes after it depend
    /// on the related answer, so the move waits for it when the next screen is not a picker or
    /// favorites.
    private func move(from: OnboardingScreen? = nil) async {
        let current = from ?? step
        // Back from the import: favorites and alerts follow what the library now holds.
        if current == .step(.history) {
            await model.readLibrary()
        }
        var next = model.screen(after: current)
        if next?.waitsForRelated ?? true {
            await model.awaitRelated()
            next = model.screen(after: current)
        }
        guard let next else {
            model.finish(skipped: false)
            onFinished()
            return
        }
        go(to: next, forward: true)
    }

    private func back() {
        guard let previous = model.screen(before: step) else { return }
        go(to: previous, forward: false)
    }

    private func go(to next: OnboardingScreen, forward: Bool) {
        model.clearProblem()
        aiSharing.problem = nil
        self.forward = forward
        withAnimation(reduceMotion ? nil : AaruMotion.ease()) {
            step = next
        }
    }

    private func skip() {
        model.finish(skipped: true)
        onFinished()
    }
}

private extension OnboardingScreen {
    /// Related titles, and the screens that only follow once the related answer is in.
    var waitsForRelated: Bool {
        switch self {
        case .aiSharing, .step(.related), .step(.notifications): true
        case .step: false
        }
    }
}
