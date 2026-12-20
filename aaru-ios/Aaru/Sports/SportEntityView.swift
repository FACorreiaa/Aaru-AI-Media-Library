import AaruAPI
import SwiftUI

typealias SportEntityPage = Components.Schemas.SportEntityPage

/// What opens an entity's sheet (SPT-013): enough to draw its header before it loads.
struct SportEntityLink: Identifiable, Hashable {
    let kind: SportEntityKind
    let providerId: String
    let name: String
    var badgeUrl: String?

    var id: String {
        "\(kind.rawValue)/\(providerId)"
    }

    init(kind: SportEntityKind, providerId: String, name: String, badgeUrl: String? = nil) {
        self.kind = kind
        self.providerId = providerId
        self.name = name
        self.badgeUrl = badgeUrl
    }

    init(_ entity: SportEntity) {
        self.init(kind: entity.kind, providerId: entity.id, name: entity.name, badgeUrl: entity.badgeUrl)
    }
}

extension SportsModel {
    /// One league, team or player's page (SPT-013); nil when it failed.
    func entityPage(_ link: SportEntityLink) async -> SportEntityPage? {
        guard let api else { return nil }
        do {
            let output = try await api.getSportEntity(path: .init(kind: link.kind, id: link.providerId))
            if case let .ok(response) = output {
                return try response.body.json
            }
        } catch {
            return nil
        }
        return nil
    }
}

/// SPT-013: one league, team or player. Badge, name and Follow, then what is live, its next
/// fixtures and its results (the provider lists a few each way). A fighter's are their
/// promotion's cards. Opened from a follow card, an event's side or a search hit.
struct SportEntityView: View {
    let model: SportsModel
    let link: SportEntityLink

    @State private var page: SportEntityPage?
    @State private var failed = false
    @State private var openEvent: SportEventLink?
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            Group {
                if let page {
                    ScrollView {
                        VStack(alignment: .leading, spacing: 20) {
                            EntityHeader(model: model, entity: page.entity)
                            if page.unavailable {
                                QuietNote(String(localized: "Sports aren't answering right now."))
                            } else if page.live.isEmpty, page.next.isEmpty, page.previous.isEmpty {
                                if page.pending {
                                    HStack(spacing: 8) {
                                        ProgressView().controlSize(.small)
                                        QuietNote(String(localized: "Fetching fixtures…"))
                                    }
                                } else {
                                    QuietNote(String(localized: "No fixtures listed."))
                                }
                            } else {
                                part(String(localized: "Live"), page.live)
                                part(String(localized: "Next"), page.next)
                                part(String(localized: "Results"), page.previous)
                            }
                            SportsCredit()
                        }
                        .frame(maxWidth: 640, alignment: .leading)
                        .frame(maxWidth: .infinity)
                        .padding(16)
                    }
                } else if failed {
                    LoadFailedView(
                        title: String(localized: "Couldn't load \(link.name)"),
                        message: String(localized: "Try again in a moment.")
                    ) {
                        await load()
                    }
                } else {
                    ProgressView().frame(maxWidth: .infinity, maxHeight: .infinity)
                }
            }
            .background(Color(.paper))
            .navigationTitle(link.name)
            #if os(iOS)
                .navigationBarTitleDisplayMode(.inline)
            #endif
                .toolbar {
                    ToolbarItem(placement: .confirmationAction) {
                        Button("Done") { dismiss() }
                    }
                }
                .task { await load() }
                .sheet(item: $openEvent) { event in
                    SportEventDetailView(model: model, id: event.id)
                }
        }
    }

    @ViewBuilder
    private func part(_ title: String, _ events: [SportEvent]) -> some View {
        if !events.isEmpty {
            VStack(alignment: .leading, spacing: 6) {
                Text(title).eyebrow()
                VStack(spacing: 0) {
                    ForEach(Array(events.enumerated()), id: \.element.id) { index, event in
                        if index > 0 {
                            Divider().padding(.leading, 12)
                        }
                        SportEventRow(event: event, showsDay: true) { openEvent = SportEventLink(id: event.id) }
                    }
                }
                .card()
            }
        }
    }

    /// Loads the page, then asks again a few times while the server is still fetching.
    private func load() async {
        for attempt in 0 ..< 5 {
            if attempt > 0 {
                do {
                    try await Task.sleep(for: SportsRefresh.pendingDelay)
                } catch {
                    return
                }
            }
            guard let found = await model.entityPage(link) else {
                failed = page == nil
                return
            }
            page = found
            failed = false
            if !found.pending { return }
        }
    }
}

/// The entity's badge, name and what it is, with Follow.
private struct EntityHeader: View {
    let model: SportsModel
    let entity: SportEntity

    var body: some View {
        let following = model.isFollowing(entity)
        HStack(spacing: 12) {
            SportBadge(url: entity.badgeUrl, sport: entity.sport, size: 48)
            VStack(alignment: .leading, spacing: 2) {
                Text(entity.name)
                    .font(.aaruDisplay(.title3, weight: .semibold))
                    .foregroundStyle(Color(.ink))
                Text(entity.detail)
                    .font(.subheadline)
                    .foregroundStyle(Color(.muted))
                    .lineLimit(1)
            }
            .accessibilityElement(children: .combine)
            .accessibilityAddTraits(.isHeader)
            Spacer(minLength: 0)
            Button(following ? "Following" : "Follow", systemImage: following ? "checkmark" : "plus") {
                Task { await model.setFollowing(entity, !following) }
            }
            .buttonStyle(.bordered)
            .tint(following ? nil : Color(.accent))
            .disabled(model.changing.contains(entity.followKey))
        }
    }
}
