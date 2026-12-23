import SwiftUI

/// The first screen (DESIGN.md §0a, 1): which kinds the user keeps, any number of them. Each
/// one chosen gets its own picker screen. "Bring your history instead" goes to the import in
/// their place, and the flow comes back from it to favorites.
struct KindsStep: View {
    @Bindable var model: OnboardingModel
    /// An import left waiting, matching or landed, said above the kinds with the way back to it.
    let started: StartedImport?
    let onSkip: () -> Void
    let onContinue: () -> Void
    let onImport: () -> Void
    let onResume: (StartedImport) -> Void

    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @Environment(\.horizontalSizeClass) private var sizeClass

    /// Two across on an iPhone, three on an iPad or a Mac. A column that only has to be 150 wide
    /// puts six across on an iPad, and the label breaks inside the word.
    private var columns: Int {
        sizeClass == .regular ? 3 : 2
    }

    var body: some View {
        OnboardingPage(
            title: String(localized: "What do you keep?"),
            subtitle: String(localized: "Pick what you watch, read and listen to. You can add the rest any time."),
            onSkip: onSkip,
            showsOwl: true
        ) {
            if let started {
                StartedImportCard(started: started) { onResume(started) }
                    .padding(.horizontal, 20)
            }
            LazyVGrid(
                columns: Array(repeating: GridItem(.flexible(), spacing: AaruSpace.medium), count: columns),
                spacing: AaruSpace.medium
            ) {
                ForEach(OnboardingKind.allCases) { kind in
                    KindCard(kind: kind, isOn: model.kinds.contains(kind)) { toggle(kind) }
                }
            }
            .padding(.horizontal, 20)
        } footer: {
            Button("Bring your history instead", action: onImport)
                .buttonStyle(OutlineCapsuleButtonStyle())
            Text("From Trakt, Letterboxd, Goodreads, MyAnimeList and more")
                .font(.footnote)
                .foregroundStyle(Color(.muted))
                .multilineTextAlignment(.center)
                .fixedSize(horizontal: false, vertical: true)
            OnboardingPill(label: String(localized: "Continue"), action: onContinue)
                .disabled(model.kinds.isEmpty)
        }
    }

    private func toggle(_ kind: OnboardingKind) {
        withAnimation(reduceMotion ? nil : AaruMotion.ease(AaruMotion.fast)) {
            if model.kinds.contains(kind) {
                model.kinds.remove(kind)
            } else {
                model.kinds.insert(kind)
            }
        }
    }
}

/// The import an earlier visit started, on the first screen.
private struct StartedImportCard: View {
    let started: StartedImport
    let onResume: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: AaruSpace.medium) {
            VStack(alignment: .leading, spacing: AaruSpace.xsmall) {
                Text(started.title)
                    .font(.headline)
                    .accessibilityAddTraits(.isHeader)
                Text(started.note)
                    .font(.subheadline)
                    .foregroundStyle(Color(.muted))
            }
            .fixedSize(horizontal: false, vertical: true)
            Button(started.action, action: onResume)
                .buttonStyle(.borderedProminent)
        }
        .padding(AaruSpace.large)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(Color(.surface), in: .rect(cornerRadius: AaruRadius.panel, style: .continuous))
        .accessibilityElement(children: .contain)
    }
}

/// One kind, a toggle: Surface at rest, an Accent ring and check when chosen.
private struct KindCard: View {
    let kind: OnboardingKind
    let isOn: Bool
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(spacing: AaruSpace.medium) {
                Image(systemName: kind.mediaKind.symbol)
                    .font(.title2)
                    .foregroundStyle(isOn ? Color(.accent) : Color(.muted))
                    .frame(width: 32)
                Text(kind.label)
                    .font(.body.weight(.semibold))
                Spacer(minLength: 0)
                Image(systemName: isOn ? "checkmark.circle.fill" : "circle")
                    .font(.title3)
                    .foregroundStyle(isOn ? Color(.accent) : Color(.lineStrong))
            }
            .padding(AaruSpace.large)
            .frame(maxWidth: .infinity, minHeight: 72)
            .background(
                isOn ? Color(.accent).opacity(AaruAlpha.tint) : Color(.surface),
                in: .rect(cornerRadius: AaruRadius.panel, style: .continuous)
            )
            .overlay {
                RoundedRectangle(cornerRadius: AaruRadius.panel, style: .continuous)
                    .strokeBorder(isOn ? Color(.accent) : Color(.line), lineWidth: isOn ? 2 : 1)
            }
            .contentShape(.rect(cornerRadius: AaruRadius.panel, style: .continuous))
        }
        .buttonStyle(.plain)
        .modifier(HoverLift())
        .accessibilityLabel(kind.label)
        .accessibilityAddTraits(isOn ? [.isButton, .isSelected] : .isButton)
    }
}
