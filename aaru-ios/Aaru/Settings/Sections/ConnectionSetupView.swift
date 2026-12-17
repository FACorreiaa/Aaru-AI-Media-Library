import AaruAPI
import SwiftUI

/// Connect one MCP client: pick it, read its steps (GET /v1/agent/setup/{kind}), then create
/// a token. The server answers the same steps with the token filled in; they are shown once.
/// Muse is setup only: it builds the connector from a message and asks for the token in its own
/// secure prompt, so its token is made as `other` and shown on its own, next to the message.
struct ConnectionSetupView: View {
    typealias Kind = Components.Schemas.AgentMCPKind

    let model: ConnectionsModel

    @Environment(\.dismiss) private var dismiss
    @State private var kind: Kind = .claude
    @State private var name = ""
    @State private var allowsLibraryWrites = false
    @State private var allowsImports = false
    @State private var preview: Components.Schemas.AgentSetup?
    @State private var created: Components.Schemas.AgentTokenCreated?
    /// The Muse setup the created token is for, or nil for any other client.
    @State private var createdForMuse: Components.Schemas.AgentSetup?
    @State private var working = false
    @State private var problem: String?
    @State private var copiedStep: String?

    var body: some View {
        NavigationStack {
            Form {
                if let created, let muse = createdForMuse {
                    Section {
                        Text(created.secret)
                            .font(.system(.footnote, design: .monospaced))
                            .textSelection(.enabled)
                        copyButton(created.secret)
                    } header: {
                        Text("Your key")
                    } footer: {
                        Text(
                            """
                            This is the key your assistant asks for. Anyone with it can read your library, so \
                            treat it like a password; Aaru shows it only now. \
                            Paste your key only into your assistant's secure credential prompt, never into a chat.
                            """
                        )
                    }
                    steps(muse)
                } else if let created {
                    Section {
                        Text(
                            """
                            Your token is in the steps below. Anyone with it can read your library, so treat it \
                            like a password; Aaru shows it only now.
                            """
                        )
                        .font(.callout)
                    }
                    if let setup = created.setup {
                        steps(setup)
                    }
                } else {
                    Section("Agent") {
                        Picker("Agent", selection: $kind) {
                            ForEach(Kind.allCases, id: \.self) { kind in
                                Text(Self.label(kind.rawValue)).tag(kind)
                            }
                        }
                        .pickerStyle(.menu)
                        if !connectsOverOAuth {
                            TextField("Name", text: $name, prompt: Text(Self.label(kind.rawValue)))
                            Toggle(isOn: $allowsLibraryWrites) {
                                Text("Allow changes")
                                Text("One item at a time, as a tap would. Bigger changes wait for your approval.")
                            }
                            Toggle(isOn: $allowsImports) {
                                Text("Allow imports")
                                Text("It can hand Aaru a list to import. You review it here before anything is added.")
                            }
                        }
                    }
                    if !connectsOverOAuth {
                        Section {
                            Button {
                                Task { await create() }
                            } label: {
                                HStack {
                                    Text(Self.connectLabel(kind))
                                    if working {
                                        Spacer()
                                        ProgressView()
                                    }
                                }
                            }
                            .disabled(working)
                        }
                    }
                    if let preview {
                        steps(preview)
                    }
                }
                if let problem {
                    Section { Text(problem).foregroundStyle(Color(.danger)) }
                }
            }
            .paperPage()
            .navigationTitle("Connect your AI assistant")
            #if os(iOS)
                .navigationBarTitleDisplayMode(.inline)
            #endif
                .toolbar {
                    ToolbarItem(placement: .confirmationAction) {
                        Button(created == nil ? "Cancel" : "Done") { dismiss() }
                    }
                }
                .task(id: kind) { await loadPreview() }
        }
        // A token shown once must not vanish on a stray swipe.
        .interactiveDismissDisabled(created != nil)
    }

