import AaruAPI
import SwiftUI

typealias ListShare = Components.Schemas.ListShare

extension ListShare {
    /// What the public page leaves out, for the list's owner; nil when it shows everything.
    var leftOutLine: String? {
        var lines: [String] = []
        if leftOut > 0 {
            lines.append(
                leftOut == 1
                    ? String(localized: "1 title can't be shown on a public page.")
                    : String(localized: "\(leftOut) titles can't be shown on a public page.")
            )
        }
        if unchecked > 0 {
            lines.append(
                unchecked == 1
                    ? String(localized: "1 title still being checked: update the link in a few minutes.")
                    : String(localized: "\(unchecked) titles still being checked: update the link in a few minutes.")
            )
        }
        return lines.isEmpty ? nil : lines.joined(separator: " ")
    }
}

/// A roadmap's public link (SHR-003): what it shows, said before one is made; then the link, Update
/// link when the list has changed since, and Stop sharing, which asks first because the address
/// never works again.
struct ShareListSheet: View {
    let api: Client?
    let listID: String
    let name: String

    private enum Stage {
        case loading
        case failed
        case ready(ListShare?)
    }

    @Environment(\.dismiss) private var dismiss
    @State private var stage = Stage.loading
    @State private var working = false
    @State private var confirmsStop = false
    @State private var problem: String?

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 20) {
                    Text(name)
                        .font(.aaruDisplay(.title2, weight: .semibold))
                        .foregroundStyle(Color(.ink))
                        .fixedSize(horizontal: false, vertical: true)
                    Text(
                        """
                        Anyone with the link sees this list's name, steps, notes and titles. Not your \
                        statuses, ratings or name. Your friends also see it's from you.
                        """
                    )
                    .font(.footnote)
                    .foregroundStyle(Color(.muted))
                    content
                    if let problem {
                        Text(problem).font(.footnote).foregroundStyle(Color(.danger))
                    }
                }
                .padding(20)
                .frame(maxWidth: 480, alignment: .leading)
                .frame(maxWidth: .infinity)
            }
            .background(Color(.paper))
            .navigationTitle("Share")
            #if os(iOS)
                .navigationBarTitleDisplayMode(.inline)
            #endif
                .toolbar {
                    ToolbarItem(placement: .cancellationAction) {
                        Button("Close") { dismiss() }
                    }
                }
        }
        #if os(iOS)
        .presentationDetents([.medium, .large])
        #endif
        .task { await load() }
        // A link made here is often tapped next: this sheet gives way to the share sheet.
        .onOpenURL { url in
            if SharedLink(url) != nil {
                dismiss()
            }
        }
    }

    @ViewBuilder private var content: some View {
        switch stage {
        case .loading:
            ProgressView().frame(maxWidth: .infinity, minHeight: 80)
        case .failed:
            Button("Try again") { Task { await load() } }
                .buttonStyle(.bordered)
        case .ready(nil):
            Button {
                Task { await share() }
            } label: {
                Text(working ? "Creating…" : "Create link")
                    .frame(maxWidth: .infinity, minHeight: 32)
            }
            .buttonStyle(.borderedProminent)
            .controlSize(.large)
            .disabled(working)
        case let .ready(share?):
            shared(share)
        }
    }

    @ViewBuilder private func shared(_ share: ListShare) -> some View {
        if let link = URL(string: share.url) {
            ShareLinkActions(link: link, name: name)
        }
        if let line = share.leftOutLine {
            Text(line).font(.footnote).foregroundStyle(Color(.muted))
        }
        if !share.current {
            HStack(spacing: 12) {
                Text("The link still shows the older version.")
                    .font(.subheadline)
                    .foregroundStyle(Color(.ink))
                Spacer(minLength: 8)
                Button("Update link") { Task { await self.share() } }
                    .buttonStyle(.bordered)
                    .disabled(working)
            }
        }
        Button("Stop sharing", role: .destructive) { confirmsStop = true }
            .disabled(working)
            .confirmationDialog("Stop sharing this list?", isPresented: $confirmsStop, titleVisibility: .visible) {
                Button("Stop sharing", role: .destructive) { Task { await stop() } }
                Button("Keep sharing", role: .cancel) {}
            } message: {
                Text("The link stops working for everyone, and sharing again makes a new one.")
            }
    }

    private func load() async {
        stage = .loading
        problem = nil
        guard let api else {
            stage = .failed
            return
        }
        do {
            switch try await api.getListShare(path: .init(id: listID)) {
            case let .ok(response):
                stage = try .ready(response.body.json.link)
            case let .default(_, error):
                problem = (try? error.body.json.message) ?? String(localized: "The link could not be loaded.")
                stage = .failed
            }
        } catch {
            problem = String(localized: "Aaru could not reach the server.")
            stage = .failed
        }
    }

    /// Makes the link, or brings it up to date at the same address.
    private func share() async {
        await run { api in
            switch try await api.shareList(path: .init(id: listID)) {
            case let .ok(response):
                stage = try .ready(response.body.json)
            case let .default(_, error):
                problem = (try? error.body.json.message) ?? String(localized: "The link could not be made.")
            }
        }
    }

    private func stop() async {
        await run { api in
            switch try await api.stopSharingList(path: .init(id: listID)) {
            case .noContent:
                stage = .ready(nil)
            case let .default(_, error):
                problem = (try? error.body.json.message)
                    ?? String(localized: "The list is still shared. Try again.")
            }
        }
    }

    private func run(_ work: (Client) async throws -> Void) async {
        guard let api, !working else { return }
        working = true
        problem = nil
        defer { working = false }
        do {
            try await work(api)
        } catch {
            problem = String(localized: "Aaru could not reach the server.")
        }
    }
}
