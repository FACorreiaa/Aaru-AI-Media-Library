import { Link } from '@tanstack/solid-router'
import { For, Show, createMemo, createResource, createSignal } from 'solid-js'
import {
  AGENT_KINDS,
  accessLabel,
  kindLabel,
  tokenKind,
} from '../lib/agents/model'
import type { AgentKind } from '../lib/agents/model'
import { lastUsedLabel } from '../lib/stremio/model'
import {
  Button,
  buttonVariants,
  Checkbox,
  CheckboxControl,
  CheckboxDescription,
  CheckboxInput,
  CheckboxLabel,
  TextField,
  TextFieldInput,
  TextFieldLabel,
  RadioGroup,
  RadioGroupItem,
  RadioGroupItemInput,
  RadioGroupItemLabel,
} from '~/components/ui'
import { ConfirmDialog } from './ConfirmDialog'
import { CopyBlock } from './CopyBlock'
import { SettingsSection } from './settings/SettingsSection'
import { EXTENSION_STORES } from '../lib/agents/extension'
import {
  ASSISTANT_EXAMPLES,
  ASSISTANT_GUIDE_PATH,
} from '../lib/agents/examples'
import { MUSE_SAFETY_LINE } from '../lib/agents/muse'
import {
  createConnection,
  getSetup,
  listConnections,
  revokeConnection,
} from '../lib/agents/server'
import type {
  AgentConnection,
  AgentSetup,
  AgentToken,
} from '../lib/agents/server'

/** The browser extension (SCR-007) is one more choice; it connects from the extension itself. */
type Choice = AgentKind | 'browser'
const CHOICES: readonly Choice[] = [...AGENT_KINDS, 'browser']

