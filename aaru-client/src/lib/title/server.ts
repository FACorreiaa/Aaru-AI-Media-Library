import { createServerFn } from '@tanstack/solid-start'
import { z } from 'zod'
import { api } from '../api/client'
import type { components } from '../api/schema'
import { errorMessage } from '../api/errors'
import { sessionRejected, sessionToken } from '../session/guard'
import type { LibraryEntry } from '../library/model'
import type { ShowWatched, TitleDetail } from './model'
import type { RelationGraph } from './relations'
import type { TitleTree } from './tree'
import { MEDIA_TYPES } from '../media'
import { RATING_MAX, RATING_MIN } from '../rating/model'
import { PREVIEW_PROVIDERS } from './preview'

// APP-005 on the web: the same `/v1` routes the Apple apps call for the Title room.

const itemId = z.string().uuid()

/** An episode or season tick: the item after it, and the action Undo takes back (absent from
 * a server that does not name it yet, so the page simply offers no Undo). */
export interface Ticked {
  entry: LibraryEntry
  actionId: string | null
}

function tickedAction(response: Response): string | null {
  return response.headers.get('Aaru-Action')
}

/** The library item (with its watched episodes) and the title it points at. A title that
 * fails to load comes back as `titleError`, so the page can say so and offer a retry. */
export const getTitlePage = createServerFn({ method: 'GET' })
  .validator(z.object({ id: itemId }))
  .handler(
    async ({
      data,
    }): Promise<{
      entry: LibraryEntry
      title: TitleDetail | null
      titleError: string | null
    }> => {
      const client = api(sessionToken())
      const item = await client.GET('/v1/library/items/{id}', {
        params: { path: { id: data.id } },
      })
      if (item.response.status === 401) sessionRejected()
      if (!item.data)
        throw new Error(
          errorMessage(item.error, 'This title is not in your library.'),
        )
      const title = await client.GET('/v1/titles/{id}', {
        params: { path: { id: item.data.title.id } },
      })
      if (title.response.status === 401) sessionRejected()
      return {
        entry: item.data,
        title: title.data ?? null,
        titleError: title.data
          ? null
          : errorMessage(title.error, 'Episodes could not be loaded.'),
      }
    },
  )

export const setEpisode = createServerFn({ method: 'POST' })
  .validator(
    z.object({
      id: itemId,
      season: z.number().int().min(0),
      episode: z.number().int().min(0),
      watched: z.boolean(),
    }),
  )
  .handler(async ({ data }): Promise<Ticked> => {
    const {
      data: entry,
      error,
      response,
    } = await api(sessionToken()).PUT(
      '/v1/library/items/{id}/episodes/{season}/{episode}',
      {
        params: {
          path: { id: data.id, season: data.season, episode: data.episode },
        },
        body: { watched: data.watched },
      },
    )
    if (response.status === 401) sessionRejected()
    if (!entry) {
      throw new Error(
        errorMessage(error, `S${data.season} E${data.episode} was not saved.`),
      )
    }
    return { entry, actionId: tickedAction(response) }
  })

export const markSeason = createServerFn({ method: 'POST' })
  .validator(z.object({ id: itemId, season: z.number().int().min(1) }))
  .handler(async ({ data }): Promise<Ticked> => {
    const {
      data: entry,
      error,
      response,
    } = await api(sessionToken()).POST(
      '/v1/library/items/{id}/seasons/{season}/watched',
      { params: { path: { id: data.id, season: data.season } } },
    )
    if (response.status === 401) sessionRejected()
    if (!entry)
      throw new Error(
        errorMessage(error, `Season ${data.season} was not marked.`),
      )
    return { entry, actionId: tickedAction(response) }
  })

/** Ticks every aired episode of a show as one undoable action. The show comes back finished,
 * or in progress while more is to come (PROG-007). No `action` when nothing changed. */
export const markShowWatched = createServerFn({ method: 'POST' })
  .validator(z.object({ id: itemId }))
  .handler(async ({ data }): Promise<ShowWatched> => {
    const {
      data: result,
      error,
      response,
    } = await api(sessionToken()).POST('/v1/library/items/{id}/watched', {
      params: { path: { id: data.id } },
    })
    if (response.status === 401) sessionRejected()
    if (!result)
      throw new Error(errorMessage(error, 'The show was not marked watched.'))
    return result
  })

const runId = z.string().uuid()

export const startRun = createServerFn({ method: 'POST' })
  .validator(
    z.object({
      id: itemId,
      mode: z.enum(['start', 'log']).default('start'),
      finishedAt: z.string().optional(),
      notes: z.string().optional(),
    }),
  )
  .handler(async ({ data }): Promise<Ticked> => {
    const {
      data: entry,
      error,
      response,
    } = await api(sessionToken()).POST('/v1/library/items/{id}/runs', {
      params: { path: { id: data.id } },
      body: {
        mode: data.mode,
        finishedAt: data.finishedAt,
        notes: data.notes,
      },
    })
    if (response.status === 401) sessionRejected()
    if (!entry) {
      throw new Error(errorMessage(error, 'Could not start or log that run.'))
    }
    return { entry, actionId: tickedAction(response) }
  })

