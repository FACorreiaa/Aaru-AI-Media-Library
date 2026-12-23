import { For, Show, createSignal } from 'solid-js'
import type { Cover, KindCard as Kind, TypeTile } from '../lib/landing/art'
import { COLORS } from '../lib/tokens.gen'

// Blue → amber, the brand gradient, in three steps so a stack of type tiles reads as three. Light
// token values in either appearance: the tiles are fixed brand art with Paper text. A shade of
// Ink rises from the foot so the title, which sits there, passes AA on every step.
const shade = `linear-gradient(to top, ${COLORS.ink.light}73, transparent 60%)`
const tileTints = [
  [COLORS.ink.light, COLORS.accent.light],
  [COLORS.accent.light, COLORS.gold.light],
  [COLORS.accent.light, COLORS.gold.light],
].map(
  ([from, to]) => `${shade}, linear-gradient(160deg, ${from} 0%, ${to} 100%)`,
)

// Back, middle, front: fanned slightly, front on top, the stack centred in the card.
const placement = {
  poster: ['left-[5%]', 'left-[31%]', 'left-[57%]'],
  square: ['left-[3%]', 'left-[30%]', 'left-[57%]'],
}
const turn = ['-rotate-6 z-0', 'rotate-0 z-10', 'rotate-6 z-20']

function CoverImage(props: { cover: Cover }) {
  const [failed, setFailed] = createSignal(false)
  return (
    <Show
      when={!failed()}
      fallback={
        <span class="absolute inset-0 grid place-items-center p-2 text-center text-xs font-medium text-muted">
          {props.cover.title}
        </span>
      }
    >
      <img
        src={props.cover.url}
        alt=""
        loading="lazy"
        decoding="async"
        class="h-full w-full object-cover"
        onError={() => setFailed(true)}
      />
    </Show>
  )
}

function TypeCover(props: { tile: TypeTile; index: number }) {
  return (
    <span
      class="absolute inset-0 flex flex-col justify-between p-3"
      style={{
        color: COLORS.paper.light,
        'background-image': tileTints[props.index % tileTints.length],
      }}
    >
      <span class="text-2xs font-semibold tracking-[0.14em] uppercase opacity-80">
        {props.tile.caption}
      </span>
      <span class="font-display text-base leading-tight font-medium">
        {props.tile.title}
      </span>
    </span>
  )
}

/** One thing Aaru tracks: three covers in a small fan, the name, one line. `compact` is the
 * first run's smaller card (ONB-001), six to a screen. */
export function KindCard(props: { kind: Kind; compact?: boolean }) {
  const width = () => (props.kind.shape === 'square' ? 'w-[40%]' : 'w-[38%]')
  const aspect = () =>
    props.kind.shape === 'square' ? 'aspect-square' : 'aspect-[2/3]'
  return (
    <article
      class={`flex flex-col rounded-card bg-surface ${props.compact ? 'p-5' : 'p-7'}`}
    >
      {/* `isolate` keeps the fan's own stacking inside the card: the first run lays a toggle over
 it, and a poster above that toggle takes the tap. */}
      <div
        class={`relative isolate mx-auto w-full ${props.compact ? 'h-28 max-w-[11rem]' : 'h-44 max-w-[17rem]'}`}
        aria-hidden="true"
      >
        <For each={props.kind.covers}>
          {(cover, index) => (
            <div
              class={`absolute bottom-0 overflow-hidden rounded-field bg-stone shadow-[0_14px_28px_-16px_rgb(0_0_0/0.55)] ring-1 ring-line ${width()} ${aspect()} ${placement[props.kind.shape][index()]} ${turn[index()]}`}
            >
              {'url' in cover ? (
                <CoverImage cover={cover} />
              ) : (
                <TypeCover tile={cover} index={index()} />
              )}
            </div>
          )}
        </For>
      </div>
      <h3
        class={`font-display font-medium ${props.compact ? 'mt-5 text-xl' : 'mt-8 text-2xl'}`}
      >
        {props.kind.name}
      </h3>
      <p
        class={`mt-2 leading-relaxed text-muted ${props.compact ? 'text-sm' : ''}`}
      >
        {props.kind.pitch}
      </p>
    </article>
  )
}
