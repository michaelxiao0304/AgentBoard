import { describe, expect, it } from 'vitest'
import { isDeletable, pruneSelection, splitSelection, toggleSelection } from './selection'
import type { TaskStatus, TaskSummary } from '@/types'

const task = (id: string, status: TaskStatus): TaskSummary => ({
  id,
  title: `title-${id}`,
  taskType: 'CODING',
  parentTaskId: null,
  status,
  ownerAgentId: null,
  question: null,
  createdAt: '2026-01-01T00:00:00Z',
  updatedAt: '2026-01-01T00:00:00Z',
})

describe('isDeletable', () => {
  it('allows the same states as single delete', () => {
    expect(isDeletable('PENDING')).toBe(true)
    expect(isDeletable('DONE')).toBe(true)
    expect(isDeletable('FAILED')).toBe(true)
    expect(isDeletable('TERMINATED')).toBe(true)
  })

  it('blocks in-flight states', () => {
    expect(isDeletable('CLAIMED')).toBe(false)
    expect(isDeletable('RUNNING')).toBe(false)
    expect(isDeletable('BLOCKED')).toBe(false)
  })
})

describe('splitSelection', () => {
  it('separates deletable from blocked tasks', () => {
    const tasks = [task('a', 'PENDING'), task('b', 'RUNNING'), task('c', 'DONE')]

    const { deletable, blocked } = splitSelection(tasks, ['a', 'b', 'c'])

    expect(deletable.map((t) => t.id)).toEqual(['a', 'c'])
    expect(blocked.map((t) => t.id)).toEqual(['b'])
  })

  it('ignores ids that are not on the board', () => {
    const { deletable, blocked } = splitSelection([task('a', 'PENDING')], ['a', 'ghost'])

    expect(deletable).toHaveLength(1)
    expect(blocked).toHaveLength(0)
  })

  it('returns empty lists for empty selection', () => {
    const { deletable, blocked } = splitSelection([task('a', 'PENDING')], [])

    expect(deletable).toEqual([])
    expect(blocked).toEqual([])
  })
})

describe('pruneSelection', () => {
  it('drops ids that disappeared from the board', () => {
    const kept = pruneSelection(['a', 'gone'], [task('a', 'PENDING')])

    expect(kept).toEqual(['a'])
  })

  it('keeps the same reference when nothing changed', () => {
    const selected = ['a']
    const kept = pruneSelection(selected, [task('a', 'PENDING')])

    expect(kept).toBe(selected)
  })

  it('keeps the same reference for an empty selection', () => {
    const selected: string[] = []

    expect(pruneSelection(selected, [task('a', 'PENDING')])).toBe(selected)
  })
})

describe('toggleSelection', () => {
  it('adds an unselected id', () => {
    expect(toggleSelection(['a'], 'b')).toEqual(['a', 'b'])
  })

  it('removes a selected id', () => {
    expect(toggleSelection(['a', 'b'], 'a')).toEqual(['b'])
  })
})
