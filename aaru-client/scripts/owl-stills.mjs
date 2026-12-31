// Remakes the 3D owl's stills (BRD-011): the first frame `src/lib/owl3d/scene.ts` draws, which
// `OwlStill` shows until the canvas takes over. Run it after any change to the model, the camera,
// the lights or the pose, or the owl changes in front of the visitor again.
//
//   npm run owl:stills -- <folder with owl.glb and owl-on-books.glb>
//
// Use the files the site serves (`OWL_3D_*_MODEL_URL` in wrangler.jsonc), not an older local cut.
// Needs Google Chrome (or CHROME=<path>) and `cwebp` (brew install webp).
import { execFileSync, spawn } from 'node:child_process'
import { mkdtempSync, readFileSync, rmSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join, resolve } from 'node:path'
import { createServer } from 'vite'

const WIDTHS = [
  { width: 360, height: 439, suffix: '' },
  { width: 720, height: 877, suffix: '@2x' },
]
const TIMEOUT_MS = 60_000

const models = process.argv[2]
if (!models) {
  console.error('Usage: npm run owl:stills -- <folder with the .glb files>')
  process.exit(1)
}
const chrome =
  process.env.CHROME ??
  '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome'
const client = resolve(import.meta.dirname, '..')
const out = join(client, 'src/assets/brand')
const work = mkdtempSync(join(tmpdir(), 'owl-stills-'))

async function bodyOf(request) {
  const chunks = []
  for await (const chunk of request) chunks.push(chunk)
  return Buffer.concat(chunks)
}

function save(name, png) {
  const source = join(work, `${name}.png`)
  writeFileSync(source, png)
  for (const { width, height, suffix } of WIDTHS) {
    const file = join(out, `${name}${suffix}.webp`)
    const size = ['-resize', String(width), String(height)]
    execFileSync('cwebp', ['-quiet', '-q', '86', ...size, source, '-o', file])
    console.log(`${name}${suffix}.webp ${readFileSync(file).length} bytes`)
  }
}

const finished = Promise.withResolvers()

/** The models going out to the page, and its pictures coming back. */
async function answer(request, response, next) {
  const [, route, name] = (request.url ?? '').split('/')
  if (route === 'models' && /^[\w-]+\.glb$/.test(name)) {
    response.end(readFileSync(join(resolve(models), name)))
  } else if (route === 'still' && /^[\w-]+$/.test(name)) {
    save(name, await bodyOf(request))
    response.end()
  } else if (route === 'done') {
    response.end()
    finished.resolve()
  } else if (route === 'failed') {
    response.end()
    finished.reject(new Error(String(await bodyOf(request))))
  } else {
    next()
  }
}

const server = await createServer({
  configFile: false,
  root: join(import.meta.dirname, 'owl-stills'),
  cacheDir: join(work, 'vite'),
  logLevel: 'error',
  server: { host: '127.0.0.1', port: 0, fs: { allow: [client] } },
  plugins: [
    {
      name: 'owl-stills',
      configureServer({ middlewares }) {
        middlewares.use((request, response, next) => {
          answer(request, response, next).catch((error) =>
            finished.reject(error),
          )
        })
      },
    },
  ],
})
await server.listen()

// Twice the size kept, so the edges are smooth once the picture is scaled down.
const browser = spawn(
  chrome,
  [
    '--headless=new',
    '--force-device-scale-factor=2',
    '--no-first-run',
    `--user-data-dir=${join(work, 'chrome')}`,
    server.resolvedUrls.local[0],
  ],
  { stdio: 'ignore' },
)
browser.on('error', finished.reject)
const timer = setTimeout(
  () => finished.reject(new Error('Chrome sent no pictures in a minute.')),
  TIMEOUT_MS,
)
try {
  await finished.promise
} finally {
  clearTimeout(timer)
  const closed = new Promise((done) => browser.once('exit', done))
  if (browser.kill()) await closed
  await server.close()
  rmSync(work, { recursive: true, force: true, maxRetries: 5 })
}