// OUT-004: connect an AI agent to Aaru over MCP. The token is shown once, inside the steps
// it fills in, right after creating it. SCR-007's browser extension is listed here too.
export function ConnectionsSection(props: { connections: AgentToken[] }) {
  const [connections, setConnections] = createSignal(props.connections)
  const [choice, setChoice] = createSignal<Choice>('claude')
  // The MCP client picked, or null for the browser extension.
  const kind = () => {
    const picked = choice()
    return picked === 'browser' ? null : picked
  }
  const [name, setName] = createSignal('')
  const [allowWrites, setAllowWrites] = createSignal(false)
  const [allowImports, setAllowImports] = createSignal(false)
  const [busy, setBusy] = createSignal(false)
  const [problem, setProblem] = createSignal<string | null>(null)
  const [fresh, setFresh] = createSignal<AgentConnection | null>(null)
  // The Muse setup the fresh token was made for: Muse gets the message, the token on its own.
  const [freshMuse, setFreshMuse] = createSignal<AgentSetup | null>(null)
  const [pending, setPending] = createSignal<AgentToken | null>(null)
  const [revoking, setRevoking] = createSignal(false)
  // The last token asked about, so the dialog keeps its title while it fades out.
  const asked = createMemo<AgentToken | null>((last) => pending() ?? last, null)
  // The steps are a convenience, as on Apple: one that cannot be read shows none, and never
  // takes the section down (a `muse` setup on a server that predates it, for one).
  const [preview] = createResource(kind, (k) =>
    getSetup({ data: { kind: k } }).catch(() => undefined),
  )
  const mcpKind = () => kind() ?? 'claude'

  const fail = (error: unknown, fallback: string) =>
    setProblem(error instanceof Error ? error.message : fallback)

  async function create() {
    const picked = mcpKind()
    const madeAs = tokenKind(picked)
    if (!madeAs) return
    setBusy(true)
    setProblem(null)
    try {
      const created = await createConnection({
        data: {
          kind: madeAs,
          // Muse's token is an `other` token; its name says what it is for.
          name: name() || (picked === 'muse' ? kindLabel(picked) : undefined),
          allowLibraryWrites: allowWrites(),
          allowImports: allowImports(),
        },
      })
      setFreshMuse(picked === 'muse' ? (preview() ?? null) : null)
      setFresh(created)
      setName('')
      setConnections(await listConnections())
    } catch (error) {
      fail(error, 'The connection could not be created.')
    } finally {
      setBusy(false)
    }
  }

  async function revoke(token: AgentToken) {
    setProblem(null)
    setRevoking(true)
    try {
      await revokeConnection({ data: { id: token.id } })
      if (fresh()?.token.id === token.id) setFresh(null)
      setConnections(connections().filter((c) => c.id !== token.id))
    } catch (error) {
      fail(error, 'That connection was not disconnected.')
    } finally {
      setRevoking(false)
      setPending(null)
    }
  }

  return (
    <SettingsSection
      id="agents"
      title="Connect your AI assistant"
      description="Ask Claude, Muse or any MCP assistant about your own library. It reads what you track; if you allow changes, it changes one item at a time, and every change shows in your history with an undo. The browser extension, last in the list, marks what you finish on streaming sites."
    >
      <Show
        when={fresh()}
        fallback={
          <div class="flex flex-col gap-4">
            <AssistantExamples />
            <RadioGroup
              aria-label="Agent"
              class="flex flex-wrap gap-2"
              value={choice()}
              onChange={(next) => {
                const picked = CHOICES.find((option) => option === next)
                if (picked) setChoice(picked)
              }}
            >
              <For each={CHOICES}>
                {(option) => (
                  <RadioGroupItem value={option}>
                    <RadioGroupItemInput />
                    <RadioGroupItemLabel class="inline-flex min-h-11 cursor-pointer items-center rounded-full border border-ink/25 px-4 text-sm font-semibold peer-focus-visible/radio-group:outline-2 peer-focus-visible/radio-group:outline-offset-2 peer-focus-visible/radio-group:outline-accent data-[checked]:border-accent data-[checked]:bg-accent data-[checked]:text-on-accent">
                      {kindLabel(option)}
                    </RadioGroupItemLabel>
                  </RadioGroupItem>
                )}
              </For>
            </RadioGroup>

            <Show when={kind()} fallback={<ExtensionSteps />}>
              <Show when={kind() === 'muse'}>
                <MuseIntro />
              </Show>
              <Show when={preview()}>
                {(setup) => <SetupSteps setup={setup()} />}
              </Show>
            </Show>

            <Show when={kind() && preview()?.auth === 'token'}>
              <TextField
                class="max-w-sm gap-1.5"
                value={name()}
                onChange={setName}
              >
                <TextFieldLabel>Name</TextFieldLabel>
                <TextFieldInput
                  type="text"
                  maxLength={80}
                  placeholder={kindLabel(mcpKind())}
                />
              </TextField>
              <Checkbox
                class="flex items-start gap-2.5"
                checked={allowWrites()}
                onChange={setAllowWrites}
              >
                <CheckboxInput />
                <CheckboxControl class="mt-0.5" />
                <span class="flex flex-col gap-1">
                  <CheckboxLabel class="cursor-pointer font-normal">
                    Allow changes
                  </CheckboxLabel>
                  <CheckboxDescription class="text-xs text-muted">
                    One item at a time, as a tap would. It can never remove
                    anything or change many items at once.
                  </CheckboxDescription>
                </span>
              </Checkbox>
              <Checkbox
                class="flex items-start gap-2.5"
                checked={allowImports()}
                onChange={setAllowImports}
              >
                <CheckboxInput />
                <CheckboxControl class="mt-0.5" />
                <span class="flex flex-col gap-1">
                  <CheckboxLabel class="cursor-pointer font-normal">
                    Allow imports
                  </CheckboxLabel>
                  <CheckboxDescription class="text-xs text-muted">
                    It can hand Aaru a list (IMDb, Letterboxd, Goodreads,
                    MyAnimeList, any CSV). You review the import here before
                    anything is added.
                  </CheckboxDescription>
                </span>
              </Checkbox>
              <Button
                variant="default"
                class="self-start"
                disabled={busy()}
                onClick={() => void create()}
              >
                {busy() ? 'Creating…' : `Connect ${kindLabel(mcpKind())}`}
              </Button>
            </Show>
          </div>
        }
      >
        {(connection) => (
          <div class="flex flex-col gap-3 rounded-panel border border-line p-4">
            <Show
              when={freshMuse()}
              fallback={
                <>
                  <p class="text-sm font-medium">
                    Your token is in the steps below. Anyone with it can read
                    your library, so treat it like a password; it is shown only
                    now.
                  </p>
                  <Show when={connection().setup}>
                    {(setup) => <SetupSteps setup={setup()} />}
                  </Show>
                </>
              }
            >
              {(setup) => (
                <>
                  <p class="text-sm font-medium">
                    This is the key Muse asks for. Anyone with it can read your
                    library, so treat it like a password; it is shown only now.
                  </p>
                  <div class="flex flex-col gap-1">
                    <span class="text-sm font-medium">Your key</span>
                    <CopyBlock text={connection().secret} />
                    <span class="text-xs text-muted">{MUSE_SAFETY_LINE}</span>
                  </div>
                  <SetupSteps setup={setup()} />
                </>
              )}
            </Show>
            <Button
              variant="link"
              size="bare"
              class="self-start text-sm font-semibold text-accent"
              onClick={() => setFresh(null)}
            >
              Done
            </Button>
          </div>
        )}
      </Show>

      <Show when={problem()}>
        {(message) => (
          <p role="alert" class="mt-3 text-sm text-danger">
            {message()}
          </p>
        )}
      </Show>

      <Show when={connections().length > 0}>
        <ul class="mt-4 divide-y divide-line border-t border-line">
          <For each={connections()}>
            {(token) => (
              <li class="flex items-center justify-between gap-4 py-3">
                <span class="min-w-0">
                  <span class="block truncate font-medium">{token.name}</span>
                  <span class="block text-xs text-muted">
                    {kindLabel(token.kind)} · {accessLabel(token)} ·{' '}
                    {lastUsedLabel(token)}
                  </span>
                </span>
                <Button
                  variant="danger-outline"
                  size="sm"
                  class="shrink-0"
                  onClick={() => setPending(token)}
                >
                  Disconnect
                </Button>
              </li>
            )}
          </For>
        </ul>
      </Show>
      <ConfirmDialog
        open={pending() !== null}
        title={`Disconnect ${asked()?.name ?? ''}?`}
        description={`${asked()?.name ?? 'It'} can no longer reach your library.`}
        confirmLabel="Disconnect"
        busy={revoking()}
        onConfirm={() => {
          const token = pending()
          if (token) void revoke(token)
        }}
        onCancel={() => setPending(null)}
      />
    </SettingsSection>
  )
}

