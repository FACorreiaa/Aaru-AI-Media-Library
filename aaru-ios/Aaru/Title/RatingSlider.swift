import AaruCore
import SwiftUI

/// A rating from 0 to 10 in half points (LIB-009), on the title page and in the Board's composer: the
/// number large, the slider under it, and Clear. Not rated shows no fill and rests in the middle, so
/// it never reads as a 0.
struct RatingSlider: View {
    let rating: Double?
    /// Every step counts at once, for a form that saves nothing until it is posted.
    var isLive = false
    let onChange: (Double?) -> Void

    @State private var draft = RatingDraft()

    private var shown: Double? {
        draft.moved ?? rating
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            HStack(alignment: .firstTextBaseline) {
                Text("Rating")
                Spacer(minLength: AaruSpace.medium)
                Button("Clear") {
                    draft.clear()
                    onChange(nil)
                }
                .buttonStyle(.borderless)
                .font(.subheadline)
                .frame(minWidth: 44, minHeight: 44)
                .accessibilityLabel("Clear rating")
                .opacity(shown == nil ? 0 : 1)
                .disabled(shown == nil)
                .accessibilityHidden(shown == nil)
            }
            number
                .accessibilityHidden(true)
            slider
        }
        .onChange(of: rating) { draft.settle() }
        .onDisappear { draft.flush(save) }
    }

    private var number: some View {
        // The large number's line holds its height, so rating a title moves nothing below it.
        ZStack(alignment: .leadingFirstTextBaseline) {
            Text(verbatim: "0").font(.aaruDisplay(.largeTitle, weight: .semibold)).hidden()
            if let shown {
                HStack(alignment: .firstTextBaseline, spacing: 2) {
                    Text(verbatim: shown.formatted(.number.precision(.fractionLength(0 ... 1))))
                        .font(.aaruDisplay(.largeTitle, weight: .semibold))
                        .foregroundStyle(Color(.ink))
                        .monospacedDigit()
                    Text(verbatim: "/10")
                        .font(.subheadline)
                        .foregroundStyle(Color(.muted))
                }
            } else {
                Text("Not rated")
                    .foregroundStyle(Color(.muted))
            }
        }
    }

    private var slider: some View {
        Slider(value: position, in: Rating.scale, step: Rating.step) {
            Text("Rating")
        } minimumValueLabel: {
            Text(verbatim: "0").font(.caption).foregroundStyle(Color(.muted))
        } maximumValueLabel: {
            Text(verbatim: "10").font(.caption).foregroundStyle(Color(.muted))
        } onEditingChanged: { editing in
            if editing {
                hold()
            } else {
                draft.release(save)
            }
        }
        .labelsHidden()
        .tint(Color(shown == nil ? .line : .accent))
        .opacity(shown == nil ? 0.6 : 1)
        .frame(minHeight: 44)
        .sensoryFeedback(.selection, trigger: shown)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("Rating")
        .accessibilityValue(shown.map(BoardRules.scoreWords) ?? String(localized: "Not rated"))
        .accessibilityAdjustableAction { direction in
            let from = shown ?? RatingDraft.resting
            switch direction {
            case .increment: move(to: min(from + Rating.step, Rating.scale.upperBound))
            case .decrement: move(to: max(from - Rating.step, Rating.scale.lowerBound))
            @unknown default: break
            }
        }
    }

    private var position: Binding<Double> {
        Binding { shown ?? RatingDraft.resting } set: { move(to: $0) }
    }

    /// Touching the thumb where it rests is a choice too: letting go there gives a 5.
    private func hold() {
        let value = shown ?? RatingDraft.resting
        if isLive {
            onChange(value)
        } else {
            draft.hold(at: value)
        }
    }

    private func move(to value: Double) {
        if isLive {
            onChange(value)
        } else {
            draft.move(to: value, save)
        }
    }

    private func save(_ value: Double) {
        if value == rating {
            draft.settle()
        } else {
            onChange(value)
        }
    }
}

/// When the slider saves. Each save is one journaled, undoable action, so it saves once, a moment
/// after the last change and never while the thumb is held: a drag, a run of arrow keys on the Mac
/// and VoiceOver's swipes are one save each.
@MainActor
@Observable
final class RatingDraft {
    /// Where the thumb rests on a title not rated.
    static let resting = 5.0

    /// The rating shown until the title has it: kept through the save, so the thumb never jumps back.
    private(set) var moved: Double?

    @ObservationIgnored private let pause: Duration
    @ObservationIgnored private var isHeld = false
    @ObservationIgnored private var isUnsaved = false
    @ObservationIgnored private var waiting: Task<Void, Never>?

    init(pause: Duration = .milliseconds(500)) {
        self.pause = pause
    }

    func hold(at value: Double) {
        waiting?.cancel()
        isHeld = true
        isUnsaved = true
        moved = value
    }

    func move(to value: Double, _ save: @escaping (Double) -> Void) {
        isUnsaved = true
        moved = value
        if !isHeld {
            saveSoon(save)
        }
    }

    func release(_ save: @escaping (Double) -> Void) {
        isHeld = false
        if isUnsaved {
            saveSoon(save)
        }
    }

    /// Saves what waits now: the page is going.
    func flush(_ save: (Double) -> Void) {
        waiting?.cancel()
        isHeld = false
        guard isUnsaved, let value = moved else { return }
        isUnsaved = false
        save(value)
    }

    /// The title's rating changed: it shows from here, unless the slider has moved on.
    func settle() {
        if !isUnsaved {
            moved = nil
        }
    }

    /// Forgets what waits: the rating was cleared.
    func clear() {
        waiting?.cancel()
        isHeld = false
        isUnsaved = false
        moved = nil
    }

    private func saveSoon(_ save: @escaping (Double) -> Void) {
        waiting?.cancel()
        waiting = Task { [pause] in
            try? await Task.sleep(for: pause)
            guard !Task.isCancelled else { return }
            flush(save)
        }
    }
}

#Preview("Rating") {
    @Previewable @State var rating: Double? = 8.5
    @Previewable @State var none: Double?
    @Previewable @State var zero: Double? = 0
    VStack(spacing: AaruSpace.large) {
        RatingSlider(rating: rating) { rating = $0 }
        RatingSlider(rating: none) { none = $0 }
        RatingSlider(rating: zero) { zero = $0 }
    }
    .padding(AaruSpace.large)
}
