// What a connected assistant can do, as a user would ask it (OUT-004). Each question is answered
// by one tool in the server's MCP catalog (aaru-server-v2 internal/mcp/catalog.go); the test
// checks every `tool` is still there. All three work on a read-only connection, the default.

export type AssistantExample = { question: string; tool: string }

export const ASSISTANT_EXAMPLES: readonly AssistantExample[] = [
  // list_airs, view calendar: episodes of tracked shows in the next days.
  {
    question: 'What airs this week from the shows I follow?',
    tool: 'list_airs',
  },
  // list_airs, view up_next: what to continue and what to start, as on Home.
  {
    question: 'What am I in the middle of, and what should I start next?',
    tool: 'list_airs',
  },
  // read_library, status wishlist and type book.
  {
    question: 'Which books are on my plan-to-read list?',
    tool: 'read_library',
  },
]

/** The public guide: every way to connect, signed out. */
export const ASSISTANT_GUIDE_PATH = '/mcp' as const
