export type TaskStatus =
  | 'PENDING'
  | 'CLAIMED'
  | 'RUNNING'
  | 'BLOCKED'
  | 'DONE'
  | 'FAILED'
  | 'TERMINATED'

export type AgentStatus = 'DISCOVERED' | 'ONLINE' | 'BUSY' | 'OFFLINE'

export interface Task {
  id: string
  title: string
  taskType: string
  payload: string | null
  resultSchema: string | null
  parentTaskId: string | null
  status: TaskStatus
  ownerAgentId: string | null
  claimToken: string | null
  leaseExpiresAt: string | null
  heartbeatAt: string | null
  question: string | null
  answer: string | null
  createdAt: string
  updatedAt: string
  version: number
}

export interface Agent {
  id: string
  name: string
  cliType: string
  description: string | null
  capabilities: string | null
  messageContract: string | null
  systemPrompt: string | null
  cliCommand: string | null
  cliPath: string | null
  workingDirectory: string | null
  status: AgentStatus
  lastSeenAt: string | null
  createdAt: string
  version: number
}

export interface CliProtocol {
  executable: string
  sendArgs: string[]
  statusArgs: string[]
  resultArgs: string[]
  messagesArgs: string[]
  sessionPattern: string
  conversationPattern: string
  usage: string
}

export interface CliInvocation {
  sessionId: string | null
  conversationId: string
}

export interface CliStatus {
  status: string | null
  messageCount: number
  duration: number
  idle: boolean
}

export interface CliMessage {
  id: string | null
  role: string | null
  content: string | null
  finished: boolean
}

export interface DiscoveredAgent {
  command: string
  displayName: string
  cliType: string
  description: string
  defaultCapabilities: string
  defaultSystemPrompt: string
  defaultWorkingDirectory: string
  detected: boolean
  path: string | null
  version: string | null
  registered: boolean
  agentId: string | null
}

export interface TaskResult {
  id: string
  taskId: string
  agentId: string
  payload: string
  schemaValid: boolean
  createdAt: string
}

export interface AuditLog {
  id: string
  taskId: string | null
  agentId: string | null
  action: string
  actor: string
  detail: string | null
  createdAt: string
}

export interface Subscription {
  id: string
  channelType: string
  agentId: string
  taskTypes: string
  createdAt: string
}

export interface Lineage {
  ancestors: string[]
  descendants: string[]
}

export interface ChannelMessage {
  id: string
  channelType: string
  externalId: string | null
  sender: string | null
  content: string | null
  status: string
  taskId: string | null
  createdAt: string
}
