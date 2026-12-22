import { describe, expect, it } from 'vitest'

// Two mistakes that only show when a page is refreshed or opened from a link, never while moving
// around inside the app. Both have reached production, so the sources are checked for them.
const sources = import.meta.glob<string>('../**/*.tsx', {
  query: '?raw',
  import: 'default',
  eager: true,
})
const helpers = import.meta.glob<string>(['../**/*.ts', '!../**/*.test.ts'], {
  query: '?raw',
  import: 'default',
  eager: true,
})

/** JSX slots a component reads in a Show's `when` and again in its body. */
function slotsReadTwice(source: string): string[] {
  const slots = new Set(
    [...source.matchAll(/(\w+)\?: (?:string \| )?JSX\.Element/g)].map(
      (m) => m[1],
    ),
  )
  return [...slots].filter((slot) => source.includes(`when={props.${slot}}`))
}

/** A component's own cleanups (two spaces in, so not inside onMount) that need a browser. */
function browserCleanups(source: string): string[] {
  return [...source.matchAll(/^ {2}onCleanup\((.*?)\)$/gms)]
    .map((m) => m[1])
    .filter(
      (body) =>
        /\b(window|document)\./.test(body) &&
        !/typeof (window|document)/.test(body),
    )
}

describe('a page that is refreshed', () => {
  it('builds each JSX slot once, or its button has nothing to hydrate', () => {
    const found = Object.entries(sources).flatMap(([file, source]) =>
      slotsReadTwice(source).map((slot) => `${file}: ${slot}`),
    )
    // Read the slot once with `children(() => props.slot)`, as OwlEmpty does.
    expect(found).toEqual([])
  })

  it('cleans up without a browser, or the server never ends the response', () => {
    const found = Object.entries({ ...sources, ...helpers }).flatMap(
      ([file, source]) => browserCleanups(source).map((b) => `${file}: ${b}`),
    )
    // Use `clearTimeout`, not `window.clearTimeout`, or guard with `typeof document`.
    expect(found).toEqual([])
  })
})
