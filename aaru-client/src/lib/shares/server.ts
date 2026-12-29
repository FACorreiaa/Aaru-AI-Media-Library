import { createServerFn } from '@tanstack/solid-start'
import { getCookie } from '@tanstack/solid-start/server'
import { z } from 'zod'
import { api } from '../api/client'
import { errorMessage } from '../api/errors'
import { MEDIA_TYPES } from '../media'
import { SESSION_COOKIE } from '../session/cookie'
import { sessionRejected, sessionToken } from '../session/guard'
import {
  DEFAULT_DESCRIPTION,
  shareDescription,
  shareImage,
  shareName,
} from './model'
import type { ListShare, ShareLink, SharePreview } from './model'

// SHR-002 on the web, over `/v1/shares`: the public page's load, and making a link. SHR-003: a
// roadmap's link, made from its list, and saving one.

/**
 * A share link's page: what it shows (null for an unknown code), whether anyone is signed in,
 * and its link preview. The preview's lines are made here, on the server, so the helpers they
 * need never ride in the bundle every page loads.
 */
export type SharePage = {
  preview: SharePreview | null
  signedIn: boolean
  head: { title: string; description: string; image: string }
}

function headOf(preview: SharePreview | null): SharePage['head'] {
  if (!preview)
    return {
      title: 'Aaru',
      description: DEFAULT_DESCRIPTION,
      image: shareImage({ kind: 'title', unavailable: true }),
    }
  return {
    title: shareName(preview) ?? 'Shared on Aaru',
    description: shareDescription(preview),
    image: shareImage(preview),
  }
}

export const loadShare = createServerFn({ method: 'GET' })
  .validator(z.object({ code: z.string().min(1).max(32) }))
  .handler(async ({ data }): Promise<SharePage> => {
    const token = getCookie(SESSION_COOKIE)
    const client = api(token, { visitor: true })
    const [preview, me] = await Promise.all([
      client.GET('/v1/shares/{code}', {
        params: { path: { code: data.code } },
      }),
      // A stale cookie only means signed out here, never an error on a public page.
      token ? client.GET('/v1/me').catch(() => null) : Promise.resolve(null),
    ])
    if (preview.response.status !== 404 && preview.data === undefined)
      throw new Error(
        errorMessage(preview.error, 'This link could not be opened.'),
      )
    const shown = preview.data ?? null
    return { preview: shown, signedIn: !!me?.data, head: headOf(shown) }
  })

const mediaRef = z.object({
  titleId: z.string().uuid().optional(),
  type: z.enum(MEDIA_TYPES),
  ids: z.record(z.string(), z.string()).optional(),
  title: z.string().optional(),
  year: z.number().int().optional(),
})

export const createShare = createServerFn({ method: 'POST' })
  .validator(
    z.object({
      target: z.object({
        kind: z.enum(['title', 'sport_event', 'concert']),
        ref: mediaRef.optional(),
        id: z.string().min(1).max(64).optional(),
      }),
      // The server holds the real limit (140 characters); this only bounds the request.
      note: z.string().max(560).optional(),
    }),
  )
  .handler(async ({ data }): Promise<ShareLink> => {
    const result = await api(sessionToken()).POST('/v1/shares', {
      body: { target: data.target, note: data.note?.trim() || undefined },
    })
    if (result.response.status === 401) sessionRejected()
    if (!result.data)
      throw new Error(errorMessage(result.error, 'The link was not made.'))
    return result.data
  })

/** "Track this in Aaru" (SHR-003): the shared roadmap as an import to review. Its job id. */
export const trackRoadmap = createServerFn({ method: 'POST' })
  .validator(z.object({ code: z.string().min(1).max(32) }))
  .handler(async ({ data }): Promise<{ id: string }> => {
    const result = await api(sessionToken()).POST('/v1/shares/{code}/plan', {
      params: { path: { code: data.code } },
    })
    if (result.response.status === 401) sessionRejected()
    if (!result.data)
      throw new Error(errorMessage(result.error, 'The list was not added.'))
    return { id: result.data.id }
  })

/**
 * Reports a shared roadmap (SHR-003). Open to anyone: a stale cookie only means signed out, as when
 * the page loads.
 */
export const reportRoadmap = createServerFn({ method: 'POST' })
  .validator(
    z.object({
      code: z.string().min(1).max(32),
      reason: z.enum(['spam', 'harassment', 'impersonation', 'other']),
      note: z.string().max(900).optional(),
    }),
  )
  .handler(async ({ data }) => {
    const { code, ...body } = data
    const result = await api(getCookie(SESSION_COOKIE), {
      visitor: true,
    }).POST('/v1/shares/{code}/report', { params: { path: { code } }, body })
    if (!result.response.ok)
      throw new Error(errorMessage(result.error, 'That report was not sent.'))
  })

const listId = z.object({ id: z.string().uuid() })

/** The list's public link; null while it is not shared. */
export const getListShare = createServerFn({ method: 'GET' })
  .validator(listId)
  .handler(async ({ data }): Promise<ListShare | null> => {
    const result = await api(sessionToken()).GET('/v1/lists/{id}/share', {
      params: { path: { id: data.id } },
    })
    if (result.response.status === 401) sessionRejected()
    if (!result.data)
      throw new Error(errorMessage(result.error, 'The link was not loaded.'))
    return result.data.link ?? null
  })

/** Makes the list's link, or brings it up to date at the same address. */
export const shareList = createServerFn({ method: 'POST' })
  .validator(listId)
  .handler(async ({ data }): Promise<ListShare> => {
    const result = await api(sessionToken()).PUT('/v1/lists/{id}/share', {
      params: { path: { id: data.id } },
    })
    if (result.response.status === 401) sessionRejected()
    if (!result.data)
      throw new Error(errorMessage(result.error, 'The link was not made.'))
    return result.data
  })

export const stopSharingList = createServerFn({ method: 'POST' })
  .validator(listId)
  .handler(async ({ data }) => {
    const result = await api(sessionToken()).DELETE('/v1/lists/{id}/share', {
      params: { path: { id: data.id } },
    })
    if (result.response.status === 401) sessionRejected()
    if (!result.response.ok)
      throw new Error(
        errorMessage(result.error, 'The list is still shared. Try again.'),
      )
  })
