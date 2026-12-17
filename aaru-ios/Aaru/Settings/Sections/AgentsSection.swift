import SwiftUI

/// Connections → Agents (OUT-004): AI agents that reach the library over MCP, and the browser
/// extension (SCR-007). Lists the live ones, disconnects them, and opens the setup sheet that
/// mints an MCP token. The extension connects from the desktop browser itself.
struct AgentsSection: View {
    let model: ConnectionsModel

    @State private var connecting = false
    @State private var showsExtension = false
    @State private var disconnecting: AgentToken?

    var body: some View {
        Section {
            AssistantExamples()
            if !model.hasLoaded, model.isAvailable {
                ProgressView().frame(maxWidth: .infinity)
            }
            ForEach(model.agents, id: \.id) { token in
                ConnectionRow(token: token, detail: detail(token)) { disconnecting = token }
            }
            Button("Choose your assistant", systemImage: "sparkles") { connecting = true }
                .disabled(!model.isAvailable)
            Link(destination: AssistantExamples.guide) {
                Label("Learn more", systemImage: "arrow.up.forward.app")
            }
            Button("Browser extension", systemImage: "puzzlepiece.extension") { showsExtension = true }
        } header: {
            Text("Connect your AI assistant")
        } footer: {
            Text(
                """
                Claude, Claude Code, Codex, Hermes, Gemini CLI or any MCP client can read your library. If you allow \
                changes, it changes one item at a time, and you can undo it in History, in Your data. The \
                browser extension marks what you finish on streaming sites.
                """
            )
        }
        .confirmsDisconnect($disconnecting, stops: { token in
            token.kind == .browser
                ? String(localized: "This browser stops marking what you watch.")
                : String(localized: "\(token.name) can no longer reach your library.")
        }, perform: { token in
            Task { await model.disconnect(token) }
        })
        .sheet(isPresented: $connecting) {
            ConnectionSetupView(model: model)
        }
        .sheet(isPresented: $showsExtension) {
            BrowserExtensionView()
        }
    }

    private func detail(_ token: AgentToken) -> Text {
        let used = ConnectionRow.lastUsed(token)
        if token.kind == .browser {
            return Text("Marks what you watch · \(used)")
        }
        var access = token.scopes.contains(.library_colon_write)
            ? String(localized: "Can change one item at a time") : String(localized: "Read only")
        if token.scopes.contains(.imports_colon_write) {
            access += String(localized: " · can send imports")
        }
        return Text("\(ConnectionSetupView.label(token.kind)) · \(access) · \(used)")
    }
}

/// What a connection is for, in the user's words (OUT-004). Each question is answered by one tool
/// in the server's MCP catalog (`aaru-server-v2/internal/mcp/catalog.go`), and all three work on a
/// read-only connection, the default. The web's `ASSISTANT_EXAMPLES` asks the same three.
struct AssistantExamples: View {
    /// The public guide: every way to connect, signed out. `from=app` marks a visit from the app,
    /// like every app guide link: a guide page shows no pricing link when opened that way
    /// (App Store 3.1.1).
    static let guide = URL(string: "https://aaruapp.com/mcp?from=app") ?? .applicationDirectory

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            Text("What can it do?").font(.subheadline.weight(.semibold)).foregroundStyle(Color(.ink))
            Group {
                // list_airs, view calendar: episodes of tracked shows in the next days.
                Text("“What airs this week from the shows I follow?”")
                // list_airs, view up_next: what to continue and what to start, as on Home.
                Text("“What am I in the middle of, and what should I start next?”")
                // read_library, status wishlist and type book.
                Text("“Which books are on my plan-to-read list?”")
            }
            .font(.callout)
            .foregroundStyle(Color(.muted))
        }
        .padding(.vertical, 2)
        .accessibilityElement(children: .combine)
    }
}
