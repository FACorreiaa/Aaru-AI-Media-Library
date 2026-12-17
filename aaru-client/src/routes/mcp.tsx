import { Link, createFileRoute } from '@tanstack/solid-router'
import { CopyBlock } from '../components/CopyBlock'
import { LegalPage } from '../components/LegalPage'
import { AARU_MCP_URL, MUSE_SAFETY_LINE, museMessage } from '../lib/agents/muse'

// OUT-004's public side: how to connect an AI assistant to Aaru over MCP. Optional, per user,
// revocable in Settings. The steps match Settings → Connections; the message is the server's.
export const Route = createFileRoute('/mcp')({
  head: () => ({
    meta: [
      { title: 'Connect your AI assistant · Aaru' },
      {
        name: 'description',
        content:
          'Connect Aaru to Muse, Claude or any MCP client to ask about your own library. Optional; you control access and can revoke it any time.',
      },
    ],
  }),
  component: ConnectAssistant,
})

const link =
  'font-medium text-accent underline underline-offset-2 hover:no-underline'
const heading = 'mt-10 font-display text-2xl font-medium'
const steps = 'mt-4 flex list-decimal flex-col gap-2 pl-5 leading-relaxed'

function ConnectAssistant() {
  return (
    <LegalPage>
      <h1 class="font-display text-4xl leading-tight font-medium tracking-tight text-balance">
        Connect your AI assistant
      </h1>
      <p class="mt-4 leading-relaxed text-muted">
        Aaru works with AI assistants that speak MCP. Once connected, an
        assistant can read your own library: what you are watching, what airs
        this week, what to add. If you allow changes, it changes one item at a
        time, and every change shows in your history with an undo. It is
        optional, and you can disconnect it any time in{' '}
        <Link to="/app/settings/connections" class={link}>
          Settings → Connections
        </Link>
        .
      </p>

      <h2 class={heading}>Connect Muse</h2>
      <p class="mt-4 leading-relaxed text-muted">
        Muse builds the connection itself when you send it a message. It needs a
        key.
      </p>
      <ol class={steps}>
        <li>
          In{' '}
          <Link to="/app/settings/connections" class={link}>
            Settings → Connections
          </Link>
          , choose Muse, then Connect Muse, and copy the key.
        </li>
        <li>
          Send Muse this message.
          <div class="mt-2">
            <CopyBlock text={museMessage()} wrap />
          </div>
        </li>
        <li>
          Enter the key only in the secure prompt Muse opens, never in the chat.
        </li>
      </ol>
      <p class="mt-4 text-sm text-muted">{MUSE_SAFETY_LINE}</p>

      <h2 class={heading}>Connect Claude</h2>
      <p class="mt-4 leading-relaxed text-muted">
        Claude signs in to Aaru instead of using a key. This works in claude.ai,
        Claude Desktop and the Claude app.
      </p>
      <ol class={steps}>
        <li>In Claude, open Settings → Connectors.</li>
        <li>Choose Add custom connector.</li>
        <li>
          Name it Aaru and enter this URL:
          <div class="mt-2">
            <CopyBlock text={AARU_MCP_URL} />
          </div>
        </li>
        <li>
          Choose Connect, then sign in to Aaru and approve. On a Team or
          Enterprise plan, an owner adds the connector for everyone first.
        </li>
      </ol>

      <h2 class={heading}>Any other MCP client</h2>
      <p class="mt-4 leading-relaxed text-muted">
        Create a key in{' '}
        <Link to="/app/settings/connections" class={link}>
          Settings → Connections
        </Link>
        , where you will also find steps for Claude Code, Codex, Hermes and
        Gemini CLI. Then point your client at:
      </p>
      <div class="mt-4">
        <CopyBlock
          text={`Transport: streamable HTTP\nURL:       ${AARU_MCP_URL}\nHeader:    Authorization: Bearer <key>`}
        />
      </div>
      <p class="mt-4 text-sm text-muted">
        Keep the key out of chats and shared files. Disconnect it in Settings
        and it stops working at once.
      </p>
    </LegalPage>
  )
}
