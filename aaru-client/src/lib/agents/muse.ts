// The message that has Muse, an agent app, build a custom connector to Aaru's MCP server. The
// server's museSetup (aaru-server-v2 internal/httpapi/agent_setup.go) is the source Settings
// shows; this copy is for the public connect page, which has no session. Both keep LuminaVault's
// wording word for word, and their tests pin the same text. It never holds a token.

/** Aaru's MCP endpoint. One API serves beta and production. */
export const AARU_MCP_URL = 'https://api.aaruapp.com/v1/mcp'

export function museMessage(url: string = AARU_MCP_URL): string {
  return [
    `Create a custom connector named Aaru. It is a remote MCP server using streamable HTTP at ${url}.`,
    'It needs the header "Authorization: Bearer <key>".',
    'Ask me for the key through your secure credential prompt, not in this chat.',
    'Then list its tools to check that it works.',
  ].join(' ')
}

/** Shown wherever the key is handed over. */
export const MUSE_SAFETY_LINE =
  "Paste your key only into your assistant's secure credential prompt, never into a chat."
