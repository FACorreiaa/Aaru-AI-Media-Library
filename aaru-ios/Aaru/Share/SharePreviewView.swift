import AaruAPI
import AaruCore
import SwiftUI

typealias ShareLinkPreview = Components.Schemas.SharePreview

/// A share link opened in the app (SHR-002), signed in or out: who sent it (friends only), the
/// shared title, match, concert or roadmap (SHR-003), and one action. The web shows the same at
/// /s/{code} and /r/{code}.
struct SharePreviewView: View {
    let api: Client?
    let link: SharedLink
    let library: LibraryModel
    let lists: ListsModel
    /// Signed out: hands the link back (with `add` set for a title) to reopen after sign-in.
    let onSignIn: (SharedLink) -> Void

    @Environment(SessionStore.self) private var session
    @Environment(AppRouter.self) private var router
    @Environment(\.dismiss) private var dismiss

    private enum Stage {
        case loading
        case missing
        case failed
        case ready(ShareLinkPreview)
    }

    @State private var stage = Stage.loading
    @State private var adding = false
    @State private var autoAdded = false
    @State private var problem: String?
    @State private var openItem: String?
    @State private var openEvent: SharedEvent?

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 24) {
                    content
                }
                .padding(.horizontal, 20)
                .padding(.vertical, 24)
                .frame(maxWidth: 480, alignment: .leading)
                .frame(maxWidth: .infinity)
            }
            .background(Color(.paper))
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Close") { dismiss() }
                }
            }
            .navigationDestination(item: $openItem) { id in
                LibraryEntryDestination(id: id, api: api, library: library, lists: lists)
            }
        }
        .assistantHost(api: api, library: library, lists: lists, isSheet: true)
        .sheet(item: $openEvent) { event in
            SportEventDetailView(model: SportsModel(api: api), id: event.id)
        }
        .task { await load() }
    }

    @ViewBuilder private var content: some View {
        switch stage {
        case .loading:
            ProgressView().frame(maxWidth: .infinity, minHeight: 240)
        case .missing:
            ContentUnavailableView(
                "This link doesn't work",
                systemImage: "link",
                description: Text("Ask whoever sent it for a new one.")
            )
        case .failed:
            LoadFailedView(
                title: String(localized: "This link didn't load"),
                message: String(localized: "Aaru could not reach the server.")
            ) {
                await load()
            }
        case let .ready(preview):
            if let from = preview.from {
                ShareSenderLine(sender: from)
            }
            if preview.unavailable {
                ContentUnavailableView(
                    preview.kind == .concert
                        ? "This concert's details aren't available right now"
                        : "This match isn't available right now",
                    systemImage: preview.kind == .concert ? "music.mic" : "sportscourt",
                    description: Text("Try the link again later.")
                )
            } else if let title = preview.title {
                ShareTitleCard(title: title)
                titleAction(preview, title: title)
            } else if let event = preview.sportEvent {
                EventHeader(event: event)
                eventAction(event)
            } else if let roadmap = preview.list {
                SharedRoadmapCard(roadmap: roadmap) { roadmapAction }
                ReportSharedRoadmapButton(api: api, code: link.code)
            } else if let concert = preview.concert {
                ConcertRow(concert: concert)
                if !session.isSignedIn {
                    signInButton(String(localized: "Concerts near you on Aaru"), link: link)
                }
            }
            if let problem {
                Text(problem).font(.footnote).foregroundStyle(Color(.danger))
            }
            if let about = URL(string: "https://aaruapp.com/") {
                Link("What is Aaru?", destination: about)
                    .font(.footnote)
                    .foregroundStyle(Color(.muted))
            }
        }
    }

    @ViewBuilder private func titleAction(_ preview: ShareLinkPreview, title: TitleDetail) -> some View {
        let kind = MediaKind(type: title._type, isAnime: title.isAnime)
        if let itemID = preview.libraryItemId {
            HStack(spacing: 12) {
                Text(inLibrary(preview.status, kind: kind))
                    .foregroundStyle(Color(.muted))
                Spacer(minLength: 8)
                Button("Open") { openItem = itemID }
                    .buttonStyle(.bordered)
            }
        } else if session.isSignedIn {
            Button {
                Task { await add(title) }
            } label: {
                Text(adding ? "Adding…" : "Add to \(LibraryStatus.wishlist.label(for: kind))")
                    .frame(maxWidth: .infinity, minHeight: 32)
            }
            .buttonStyle(.borderedProminent)
            .controlSize(.large)
            .disabled(adding)
        } else {
            signInButton(String(localized: "Add to my Aaru"), link: link.addingTitle())
        }
    }

    @ViewBuilder private func eventAction(_ event: SportEvent) -> some View {
        if !session.isSignedIn {
            signInButton(String(localized: "Follow sports on Aaru"), link: link)
        } else if router.sportsAvailable {
            Button {
                openEvent = SharedEvent(id: event.id)
            } label: {
                Text("Open in Sports").frame(maxWidth: .infinity, minHeight: 32)
            }
            .buttonStyle(.borderedProminent)
            .controlSize(.large)
        }
    }

    @ViewBuilder private var roadmapAction: some View {
        if session.isSignedIn {
            Button {
                Task { await track() }
            } label: {
                Text(adding ? "Opening the review…" : "Track this in Aaru")
                    .frame(maxWidth: .infinity, minHeight: 32)
            }
            .buttonStyle(.borderedProminent)
            .controlSize(.large)
            .disabled(adding)
        } else {
            signInButton(String(localized: "Track this in Aaru"), link: link.addingTitle())
        }
    }

    /// Closes onto Welcome; RootView reopens the link once the person is signed in.
    private func signInButton(_ label: String, link: SharedLink) -> some View {
        Button {
            onSignIn(link)
            dismiss()
        } label: {
            Text(label).frame(maxWidth: .infinity, minHeight: 32)
        }
        .buttonStyle(.borderedProminent)
        .controlSize(.large)
    }

    /// "In your library · Watching".
    private func inLibrary(_ status: LibraryStatus?, kind: MediaKind) -> String {
        guard let status else { return String(localized: "In your library") }
        return String(localized: "In your library · \(status.label(for: kind))")
    }

    private func load() async {
        guard let api else {
            failed(status: nil)
            return
        }
        do {
            let preview: ShareLinkPreview
            switch try await api.getSharePreview(path: .init(code: link.code)) {
            case let .ok(response):
                preview = try response.body.json
            case let .default(status, _):
                failed(status: status)
                return
            }
            stage = .ready(preview)
            if link.add, !autoAdded, let title = preview.title, ShareAutoAdd.should(
                add: link.add, signedIn: session.isSignedIn, isTitle: preview.kind == .title,
                unavailable: preview.unavailable, alreadyInLibrary: preview.libraryItemId != nil
            ) {
                autoAdded = true
                await add(title)
            } else if link.add, !autoAdded, session.isSignedIn, preview.list != nil {
                autoAdded = true
                await track()
            }
        } catch {
            failed(status: nil)
        }
    }

    /// Only an unknown code says the link doesn't work; a failed reload keeps the card on screen.
    private func failed(status: Int?) {
        let showing = if case .ready = stage {
            true
        } else {
            false
        }
        switch ShareLoadFailure.after(status: status, showingContent: showing) {
        case .missing: stage = .missing
        case .retry: stage = .failed
        case .keep: break
        }
    }

    /// The shared roadmap as an import to review; this sheet closes so the review can open, the way
    /// "Add the chain" does. Nothing is added until it is approved.
    private func track() async {
        guard let api, !adding else { return }
        adding = true
        problem = nil
        defer { adding = false }
        do {
            switch try await api.planSharedRoadmap(path: .init(code: link.code)) {
            case let .accepted(response):
                let id = try response.body.json.id
                dismiss()
                try? await Task.sleep(for: .milliseconds(400))
                PushInbox.shared.importID = id
            case let .default(_, error):
                problem = (try? error.body.json.message) ?? String(localized: "The list was not added.")
            }
        } catch {
            problem = String(localized: "Aaru could not reach the server.")
        }
    }

    /// Plan to watch, the same write as a tap anywhere else; then the preview says it is theirs.
    private func add(_ title: TitleDetail) async {
        guard !adding else { return }
        adding = true
        problem = nil
        defer { adding = false }
        let ref = MediaRef(_type: title._type, ids: title.ids, title: title.title, year: title.year)
        if let failed = await library.add(ref, named: title.title, status: .wishlist, api: api) {
            problem = failed
            return
        }
        await load()
    }
}

/// A match to open from the share sheet, as a sheet item.
private struct SharedEvent: Identifiable {
    let id: String
}
