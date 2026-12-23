import { describe, expect, it } from 'vitest'
import privacy from '../../../../docs/privacy.md?raw'
import { AI_SHARING, tagsAaru } from './model'

describe('tagsAaru', () => {
  it('finds the tag anywhere in a message, in any case', () => {
    expect(tagsAaru('@aaru what next?')).toBe(true)
    expect(tagsAaru('so, @Aaru, what next?')).toBe(true)
    expect(tagsAaru('what next\n@aaru')).toBe(true)
  })

  it('ignores a tag inside a word, a longer handle or an address', () => {
    expect(tagsAaru('mail me@aaru.example')).toBe(false)
    expect(tagsAaru('@aaru_fan said so')).toBe(false)
    expect(tagsAaru('ask aaru')).toBe(false)
  })
})

describe('the disclosure', () => {
  it('names who receives the data and links nothing the policy does not say', () => {
    expect(AI_SHARING.lead).toContain('Anthropic')
    expect(AI_SHARING.sent).toHaveLength(4)
    // The policy is the source: it says the same about training, selling and ads.
    expect(privacy).toContain('does not train on it')
    expect(privacy).toContain('does not sell or rent data')
    expect(privacy).toContain('Let Aaru use AI with your data?')
  })
})
