import { parseArgs } from 'node:util'

const parsed = parseArgs({
  options: {
    baseline: { type: 'string', default: 'http://localhost:8082' },
    optimized: { type: 'string', default: 'http://localhost:8081' },
    depth: { type: 'string', default: '800' },
    width: { type: 'string', default: '1000' },
  },
})

const depth = Number(parsed.values.depth)
const width = Number(parsed.values.width)

const call = async (api, method, path, body) => {
  const response = await fetch(`${api}${path}`, {
    method,
    headers: { 'Content-Type': 'application/json' },
    body: body === undefined ? undefined : JSON.stringify(body),
  })
  const text = await response.text()
  return text ? JSON.parse(text) : null
}

const percentile = (values, ratio) => {
  const sorted = [...values].sort((a, b) => a - b)
  return sorted[Math.min(sorted.length - 1, Math.floor(sorted.length * ratio))]
}

async function runScenario(api, label) {
  let parent = null
  const createSamples = []
  for (let index = 1; index <= depth; index += 1) {
    const started = performance.now()
    const task = await call(api, 'POST', '/api/tasks', {
      title: `chain-${label}-${index}`,
      taskType: 'CHAIN',
      payload: '{}',
      resultSchema: '{"type":"object"}',
      parentTaskId: parent,
      actor: 'bench',
    })
    createSamples.push(performance.now() - started)
    parent = task.id
  }
  const deepCreateP50 = percentile(createSamples.slice(-50), 0.5)
  const deepCreateP95 = percentile(createSamples.slice(-50), 0.95)

  const lineageStart = performance.now()
  const lineage = await call(api, 'GET', `/api/tasks/${parent}/lineage`)
  const lineageMs = performance.now() - lineageStart

  const root = await call(api, 'POST', '/api/tasks', {
    title: `root-${label}`,
    taskType: 'ROOT',
    payload: '{}',
    resultSchema: '{"type":"object"}',
    parentTaskId: null,
    actor: 'bench',
  })
  for (let index = 0; index < width; index += 1) {
    await call(api, 'POST', '/api/tasks', {
      title: `leaf-${label}-${index}`,
      taskType: 'LEAF',
      payload: '{}',
      resultSchema: '{"type":"object"}',
      parentTaskId: root.id,
      actor: 'bench',
    })
  }
  const wideStart = performance.now()
  const wide = await call(api, 'GET', `/api/tasks/${root.id}/lineage`)
  const wideMs = performance.now() - wideStart

  return {
    label,
    deepCreateP50: Number(deepCreateP50.toFixed(2)),
    deepCreateP95: Number(deepCreateP95.toFixed(2)),
    deepLineageMs: Number(lineageMs.toFixed(1)),
    deepAncestors: lineage.ancestors.length,
    wideLineageMs: Number(wideMs.toFixed(1)),
    wideDescendants: wide.descendants.length,
  }
}

console.log(`\n=== 血缘链路 A/B 对比 · 深度 ${depth} · 宽度 ${width} ===\n`)
const baseline = await runScenario(parsed.values.baseline, 'baseline')
const optimized = await runScenario(parsed.values.optimized, 'optimized')

const rows = [
  ['深链创建 p50 (ms)', baseline.deepCreateP50, optimized.deepCreateP50],
  ['深链创建 p95 (ms)', baseline.deepCreateP95, optimized.deepCreateP95],
  ['深链血缘端点 (ms)', baseline.deepLineageMs, optimized.deepLineageMs],
  ['宽树血缘端点 (ms)', baseline.wideLineageMs, optimized.wideLineageMs],
]
console.log('指标'.padEnd(24) + '基线'.padStart(12) + '优化后'.padStart(12) + '倍数'.padStart(12))
for (const [name, before, after] of rows) {
  console.log(name.padEnd(24) + String(before).padStart(12) + String(after).padStart(12) + (before / after).toFixed(1).padStart(11) + 'x')
}
console.log(`\n校验: 基线深链祖先 ${baseline.deepAncestors} / 优化后 ${optimized.deepAncestors}；宽树后代 ${baseline.wideDescendants} / ${optimized.wideDescendants}`)
console.log(JSON.stringify({ baseline, optimized }))
