import { parseArgs } from 'node:util'

const parsed = parseArgs({
  options: {
    api: { type: 'string', default: 'http://localhost:8081' },
    scale: { type: 'string', default: '200' },
    repeats: { type: 'string', default: '200' },
    label: { type: 'string', default: 'baseline' },
  },
})

const api = parsed.values.api
const scale = Number(parsed.values.scale)
const repeats = Number(parsed.values.repeats)

async function call(method, path, body) {
  const response = await fetch(`${api}${path}`, {
    method,
    headers: { 'Content-Type': 'application/json' },
    body: body === undefined ? undefined : JSON.stringify(body),
  })
  const text = await response.text()
  return text ? JSON.parse(text) : null
}

function percentile(values, ratio) {
  const sorted = [...values].sort((a, b) => a - b)
  const index = Math.min(sorted.length - 1, Math.floor(sorted.length * ratio))
  return sorted[index]
}

async function measure(label, fn, iterations) {
  const samples = []
  const started = process.hrtime.bigint()
  for (let index = 0; index < iterations; index += 1) {
    const begin = process.hrtime.bigint()
    await fn(index)
    samples.push(Number(process.hrtime.bigint() - begin) / 1e6)
  }
  const total = Number(process.hrtime.bigint() - started) / 1e6
  const sum = samples.reduce((acc, value) => acc + value, 0)
  console.log(
    `${label.padEnd(34)} n=${String(iterations).padStart(4)}  p50=${percentile(samples, 0.5).toFixed(2)}ms  p95=${percentile(samples, 0.95).toFixed(2)}ms  mean=${(sum / samples.length).toFixed(2)}ms  total=${total.toFixed(0)}ms  rps=${((iterations / total) * 1000).toFixed(0)}`,
  )
  return { label, p50: percentile(samples, 0.5), p95: percentile(samples, 0.95), total }
}

const results = []
console.log(`\n=== 性能基线 (${parsed.values.label}) · ${api} · ${new Date().toISOString()} ===`)

results.push(
  await measure('GET /api/tasks', async () => {
    await call('GET', '/api/tasks')
  }, repeats),
)

results.push(
  await measure('GET /api/agents', async () => {
    await call('GET', '/api/agents')
  }, repeats),
)

results.push(
  await measure('GET /api/capability-tags', async () => {
    await call('GET', '/api/capability-tags')
  }, repeats),
)

results.push(
  await measure('GET /api/cli/protocols', async () => {
    await call('GET', '/api/cli/protocols')
  }, repeats),
)

results.push(
  await measure('POST /api/tasks (创建)', async (index) => {
    await call('POST', '/api/tasks', {
      title: `bench-${parsed.values.label}-${index}`,
      taskType: 'BENCH',
      payload: '{"v":1}',
      resultSchema: '{"type":"object"}',
      parentTaskId: null,
      actor: 'bench',
    })
  }, scale),
)

const agents = await call('GET', '/api/agents')
const online = agents.find((agent) => agent.status === 'ONLINE') ?? agents[0]
if (online) {
  await call('POST', `/api/agents/${online.id}/online`)
  const pending = (await call('GET', '/api/tasks')).filter((task) => task.status === 'PENDING')
  if (pending.length > 0) {
    results.push(
      await measure('POST /api/tasks/{id}/claim (认领)', async (index) => {
        const task = pending[index % pending.length]
        await call('POST', `/api/tasks/${task.id}/claim`, { agentId: online.id })
      }, Math.min(50, pending.length)),
    )
  }
}

const pollPaths = ['/api/tasks', '/api/agents', '/api/subscriptions', '/api/health', '/api/cli/protocols', '/api/capability-tags']
results.push(
  await measure('前端轮询一轮 (6 个接口)', async () => {
    await Promise.all(pollPaths.map((path) => call('GET', path)))
  }, Math.min(repeats, 100)),
)

const taskCount = (await call('GET', '/api/tasks')).length
const agentCount = (await call('GET', '/api/agents')).length
console.log(`\n数据集: tasks=${taskCount} agents=${agentCount}\n`)
console.log(JSON.stringify({ label: parsed.values.label, results, taskCount, agentCount }, null, 2))
