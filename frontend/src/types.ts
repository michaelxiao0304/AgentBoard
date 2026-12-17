export type TaskStatus =
  | 'PENDING'
  | 'CLAIMED'
  | 'RUNNING'
  | 'BLOCKED'
  | 'DONE'
  | 'FAILED'
  | 'TERMINATED'

export type AgentStatus = 'DISCOVERED' | 'ONLINE' | 'BUSY' | 'OFFLINE'

export interface TaskSummary {
  id: string
  title: string
  taskType: string
  parentTaskId: string | null
  status: TaskStatus
  ownerAgentId: string | null
  question: string | null
  createdAt: string
  updatedAt: string
}

export interface Task extends TaskSummary {
  payload: string | null
  resultSchema: string | null
  followUp: string | null
  claimToken: string | null
  leaseExpiresAt: string | null
  heartbeatAt: string | null
  sessionId: string | null
  conversationId: string | null
  answer: string | null
  version: number
}

export interface Agent {
  id: string
  name: string
  cliType: string
  description: string | null
  capabilities: string | null
  messageContract: string | null
  typeContracts: string | null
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
  reasoning: string | null
  toolName: string | null
  toolStatus: string | null
  toolResult: string | null
  customType: string | null
  customData: string | null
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
  nodes: TaskSummary[]
}

export interface ContractInfo {
  source: 'TASK' | 'AGENT_TYPE' | 'AGENT' | 'NONE'
  schema: string | null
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
