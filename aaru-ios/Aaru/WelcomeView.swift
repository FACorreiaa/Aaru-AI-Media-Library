import AaruAPI
import AuthenticationServices
import SwiftUI

/// The signed-out landing screen (DESIGN.md §0), the web landing's hero in the app: the privacy
/// pill, its headline and line, centred on an iPhone, with the owl, the pillars and sign-in.
struct WelcomeView: View {
    let api: Client?
    /// The server ended the last session (a 401): say so instead of a silent sign-out (UX-090).
    var signedOutByServer = false
    /// Apple's authorization and the raw nonce whose hash it carries.
    var onAppleAuthorization: (ASAuthorization, String) -> Void
    var onAppleError: (any Error) -> Void
    var onContinueWithEmail: () -> Void
    /// Nil when this build has no Google client: the button is not shown.
    var onContinueWithGoogle: (() -> Void)?

    @Environment(\.colorScheme) private var scheme
    @Environment(\.dynamicTypeSize) private var typeSize
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var nonce = ""
    /// Where the pointer or a finger is, for the 3D owl to look at (BRD-011).
    @State private var owlPointer: CGPoint?
    /// The iPhone's copy runs on past the pinned buttons: the fade and chevron over their top
    /// edge say there is more, until the end is in view.
    @State private var moreBelow = false

    #if os(iOS)
        @Environment(\.horizontalSizeClass) private var sizeClass
        private var isWide: Bool {
            sizeClass == .regular
        }
    #else
        private let isWide = true
    #endif

    var body: some View {
        Group {
            if isWide {
                wide
            } else {
                phone
            }
        }
        .background(Color(.paper).ignoresSafeArea())
        .foregroundStyle(Color(.ink))
        // Hover only. A finger is followed over the owl and the copy, never over `actions`:
        // a touch-down gesture there kept the Apple button from getting its tap.
        .owlFollows($owlPointer)
    }

    /// iPad and Mac: the owl beside the copy and the buttons.
    private var wide: some View {
        ScrollView {
            HStack(alignment: .center, spacing: AaruSpace.page) {
                owl
                    .frame(maxWidth: 380)
                    .owlFollowsTouch($owlPointer)
                VStack(alignment: .leading, spacing: 32) {
                    copy(centred: false, scale: .regular)
                        .owlFollowsTouch($owlPointer)
                    actions
                }
                .frame(maxWidth: 420)
            }
            .padding(48)
            .frame(maxWidth: .infinity)
        }
        .scrollBounceBehavior(.basedOnSize)
    }

    /// An iPhone: the owl over the copy, the buttons pinned to the bottom. The copy takes the
    /// larger type when it fits above the buttons and the smaller when not, and the owl takes
    /// the height left over, between a small owl and the full one, so the sub-line and the
    /// pillars stay above the buttons on every iPhone at the default text size. Where even
    /// that runs over (an iPhone SE, the larger text sizes) the page scrolls, and a fade with a
    /// chevron over the buttons' top edge says so. At the accessibility text sizes the buttons
    /// follow the copy instead of being pinned, so no text ever sits under them.
    private var phone: some View {
        let pinsActions = !typeSize.isAccessibilitySize
        let topPadding: CGFloat = 8
        let bottomPadding: CGFloat = 16
        return GeometryReader { proxy in
            ScrollView {
                VStack(spacing: AaruSpace.section) {
                    HeroStack(
                        available: proxy.size.height - topPadding - bottomPadding,
                        owlAspect: OwlStage.aspect,
                        spacing: AaruSpace.large
                    ) {
                        owl
                        ViewThatFits(in: .vertical) {
                            copy(centred: true, scale: .regular)
                            copy(centred: true, scale: .compact)
                        }
                    }
                    .owlFollowsTouch($owlPointer)
                    if !pinsActions {
                        actions
                    }
                }
                .padding(.horizontal, 24)
                .padding(.top, topPadding)
                .padding(.bottom, bottomPadding)
            }
            .scrollBounceBehavior(.basedOnSize)
            .scrollIndicatorsFlash(onAppear: true)
            .onScrollGeometryChange(for: Bool.self) { geometry in
                // `containerSize` is the visible height between the status bar and the pinned
                // buttons, and at rest the offset is minus the top inset: the content's end is in
                // view once offset, top inset and that height reach it.
                let visibleBottom = geometry.contentOffset.y + geometry.contentInsets.top
                    + geometry.containerSize.height
                return visibleBottom < geometry.contentSize.height - 1
            } action: { _, more in
                moreBelow = more
            }
        }
        // On the reader, not the scroll view: the reader ends at the buttons' top edge, while
        // the scroll view runs on beneath them.
        .overlay(alignment: .bottom) {
            if moreBelow {
                MoreBelowCue()
                    .transition(.opacity)
            }
        }
        .animation(reduceMotion ? nil : AaruMotion.ease(AaruMotion.fast), value: moreBelow)
        .safeAreaInset(edge: .bottom, spacing: 0) {
            if pinsActions {
                actions
                    .padding(.horizontal, 24)
                    .padding(.top, 12)
                    .padding(.bottom, 8)
                    .background(Color(.paper))
            }
        }
    }