    /// Claude asks for approval in Aaru itself: no token to make here, only the steps.
    private var connectsOverOAuth: Bool {
        kind == .claude || preview?.auth == .oauth
    }

    @ViewBuilder
    private func steps(_ setup: Components.Schemas.AgentSetup) -> some View {
        ForEach(Array(setup.steps.enumerated()), id: \.offset) { _, step in
            Section {
                Text(step.text)
                    .font(.system(.footnote, design: .monospaced))
                    .textSelection(.enabled)
                copyButton(step.text)
                // The message only: Muse's setup never holds the token, and the token is never shared.
                if let message = Self.shareText(setup), message == step.text {
                    ShareLink(item: message) {
                        Label("Send setup to my computer", systemImage: "square.and.arrow.up")
                    }
                }
            } header: {
                Text(step.label)
            } footer: {
                if let note = step.note {
                    Text(note)
                }
            }
        }
        Section("Then ask your agent") {
            Text(setup.prompt).font(.footnote).textSelection(.enabled)
            copyButton(setup.prompt)
        }
    }

    private func copyButton(_ text: String) -> some View {
        Button {
            Pasteboard.copy(text)
            copiedStep = text
        } label: {
            Label(copiedStep == text ? "Copied" : "Copy", systemImage: copiedStep == text ? "checkmark" : "doc.on.doc")
        }
    }

    private func loadPreview() async {
        preview = nil
        // The steps are a convenience; creating still works without them.
        preview = await model.setup(for: kind)
    }

    private func create() async {
        working = true
        problem = nil
        defer { working = false }
        guard let tokenKind = Self.tokenKind(for: kind) else { return }
        let trimmed = name.trimmingCharacters(in: .whitespacesAndNewlines)
        let body = Components.Schemas.AgentTokenCreate(
            kind: tokenKind, name: trimmed.isEmpty ? Self.defaultName(for: kind) : trimmed,
            allowLibraryWrites: allowsLibraryWrites, allowImports: allowsImports
        )
        let museSetup = kind == .muse ? preview : nil
        switch await model.create(body) {
        case let .success(result):
            createdForMuse = museSetup
            created = result
        case let .failure(failure): problem = failure
            .message ?? String(localized: "The connection could not be created.")
        }
    }

    nonisolated static func label(_ kind: String) -> String {
        switch kind {
        case "claude": "Claude"
        case "muse": "Muse"
        case "claude_code": "Claude Code"
        case "codex": "Codex"
        case "hermes": "Hermes"
        case "gemini": "Gemini CLI"
        case "stremio": "Stremio"
        case "browser": String(localized: "Browser extension")
        case "music": String(localized: "Music scrobbler")
        default: String(localized: "MCP client")
        }
    }

    static func label(_ kind: Components.Schemas.AgentTokenKind) -> String {
        label(kind.rawValue)
    }

    /// The create button. Muse's stays generic: Muse is named only in the picker and its steps.
    nonisolated static func connectLabel(_ kind: Kind) -> String {
        kind == .muse ? String(localized: "Create a key") : String(localized: "Connect \(label(kind.rawValue))")
    }

    /// The kind a client's token is made as. Muse has no token kind of its own: its token is `other`.
    nonisolated static func tokenKind(for kind: Kind) -> Components.Schemas.AgentTokenKind? {
        kind == .muse ? .other : Components.Schemas.AgentTokenKind(rawValue: kind.rawValue)
    }

    /// A Muse token is named for Muse unless the user named it; the server names the others.
    nonisolated static func defaultName(for kind: Kind) -> String? {
        kind == .muse ? "Muse" : nil
    }

    /// What "Send setup to my computer" shares: Muse's message, which never holds the token. Nil for
    /// every other client, whose steps may hold it.
    nonisolated static func shareText(_ setup: Components.Schemas.AgentSetup) -> String? {
        guard setup.kind == .muse else { return nil }
        return setup.steps.first?.text
    }
}
