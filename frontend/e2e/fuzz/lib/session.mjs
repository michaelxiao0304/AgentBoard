import { closeSession, openBoard } from './browser.mjs'
import { executeAction } from './actions.mjs'
import { readViolations } from './properties.mjs'

const MUTATING_PATTERN = /注册|保存|发送|订阅|创建任务|添加到看板|复制|开始|终止|回复/

async function fetchCounts(apiBase) {
  if (!apiBase) return null
  const read = async (path) => {
    try {
      const response = await fetch(`${apiBase}${path}`)
      if (!response.ok) return null
      const body = await response.json()
      return Array.isArray(body) ? body : null
    } catch {
      return null
    }
  }
  const [agents, tasks] = await Promise.all([read('/api/agents'), read('/api/tasks')])
  return { agents, tasks }
}

const countVisible = (page, selector) =>
  page
    .evaluate((target) => {
      return Array.from(document.querySelectorAll(target)).filter((element) => {
        const style = window.getComputedStyle(element)
        if (style.display === 'none' || style.visibility === 'hidden') return false
        const rect = element.getBoundingClientRect()
        return rect.width > 0 && rect.height > 0
      }).length
    }, selector)
    .catch(() => 0)

export function createTracker(navigations) {
  return {
    errorCount: 0,
    navigationCount: navigations ? navigations.length : 0,
    dialogsBefore: 0,
    menusBefore: 0,
    drawersBefore: 0,
  }
}

export async function evaluateStep(page, action, tracker, options = {}) {
  const { errors, navigations } = options
  const violations = []

  try {
    violations.push(...(await readViolations(page)))
  } catch (error) {
    const message = error instanceof Error ? error.message : String(error)
    violations.push({ property: 'unexpected-navigation', detail: `页面上下文失效: ${message}` })
  }

  if (errors && errors.length > tracker.errorCount) {
    violations.push({ property: 'no-uncaught-error', detail: errors.slice(tracker.errorCount)[0] })
  }
  tracker.errorCount = errors ? errors.length : 0

  if (navigations && navigations.length > tracker.navigationCount) {
    tracker.navigationCount = navigations.length
    violations.push({ property: 'unexpected-navigation', detail: `页面发生导航: ${navigations[navigations.length - 1]}` })
  }

  if (action.kind === 'press' && action.key === 'Escape' && tracker.menusBefore === 0) {
    const remaining =
      (await countVisible(page, '[role=dialog],[role=alertdialog]')) + (await countVisible(page, 'aside'))
    if (remaining > 0 && remaining >= tracker.dialogsBefore + tracker.drawersBefore) {
      violations.push({ property: 'escape-closes-overlay', detail: `按下 Escape 后仍残留 ${remaining} 个弹层` })
    }
  }

  tracker.dialogsBefore = await countVisible(page, '[role=dialog],[role=alertdialog]')
  tracker.menusBefore = await countVisible(page, '[role=menu]')
  tracker.drawersBefore = await countVisible(page, 'aside')

  return violations
}

export async function checkCreateDelta(apiBase, before, violations) {
  if (!before || !apiBase) return
  const after = await fetchCounts(apiBase)
  if (!after) return
  if (before.agents && after.agents) {
    const known = new Set(before.agents.map((agent) => agent.id))
    const created = after.agents.filter((agent) => !known.has(agent.id))
    const byCommand = new Map()
    for (const agent of created) {
      const command = agent.cliCommand ?? agent.name
      byCommand.set(command, (byCommand.get(command) ?? 0) + 1)
    }
    for (const [command, count] of byCommand) {
      if (count > 1) {
        violations.push({ property: 'no-duplicate-create', detail: `一次提交为同一实体「${command}」新建了 ${count} 份` })
      }
    }
  }
  if (before.tasks && after.tasks) {
    const known = new Set(before.tasks.map((task) => task.id))
    const created = after.tasks.filter((task) => !known.has(task.id))
    const byTitle = new Map()
    for (const task of created) {
      byTitle.set(task.title, (byTitle.get(task.title) ?? 0) + 1)
    }
    for (const [title, count] of byTitle) {
      if (count > 1) {
        violations.push({ property: 'no-duplicate-create', detail: `一次提交新建了 ${count} 个同名任务「${title}」` })
      }
    }
  }
}

export async function fetchEntityCounts(apiBase) {
  return fetchCounts(apiBase)
}

export async function checkListConsistency(page, apiBase) {
  if (!apiBase) return []
  const state = await page
    .evaluate(() => {
      const visible = (element) => {
        const style = window.getComputedStyle(element)
        if (style.display === 'none' || style.visibility === 'hidden') return false
        const rect = element.getBoundingClientRect()
        return rect.width > 0 && rect.height > 0
      }
      const heading = Array.from(document.querySelectorAll('main h2')).find(
        (element) => element.innerText.trim() === '智能体治理' && visible(element),
      )
      return {
        viewActive: Boolean(heading),
        ids: Array.from(document.querySelectorAll('[data-agent-id]'))
          .filter(visible)
          .map((element) => element.getAttribute('data-agent-id')),
      }
    })
    .catch(() => null)
  if (!state || !state.viewActive) return []
  const apiAgents = await fetchCounts(apiBase)
  if (!apiAgents?.agents) return []
  const apiIds = new Set(apiAgents.agents.map((agent) => agent.id))
  const rendered = new Set(state.ids)
  const phantom = [...rendered].filter((id) => !apiIds.has(id))
  const missing = [...apiIds].filter((id) => !rendered.has(id))
  const violations = []
  if (phantom.length > 0) {
    violations.push({ property: 'list-matches-api', detail: `页面出现后端不存在的智能体卡片: ${phantom.join(',')}` })
  }
  if (missing.length > 0) {
    violations.push({ property: 'list-matches-api', detail: `后端存在但页面未渲染的智能体: ${missing.join(',')}` })
  }
  return violations
}

export async function runSequence(browser, url, sequence, options = {}) {
  const session = await openBoard(browser, url, options)
  const { page, errors, navigations } = session
  const apiBase = options.apiBase
  const timeline = []
  let violation = null
  let violatedAt = -1
  const tracker = createTracker(navigations)

  for (let index = 0; index < sequence.length; index += 1) {
    const action = sequence[index]
    const mutating = MUTATING_PATTERN.test(action.label ?? '')
    const before = mutating ? await fetchEntityCounts(apiBase) : null
    const status = await executeAction(page, action)
    await page.waitForTimeout(options.settleMs ?? 60)
    const violations = await evaluateStep(page, action, tracker, { errors, navigations })
    await checkCreateDelta(apiBase, before, violations)
    timeline.push({ index, action, status, errorCount: tracker.errorCount, violations })
    if (violations.length > 0) {
      violation = violations
      violatedAt = index
      break
    }
  }

  if (!violation) {
    const consistency = await checkListConsistency(page, apiBase)
    if (consistency.length > 0) {
      violation = consistency
      violatedAt = Math.max(0, timeline.length - 1)
    }
  }

  await closeSession(session)
  return { violation, violatedAt, timeline }
}
