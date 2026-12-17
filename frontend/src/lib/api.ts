import type {
  Agent,
  AuditLog,
  ChannelMessage,
  CliInvocation,
  CliMessage,
  CliProtocol,
  CliStatus,
  ContractInfo,
  DiscoveredAgent,
  Lineage,
  Subscription,
  Task,
  TaskResult,
  TaskSummary,
} from '@/types'

const BASE = '/api'

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  const response = await fetch(`${BASE}${path}`, {
    ...init,
    headers: {
      'Content-Type': 'application/json',
      ...(init?.headers ?? {}),
    },
  })
  if (!response.ok) {
    let message = `HTTP ${response.status}`
    try {
      const body = await response.json()
      message = body.message ?? body.code ?? message
    } catch {
      // keep the status message
    }
    throw new Error(message)
  }
  if (response.status === 204 || response.headers.get('content-length') === '0') {
    return undefined as T
  }
  return response.json() as Promise<T>
}

export const api = {
  health: () => request<{ status: string }>('/health'),

  listTasks: () => request<TaskSummary[]>('/tasks'),
  getTask: (id: string) => request<Task>(`/tasks/${id}`),
  createTask: (body: {
    title: string
    taskType: string
    payload: string
    resultSchema: string
    parentTaskId: string | null
    actor: string
    followUp: string | null
  }) =>
    request<Task>('/tasks', { method: 'POST', body: JSON.stringify(body) }),
  claim: (id: string, agentId: string) =>
    request<{ token: string }>(`/tasks/${id}/claim`, {
      method: 'POST',
      body: JSON.stringify({ agentId }),
    }),
  start: (id: string, agentId: string, token: string) =>
    request<void>(`/tasks/${id}/start`, {
      method: 'POST',
      body: JSON.stringify({ agentId, token }),
    }),
  heartbeat: (id: string, agentId: string, token: string) =>
    request<void>(`/tasks/${id}/heartbeat`, {
      method: 'POST',
      body: JSON.stringify({ agentId, token }),
    }),
  submitResult: (id: string, agentId: string, token: string, payload: string) =>
    request<TaskResult>(`/tasks/${id}/result`, {
      method: 'POST',
      body: JSON.stringify({ agentId, token, payload }),
    }),
  results: (id: string) => request<TaskResult[]>(`/tasks/${id}/results`),
  lineage: (id: string) => request<Lineage>(`/tasks/${id}/lineage`),
  contract: (id: string) => request<ContractInfo>(`/tasks/${id}/contract`),
  bindSession: (
    id: string,
    body: { agentId: string; token: string; sessionId: string | null; conversationId: string },
  ) =>
    request<Task>(`/tasks/${id}/session`, {
      method: 'POST',
      body: JSON.stringify(body),
    }),
  audit: (id: string) => request<AuditLog[]>(`/tasks/${id}/audit`),
  ask: (id: string, agentId: string, token: string, question: string) =>
    request<void>(`/tasks/${id}/ask`, {
      method: 'POST',
      body: JSON.stringify({ agentId, token, question }),
    }),
  answer: (id: string, answer: string, operator: string) =>
    request<void>(`/tasks/${id}/answer`, {
      method: 'POST',
      body: JSON.stringify({ answer, operator }),
    }),
  terminate: (id: string, reason: string, operator: string) =>
    request<void>(`/tasks/${id}/terminate`, {
      method: 'POST',
      body: JSON.stringify({ reason, operator }),
    }),
  deleteTask: async (id: string, operator = 'human') => {
    await request<void>(`/tasks/${id}?operator=${encodeURIComponent(operator)}`, { method: 'DELETE' })
    return true
  },
  deleteTasks: async (ids: string[], operator = 'human') =>
    (
      await request<{ removed: number }>('/tasks/batch-delete', {
        method: 'POST',
        body: JSON.stringify({ taskIds: ids, operator }),
      })
    ).removed,

  listAgents: () => request<Agent[]>('/agents'),
  discoverAgents: () => request<DiscoveredAgent[]>('/agents/discover'),
  adoptAgent: (command: string) =>
    request<Agent>('/agents/adopt', { method: 'POST', body: JSON.stringify({ command }) }),
  updateAgent: (id: string, body: {
    name: string
    cliType: string
    description: string
    capabilities: string
    messageContract: string
    typeContracts?: string
    systemPrompt: string
    workingDirectory: string
  }) => request<void>(`/agents/${id}`, { method: 'PUT', body: JSON.stringify(body) }),
  registerAgent: (body: {
    name: string
    cliType: string
    description: string
    capabilities: string
    messageContract: string
    typeContracts?: string
    systemPrompt: string
    workingDirectory: string
  }) => request<Agent>('/agents/register', { method: 'POST', body: JSON.stringify(body) }),
  capabilityTags: () => request<string[]>('/capability-tags'),
  addCapabilityTag: async (name: string) =>
    (await request<{ name: string }>('/capability-tags', {
      method: 'POST',
      body: JSON.stringify({ name }),
    })).name,
  cloneAgent: (id: string, name?: string) =>
    request<Agent>(`/agents/${id}/clone`, {
      method: 'POST',
      body: name ? JSON.stringify({ name }) : undefined,
    }),
  agentOnline: (id: string) => request<void>(`/agents/${id}/online`, { method: 'POST' }),
  agentOffline: (id: string) => request<void>(`/agents/${id}/offline`, { method: 'POST' }),
  agentHeartbeat: (id: string) => request<void>(`/agents/${id}/heartbeat`, { method: 'POST' }),

  cliProtocols: () => request<Record<string, CliProtocol>>('/cli/protocols'),
  cliSend: (id: string, message: string) =>
    request<CliInvocation>(`/agents/${id}/cli/send`, {
      method: 'POST',
      body: JSON.stringify({ message }),
    }),
  cliStatus: (id: string, conversationId: string) =>
    request<CliStatus>(`/agents/${id}/cli/status?conversationId=${encodeURIComponent(conversationId)}`),
  cliResult: (id: string, conversationId: string) =>
    request<{ result: string }>(`/agents/${id}/cli/result?conversationId=${encodeURIComponent(conversationId)}`),
  cliMessages: (id: string, conversationId: string) =>
    request<CliMessage[]>(`/agents/${id}/cli/messages?conversationId=${encodeURIComponent(conversationId)}`),

  listSubscriptions: () => request<Subscription[]>('/subscriptions'),
  subscribe: (body: { channelType: string; agentId: string; taskTypes: string[] }) =>
    request<Subscription>('/subscriptions', { method: 'POST', body: JSON.stringify(body) }),
  unsubscribe: (id: string) => request<void>(`/subscriptions/${id}`, { method: 'DELETE' }),

  inbound: (
    channelType: string,
    body: { externalId: string; sender: string; content: string; signature: string },
  ) =>
    request<ChannelMessage>(`/channels/${channelType}/inbound`, {
      method: 'POST',
      body: JSON.stringify(body),
    }),
}