export const updateRun = createServerFn({ method: 'POST' })
  .validator(
    z.object({
      id: itemId,
      runId,
      patch: z.object({
        finished: z.boolean().optional(),
        finishedAt: z.string().optional(),
        bookPage: z.number().int().min(0).optional(),
        bookPercent: z.number().min(0).max(100).optional(),
        mangaChapter: z.number().int().min(0).optional(),
        mangaVolume: z.number().int().min(0).optional(),
        notes: z.string().optional(),
        clear: z
          .array(z.enum(['notes', 'bookProgress', 'mangaProgress']))
          .optional(),
      }),
    }),
  )
  .handler(async ({ data }): Promise<Ticked> => {
    const {
      data: entry,
      error,
      response,
    } = await api(sessionToken()).PATCH('/v1/library/items/{id}/runs/{runId}', {
      params: { path: { id: data.id, runId: data.runId } },
      body: data.patch,
    })
    if (response.status === 401) sessionRejected()
    if (!entry) {
      throw new Error(errorMessage(error, 'That change was not saved.'))
    }
    return { entry, actionId: tickedAction(response) }
  })

export const deleteRun = createServerFn({ method: 'POST' })
  .validator(z.object({ id: itemId, runId }))
  .handler(async ({ data }): Promise<Ticked> => {
    const {
      data: entry,
      error,
      response,
    } = await api(sessionToken()).DELETE(
      '/v1/library/items/{id}/runs/{runId}',
      {
        params: { path: { id: data.id, runId: data.runId } },
      },
    )
    if (response.status === 401) sessionRejected()
    if (!entry) {
      throw new Error(errorMessage(error, 'Could not remove that run.'))
    }
    return { entry, actionId: tickedAction(response) }
  })

export const setRunEpisode = createServerFn({ method: 'POST' })
  .validator(
    z.object({
      id: itemId,
      runId,
      season: z.number().int().min(0),
      episode: z.number().int().min(1),
      watched: z.boolean(),
    }),
  )
  .handler(async ({ data }): Promise<Ticked> => {
    const {
      data: entry,
      error,
      response,
    } = await api(sessionToken()).PUT(
      '/v1/library/items/{id}/runs/{runId}/episodes/{season}/{episode}',
      {
        params: {
          path: {
            id: data.id,
            runId: data.runId,
            season: data.season,
            episode: data.episode,
          },
        },
        body: { watched: data.watched },
      },
    )
    if (response.status === 401) sessionRejected()
    if (!entry) {
      throw new Error(
        errorMessage(error, `S${data.season} E${data.episode} was not saved.`),
      )
    }
    return { entry, actionId: tickedAction(response) }
  })

export const markRunSeason = createServerFn({ method: 'POST' })
  .validator(z.object({ id: itemId, runId, season: z.number().int().min(1) }))
  .handler(async ({ data }): Promise<Ticked> => {
    const {
      data: entry,
      error,
      response,
    } = await api(sessionToken()).POST(
      '/v1/library/items/{id}/runs/{runId}/seasons/{season}/watched',
      {
        params: {
          path: { id: data.id, runId: data.runId, season: data.season },
        },
      },
    )
    if (response.status === 401) sessionRejected()
    if (!entry) {
      throw new Error(
        errorMessage(error, `Season ${data.season} was not marked.`),
      )
    }
    return { entry, actionId: tickedAction(response) }
  })

export const markRunShowWatched = createServerFn({ method: 'POST' })
  .validator(z.object({ id: itemId, runId }))
  .handler(async ({ data }): Promise<ShowWatched> => {
    const {
      data: result,
      error,
      response,
    } = await api(sessionToken()).POST(
      '/v1/library/items/{id}/runs/{runId}/watched',
      { params: { path: { id: data.id, runId: data.runId } } },
    )
    if (response.status === 401) sessionRejected()
    if (!result) {
      throw new Error(
        errorMessage(error, 'The rewatch was not marked finished.'),
      )
    }
    return result
  })

type ItemPatchBody = components['schemas']['LibraryItemPatch']

async function patchItem(id: string, patch: ItemPatchBody): Promise<Ticked> {
  const {
    data: entry,
    error,
    response,
  } = await api(sessionToken()).PATCH('/v1/library/items/{id}', {
    params: { path: { id } },
    body: patch,
  })
  if (response.status === 401) sessionRejected()
  if (!entry) throw new Error(errorMessage(error, 'That change was not saved.'))
  return { entry, actionId: tickedAction(response) }
}

