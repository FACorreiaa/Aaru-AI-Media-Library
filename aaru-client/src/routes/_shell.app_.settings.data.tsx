import { Link, createFileRoute } from '@tanstack/solid-router'
import { For, Show, createSignal } from 'solid-js'
import { SettingsPageTitle } from '../components/settings/SettingsNav'
import { SettingsSection } from '../components/settings/SettingsSection'
import {
  Button,
  Switch,
  SwitchControl,
  SwitchDescription,
  SwitchInput,
  SwitchLabel,
  SwitchThumb,
  buttonVariants,
} from '~/components/ui'
import { AiSharingDisclosure } from '../components/ai-sharing/AiSharingDisclosure'
import { AI_SHARING } from '../lib/ai-sharing/model'
import { HistoryList } from '../components/HistoryList'
import { loadHistory } from '../lib/history/load'
import { periodLabel, recapShortcuts } from '../lib/recap/model'
import { deleteChats } from '../lib/assistant/server'
import {
  chatsCleared,
  resetAssistantChat,
  wantAssistantChat,
} from '../lib/assistant/session'
import { ChatHistory } from '../components/assistant/ChatHistory'
import { useAppShell } from '../components/shell/context'
import { ConfirmDialog } from '../components/ConfirmDialog'

export const Route = createFileRoute('/_shell/app_/settings/data')({
  head: () => ({ meta: [{ title: 'Your data · Settings · Aaru' }] }),
  loader: () => loadHistory(),
  component: YourData,
})

/** Settings → Your data (DESIGN.md §18): recaps, History with Undo, Export. */
function YourData() {
  const data = Route.useLoaderData()
  return (
    <>
      <SettingsPageTitle title="Your data" />

      <SettingsSection
        id="recaps"
        title="Recaps"
        description="What you watched, read and listened to, as a story you can share."
      >
        <div class="flex flex-wrap gap-2">
          <For each={recapShortcuts(new Date())}>
            {(period) => (
              <Link
                to="/app/recap"
                search={period}
                class={buttonVariants({ variant: 'outline', size: 'sm' })}
              >
                {periodLabel(period)}
              </Link>
            )}
          </For>
        </div>
      </SettingsSection>

      <SettingsSection
        id="history"
        title="History"
        description="Every change to your library, newest first: yours, an import's, or a connection's. Undo puts it back."
      >
        <HistoryList actions={data().actions} problem={data().problem} />
      </SettingsSection>

      <SettingsSection
        id="export"
        title="Export"
        description="Everything Aaru holds for you. The spreadsheet opens anywhere and imports back into Aaru."
      >
        {/* Plain links, not router links: the Worker answers with a download. */}
        <div class="flex flex-wrap gap-3">
          <a
            href="/app/export?format=json"
            download=""
            class={buttonVariants({ variant: 'outline', size: 'sm' })}
          >
            Everything (JSON)
          </a>
          <a
            href="/app/export?format=csv"
            download=""
            class={buttonVariants({ variant: 'outline', size: 'sm' })}
          >
            Library spreadsheet (CSV)
          </a>
        </div>
      </SettingsSection>

      <AiSharingSection />
      <ChatsSection />
    </>
  )
}

/** PRV-002: AI data sharing, the same disclosure the first run shows, with the switch. Off stops
 * new sends; it deletes nothing, and the note says where chats are deleted. */
function AiSharingSection() {
  const shell = useAppShell()
  const [busy, setBusy] = createSignal(false)
  const [problem, setProblem] = createSignal<string | null>(null)

  async function change(allowed: boolean) {
    if (busy()) return
    setBusy(true)
    setProblem(null)
    try {
      await shell.setAiSharing(allowed)
    } catch (error) {
      setProblem(error instanceof Error ? error.message : 'That was not saved.')
    } finally {
      setBusy(false)
    }
  }

  return (
    <SettingsSection
      id="ai-sharing"
      title="AI data sharing"
      footer={AI_SHARING.off}
    >
      <AiSharingDisclosure class="max-w-prose" />
      <Switch
        class="mt-5 flex items-start gap-3 text-sm"
        checked={shell.aiSharing() === 'allowed'}
        disabled={busy()}
        onChange={(next) => void change(next)}
      >
        <SwitchInput />
        <SwitchControl>
          <SwitchThumb />
        </SwitchControl>
        <span>
          <SwitchLabel class="cursor-pointer">AI data sharing</SwitchLabel>
          <SwitchDescription class="block text-xs">
            {shell.aiSharing() === 'allowed'
              ? 'On. Aaru may send Anthropic what is listed above.'
              : 'Off. Aaru sends Anthropic nothing of yours.'}
          </SwitchDescription>
        </span>
      </Switch>
      <Show when={problem()}>
        {(line) => (
          <p role="alert" class="mt-3 text-sm text-danger">
            {line()}
          </p>
        )}
      </Show>
    </SettingsSection>
  )
}

/** ASK-009, ASK-011: the user's chats, to open or delete one, and Delete my chats with Aaru.
 * Changes Aaru made stay; so does the daily count. */
function ChatsSection() {
  const shell = useAppShell()
  const [asking, setAsking] = createSignal(false)
  const [busy, setBusy] = createSignal(false)
  const [done, setDone] = createSignal(false)
  const [problem, setProblem] = createSignal<string | null>(null)

  async function remove() {
    setBusy(true)
    setProblem(null)
    try {
      await deleteChats()
      resetAssistantChat()
      setDone(true)
      setAsking(false)
    } catch (error) {
      setProblem(
        error instanceof Error ? error.message : 'Your chats were not deleted.',
      )
    } finally {
      setBusy(false)
    }
  }

  return (
    <SettingsSection
      id="chats"
      title="Chats with Aaru"
      description="What you asked Aaru from the owl, and its answers. Open one to read it again or carry on; they stay until you delete them."
    >
      {/* Keyed on the clear count: Delete my chats empties the list too. */}
      <Show when={chatsCleared() + 1} keyed>
        <ChatHistory
          class="mb-5"
          onOpen={(chat) => {
            wantAssistantChat(chat.id)
            shell.openAssistant()
          }}
        />
      </Show>
      <div class="flex flex-wrap items-center gap-3">
        <Button
          variant="danger-outline"
          size="sm"
          disabled={busy()}
          onClick={() => {
            setDone(false)
            setAsking(true)
          }}
        >
          Delete my chats with Aaru
        </Button>
        <Show when={done()}>
          <p role="status" class="text-sm text-muted">
            Deleted.
          </p>
        </Show>
      </div>
      <Show when={problem()}>
        {(line) => (
          <p role="alert" class="mt-3 text-sm text-danger">
            {line()}
          </p>
        )}
      </Show>
      <ConfirmDialog
        open={asking()}
        title="Delete your chats with Aaru?"
        description="This removes everything you and Aaru said. Changes Aaru made to your library stay, and your daily count of questions stays."
        confirmLabel="Delete chats"
        busy={busy()}
        onConfirm={() => void remove()}
        onCancel={() => setAsking(false)}
      />
    </SettingsSection>
  )
}
