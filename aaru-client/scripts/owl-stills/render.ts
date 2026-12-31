// Draws the first frame of each 3D owl with the site's own renderer and sends it back to
// `scripts/owl-stills.mjs`, which writes it to `src/assets/brand`.
import { mountOwl } from '../../src/lib/owl3d/scene'
import type { OwlFraming } from '../../src/lib/owl3d/scene'
import type { OwlState } from '../../src/lib/owl-motion'

interface Still {
  name: string
  model: string
  framing: OwlFraming
  state: OwlState
}

const STILLS: Still[] = [
  {
    name: 'owl-3d-books',
    model: '/models/owl-on-books.glb',
    framing: 'books',
    state: 'standing',
  },
  {
    name: 'owl-3d-standing',
    model: '/models/owl.glb',
    framing: 'owl',
    state: 'standing',
  },
  {
    name: 'owl-3d-curious',
    model: '/models/owl.glb',
    framing: 'owl',
    state: 'curious',
  },
]

/** The first frame, read inside `onFirstFrame`: WebGL clears its canvas once the frame is shown. */
async function firstFrame(still: Still): Promise<Blob> {
  const canvas = document.createElement('canvas')
  // The Workers types claim `append` for their HTML rewriter; `appendChild` is the DOM's alone.
  document.body.appendChild(canvas)
  const picture = await new Promise<Blob | null>((resolve, reject) => {
    mountOwl(canvas, {
      modelUrl: still.model,
      framing: still.framing,
      state: still.state,
      onFirstFrame: () => canvas.toBlob(resolve),
    }).then((scene) => scene.setRunning(true), reject)
  })
  canvas.remove()
  if (!picture) throw new Error(`${still.name}: the canvas gave no picture.`)
  return picture
}

const send = (path: string, body: Blob | string) =>
  fetch(path, { method: 'POST', body })

try {
  const pictures = await Promise.all(
    STILLS.map(async (still) => ({
      name: still.name,
      picture: await firstFrame(still),
    })),
  )
  await Promise.all(
    pictures.map(({ name, picture }) => send(`/still/${name}`, picture)),
  )
  await send('/done', '')
} catch (error) {
  await send('/failed', String(error))
}
