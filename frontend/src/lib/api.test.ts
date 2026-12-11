import { describe, it, expect, beforeEach, vi } from 'vitest'
import { api } from './api'

const fetchMock = vi.fn()

function jsonResponse(body: unknown, status = 200, headers: Record<string, string> = {}) {
  return {
    ok: status >= 200 && status < 300,
    status,
    headers: { get: (key: string) => headers[key] ?? null },
    json: async () => body,
  }
}

beforeEach(() => {
  fetchMock.mockReset()
  vi.stubGlobal('fetch', fetchMock)
})

describe('request layer', () => {
  it('adds JSON content type on GET', async () => {
    fetchMock.mockResolvedValue(jsonResponse({ status: 'UP' }))
    const result = await api.health()
    expect(result).toEqual({ status: 'UP' })
    expect(fetchMock).toHaveBeenCalledWith('/api/health', expect.objectContaining({
      headers: { 'Content-Type': 'application/json' },
    }))
  })

  it('throws error message from JSON error body', async () => {
    fetchMock.mockResolvedValue(jsonResponse({ code: 'INVALID_LEASE', message: 'bad lease' }, 409))
    await expect(api.claim('t1', 'a1')).rejects.toThrow('bad lease')
  })

  it('falls back to code when message missing', async () => {
    fetchMock.mockResolvedValue(jsonResponse({ code: 'CLI_EXEC_FAILED' }, 500))
    await expect(api.claim('t1', 'a1')).rejects.toThrow('CLI_EXEC_FAILED')
  })

  it('falls back to HTTP status for non-JSON error', async () => {
    fetchMock.mockResolvedValue({
      ok: false,
      status: 503,
      headers: { get: () => null },
      json: async () => { throw new Error('not json') },
    })
    await expect(api.claim('t1', 'a1')).rejects.toThrow('HTTP 503')
  })

  it('returns undefined for 204 or zero-length response', async () => {
    fetchMock.mockResolvedValue(jsonResponse(undefined, 204, { 'content-length': '0' }))
    await expect(api.agentOffline('a1')).resolves.toBeUndefined()
  })
})

describe('task API paths and bodies', () => {
  it('claims with agent id in POST body', async () => {
    fetchMock.mockResolvedValue(jsonResponse({ token: 'tok' }))
    const result = await api.claim('t-1', 'a-1')
    expect(result.token).toBe('tok')
    const [url, init] = fetchMock.mock.calls[0]
    expect(url).toBe('/api/tasks/t-1/claim')
    expect(init.method).toBe('POST')
    expect(JSON.parse(init.body)).toEqual({ agentId: 'a-1' })
  })

  it('submits heartbeat with agent and token', async () => {
    fetchMock.mockResolvedValue(jsonResponse(undefined, 200, { 'content-length': '0' }))
    await api.heartbeat('t-1', 'a-1', 'tok')
    const [url, init] = fetchMock.mock.calls[0]
    expect(url).toBe('/api/tasks/t-1/heartbeat')
    expect(JSON.parse(init.body)).toEqual({ agentId: 'a-1', token: 'tok' })
  })

  it('encodes conversation id in CLI query strings', async () => {
    fetchMock.mockResolvedValue(jsonResponse({ status: 'idle' }))
    await api.cliStatus('a-1', 'conversation/with slash')
    expect(fetchMock.mock.calls[0][0]).toBe(
      '/api/agents/a-1/cli/status?conversationId=conversation%2Fwith%20slash',
    )
  })
})

describe('agent API paths and bodies', () => {
  it('registers agent with working directory', async () => {
    fetchMock.mockResolvedValue(jsonResponse({ id: 'a-new' }))
    const body = {
      name: 'n',
      cliType: 'CATDESK',
      description: 'd',
      capabilities: '[]',
      messageContract: '{}',
      systemPrompt: 'p',
      workingDirectory: '/tmp/work',
    }
    await api.registerAgent(body)
    const [url, init] = fetchMock.mock.calls[0]
    expect(url).toBe('/api/agents/register')
    expect(JSON.parse(init.body)).toEqual(body)
  })

  it('updates agent via PUT preserving working directory', async () => {
    fetchMock.mockResolvedValue(jsonResponse(undefined, 200, { 'content-length': '0' }))
    await api.updateAgent('a-1', {
      name: 'n',
      cliType: 'CATDESK',
      description: 'd',
      capabilities: '[]',
      messageContract: '{}',
      systemPrompt: 'p',
      workingDirectory: '/tmp/work',
    })
    const [url, init] = fetchMock.mock.calls[0]
    expect(url).toBe('/api/agents/a-1')
    expect(init.method).toBe('PUT')
    expect(JSON.parse(init.body).workingDirectory).toBe('/tmp/work')
  })
})

describe('subscription and channel API', () => {
  it('unsubscribes via DELETE', async () => {
    fetchMock.mockResolvedValue(jsonResponse(undefined, 200, { 'content-length': '0' }))
    await api.unsubscribe('s-1')
    expect(fetchMock.mock.calls[0][0]).toBe('/api/subscriptions/s-1')
    expect(fetchMock.mock.calls[0][1].method).toBe('DELETE')
  })

  it('posts channel inbound with signature', async () => {
    fetchMock.mockResolvedValue(jsonResponse({ status: 'LINKED' }))
    const body = { externalId: 'e1', sender: 'u1', content: 'work', signature: 'sig' }
    await api.inbound('wecom', body)
    const [url, init] = fetchMock.mock.calls[0]
    expect(url).toBe('/api/channels/wecom/inbound')
    expect(JSON.parse(init.body)).toEqual(body)
  })
})
