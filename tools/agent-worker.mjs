#!/usr/bin/env node

const argv = process.argv.slice(2)

function option(name, fallback) {
  const index = argv.indexOf(`--${name}`)
  return index >= 0 && index + 1 < argv.length ? argv[index + 1] : fallback
}

const BASE = option('base', 'http://localhost:8080').replace(/\/$/, '')
const AGENT_REF = option('agent', '')
const POLL_MS = Number(option('poll', '4000'))
const MAX_WAIT_MS = Number(option('timeout', '900000'))
const TASK_FILTER = option('task', '')
const ONCE = argv.includes('--once')
const HEARTBEAT_MS = 20000
const STATUS_POLL_MS = 5000
const AGENT_HEARTBEAT_MS = Number(option('agent-heartbeat', '15000'))
const RECONNECT_MS = Number(option('reconnect', '3000'))
const IDLE_GRACE_MS = Number(option('idle-grace', '120000'))

const log = (...parts) => console.log(new Date().toISOString().slice(11, 19), ...parts)
const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms))

class ApiError extends Error {
  constructor(code, message, status) {
    super(message)
    this.code = code
    this.status = status
  }
}

class FatalError extends Error {}

async function api(path, { method = 'GET', body } = {}) {
  const response = await fetch(`${BASE}${path}`, {
    method,
    headers: { 'Content-Type': 'application/json' },
    body: body === undefined ? undefined : JSON.stringify(body),
  })
  const text = await response.text()
  const parsed = text ? safeParse(text) : null
  if (!response.ok) {
    throw new ApiError(parsed?.code ?? 'HTTP_ERROR', parsed?.message ?? `HTTP ${response.status}`, response.status)
  }
  return parsed
}

function safeParse(text) {
  try {
    return JSON.parse(text)
  } catch {
    return null
  }
}

function parseCapabilities(raw) {
  if (!raw) return []
  const parsed = safeParse(raw)
  if (Array.isArray(parsed)) return parsed.map((c) => String(c).toUpperCase())
  return raw.split(',').map((c) => c.trim().toUpperCase()).filter(Boolean)
}

function extractJson(raw) {
  if (!raw) return null
  const trimmed = raw.trim()
  if (safeParse(trimmed)) return trimmed
  const fenced = trimmed.match(/```(?:json)?\s*([\s\S]*?)```/)
  if (fenced && safeParse(fenced[1].trim())) return fenced[1].trim()
  const start = trimmed.indexOf('{')
  if (start >= 0) {
    let depth = 0
    let inString = false
    let escaped = false
    for (let i = start; i < trimmed.length; i += 1) {
      const char = trimmed[i]
      if (inString) {
        if (escaped) escaped = false
        else if (char === '\\') escaped = true
        else if (char === '"') inString = false
        continue
      }
      if (char === '"') inString = true
      else if (char === '{') depth += 1
      else if (char === '}') {
        depth -= 1
        if (depth === 0) {
          const candidate = trimmed.slice(start, i + 1)
          if (safeParse(candidate)) return candidate
          break
        }
      }
    }
  }
  return JSON.stringify({ summary: trimmed })
}

async function pickTask(agent, capabilities) {
  const tasks = await api('/api/tasks')
  const candidates = tasks
    .filter((task) => task.status === 'PENDING')
    .filter((task) => !TASK_FILTER || task.id === TASK_FILTER || task.id.startsWith(TASK_FILTER))
    .filter((task) => capabilities.length === 0 || capabilities.includes(String(task.taskType).toUpperCase()))
    .sort((a, b) => new Date(a.createdAt) - new Date(b.createdAt))

  for (const task of candidates) {
    try {
      const { token } = await api(`/api/tasks/${task.id}/claim`, {
        method: 'POST',
        body: { agentId: agent.id },
      })
      log(`认领 ${task.id.slice(0, 8)} · ${task.title}`)
      return { ...task, token }
    } catch (error) {
      if (error.code === 'DEPENDENCY_NOT_READY') {
        log(`跳过 ${task.id.slice(0, 8)}：上游结果尚未通过契约校验`)
      } else if (error.code !== 'TASK_NOT_CLAIMABLE' && error.code !== 'CLAIM_CONFLICT') {
        log(`认领失败 ${task.id.slice(0, 8)}：${error.message}`)
      }
    }
  }
  return null
}

