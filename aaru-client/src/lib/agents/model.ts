import type { components } from '../api/schema'

type AgentToken = components['schemas']['AgentToken']
export type AgentKind = components['schemas']['AgentMCPKind']

/**
 * The MCP clients Settings offers, in the order it shows them. Claude connects over OAuth. Muse
 * is setup only: it builds the connector from a message, and its token is made as `other`.
 */
export const AGENT_KINDS = [
  'claude',
  'muse',
  'claude_code',
  'codex',
  'hermes',
  'gemini',
  'other',
] as const satisfies readonly AgentKind[]

/** The kinds a token can be made as from Settings: every MCP client but Muse. */
export const MCP_TOKEN_KINDS = [
  'claude_code',
  'codex',
  'hermes',
  'gemini',
  'other',
] as const satisfies readonly AgentToken['kind'][]

type McpTokenKind = (typeof MCP_TOKEN_KINDS)[number]

/**
 * The kind to make a client's token as: Muse's is an `other` token named Muse. Null for Claude,
 * which connects over OAuth and never gets a token here.
 */
export function tokenKind(kind: AgentKind): McpTokenKind | null {
  if (kind === 'claude') return null
  return kind === 'muse' ? 'other' : kind
}

const labels: Record<AgentToken['kind'] | AgentKind, string> = {
  muse: 'Muse',
  claude_code: 'Claude Code',
  codex: 'Codex',
  hermes: 'Hermes',
  gemini: 'Gemini CLI',
  other: 'Other MCP client',
  stremio: 'Stremio',
  claude: 'Claude',
  browser: 'Browser extension',
  music: 'Music scrobbler',
}

export const kindLabel = (kind: AgentToken['kind'] | AgentKind) => labels[kind]

/** What a connection may do, in the words Settings uses. */
export function accessLabel(token: AgentToken): string {
  if (token.kind === 'browser') return 'Marks what you watch'
  const access = token.scopes.includes('library:write')
    ? 'Can change one item at a time'
    : 'Read only'
  return token.scopes.includes('imports:write')
    ? `${access} · can send imports`
    : access
}
