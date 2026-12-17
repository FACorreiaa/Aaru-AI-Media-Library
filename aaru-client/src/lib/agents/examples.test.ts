import { describe, expect, it } from 'vitest'
// The server's tool list: Settings must never promise a tool the MCP server does not have.
import catalog from '../../../../aaru-server-v2/internal/mcp/catalog.go?raw'
import { ASSISTANT_EXAMPLES } from './examples'

describe('assistant examples', () => {
  it('are two or three questions', () => {
    expect(ASSISTANT_EXAMPLES.length).toBeGreaterThanOrEqual(2)
    expect(ASSISTANT_EXAMPLES.length).toBeLessThanOrEqual(3)
  })

  it.each(ASSISTANT_EXAMPLES)(
    '$question uses $tool, a real MCP tool',
    ({ question, tool }) => {
      expect(question.endsWith('?')).toBe(true)
      expect(catalog).toMatch(new RegExp(`Name:\\s+"${tool}"`))
    },
  )
})