async function buildPrompt(agent, task) {
  const full = await api(`/api/tasks/${task.id}`)
  let upstream = ''
  if (full.parentTaskId) {
    const results = await api(`/api/tasks/${full.parentTaskId}/results`)
    const valid = results.filter((r) => r.schemaValid).pop()
    if (valid) upstream = `\n[上游任务结果]\n${valid.payload}\n`
  }
  let contract = ''
  try {
    const resolved = await api(`/api/tasks/${task.id}/contract`)
    if (resolved?.schema) contract = resolved.schema
  } catch {
    contract = full.resultSchema ?? ''
  }
  let taskTypes = []
  try {
    taskTypes = await api('/api/capability-tags')
  } catch {
    taskTypes = []
  }
  const instruction = (full.payload ?? '').trim()
  const sections = [
    `[角色设定]\n${agent.systemPrompt ?? ''}`,
    `[任务]\n标题：${full.title}\n类型：${full.taskType}`,
  ]
  if (instruction) sections.push(`[任务说明]\n${instruction}${upstream}`)
  else if (upstream) sections.push(`[上游任务结果]${upstream}`)
  sections.push(buildFollowUpSection(agent, task, taskTypes))
  sections.push(
    `[输出要求]\n只输出一个 JSON 对象，严格符合下面的 JSON Schema，不要输出任何解释性文字：\n${contract || '{"type":"object"}'}`,
  )
  return sections.join('\n\n')
}

function buildFollowUpSection(agent, task, taskTypes) {
  const types = Array.isArray(taskTypes) && taskTypes.length ? taskTypes.join(', ') : '不限'
  return `[后续任务（可选）]
如果你根据任务说明和自己的产出判断还需要其他 Agent 继续处理（例如复核、测试、部署），可以在输出最终结果之前调用下面的接口创建后续任务；不需要就忽略这一段，不要创建。

curl -sS -X POST ${BASE}/api/tasks/${task.id}/follow-ups \\
  -H 'Content-Type: application/json' \\
  -d '{"agentId":"${agent.id}","token":"${task.token}","title":"后续任务标题","taskType":"REVIEW","payload":"给后续 Agent 的自然语言说明"}'

可用任务类型：${types}
后续任务会挂在当前任务之下，等当前任务结果通过契约校验后才会被其他 Agent 认领。`
}

async function fetchResult(agent, conversationId) {
  const query = `conversationId=${encodeURIComponent(conversationId)}`
  const { result } = await api(`/api/agents/${agent.id}/cli/result?${query}`)
  if (result && result.trim()) return result
  const messages = await api(`/api/agents/${agent.id}/cli/messages?${query}`)
  const replies = messages.filter((m) => m.role === 'assistant' && m.content && m.content.trim())
  return replies.length ? replies[replies.length - 1].content : null
}

async function waitForResult(agent, conversationId) {
  const deadline = Date.now() + MAX_WAIT_MS
  let failures = 0
  let idleSince = null
  while (Date.now() < deadline) {
    try {
      const status = await api(`/api/agents/${agent.id}/cli/status?conversationId=${encodeURIComponent(conversationId)}`)
      if (status.idle) {
        const raw = await fetchResult(agent, conversationId)
        if (raw && raw.trim()) return raw
        if (!idleSince) idleSince = Date.now()
        if (Date.now() - idleSince > IDLE_GRACE_MS) {
          throw new ApiError('NO_RESULT', `cli idle for ${IDLE_GRACE_MS}ms without a usable reply`, 504)
        }
      } else {
        idleSince = null
      }
      failures = 0
    } catch (error) {
      failures += 1
      if (failures >= 3) throw error
    }
    await sleep(STATUS_POLL_MS)
  }
  throw new ApiError('CLI_TIMEOUT', `cli result timeout after ${MAX_WAIT_MS}ms`, 504)
}