    /// The web landing's hero copy (DESIGN.md §0): the wordmark, the privacy pill, the two-line
    /// headline with its second line in Accent, and the line under it; then the pillars. Centred
    /// on an iPhone as the web's is; leading beside the owl on an iPad or a Mac. `compact` is the
    /// same copy a step smaller, for an iPhone whose screen the larger type would overrun.
    private func copy(centred: Bool, scale: CopyScale) -> some View {
        let alignment: HorizontalAlignment = centred ? .center : .leading
        let textAlignment: TextAlignment = centred ? .center : .leading
        let compact = scale == .compact
        return VStack(alignment: alignment, spacing: compact ? AaruSpace.medium : AaruSpace.xlarge) {
            Image(.wordmark)
                .resizable()
                .scaledToFit()
                .frame(height: compact ? 28 : 34)
                .accessibilityLabel("Aaru")
            PrivacyPill()
            VStack(alignment: alignment, spacing: 0) {
                Text("Everything you watch, read and follow.")
                Text("One calm library.")
                    .foregroundStyle(Color(.accent))
            }
            .font(.aaruDisplay(compact ? .title : .largeTitle))
            .multilineTextAlignment(textAlignment)
            .fixedSize(horizontal: false, vertical: true)
            .accessibilityElement(children: .combine)
            .accessibilityAddTraits(.isHeader)
            Text("""
            TV shows, movies, anime, manga, books, music and sports in one private library. Bring your history, \
            leave whenever you like.
            """)
            .font(compact ? .body : .title3)
            .foregroundStyle(Color(.muted))
            .multilineTextAlignment(textAlignment)
            .fixedSize(horizontal: false, vertical: true)
            VStack(alignment: .leading, spacing: compact ? 10 : AaruSpace.large) {
                Pillar(symbol: "square.stack.3d.up", text: "One library, five plain statuses")
                Pillar(symbol: "lock", text: "Private by default. No public profile, no ads")
                Pillar(symbol: "arrow.down.doc", text: "Bring your history from Trakt, IMDb, Letterboxd and Goodreads")
            }
            .font(compact ? .callout : .body)
            .padding(.top, 4)
        }
        .frame(maxWidth: .infinity, alignment: centred ? .center : .leading)
    }

    private var actions: some View {
        VStack(spacing: 12) {
            if signedOutByServer {
                Label("You were signed out. Sign in again.", systemImage: "person.crop.circle.badge.exclamationmark")
                    .font(.callout)
                    .foregroundStyle(Color(.ink))
                    .frame(maxWidth: .infinity, alignment: .leading)
            }
            SignInWithAppleButton(.signIn) { request in
                nonce = SignInNonce.make()
                request.requestedScopes = [.fullName, .email]
                request.nonce = SignInNonce.sha256(nonce)
            } onCompletion: { result in
                switch result {
                case let .success(authorization): onAppleAuthorization(authorization, nonce)
                case let .failure(error): onAppleError(error)
                }
            }
            .signInWithAppleButtonStyle(scheme == .dark ? .white : .black) // brand-guard: allow
            .frame(height: 52)
            .clipShape(.rect(cornerRadius: AaruRadius.field, style: .continuous))
            if let onContinueWithGoogle {
                Button("Continue with Google", action: onContinueWithGoogle)
                    .buttonStyle(OutlineButtonStyle())
            }
            Button("Continue with email", action: onContinueWithEmail)
                .buttonStyle(OutlineButtonStyle())
            HStack(spacing: 6) {
                Link("Terms", destination: URL(string: "https://aaruapp.com/terms") ?? .applicationDirectory)
                Text("·")
                Link("Privacy", destination: URL(string: "https://aaruapp.com/privacy") ?? .applicationDirectory)
            }
            .font(.footnote)
            .foregroundStyle(Color(.muted))
            .padding(.top, 4)
            #if DEBUG || BETA
                APIStatusLabel(api: api)
                    .font(.caption2)
                    .foregroundStyle(Color(.muted))
                    .padding(.top, 4)
            #endif
        }
    }
}

private extension WelcomeView {
    /// The owl introduced, with what it is for VoiceOver. It is the 3D owl, off the
    /// disc (BRD-011); the still stands in under Reduce Motion, Low Power Mode or a failed load.
    @ViewBuilder var owl: some View {
        let label = Text("Aaru's mascot, a small white robot owl with glowing amber eyes")
        Owl3DView(label: label, pointer: owlPointer)
    }
}

