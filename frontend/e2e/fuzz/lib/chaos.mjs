const TERMINAL_STATES = new Set(['COMPLETED', 'FAILED', 'TERMINATED'])

async function callJson(method, path, body) {
  try {
    const response = await fetch(path, {
      method,
      headers: { 'Content-Type': 'application/json' },
      body: body === undefined ? undefined : JSON.stringify(body),
    })
    if (!response.ok) return null
    const text = await response.text()
    return text ? JSON.parse(text) : null
  } catch {
    return null
  }
}

export async function readAgents(apiBase) {
  return (await callJson('GET', `${apiBase}/api/agents`)) ?? []
}

export async function readTasks(apiBase) {
  return (await callJson('GET', `${apiBase}/api/tasks`)) ?? []
}

export async function ensureOnlineAgents(apiBase, count = 2) {
  const agents = await readAgents(apiBase)
  const online = agents.filter((agent) => agent.status === 'ONLINE')
  const candidates = agents.filter((agent) => agent.status !== 'ONLINE')
  for (const agent of candidates) {
    if (online.length >= count) break
    const result = await callJson('POST', `${apiBase}/api/agents/${agent.id}/online`)
    if (result) online.push({ ...agent, status: 'ONLINE' })
  }
  return online
}

export async function perturbState(apiBase, random) {
  const effects = []
  const agents = await ensureOnlineAgents(apiBase, 2)
  if (agents.length === 0) return effects
  const tasks = await readTasks(apiBase)

  const claimable = tasks.filter((task) => task.status === 'PENDING')
  if (claimable.length > 0) {
    const task = random.pick(claimable)
    const agent = random.pick(agents)
    const claim = await callJson('POST', `${apiBase}/api/tasks/${task.id}/claim`, { agentId: agent.id })
    if (claim) {
      effects.push(`认领 ${task.title.slice(0, 14)}`)
      if (random.bool(0.7)) {
        const started = await callJson('POST', `${apiBase}/api/tasks/${task.id}/start`, {
          agentId: agent.id,
          token: claim.token,
        })
        if (started) effects.push(`执行中 ${task.title.slice(0, 14)}`)
        if (random.bool(0.6)) {
          const asked = await callJson('POST', `${apiBase}/api/tasks/${task.id}/ask`, {
            agentId: agent.id,
            token: claim.token,
            question: '需要人工裁决：是否继续？',
          })
          if (asked) effects.push(`待人工 ${task.title.slice(0, 14)}`)
        }
      }
    }
  }

  if (random.bool(0.5)) {
    const created = await callJson('POST', `${apiBase}/api/tasks`, {
      title: `扰动任务-${random.int(1000)}`,
      taskType: 'FUZZ',
      payload: '{"noise":true}',
      resultSchema: '{"type":"object"}',
      parentTaskId: null,
      actor: 'chaos',
    })
    if (created) effects.push('新建扰动任务')
  }

  const killable = tasks.filter((task) => !TERMINAL_STATES.has(task.status) && task.status !== 'PENDING')
  if (killable.length > 0 && random.bool(0.3)) {
    const task = random.pick(killable)
    const terminated = await callJson('POST', `${apiBase}/api/tasks/${task.id}/terminate`, {
      reason: 'chaos',
      operator: 'chaos',
    })
    if (terminated) effects.push(`终止 ${task.title.slice(0, 14)}`)
  }

  return effects
}