async function runTask(agent, task) {
  await api(`/api/tasks/${task.id}/start`, {
    method: 'POST',
    body: { agentId: agent.id, token: task.token },
  })

  const heartbeat = setInterval(() => {
    api(`/api/tasks/${task.id}/heartbeat`, {
      method: 'POST',
      body: { agentId: agent.id, token: task.token },
    }).catch(() => {})
  }, HEARTBEAT_MS)

  try {
    const prompt = await buildPrompt(agent, task)
    const invocation = await api(`/api/agents/${agent.id}/cli/send`, {
      method: 'POST',
      body: { message: prompt },
    })
    log(`已投递 CLI 会话 ${invocation.conversationId}`)
    await api(`/api/tasks/${task.id}/session`, {
      method: 'POST',
      body: {
        agentId: agent.id,
        token: task.token,
        sessionId: invocation.sessionId ?? null,
        conversationId: invocation.conversationId,
      },
    }).catch((error) => log(`会话 ID 回写失败：${error.message}`))

    const raw = await waitForResult(agent, invocation.conversationId)
    const payload = extractJson(raw)
    if (!payload) throw new ApiError('EMPTY_RESULT', 'cli returned empty result', 502)

    const result = await api(`/api/tasks/${task.id}/result`, {
      method: 'POST',
      body: { agentId: agent.id, token: task.token, payload },
    })
    log(result.schemaValid ? `完成 ${task.id.slice(0, 8)} · 契约通过` : `完成 ${task.id.slice(0, 8)} · 契约失败`)
    const lineage = await api(`/api/tasks/${task.id}/lineage`).catch(() => null)
    const spawned = lineage?.descendants ?? []
    if (spawned.length) {
      log(`已产生 ${spawned.length} 个后续任务：${spawned.map((id) => id.slice(0, 8)).join(', ')}`)
    }
    return result
  } catch (error) {
    log(`执行失败 ${task.id.slice(0, 8)}：${error.message}`)
    await api(`/api/tasks/${task.id}/terminate`, {
      method: 'POST',
      body: { reason: `agent worker failed: ${error.message}`, operator: agent.name },
    }).catch(() => {})
    return null
  } finally {
    clearInterval(heartbeat)
  }
}

async function resolveAgent() {
  const agents = await api('/api/agents')
  const agent = agents.find((a) => a.id === AGENT_REF || a.name === AGENT_REF)
  if (!agent) throw new FatalError(`找不到 Agent: ${AGENT_REF}`)
  return agent
}

async function ensureOnline(agent) {
  if (agent.status === 'ONLINE' || agent.status === 'BUSY') return false
  await api(`/api/agents/${agent.id}/online`, { method: 'POST' })
  return true
}

async function main() {
  if (!AGENT_REF) {
    console.error('用法: node tools/agent-worker.mjs --agent <agentId|名称> [--task <任务ID前缀>] [--base http://localhost:8080] [--poll 4000] [--agent-heartbeat 15000] [--reconnect 3000] [--once]')
    process.exit(1)
  }

  let agent = null
  let capabilities = []
  let agentHeartbeat = null

  const stopAgentHeartbeat = () => {
    if (agentHeartbeat) {
      clearInterval(agentHeartbeat)
      agentHeartbeat = null
    }
  }

  const startAgentHeartbeat = (agentId) => {
    stopAgentHeartbeat()
    agentHeartbeat = setInterval(() => {
      api(`/api/agents/${agentId}/heartbeat`, { method: 'POST' }).catch(() => {})
    }, AGENT_HEARTBEAT_MS)
  }

  for (;;) {
    try {
      if (!agent) {
        agent = await resolveAgent()
        capabilities = parseCapabilities(agent.capabilities)
        await ensureOnline(agent)
        startAgentHeartbeat(agent.id)
        log(`${agent.name} 已上岗 · 能力 ${capabilities.join(',') || '不限'} · CLI ${agent.cliCommand}`)
      } else {
        const current = await resolveAgent()
        capabilities = parseCapabilities(current.capabilities)
        if (await ensureOnline(current)) {
          log(`${current.name} 状态被降级，已重新上岗`)
        }
        agent = current
      }

      const task = await pickTask(agent, capabilities)
      if (task) {
        await runTask(agent, task)
        if (ONCE) return
        continue
      }
      if (ONCE) {
        log('当前没有可认领的任务')
        return
      }
      await sleep(POLL_MS)
    } catch (error) {
      if (error instanceof FatalError) {
        stopAgentHeartbeat()
        throw error
      }
      log(`后端不可达，${RECONNECT_MS}ms 后重连：${error.message}`)
      agent = null
      stopAgentHeartbeat()
      await sleep(RECONNECT_MS)
    }
  }
}

main().catch((error) => {
  console.error('worker 退出：', error.message)
  process.exit(1)
})