/// The web landing's pill over the headline: an Accent dot and the privacy line, on Surface.
private struct PrivacyPill: View {
    var body: some View {
        HStack(spacing: 8) {
            Circle()
                .fill(Color(.accent))
                .frame(width: 6, height: 6)
                .accessibilityHidden(true)
            Text("Private by default. No ads, no feed.")
                .font(.subheadline.weight(.medium))
                .foregroundStyle(Color(.muted))
                .fixedSize(horizontal: false, vertical: true)
        }
        .pill(Color(.surface), edge: Color(.line))
    }
}

private struct Pillar: View {
    let symbol: String
    let text: LocalizedStringKey

    var body: some View {
        Label {
            Text(text)
                .fixedSize(horizontal: false, vertical: true)
        } icon: {
            Image(systemName: symbol)
                .foregroundStyle(.tint)
                .frame(width: 24)
        }
    }
}

/// The welcome copy's two sizes on an iPhone.
private enum CopyScale {
    case regular
    case compact
}

/// The owl over the copy on an iPhone. The copy is offered the height left after the smallest
/// owl, so a `ViewThatFits` inside it picks the larger type only when that fits; the owl then
/// takes what height remains, up to its full size. When even the smallest owl and the smaller
/// copy run past `available`, the stack is simply taller and its scroll view scrolls.
private struct HeroStack: Layout {
    /// The height visible above the pinned buttons.
    var available: CGFloat
    /// The owl's width over its height (`OwlStage.aspect`, passed in: a layout is not on the
    /// main actor).
    var owlAspect: CGFloat
    var spacing: CGFloat
    /// The owl's height: from small but still the owl, to the 160-point-wide owl.
    private var owlHeights: ClosedRange<CGFloat> {
        88 ... 160 / owlAspect
    }

    private func measure(width: CGFloat, subviews: Subviews) -> (owl: CGFloat, copy: CGFloat) {
        guard subviews.count == 2 else { return (0, 0) }
        let room = max(0, available - owlHeights.lowerBound - spacing)
        let copy = subviews[1].sizeThatFits(ProposedViewSize(width: width, height: room)).height
        let owl = min(max(available - spacing - copy, owlHeights.lowerBound), owlHeights.upperBound)
        return (owl, copy)
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let width = proposal.replacingUnspecifiedDimensions().width
        let size = measure(width: width, subviews: subviews)
        return CGSize(width: width, height: size.owl + spacing + size.copy)
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        guard subviews.count == 2 else { return }
        let size = measure(width: bounds.width, subviews: subviews)
        subviews[0].place(
            at: CGPoint(x: bounds.midX, y: bounds.minY),
            anchor: .top,
            proposal: ProposedViewSize(width: size.owl * owlAspect, height: size.owl)
        )
        subviews[1].place(
            at: CGPoint(x: bounds.minX, y: bounds.minY + size.owl + spacing),
            anchor: .topLeading,
            proposal: ProposedViewSize(width: bounds.width, height: size.copy)
        )
    }
}

/// Over the pinned buttons' top edge while the copy runs on below them: the copy fades into
/// the paper and a chevron points down. It only tells; scrolling is the page's own.
private struct MoreBelowCue: View {
    var body: some View {
        LinearGradient(
            colors: [Color(.paper).opacity(0), Color(.paper)],
            startPoint: .top,
            endPoint: .bottom
        )
        .frame(height: 44)
        .overlay(alignment: .bottom) {
            Image(systemName: "chevron.compact.down")
                .font(.title2.weight(.semibold))
                .foregroundStyle(Color(.muted))
                .padding(.bottom, 2)
        }
        .allowsHitTesting(false)
        .accessibilityHidden(true)
    }
}

/// Full-width outlined button, the quiet partner of the Sign in with Apple button.
struct OutlineButtonStyle: ButtonStyle {
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.body.weight(.semibold))
            .frame(maxWidth: .infinity, minHeight: 52)
            .foregroundStyle(Color(.ink))
            .overlay {
                RoundedRectangle(cornerRadius: AaruRadius.field, style: .continuous)
                    .strokeBorder(Color(.lineStrong), lineWidth: 1)
            }
            .contentShape(.rect(cornerRadius: AaruRadius.field, style: .continuous))
            .opacity(configuration.isPressed ? 0.75 : 1)
            .scaleEffect(configuration.isPressed && !reduceMotion ? 0.98 : 1)
            .animation(.snappy(duration: 0.15), value: configuration.isPressed)
    }
}

#Preview("Light") {
    WelcomeView(api: nil, onAppleAuthorization: { _, _ in }, onAppleError: { _ in }, onContinueWithEmail: {})
}

#Preview("Dark") {
    WelcomeView(api: nil, onAppleAuthorization: { _, _ in }, onAppleError: { _ in }, onContinueWithEmail: {})
        .preferredColorScheme(.dark)
}