/** What a connection is for, in the user's words, and the public guide (OUT-004). */
function AssistantExamples() {
  return (
    <div class="flex flex-col gap-2">
      <span class="text-sm font-medium">What can it do?</span>
      <ul class="flex flex-col gap-1 text-sm text-muted">
        <For each={ASSISTANT_EXAMPLES}>
          {(example) => <li>“{example.question}”</li>}
        </For>
      </ul>
      <Link
        to={ASSISTANT_GUIDE_PATH}
        class="self-start text-sm font-semibold text-accent underline-offset-2 hover:underline"
      >
        Full guide
      </Link>
    </div>
  )
}

/** Muse builds the connector itself from a message; it asks for the key in its own prompt. */
function MuseIntro() {
  return (
    <div class="flex flex-col gap-3">
      <p class="max-w-prose text-sm">
        Muse builds the connection itself when you send it the message below. It
        needs a key.
      </p>
      <ol class="flex list-decimal flex-col gap-1 pl-5 text-sm">
        <li>Create a key here with Connect Muse.</li>
        <li>Send Muse the message.</li>
        <li>
          Enter the key only in the secure prompt Muse opens, never in the chat.
        </li>
      </ol>
    </div>
  )
}

/** SCR-007: the extension connects itself; Settings only says how. */
function ExtensionSteps() {
  return (
    <div class="flex flex-col gap-3">
      <p class="max-w-prose text-sm">
        Finish an episode or a film on Netflix, Disney+ or Prime Video in your
        browser and it is marked watched here. A YouTube video shows in Now
        playing while it plays. The extension can’t read your library.
      </p>
      <ol class="flex list-decimal flex-col gap-1 pl-5 text-sm">
        <li>Install Aaru for Chrome or Firefox.</li>
        <li>Click Aaru in the toolbar, then Connect.</li>
        <li>Approve on the page it opens.</li>
      </ol>
      <Show
        when={EXTENSION_STORES.length > 0}
        fallback={
          <p class="text-xs text-muted">
            Not in the Chrome Web Store or Firefox Add-ons yet.
          </p>
        }
      >
        <div class="flex flex-wrap gap-2">
          <For each={EXTENSION_STORES}>
            {(store) => (
              <a
                href={store.href}
                target="_blank"
                rel="noopener noreferrer"
                class={buttonVariants({ variant: 'outline' })}
              >
                {store.label}
              </a>
            )}
          </For>
        </div>
      </Show>
    </div>
  )
}

function SetupSteps(props: { setup: AgentSetup }) {
  return (
    <ol class="flex flex-col gap-3">
      <For each={props.setup.steps}>
        {(step) => (
          <li class="flex flex-col gap-1">
            <span class="text-sm font-medium">{step.label}</span>
            <CopyBlock text={step.text} />
            <Show when={step.note}>
              {(note) => <span class="text-xs text-muted">{note()}</span>}
            </Show>
          </li>
        )}
      </For>
      <li class="flex flex-col gap-1">
        <span class="text-sm font-medium">Then ask your agent</span>
        <CopyBlock text={props.setup.prompt} wrap />
      </li>
    </ol>
  )
}
