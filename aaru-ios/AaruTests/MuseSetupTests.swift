import AaruAPI
import Foundation
import Testing
@testable import Aaru

/// Connect Muse (OUT-004): Muse is setup only. Its token is made as `other`, and "Send setup to my
/// computer" shares the message alone, never the token.
struct MuseSetupTests {
    private static let message = "Create a custom connector named Aaru. It is a remote MCP server using streamable "
        + "HTTP at https://api.aaruapp.com/v1/mcp. It needs the header \\\"Authorization: Bearer <key>\\\". Ask me "
        + "for the key through your secure credential prompt, not in this chat. "
        + "Then list its tools to check that it works."

    /// `GET /v1/agent/setup/muse` as the server answers it (aaru-server-v2 museSetup).
    private static let museJSON = """
    {"kind":"muse","title":"Muse","auth":"token","url":"https://api.aaruapp.com/v1/mcp",
     "steps":[{"label":"Send Muse this message","language":"text","text":"\(message)",
       "note":"Paste your key only into your assistant's secure credential prompt, never into a chat."}],
     "prompt":"You are connected to my Aaru library."}
    """

    @Test
    func museDecodesAndSharesOnlyTheMessage() throws {
        let setup = try JSONDecoder().decode(Components.Schemas.AgentSetup.self, from: Data(Self.museJSON.utf8))
        #expect(setup.kind == .muse)

        let shared = try #require(ConnectionSetupView.shareText(setup))
        #expect(shared.contains("https://api.aaruapp.com/v1/mcp"))
        #expect(shared.contains("named Aaru"))
        #expect(shared.contains("secure credential prompt"))
        #expect(!shared.contains("aaru_mcp_"))
        #expect(!shared.contains("PASTE_YOUR_TOKEN_HERE"))
    }

    @Test
    func otherClientsShareNothing() {
        let codex = Components.Schemas.AgentSetup(
            kind: .codex, title: "Codex", auth: .token, url: "https://api.aaruapp.com/v1/mcp",
            steps: [.init(label: "Keep the token", language: .bash, text: "export AARU_MCP_TOKEN=\"aaru_mcp_secret\"")],
            prompt: ""
        )
        #expect(ConnectionSetupView.shareText(codex) == nil)
    }

    @Test
    func museTokensAreOtherTokensNamedMuse() {
        #expect(ConnectionSetupView.tokenKind(for: .muse) == .other)
        #expect(ConnectionSetupView.tokenKind(for: .codex) == .codex)
        #expect(ConnectionSetupView.defaultName(for: .muse) == "Muse")
        #expect(ConnectionSetupView.defaultName(for: .codex) == nil)
        #expect(ConnectionSetupView.label("muse") == "Muse")
    }

    @Test
    func theCreateButtonStaysGenericForMuse() {
        #expect(!ConnectionSetupView.connectLabel(.muse).contains("Muse"))
        #expect(ConnectionSetupView.connectLabel(.codex) == "Connect Codex")
    }

    /// The guide opened from Settings says it came from the app (App Store 3.1.1).
    @Test
    func theGuideLinkSaysItCameFromTheApp() {
        #expect(AssistantExamples.guide.absoluteString == "https://aaruapp.com/mcp?from=app")
    }
}
