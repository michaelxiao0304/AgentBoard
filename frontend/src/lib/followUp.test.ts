import { describe, it, expect } from 'vitest'
import { buildFollowUp, parseFollowUp, defaultFollowUpTitle } from './followUp'

describe('buildFollowUp', () => {
  it('returns null when disabled', () => {
    expect(buildFollowUp({ enabled: false, taskType: 'REVIEW', title: 'x', payload: 'y' })).toBeNull()
  })

  it('returns null when task type is blank', () => {
    expect(buildFollowUp({ enabled: true, taskType: '   ', title: '', payload: '' })).toBeNull()
  })

  it('serializes task type only', () => {
    expect(buildFollowUp({ enabled: true, taskType: 'review', title: '', payload: '' })).toBe(
      '{"taskType":"REVIEW"}',
    )
  })

  it('includes trimmed title and payload', () => {
    expect(
      buildFollowUp({ enabled: true, taskType: 'REVIEW', title: '  复核  ', payload: ' 检查产出 ' }),
    ).toBe('{"taskType":"REVIEW","title":"复核","payload":"检查产出"}')
  })

  it('drops blank title and payload', () => {
    expect(buildFollowUp({ enabled: true, taskType: 'REVIEW', title: '   ', payload: '' })).toBe(
      '{"taskType":"REVIEW"}',
    )
  })

  it('round trips through parseFollowUp', () => {
    const raw = buildFollowUp({ enabled: true, taskType: 'TESTING', title: '跑测试', payload: 'p' })
    expect(parseFollowUp(raw)).toEqual({ taskType: 'TESTING', title: '跑测试', payload: 'p' })
  })
})

describe('parseFollowUp', () => {
  it('returns null for empty input', () => {
    expect(parseFollowUp(null)).toBeNull()
    expect(parseFollowUp(undefined)).toBeNull()
    expect(parseFollowUp('   ')).toBeNull()
  })

  it('returns null for invalid json', () => {
    expect(parseFollowUp('not-json')).toBeNull()
  })

  it('returns null for array', () => {
    expect(parseFollowUp('["REVIEW"]')).toBeNull()
  })

  it('returns null when task type missing', () => {
    expect(parseFollowUp('{"title":"只有标题"}')).toBeNull()
  })

  it('uppercases task type and nulls blank fields', () => {
    expect(parseFollowUp('{"taskType":"review","title":"  ","payload":""}')).toEqual({
      taskType: 'REVIEW',
      title: null,
      payload: null,
    })
  })

  it('ignores non-string fields', () => {
    expect(parseFollowUp('{"taskType":"REVIEW","title":123,"payload":{}}')).toEqual({
      taskType: 'REVIEW',
      title: null,
      payload: null,
    })
  })
})

describe('defaultFollowUpTitle', () => {
  it('joins parent title and uppercased type', () => {
    expect(defaultFollowUpTitle('根任务', 'review')).toBe('根任务 · REVIEW')
  })
})
