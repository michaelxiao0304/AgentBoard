import { mkdirSync, writeFileSync } from 'node:fs'
import path from 'node:path'
import { parseArgs } from 'node:util'
import { launchBrowser, openBoard, closeSession } from './lib/browser.mjs'
import { collectCandidates, executeAction, generateAction } from './lib/actions.mjs'
import { checkCreateDelta, checkListConsistency, createTracker, evaluateStep, fetchEntityCounts } from './lib/session.mjs'
import { shrinkSequence } from './lib/shrink.mjs'
import { PROPERTY_RULES } from './lib/properties.mjs'
import { createRandom } from './lib/random.mjs'
import { perturbState } from './lib/chaos.mjs'

const rawArgs = process.argv.slice(2)
const noShrink = rawArgs.includes('--no-shrink')
const parsed = parseArgs({
  args: rawArgs.filter((argument) => argument !== '--no-shrink'),
  options: {
    url: { type: 'string', default: 'http://localhost:5174' },
    api: { type: 'string', default: 'http://localhost:8081' },
    steps: { type: 'string', default: '200' },
    seed: { type: 'string', default: '20261216' },
    out: { type: 'string', default: 'e2e/fuzz/artifacts' },
    shrink: { type: 'boolean', default: true },
    headed: { type: 'boolean', default: false },
    settle: { type: 'string', default: '60' },
  },
})

const shrinkEnabled = parsed.values.shrink && !noShrink
const MUTATING_PATTERN = /注册|保存|发送|订阅|创建任务|添加到看板|复制|开始|终止|回复/

const url = parsed.values.url
const apiBase = parsed.values.api
const steps = Number(parsed.values.steps)
const seed = Number(parsed.values.seed)
const outRoot = path.resolve(process.cwd(), parsed.values.out)
const settleMs = Number(parsed.values.settle)
const runId = `${seed}-${Date.now()}`
const outDir = path.join(outRoot, runId)

function describeAction(action) {
  if (!action) return '(unknown)'
  if (action.label) return action.label
  return action.kind
}

function renderReport(payload) {
  const lines = []
  lines.push(`# 随机乱点违规报告`)
  lines.push('')
  lines.push(`- 运行种子：\`${seed}\``)
  lines.push(`- 目标地址：\`${url}\``)
  lines.push(`- 违规性质：${payload.violations.map((item) => `\`${item.property}\``).join(', ')}`)
  lines.push(`- 详情：${payload.violations.map((item) => item.detail).join('；')}`)
  lines.push('')
  lines.push('## 最小复现步骤')
  lines.push('')
  payload.minimal.forEach((action, index) => {
    lines.push(`${index + 1}. ${describeAction(action)}`)
  })
  lines.push('')
  lines.push('## 原始随机序列')
  lines.push('')
  payload.sequence.forEach((action, index) => {
    lines.push(`${index + 1}. ${describeAction(action)}${action.status ? ` — ${action.status}` : ''}`)
  })
  lines.push('')
  lines.push('## 复现方式')
  lines.push('')
  lines.push('```bash')
  lines.push(`node e2e/fuzz/replay.mjs --url ${url} --actions e2e/fuzz/artifacts/${runId}/minimal-actions.json`)
  lines.push('```')
  return lines.join('\n')
}

async function main() {
  mkdirSync(outDir, { recursive: true })
  const browser = await launchBrowser({ headless: !parsed.values.headed })
  const random = createRandom(seed)
  const session = await openBoard(browser, url)
  const { page, errors, navigations } = session
  const sequence = []
  let violation = null
  let violatedAt = -1

  console.log(`[fuzz] 目标 ${url} · 种子 ${seed} · 步数 ${steps}`)
  const tracker = createTracker(navigations)
  for (let step = 0; step < steps; step += 1) {
    if (apiBase && step % 6 === 0) {
      const effects = await perturbState(apiBase, random)
      if (effects.length > 0 && step % 30 === 0) console.log(`[fuzz] 状态扰动: ${effects.join(' / ')}`)
    }
    const candidates = await page.evaluate(collectCandidates).catch(() => [])
    const action = generateActionSafe(random, candidates)
    const before = MUTATING_PATTERN.test(action.label ?? '') ? await fetchEntityCounts(apiBase) : null
    const status = await executeAction(page, action)
    await page.waitForTimeout(settleMs)
    const violations = await evaluateStep(page, action, tracker, { errors, navigations })
    await checkCreateDelta(apiBase, before, violations)
    if (step % 5 === 0) {
      violations.push(...(await checkListConsistency(page, apiBase)))
    }
    sequence.push({ ...action, status })
    if (violations.length > 0) {
      violation = violations
      violatedAt = step
      console.log(`[fuzz] 第 ${step + 1} 步撞破底线: ${violations.map((item) => item.property).join(', ')}`)
      await page.screenshot({ path: path.join(outDir, 'violation.png'), fullPage: false }).catch(() => {})
      break
    }
    if ((step + 1) % 25 === 0) console.log(`[fuzz] 已执行 ${step + 1} 步，当前无违规`)
  }

  await closeSession(session)

  const payload = {
    seed,
    url,
    steps,
    violatedAt,
    violations: violation ?? [],
    sequence,
    minimal: sequence,
  }

  if (violation) {
    writeFileSync(path.join(outDir, 'violation.json'), JSON.stringify(payload, null, 2))
    if (shrinkEnabled) {
      console.log('[fuzz] 开始缩减复现序列…')
      const shrunk = await shrinkSequence(browser, url, sequence, { settleMs, apiBase, property: violation[0]?.property })
      payload.minimal = shrunk.sequence
      writeFileSync(path.join(outDir, 'minimal-actions.json'), JSON.stringify(shrunk.sequence, null, 2))
      console.log(`[fuzz] 缩减完成：${sequence.length} 步 → ${shrunk.sequence.length} 步（试跑 ${shrunk.trials} 次）`)
    }
    writeFileSync(path.join(outDir, 'report.md'), renderReport(payload))
    console.log(`[fuzz] 报告已写入 ${outDir}`)
    await browser.close()
    process.exitCode = 1
    return
  }

  writeFileSync(path.join(outDir, 'clean-run.json'), JSON.stringify(payload, null, 2))
  console.log(`[fuzz] ${steps} 步全部通过，未撞破底线。记录：${outDir}`)
  await browser.close()
  process.exitCode = 0
}

function generateActionSafe(random, candidates) {
  if (!candidates || candidates.length === 0) {
    return { kind: 'press', key: 'Escape', label: '按键 Escape' }
  }
  return generateAction(random, candidates)
}

main().catch((error) => {
  console.error('[fuzz] 运行失败:', error)
  process.exitCode = 2
})
