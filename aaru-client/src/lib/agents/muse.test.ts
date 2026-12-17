import { describe, expect, it } from 'vitest'
import { AARU_MCP_URL, MUSE_SAFETY_LINE, museMessage } from './muse'

describe('Muse message', () => {
  it('is the shared template, word for word (the Go test pins the same text)', () => {
    expect(museMessage()).toBe(
      'Create a custom connector named Aaru. It is a remote MCP server using streamable HTTP at https://api.aaruapp.com/v1/mcp. ' +
        'It needs the header "Authorization: Bearer <key>". Ask me for the key through your secure credential prompt, ' +
        'not in this chat. Then list its tools to check that it works.',
    )
  })

  it('names Aaru and the endpoint, and never holds a token', () => {
    const message = museMessage()
    expect(message).toContain(AARU_MCP_URL)
    expect(message).toContain('Aaru')
    expect(message).toContain('secure credential prompt')
    expect(message).not.toContain('aaru_mcp_')
    expect(message).not.toContain('PASTE_YOUR_TOKEN_HERE')
    expect(MUSE_SAFETY_LINE).toContain('never into a chat')
  })
})
