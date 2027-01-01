import { For, Show } from 'solid-js'
import {
  Button,
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuPortal,
  DropdownMenuRadioGroup,
  DropdownMenuRadioItem,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from '~/components/ui'
import type { BarMenuProps } from './BarMenu'

/** BarMenu's menu itself, loaded the first time one is asked for. */
export default function BarMenuPopup(
  props: BarMenuProps & {
    open: boolean
    onOpenChange: (open: boolean) => void
  },
) {
  const choose = (value: string) =>
    props.items.find((item) => item.value === value)?.onSelect()

  return (
    <DropdownMenu
      placement={props.placement ?? 'bottom-start'}
      open={props.open}
      onOpenChange={props.onOpenChange}
    >
      <DropdownMenuTrigger
        as={Button}
        variant="ghost"
        size="bare"
        aria-label={props.label}
        class={props.class}
      >
        {props.children}
      </DropdownMenuTrigger>
      <DropdownMenuPortal>
        <DropdownMenuContent class="min-w-52 rounded-panel border-line bg-paper p-1">
          <Show
            when={props.value !== undefined}
            fallback={
              <For each={props.items}>
                {(item) => (
                  <>
                    <Show when={item.separated}>
                      <DropdownMenuSeparator />
                    </Show>
                    <DropdownMenuItem
                      class="min-h-10 rounded-field px-3"
                      onSelect={item.onSelect}
                    >
                      {item.label}
                    </DropdownMenuItem>
                  </>
                )}
              </For>
            }
          >
            <DropdownMenuRadioGroup value={props.value} onChange={choose}>
              <For each={props.items}>
                {(item) => (
                  <DropdownMenuRadioItem
                    value={item.value}
                    closeOnSelect
                    class="min-h-10 rounded-field"
                  >
                    {item.label}
                  </DropdownMenuRadioItem>
                )}
              </For>
            </DropdownMenuRadioGroup>
          </Show>
        </DropdownMenuContent>
      </DropdownMenuPortal>
    </DropdownMenu>
  )
}
