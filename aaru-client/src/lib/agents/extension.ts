// SCR-007: the handshake between the connect page and Aaru's browser extension. The extension's
// content script runs on this page only; both sides talk with `window.postMessage` on this
// origin, so no other site can hand the extension a token or read one. Mirrored in
// `aaru-extension/src/protocol.ts`; change both together.

import { isRecord } from '../record'

/** Page → extension: are you there? Extension → page: `ready`. */
export const PING = 'aaru-extension:ping'
export const READY = 'aaru-extension:ready'
/** Page → extension: the new token. Extension → page: `connected` once it is stored. */
export const TOKEN = 'aaru-extension:token'
export const CONNECTED = 'aaru-extension:connected'

export type ExtensionMessage =
  | { type: typeof PING }
  | { type: typeof READY; version: string }
  | { type: typeof TOKEN; secret: string }
  | { type: typeof CONNECTED }

const TYPES = new Set<string>([PING, READY, TOKEN, CONNECTED])

/** A message from this page's own window and origin, of a type the handshake knows. */
export function extensionMessage(
  event: Pick<MessageEvent, 'data' | 'origin' | 'source'>,
  self: { origin: string; window: unknown },
): ExtensionMessage | null {
  if (event.source !== self.window || event.origin !== self.origin) return null
  const data: unknown = event.data
  return isExtensionMessage(data) ? data : null
}

/** By its type alone, as the handshake always has: the page trusts its own origin's extension. */
function isExtensionMessage(data: unknown): data is ExtensionMessage {
  return isRecord(data) && typeof data.type === 'string' && TYPES.has(data.type)
}

/** The extension's store listings (SCR-007), both public since 2026-12-31. `live` off takes a
 * listing out of every page, for a store that pulls it. Chrome's link is the item's id, Firefox's
 * the add-on's AMO slug; each store sends the visitor on to their own language. */
const EXTENSION_LISTINGS: { label: string; href: string; live: boolean }[] = [
  {
    label: 'Chrome Web Store',
    href: 'https://chromewebstore.google.com/detail/oninoonapkafojhdhgcbhkimmocmmoig',
    live: true,
  },
  {
    label: 'Firefox Add-ons',
    href: 'https://addons.mozilla.org/firefox/addon/aaru/',
    live: true,
  },
]

/** Where to get the extension: the listings that are live. Settings, Connections, the landing
 * page's apps section and FAQ and the connect page link to nothing while this is empty. */
export const EXTENSION_STORES: { label: string; href: string }[] =
  EXTENSION_LISTINGS.filter((listing) => listing.live).map(
    ({ label, href }) => ({ label, href }),
  )

/** How long the page waits for the extension to answer before saying it is not installed. */
export const READY_TIMEOUT_MS = 2500
/** How long it waits for the extension to store a token before taking the token back. */
export const STORE_TIMEOUT_MS = 5000
