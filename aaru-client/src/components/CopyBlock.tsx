import { createSignal } from 'solid-js'
import { Button, toast } from '~/components/ui'

/** Text to copy (a command, a config, a message) with a Copy button in its corner. */
export function CopyBlock(props: { text: string; wrap?: boolean }) {
  const [copied, setCopied] = createSignal(false)
  async function copy() {
    try {
      await navigator.clipboard.writeText(props.text)
      setCopied(true)
      // The label change is silent to a screen reader; the toast is announced.
      toast('Copied to the clipboard.')
      setTimeout(() => setCopied(false), 2000)
    } catch {
      // Clipboard can be blocked; the text stays selectable.
    }
  }
  return (
    <div class="relative rounded-field bg-paper">
      <pre
        class="overflow-x-auto p-3 pr-20 font-mono text-xs"
        classList={{ 'whitespace-pre-wrap': props.wrap }}
      >
        {props.text}
      </pre>
      <Button
        variant="outline"
        size="xs"
        class="absolute top-2 right-2 bg-surface"
        onClick={() => void copy()}
      >
        {copied() ? 'Copied' : 'Copy'}
      </Button>
    </div>
  )
}