export const updateItem = createServerFn({ method: 'POST' })
  .validator(
    z.object({
      id: itemId,
      patch: z
        .object({
          status: z.enum([
            'wishlist',
            'in_progress',
            'on_hold',
            'finished',
            'dropped',
          ]),
          rating: z.number().min(RATING_MIN).max(RATING_MAX),
          notes: z.string().max(10_000),
          isOwned: z.boolean(),
          bookPage: z.number().int().min(0),
          mangaChapter: z.number().int().min(0),
          mangaVolume: z.number().int().min(0),
          clear: z.array(
            z.enum(['rating', 'notes', 'bookProgress', 'mangaProgress']),
          ),
        })
        .partial(),
    }),
  )
  .handler(
    async ({ data }): Promise<LibraryEntry> =>
      (await patchItem(data.id, data.patch)).entry,
  )

/** One step on a Reading card (a page, a chapter, or read), with the action it made for the
 * Undo toast. Narrower than `updateItem` on purpose. */
export const stepItem = createServerFn({ method: 'POST' })
  .validator(
    z.object({
      id: itemId,
      patch: z.union([
        z.object({ bookPage: z.number().int().min(0) }).strict(),
        z.object({ mangaChapter: z.number().int().min(0) }).strict(),
        z.object({ status: z.literal('finished') }).strict(),
      ]),
    }),
  )
  .handler(async ({ data }): Promise<Ticked> => patchItem(data.id, data.patch))

/** UX-061: takes the title out of the library. The server journals it, so History can undo it. */
export const removeItem = createServerFn({ method: 'POST' })
  .validator(z.object({ id: itemId }))
  .handler(async ({ data }): Promise<void> => {
    const { error, response } = await api(sessionToken()).DELETE(
      '/v1/library/items/{id}',
      { params: { path: { id: data.id } } },
    )
    if (response.status === 401) sessionRejected()
    if (!response.ok)
      throw new Error(errorMessage(error, 'The title was not removed.'))
  })

/** LIB-006: the page for a title by one provider id, and the caller's item when they have it.
 * Resolving may add the title to the catalog; it never adds it to the library. */
export const resolveTitle = createServerFn({ method: 'GET' })
  .validator(
    z.object({
      type: z.enum(MEDIA_TYPES),
      provider: z.enum(PREVIEW_PROVIDERS),
      ref: z.string().min(1).max(200),
    }),
  )
  .handler(
    async ({
      data,
    }): Promise<{ title: TitleDetail; libraryItemId?: string }> => {
      const {
        data: preview,
        error,
        response,
      } = await api(sessionToken()).POST('/v1/titles/resolve', {
        body: { type: data.type, ids: { [data.provider]: data.ref } },
      })
      if (response.status === 401) sessionRejected()
      if (!preview)
        throw new Error(errorMessage(error, 'This title could not be found.'))
      return preview
    },
  )

/** GRAPH-002: the title's relation graph, marked with the caller's library. A graph the server
 * cut short says `partial`; asking again a few seconds later finds the rest cached. */
export const loadRelations = createServerFn({ method: 'GET' })
  .validator(
    z.object({
      titleId: z.string().uuid(),
      order: z.enum(['release', 'story']).optional(),
    }),
  )
  .handler(async ({ data }): Promise<RelationGraph> => {
    const {
      data: graph,
      error,
      response,
    } = await api(sessionToken()).GET('/v1/titles/{id}/relations', {
      params: { path: { id: data.titleId }, query: { order: data.order } },
    })
    if (response.status === 401) sessionRejected()
    if (!graph)
      throw new Error(
        errorMessage(error, 'Related titles could not be loaded.'),
      )
    return graph
  })

/** GRAPH-005: the title tree ("From here"), marked with the caller's library. A tree the server
 * cut short says `partial`; asking again a few seconds later finds the rest cached. It asks for
 * the cast (GRAPH-006): a film's or show's lead and second actor come as rows of their own. */
export const loadTree = createServerFn({ method: 'GET' })
  .validator(z.object({ titleId: z.string().uuid() }))
  .handler(async ({ data }): Promise<TitleTree> => {
    const {
      data: tree,
      error,
      response,
    } = await api(sessionToken()).GET('/v1/titles/{id}/tree', {
      params: { path: { id: data.titleId }, query: { cast: true } },
    })
    if (response.status === 401) sessionRejected()
    if (!tree)
      throw new Error(errorMessage(error, 'The tree could not be loaded.'))
    return tree
  })

/** GRAPH-003: "Add the chain": the graph's main chain as a capture to review. Its job id. */
export const planChain = createServerFn({ method: 'POST' })
  .validator(
    z.object({
      titleId: z.string().uuid(),
      order: z.enum(['release', 'story']).optional(),
    }),
  )
  .handler(async ({ data }): Promise<{ id: string }> => {
    const {
      data: job,
      error,
      response,
    } = await api(sessionToken()).POST('/v1/titles/{id}/relations/chain', {
      params: { path: { id: data.titleId }, query: { order: data.order } },
    })
    if (response.status === 401) sessionRejected()
    if (!job)
      throw new Error(errorMessage(error, 'The chain could not be planned.'))
    return { id: job.id }
  })
