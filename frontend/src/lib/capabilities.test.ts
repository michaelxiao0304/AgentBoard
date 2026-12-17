import { describe, expect, it } from 'vitest'
import {
  mergeCapabilities,
  normalizeCapability,
  parseCapabilities,
  serializeCapabilities,
} from './capabilities'

describe('parseCapabilities', () => {
  it('parses a JSON array of strings', () => {
    expect(parseCapabilities('["CODING","RESEARCH"]')).toEqual(['CODING', 'RESEARCH'])
  })

  it('returns empty for null, blank, non-array or invalid JSON', () => {
    expect(parseCapabilities(null)).toEqual([])
    expect(parseCapabilities('')).toEqual([])
    expect(parseCapabilities('   ')).toEqual([])
    expect(parseCapabilities('{"a":1}')).toEqual([])
    expect(parseCapabilities('not json')).toEqual([])
  })

  it('filters non-string and blank entries', () => {
    expect(parseCapabilities('["CODING",1,null," ","REVIEW"]')).toEqual(['CODING', 'REVIEW'])
  })
})

describe('serializeCapabilities', () => {
  it('deduplicates and trims tags', () => {
    expect(serializeCapabilities([' CODING ', 'CODING', '', 'REVIEW'])).toBe('["CODING","REVIEW"]')
  })

  it('serializes empty list', () => {
    expect(serializeCapabilities([])).toBe('[]')
  })
})

describe('mergeCapabilities', () => {
  it('adds a new tag and keeps existing ones', () => {
    expect(mergeCapabilities(['CODING'], 'REVIEW')).toEqual(['CODING', 'REVIEW'])
  })

  it('does not duplicate an existing tag', () => {
    expect(mergeCapabilities(['CODING'], 'CODING')).toEqual(['CODING'])
  })

  it('ignores empty value', () => {
    expect(mergeCapabilities(['CODING'], '')).toEqual(['CODING'])
  })
})

describe('normalizeCapability', () => {
  it('trims and uppercases', () => {
    expect(normalizeCapability('  design ')).toBe('DESIGN')
  })
})
