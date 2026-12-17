import { describe, it, expect, beforeEach, vi } from 'vitest'
import { api } from './api'

const fetchMock = vi.fn()

function ok(body: unknown = undefined) {
  return {
    ok: true,
    status: 200,
    headers: { get: () => null },
    json: async () => body,
  }
}

beforeEach(() => {
  fetchMock.mockReset()
  vi.stubGlobal('fetch', fetchMock)
})

describe('remaining task commands', () => {
  it('creates task with all fields', async () => {
    fetchMock.mockResolvedValue(ok({ id: 't1' }))
    const body = {
      title: 'title',
      taskType: 'GENERIC',
      payload: '{}',
      resultSchema: '{}',
      parentTaskId: null,
      actor: 'human',
      followUp: '{"taskType":"REVIEW"}',
    }
    await api.createTask(body)
    const [url, init] = fetchMock.mock.calls[0]
    expect(url).toBe('/api/tasks')
    expect(JSON.parse(init.body)).toEqual(body)
  })

  it('gets task, results, lineage and audit', async () => {
    fetchMock.mockResolvedValue(ok({}))
    await api.getTask('t1')
    await api.results('t1')
    await api.lineage('t1')
    await api.audit('t1')
    expect(fetchMock.mock.calls.map((c) => c[0])).toEqual([
      '/api/tasks/t1',
      '/api/tasks/t1/results',
      '/api/tasks/t1/lineage',
      '/api/tasks/t1/audit',
    ])
  })

  it('starts and submits result', async () => {
    fetchMock.mockResolvedValue(ok({}))
    await api.start('t1', 'a1', 'tok')
    await api.submitResult('t1', 'a1', 'tok', '{"x":1}')
    const [, startInit] = fetchMock.mock.calls[0]
    const [, resultInit] = fetchMock.mock.calls[1]
    expect(JSON.parse(startInit.body)).toEqual({ agentId: 'a1', token: 'tok' })
    expect(JSON.parse(resultInit.body)).toEqual({ agentId: 'a1', token: 'tok', payload: '{"x":1}' })
  })

  it('asks, answers and terminates', async () => {
    fetchMock.mockResolvedValue(ok())
    await api.ask('t1', 'a1', 'tok', 'question')
    await api.answer('t1', 'answer', 'human')
    await api.terminate('t1', 'reason', 'human')
    const calls = fetchMock.mock.calls
    expect(calls[0][0]).toBe('/api/tasks/t1/ask')
    expect(JSON.parse(calls[0][1].body)).toEqual({ agentId: 'a1', token: 'tok', question: 'question' })
    expect(calls[1][0]).toBe('/api/tasks/t1/answer')
    expect(calls[2][0]).toBe('/api/tasks/t1/terminate')
  })
})

describe('remaining agent and cli commands', () => {
  it('lists and discovers agents', async () => {
    fetchMock.mockResolvedValue(ok([]))
    await expect(api.listAgents()).resolves.toEqual([])
    await expect(api.discoverAgents()).resolves.toEqual([])
    expect(fetchMock.mock.calls.map((c) => c[0])).toEqual(['/api/agents', '/api/agents/discover'])
  })

  it('adopts agent by command', async () => {
    fetchMock.mockResolvedValue(ok({ id: 'a1' }))
    await api.adoptAgent('catdesk')
    expect(fetchMock.mock.calls[0][0]).toBe('/api/agents/adopt')
    expect(JSON.parse(fetchMock.mock.calls[0][1].body)).toEqual({ command: 'catdesk' })
  })

  it('sets agent online and heartbeat', async () => {
    fetchMock.mockResolvedValue(ok())
    await api.agentOnline('a1')
    await api.agentHeartbeat('a1')
    expect(fetchMock.mock.calls[0][0]).toBe('/api/agents/a1/online')
    expect(fetchMock.mock.calls[1][0]).toBe('/api/agents/a1/heartbeat')
  })

  it('sends cli message', async () => {
    fetchMock.mockResolvedValue(ok({ sessionId: null, conversationId: 'c1' }))
    await api.cliSend('a1', 'hello')
    expect(fetchMock.mock.calls[0][0]).toBe('/api/agents/a1/cli/send')
    expect(JSON.parse(fetchMock.mock.calls[0][1].body)).toEqual({ message: 'hello' })
  })

  it('gets cli result and messages', async () => {
    fetchMock.mockResolvedValueOnce(ok({ result: 'r1' })).mockResolvedValueOnce(ok([]))
    await expect(api.cliResult('a1', 'c1')).resolves.toEqual({ result: 'r1' })
    await expect(api.cliMessages('a1', 'c1')).resolves.toEqual([])
    expect(fetchMock.mock.calls[0][0]).toBe('/api/agents/a1/cli/result?conversationId=c1')
    expect(fetchMock.mock.calls[1][0]).toBe('/api/agents/a1/cli/messages?conversationId=c1')
  })

  it('gets cli protocols', async () => {
    fetchMock.mockResolvedValue(ok({}))
    await api.cliProtocols()
    expect(fetchMock.mock.calls[0][0]).toBe('/api/cli/protocols')
  })
})

describe('subscription commands', () => {
  it('lists and subscribes', async () => {
    fetchMock.mockResolvedValue(ok([]))
    await api.listSubscriptions()
    await api.subscribe({ channelType: 'wecom', agentId: 'a1', taskTypes: ['RESEARCH'] })
    expect(fetchMock.mock.calls[0][0]).toBe('/api/subscriptions')
    expect(JSON.parse(fetchMock.mock.calls[1][1].body)).toEqual({
      channelType: 'wecom',
      agentId: 'a1',
      taskTypes: ['RESEARCH'],
    })
  })
})
