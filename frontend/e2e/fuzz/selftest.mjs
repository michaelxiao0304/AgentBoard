import { launchBrowser, openBoard, closeSession } from './lib/browser.mjs'
import { readViolations } from './lib/properties.mjs'
import { runSequence } from './lib/session.mjs'

const url = process.argv.includes('--url')
  ? process.argv[process.argv.indexOf('--url') + 1]
  : 'http://localhost:5175'

const openAgentsView = async (page) => {
  await page.getByRole('radio', { name: '智能体', exact: true }).click({ timeout: 4000 })
  await page.waitForTimeout(250)
}

const openRegisterDialog = async (page) => {
  await openAgentsView(page)
  await page.getByRole('button', { name: '手动注册', exact: true }).click({ timeout: 4000 })
  await page.waitForTimeout(350)
}

const cases = [
  {
    name: 'no-blank-screen',
    mutate: () => {
      document.getElementById('root').innerHTML = ''
    },
  },
  {
    name: 'no-blank-screen',
    mutate: () => {
      document.querySelectorAll('main').forEach((element) => {
        element.innerHTML = ''
      })
    },
  },
  {
    name: 'no-duplicate-cards',
    prepare: openAgentsView,
    mutate: () => {
      const card = document.querySelector('[data-agent-id]')
      if (!card) throw new Error('没有可克隆的智能体卡片')
      card.parentElement.appendChild(card.cloneNode(true))
    },
  },
  {
    name: 'no-duplicate-dialog',
    prepare: openRegisterDialog,
    mutate: () => {
      const dialog = document.querySelector('[role=dialog]')
      if (!dialog) throw new Error('没有可克隆的弹窗')
      dialog.parentElement.appendChild(dialog.cloneNode(true))
    },
  },
  {
    name: 'single-toast-region',
    mutate: () => {
      const region = document.createElement('div')
      region.setAttribute('data-slot', 'toast-region')
      region.style.cssText = 'position:fixed;top:0;left:0;width:120px;height:40px'
      document.body.appendChild(region)
      const second = region.cloneNode(true)
      document.body.appendChild(second)
    },
  },
  {
    name: 'no-duplicate-ids',
    mutate: () => {
      const target = document.querySelector('main h2')
      if (!target) return
      target.id = 'duplicate-probe-id'
      const clone = target.cloneNode(true)
      clone.id = 'duplicate-probe-id'
      target.parentElement.appendChild(clone)
    },
  },
  {
    name: 'no-horizontal-overflow',
    mutate: () => {
      const spacer = document.createElement('div')
      spacer.style.cssText = 'width:3000px;height:10px'
      document.querySelector('main').appendChild(spacer)
    },
  },
  {
    name: 'single-view-visible',
    mutate: () => {
      const hidden = document.querySelector('main > div.invisible, main > div[aria-hidden="true"]')
      if (!hidden) throw new Error('找不到被隐藏的视图容器')
      hidden.classList.remove('invisible')
      hidden.removeAttribute('aria-hidden')
      hidden.removeAttribute('inert')
    },
  },
]

const browser = await launchBrowser({ headless: true })
const failures = []

for (const testCase of cases) {
  const session = await openBoard(browser, url)
  const { page } = session
  try {
    if (testCase.prepare) await testCase.prepare(page)
    await page.evaluate(testCase.mutate)
    const violations = await readViolations(page)
    const detected = violations.some((violation) => violation.property === testCase.name)
    console.log(
      `[selftest] ${detected ? 'PASS' : 'FAIL'} 期望触发 ${testCase.name}${
        detected ? '' : ` · 实际检出: ${violations.map((violation) => violation.property).join(',') || '无'}`
      }`,
    )
    if (!detected) failures.push(testCase.name)
  } catch (error) {
    console.log(`[selftest] ERROR ${testCase.name}: ${error.message}`)
    failures.push(testCase.name)
  }
  await closeSession(session)
}

const apiBase = process.argv.includes('--api')
  ? process.argv[process.argv.indexOf('--api') + 1]
  : 'http://localhost:8081'
await fetch(`${apiBase}/api/agents/register`, {
  method: 'POST',
  headers: { 'Content-Type': 'application/json' },
  body: JSON.stringify({ name: 'selftest-agent', cliType: 'OTHER', description: 'selftest', capabilities: '[]', messageContract: '{}', systemPrompt: 's', workingDirectory: '/tmp' }),
})
await fetch(`${apiBase}/api/tasks`, {
  method: 'POST',
  headers: { 'Content-Type': 'application/json' },
  body: JSON.stringify({ title: 'selftest-task', taskType: 'SELFTEST', payload: '{}', resultSchema: '{}', parentTaskId: null, actor: 'selftest' }),
})
const escapeSequence = [
  { kind: 'open-task', taskIndex: 0, label: '打开任务抽屉' },
  { kind: 'inject-escape-blocker', label: '注入 Esc 拦截器' },
  { kind: 'press', key: 'Escape', label: '按键 Escape' },
]
const escapeResult = await runSequence(browser, url, escapeSequence, { settleMs: 60 })
const escapeDetected = escapeResult.violation?.some((violation) => violation.property === 'escape-closes-overlay')
console.log(`[selftest] ${escapeDetected ? 'PASS' : 'FAIL'} 期望触发 escape-closes-overlay`)
if (!escapeDetected) failures.push('escape-closes-overlay')

const session = await openBoard(browser, url)
const { page, errors } = session
await page.evaluate(() => {
  setTimeout(() => {
    throw new Error('selftest-canary-error')
  }, 0)
})
await page.waitForTimeout(500)
const errorDetected = errors.some((error) => error.includes('selftest-canary-error'))
console.log(`[selftest] ${errorDetected ? 'PASS' : 'FAIL'} 期望触发 no-uncaught-error`)
if (!errorDetected) failures.push('no-uncaught-error')
await closeSession(session)

await browser.close()

if (failures.length > 0) {
  console.error(`[selftest] 检测器存在假阴性: ${failures.join(', ')}`)
  process.exitCode = 1
} else {
  console.log('[selftest] 全部不变量均可被触发，检测器有效')
}
