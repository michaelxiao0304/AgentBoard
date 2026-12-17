import { describe, expect, it } from 'vitest'
import { formatJson, validateJson } from './json'

describe('validateJson', () => {
  it('accepts empty text', () => {
    expect(validateJson('')).toEqual({ valid: true, message: null })
    expect(validateJson('   ')).toEqual({ valid: true, message: null })
  })

  it('accepts valid objects, arrays and primitives', () => {
    expect(validateJson('{"format":"json"}').valid).toBe(true)
    expect(validateJson('[1,2,3]').valid).toBe(true)
    expect(validateJson('42').valid).toBe(true)
    expect(validateJson('null').valid).toBe(true)
  })

  it('rejects malformed JSON with a message', () => {
    const result = validateJson('{bad}')
    expect(result.valid).toBe(false)
    expect(result.message).toBeTruthy()
  })
})

describe('formatJson', () => {
  it('pretty prints valid JSON', () => {
    expect(formatJson('{"a":1}')).toBe('{\n  "a": 1\n}')
  })

  it('returns null for invalid JSON', () => {
    expect(formatJson('{oops')).toBeNull()
  })
})
