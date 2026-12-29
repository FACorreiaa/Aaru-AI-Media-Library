import { Show, createSignal } from 'solid-js'
import {
  Button,
  TextField,
  TextFieldInput,
  TextFieldLabel,
} from '~/components/ui'

/** A link that was made: the address, Share (where the device has a share sheet) and Copy link. */
export function ShareLinkBox(props: { url: string; name: string }) {
  const [notice, setNotice] = createSignal<string | null>(null)
  const [problem, setProblem] = createSignal<string | null>(null)

  const canShare = () =>
    typeof navigator !== 'undefined' && typeof navigator.share === 'function'

  async function share() {
    try {
      await navigator.share({ title: props.name, url: props.url })
    } catch (error) {
      if (error instanceof DOMException && error.name === 'AbortError') return
      setProblem('The share sheet did not open. Copy the link instead.')
    }
  }

  async function copy() {
    try {
      await navigator.clipboard.writeText(props.url)
      setNotice('Link copied.')
    } catch {
      setProblem('The link could not be copied. Select it and copy it instead.')
    }
  }

  return (
    <>
      <TextField value={props.url} readOnly>
        <TextFieldLabel class="sr-only">Link</TextFieldLabel>
        <TextFieldInput
          readOnly
          onFocus={(event) => event.currentTarget.select()}
        />
      </TextField>
      <div class="mt-4 flex gap-2">
        <Show when={canShare()}>
          <Button class="flex-1" onClick={() => void share()}>
            Share…
          </Button>
        </Show>
        <Button variant="outline" class="flex-1" onClick={() => void copy()}>
          Copy link
        </Button>
      </div>
      <Show when={notice()}>
        {(message) => (
          <p role="status" class="mt-2 text-sm font-medium">
            {message()}
          </p>
        )}
      </Show>
      <Show when={problem()}>
        {(message) => (
          <p role="alert" class="mt-2 text-sm text-danger">
            {message()}
          </p>
        )}
      </Show>
    </>
  )
}
