import { Show, createSignal } from 'solid-js'
import {
  AlertDialog,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogPortal,
  AlertDialogTitle,
  Button,
} from '~/components/ui'
import {
  BLOCKED_MESSAGE,
  browserPushSupport,
  turnOn,
} from '../../lib/push/enable'
import { getPushSetup, saveNotifications } from '../../lib/push/server'
import {
  alertOfferMessage,
  alertOfferTitle,
} from '../../lib/sports/alert-offer'
import type { SportEntity } from '../../lib/sports/model'

/**
 * The Sports switch offered after a follow (SPT-007…009). "Turn on" signs this browser up for
 * alerts when it can, then turns Sports on for the account, which the iPhone follows too. A
 * browser that takes no push (an iPhone's Safari outside the Home Screen) still turns the
 * account's switch on.
 */
export function AlertOfferDialog(props: {
  entity: SportEntity
  open: boolean
  onClose: () => void
}) {
  const [busy, setBusy] = createSignal(false)
  const [problem, setProblem] = createSignal<string | null>(null)

  async function turnOnAlerts() {
    setBusy(true)
    setProblem(null)
    try {
      const setup = await getPushSetup()
      if (setup.publicKey && browserPushSupport() === 'supported') {
        // Sports counts as on, so signing up does not turn New episodes on as well.
        const result = await turnOn(setup.publicKey, {
          ...setup.settings,
          sports: true,
        })
        if (result.kind === 'blocked') {
          setProblem(BLOCKED_MESSAGE)
          return
        }
      }
      await saveNotifications({ data: { sports: true } })
      props.onClose()
    } catch (error) {
      setProblem(error instanceof Error ? error.message : 'That was not saved.')
    } finally {
      setBusy(false)
    }
  }

  return (
    <AlertDialog
      open={props.open}
      onOpenChange={(open) => {
        if (!open && !busy()) props.onClose()
      }}
    >
      <AlertDialogPortal>
        <AlertDialogContent class="w-[min(26rem,calc(100vw-2rem))]">
          <AlertDialogHeader>
            <AlertDialogTitle>{alertOfferTitle(props.entity)}</AlertDialogTitle>
            <AlertDialogDescription>
              {alertOfferMessage(props.entity)}
            </AlertDialogDescription>
            <Show when={problem()}>
              {(message) => (
                <AlertDialogDescription class="text-danger">
                  {message()}
                </AlertDialogDescription>
              )}
            </Show>
          </AlertDialogHeader>
          <AlertDialogFooter class="mt-2 flex-row flex-wrap justify-end">
            <AlertDialogCancel
              class="min-h-0 px-4 py-1.5 text-sm"
              disabled={busy()}
            >
              Not now
            </AlertDialogCancel>
            <Button
              size="sm"
              disabled={busy()}
              onClick={() => void turnOnAlerts()}
            >
              Turn on
            </Button>
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialogPortal>
    </AlertDialog>
  )
}
