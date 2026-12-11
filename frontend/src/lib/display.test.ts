import { describe, it, expect } from 'vitest'
import { taskStatusMeta, agentStatusMeta, formatTime, prettyJson } from './display'

describe('taskStatusMeta', () => {
  it('covers all seven task statuses with labels and styles', () => {
    const statuses = ['PENDING', 'CLAIMED', 'RUNNING', 'BLOCKED', 'DONE', 'FAILED', 'TERMINATED'] as const
    for (const status of statuses) {
      const meta = taskStatusMeta[status]
      expect(meta.label).toBeTruthy()
      expect(meta.dot).toContain('bg-')
      expect(meta.chip).toContain('bg-')
    }
  })

  it('uses the reviewed label for blocked tasks', () => {
    expect(taskStatusMeta.BLOCKED.label).toBe('待人工答复')
  })
})

describe('agentStatusMeta', () => {
  it('covers all four agent statuses', () => {
    const statuses = ['DISCOVERED', 'ONLINE', 'BUSY', 'OFFLINE'] as const
    for (const status of statuses) {
      const meta = agentStatusMeta[status]
      expect(meta.label).toBeTruthy()
      expect(meta.dot).toContain('bg-')
    }
  })
})

describe('formatTime', () => {
  it('returns placeholder for null', () => {
    expect(formatTime(null)).toBe('—')
  })

  it('returns original string for invalid date', () => {
    expect(formatTime('not-a-date')).toBe('not-a-date')
  })

  it('formats valid ISO date to zh-CN month/day/hour/minute', () => {
    const formatted = formatTime('2026-12-11T07:41:25.264Z')
    expect(formatted).toMatch(/12\/11/)
    expect(formatted).toMatch(/\d{2}:\d{2}/)
    expect(formatted).not.toContain('T')
  })
})

describe('prettyJson', () => {
  it('returns placeholder for null', () => {
    expect(prettyJson(null)).toBe('—')
  })

  it('pretty prints valid JSON', () => {
    expect(prettyJson('{"a":1}')).toBe('{\n  "a": 1\n}')
  })

  it('returns original text for invalid JSON', () => {
    expect(prettyJson('{bad')).toBe('{bad')
  })
})
