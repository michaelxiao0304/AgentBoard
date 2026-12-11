import { describe, it, expect } from 'vitest'
import { cn } from './utils'

describe('cn', () => {
  it('joins truthy class names', () => {
    expect(cn('a', 'b')).toBe('a b')
  })

  it('drops falsy inputs', () => {
    expect(cn('a', null, undefined, false, 'b')).toBe('a b')
  })

  it('merges conflicting tailwind utilities keeping the last', () => {
    expect(cn('px-2', 'px-4')).toBe('px-4')
  })

  it('supports conditional object syntax', () => {
    expect(cn({ 'bg-red-500': true, 'text-white': false, block: true })).toBe('bg-red-500 block')
  })
})
