import { Show, Suspense, createSignal, lazy } from 'solid-js'
import type { JSX } from 'solid-js'
import { Button } from '~/components/ui'

// The shell's menus: a kind, a view, your account. The button is on the page at once; the menu
// behind it loads on the first hover, focus or press, so no page carries it on its first load.

const loadPopup = () => import('./BarMenuPopup')
const BarMenuPopup = lazy(loadPopup)

export type BarMenuItem = {
  value: string
  label: string
  onSelect: () => void
  /** A line above it. */
  separated?: boolean
}

export type BarMenuProps = {
  /** What the button says to assistive tech, e.g. "Kind: Films". */
  label: string
  items: readonly BarMenuItem[]
  /** The choice in force: the menu marks it. Absent for a menu of actions. */
  value?: string
  placement?: 'bottom-start' | 'bottom-end' | 'top-start'
  class?: string
  children: JSX.Element
}

export function BarMenu(props: BarMenuProps) {
  const [open, setOpen] = createSignal(false)
  const [mounted, setMounted] = createSignal(false)

  // Until the menu has loaded, the same button stands in and asks for it.
  const standIn = () => (
    <Button
      variant="ghost"
      size="bare"
      aria-label={props.label}
      aria-haspopup="menu"
      class={props.class}
      onPointerEnter={() => void loadPopup()}
      onFocus={() => void loadPopup()}
      onClick={() => {
        setMounted(true)
        setOpen(true)
      }}
    >
      {props.children}
    </Button>
  )

  return (
    <Show when={mounted()} fallback={standIn()}>
      <Suspense fallback={standIn()}>
        <BarMenuPopup {...props} open={open()} onOpenChange={setOpen} />
      </Suspense>
    </Show>
  )
}
