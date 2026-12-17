export const GARBAGE_TEXTS = [
  '<script>alert(1)</script>',
  "'; DROP TABLE agent; --",
  '{{7*7}}',
  '$(whoami)',
  '`id`',
  '../../../../etc/passwd',
  '😀🔥💥🧨',
  'مرحبا\u202e',
  'a\u200Bb\u200Cc',
  'line1\nline2\ttab\r\n',
  '"quoted" \'single\' `backtick`',
  'x'.repeat(2000),
  '你好，世界 🇨🇳',
  '<img src=x onerror=alert(1)>',
  '%00%2e%2e%2f',
  '&amp;&lt;&#x27;',
  '🙈🙉🙊',
  'null',
]

export const TAB_NAMES = ['任务看板', '智能体', '频道']
export const THEME_NAMES = ['浅色', '深色', '跟随系统']
export const SUBMIT_PATTERN = /注册|保存|发送|订阅|创建任务|开始|终止|回复|添加/
export const PRESS_KEYS = ['Escape', 'Enter', 'Tab', 'ArrowDown', 'ArrowUp', 'Backspace', 'Delete']
export const DIALOG_ENTRY_NAMES = ['手动注册', '编辑', '命令配置']
export const NESTED_ENTRY_NAMES = ['展开消息契约编辑']
export const DRAWER_BUTTON_NAMES = ['开始执行', '提交结果', '终止任务', '回答问题', '关闭']

export const collectCandidates = () => {
  const isVisible = (element) => {
    const style = window.getComputedStyle(element)
    if (style.display === 'none' || style.visibility === 'hidden') return false
    if (Number(style.opacity) < 0.05) return false
    const rect = element.getBoundingClientRect()
    return rect.width > 0 && rect.height > 0
  }
  const nameOf = (element) => {
    const aria = element.getAttribute('aria-label')
    if (aria && aria.trim()) return aria.trim().replace(/\s+/g, ' ').slice(0, 80)
    const labelledBy = element.getAttribute('aria-labelledby')
    if (labelledBy) {
      const target = document.getElementById(labelledBy)
      if (target && target.innerText.trim()) return target.innerText.trim().replace(/\s+/g, ' ').slice(0, 80)
    }
    if (element.tagName === 'INPUT' || element.tagName === 'TEXTAREA' || element.tagName === 'SELECT') {
      const label = element.closest('label')
      if (label && label.innerText.trim()) return label.innerText.trim().replace(/\s+/g, ' ').slice(0, 80)
    }
    const text = (element.innerText || element.textContent || '').trim()
    return text.replace(/\s+/g, ' ').slice(0, 80)
  }
  const pathOf = (element) => {
    const parts = []
    let current = element
    while (current && current.nodeType === 1 && parts.length < 8) {
      let part = current.tagName.toLowerCase()
      if (current.id) {
        parts.unshift(`#${CSS.escape(current.id)}`)
        break
      }
      const parent = current.parentElement
      if (parent) {
        const siblings = Array.from(parent.children).filter((child) => child.tagName === current.tagName)
        if (siblings.length > 1) part += `:nth-of-type(${siblings.indexOf(current) + 1})`
      }
      parts.unshift(part)
      current = parent
    }
    return parts.join(' > ')
  }
  const roleOf = (element) => {
    if (element.tagName === 'BUTTON') return 'button'
    if (element.tagName === 'TEXTAREA') return 'textbox'
    if (element.tagName === 'SELECT') return 'combobox'
    if (element.tagName === 'INPUT') {
      const type = (element.getAttribute('type') || 'text').toLowerCase()
      if (type === 'radio') return 'radio'
      if (type === 'checkbox') return 'checkbox'
      return 'textbox'
    }
    return element.getAttribute('role') || 'generic'
  }
  const counters = {}
  const candidates = []
  const selector = 'button, [role=menuitem], [role=radio], [role=checkbox], input:not([type=hidden]), textarea, select, [role=tab]'
  Array.from(document.querySelectorAll(selector)).forEach((element) => {
    if (!isVisible(element)) return
    const name = nameOf(element)
    if (!name) return
    const role = roleOf(element)
    const key = `${role}::${name}`
    const index = counters[key] ?? 0
    counters[key] = index + 1
    candidates.push({
      role,
      name,
      index,
      scope: element.closest('[role=dialog]') ? 'dialog' : 'page',
      path: pathOf(element),
    })
  })
  const cards = Array.from(document.querySelectorAll('article')).filter(isVisible)
  cards.forEach((card, index) => {
    const heading = card.querySelector('h3, h4, p')
    const name = heading ? heading.innerText.trim().replace(/\s+/g, ' ').slice(0, 60) : `card-${index}`
    if (!name) return
    candidates.push({ role: 'article', name, index, scope: 'page', path: pathOf(card) })
  })
  const taskCards = Array.from(document.querySelectorAll('[data-task-id]')).filter(isVisible)
  taskCards.forEach((card) => {
    const title = (card.innerText || '').trim().split('\n')[0].replace(/\s+/g, ' ').slice(0, 60)
    if (!title) return
    candidates.push({ role: 'task', name: title, index: 0, scope: 'page', path: pathOf(card), taskId: card.getAttribute('data-task-id') })
  })
  return candidates
}

export function generateAction(random, candidates) {
  const buttons = candidates.filter((candidate) => candidate.role === 'button')
  const menuItems = candidates.filter((candidate) => candidate.role === 'menuitem')
  const textboxes = candidates.filter((candidate) => candidate.role === 'textbox' || candidate.role === 'combobox')
  const radios = candidates.filter((candidate) => candidate.role === 'radio')
  const cards = candidates.filter((candidate) => candidate.role === 'article')
  const kind = random.weighted([
    { value: 'click', weight: 24 },
    { value: 'rapid-click', weight: 12 },
    { value: 'double-click', weight: 5 },
    { value: 'tab', weight: 9 },
    { value: 'type', weight: 14 },
    { value: 'press', weight: 9 },
    { value: 'scroll', weight: 4 },
    { value: 'hover', weight: 4 },
    { value: 'submit', weight: 5 },
    { value: 'theme', weight: 3 },
    { value: 'resize', weight: 2 },
    { value: 'menu-item', weight: 8 },
    { value: 'dialog-entry', weight: 6 },
    { value: 'nested-entry', weight: 5 },
    { value: 'task-action', weight: 9 },
    { value: 'escape-probe', weight: 6 },
    { value: 'open-task', weight: 6 },
  ])

  if (kind === 'open-task') {
    return { kind: 'open-task', taskIndex: random.int(6), label: '打开任务详情抽屉' }
  }
  if (kind === 'escape-probe') {
    return { kind: 'escape-probe', label: '打开抽屉并按 Escape' }
  }
  if (kind === 'task-action') {
    const tasks = candidates.filter((candidate) => candidate.role === 'task')
    const taskIndex = tasks.length > 0 ? random.int(tasks.length) : random.int(8)
    const button = random.pick(DRAWER_BUTTON_NAMES)
    return { kind: 'task-action', taskIndex, button, label: `任务#${taskIndex} → ${button}` }
  }

  if (kind === 'menu-item' && menuItems.length > 0) {
    const target = random.pick(menuItems)
    return { kind: 'click', role: target.role, name: target.name, index: target.index, scope: target.scope, path: target.path, label: `菜单项 ${target.name}` }
  }
  if (kind === 'dialog-entry') {
    const entries = candidates.filter((candidate) => DIALOG_ENTRY_NAMES.includes(candidate.name))
    if (entries.length > 0) {
      const target = random.pick(entries)
      return { kind: 'click', role: target.role, name: target.name, index: target.index, scope: target.scope, path: target.path, label: `打开弹窗入口 ${target.name}` }
    }
  }
  if (kind === 'nested-entry') {
    const nested = candidates.filter((candidate) => NESTED_ENTRY_NAMES.includes(candidate.name))
    if (nested.length > 0) {
      const target = random.pick(nested)
      return { kind: 'click', role: target.role, name: target.name, index: target.index, scope: target.scope, path: target.path, label: `展开嵌套编辑器 ${target.name}` }
    }
  }

  if (kind === 'tab' && radios.length > 0) {
    const target = random.pick(radios)
    return { kind: 'click', role: target.role, name: target.name, index: target.index, scope: target.scope, path: target.path, label: `切换标签 ${target.name}` }
  }
  if (kind === 'theme') {
    const name = random.pick(THEME_NAMES)
    return { kind: 'click', role: 'button', name, index: 0, scope: 'page', path: '', label: `切换主题 ${name}` }
  }
  if (kind === 'type' && textboxes.length > 0) {
    const target = random.pick(textboxes)
    const text = random.pick(GARBAGE_TEXTS)
    return {
      kind: 'type',
      role: target.role,
      name: target.name,
      index: target.index,
      scope: target.scope,
      path: target.path,
      text,
      mode: random.bool(0.5) ? 'fill' : 'press',
      label: `输入怪字符到「${target.name}」`,
    }
  }
  if (kind === 'submit' && buttons.length > 0) {
    const matches = buttons.filter((candidate) => SUBMIT_PATTERN.test(candidate.name))
    if (matches.length > 0) {
      const target = random.pick(matches)
      return { kind: 'click', role: target.role, name: target.name, index: target.index, scope: target.scope, path: target.path, label: `提交 ${target.name}` }
    }
  }
  if (kind === 'hover' && cards.length > 0) {
    const target = random.pick(cards)
    return { kind: 'hover', role: 'article', name: target.name, index: target.index, scope: 'page', path: target.path, label: `悬停卡片 ${target.name}` }
  }
  if (kind === 'press') {
    const key = random.pick(PRESS_KEYS)
    return { kind: 'press', key, label: `按键 ${key}` }
  }
  if (kind === 'scroll') {
    return { kind: 'scroll', target: random.bool(0.5) ? 'main' : 'window', delta: random.int(600) - 300, label: '滚动页面' }
  }
  if (kind === 'resize') {
    return { kind: 'resize', width: 640 + random.int(900), height: 480 + random.int(600), label: '改变视口尺寸' }
  }
  if (kind === 'double-click' && buttons.length > 0) {
    const target = random.pick(buttons)
    return { kind: 'double-click', role: target.role, name: target.name, index: target.index, scope: target.scope, path: target.path, label: `双击 ${target.name}` }
  }
  if (kind === 'rapid-click') {
    const pool = menuItems.length > 0 && random.bool(0.35) ? menuItems : buttons
    if (pool.length === 0) return { kind: 'press', key: 'Escape', label: '按键 Escape' }
    const target = random.pick(pool)
    return {
      kind: 'rapid-click',
      role: target.role,
      name: target.name,
      index: target.index,
      scope: target.scope,
      path: target.path,
      times: 3 + random.int(6),
      gapMs: 5 + random.int(40),
      label: `连击 ${target.name}`,
    }
  }
  const pool = menuItems.length > 0 ? menuItems : buttons
  if (pool.length === 0) return { kind: 'press', key: 'Escape', label: '按键 Escape' }
  const target = random.pick(pool)
  return { kind: 'click', role: target.role, name: target.name, index: target.index, scope: target.scope, path: target.path, label: `点击 ${target.name}` }
}

async function resolveTarget(page, action) {
  const scope = action.scope === 'dialog' ? page.locator('[role=dialog]').first() : page
  try {
    const byRole = scope.getByRole(action.role, { name: action.name, exact: true })
    if ((await byRole.count()) > action.index) return byRole.nth(action.index)
  } catch {
    return null
  }
  if (action.path) {
    try {
      const byPath = page.locator(action.path)
      if ((await byPath.count()) > 0) return byPath.first()
    } catch {
      return null
    }
  }
  return null
}

export async function executeAction(page, action) {
  try {
    if (action.kind === 'click') {
      const target = await resolveTarget(page, action)
      if (!target) return 'skipped'
      await target.click({ timeout: 1500, force: true })
      return 'done'
    }
    if (action.kind === 'double-click') {
      const target = await resolveTarget(page, action)
      if (!target) return 'skipped'
      await target.dblclick({ timeout: 1500, force: true })
      return 'done'
    }
    if (action.kind === 'rapid-click') {
      const target = await resolveTarget(page, action)
      if (!target) return 'skipped'
      for (let index = 0; index < action.times; index += 1) {
        await target.click({ timeout: 1200, force: true }).catch(() => {})
        await page.waitForTimeout(action.gapMs)
      }
      return 'done'
    }
    if (action.kind === 'type') {
      const target = await resolveTarget(page, action)
      if (!target) return 'skipped'
      await target.click({ timeout: 1500, force: true })
      if (action.mode === 'fill') {
        await target.fill(action.text, { timeout: 1500 })
      } else {
        await target.pressSequentially(action.text.slice(0, 120), { delay: 5, timeout: 3000 }).catch(async () => {
          await target.fill(action.text.slice(0, 120), { timeout: 1500 }).catch(() => {})
        })
      }
      return 'done'
    }
    if (action.kind === 'task-action') {
      let cards = page.locator('[data-task-id]')
      if ((await cards.count()) === 0) {
        const boardTab = page.getByRole('radio', { name: '任务看板', exact: true })
        if ((await boardTab.count()) === 0) return 'skipped'
        await boardTab.click({ timeout: 1500, force: true })
        await page.waitForTimeout(350)
        cards = page.locator('[data-task-id]')
      }
      const total = await cards.count()
      if (total === 0) return 'skipped'
      const drawerOpen = await page.locator('aside').first().isVisible().catch(() => false)
      if (drawerOpen) {
        await page.keyboard.press('Escape')
        await page.waitForTimeout(250)
      }
      for (let offset = 0; offset < Math.min(total, 6); offset += 1) {
        const index = (action.taskIndex + offset) % total
        await cards.nth(index).click({ timeout: 1500, force: true })
        await page.waitForTimeout(450)
        const inDrawer = page.locator('aside').getByRole('button', { name: action.button, exact: true })
        if ((await inDrawer.count()) > 0) {
          await inDrawer.first().click({ timeout: 1500, force: true })
          return 'done'
        }
        const anywhere = page.getByRole('button', { name: action.button, exact: true })
        if ((await anywhere.count()) > 0) {
          await anywhere.last().click({ timeout: 1500, force: true })
          return 'done'
        }
        await page.keyboard.press('Escape')
        await page.waitForTimeout(200)
      }
      return 'skipped'
    }
    if (action.kind === 'escape-probe') {
      const drawerVisible = await page.locator('aside').first().isVisible().catch(() => false)
      if (!drawerVisible) {
        let cards = page.locator('[data-task-id]')
        if ((await cards.count()) === 0) {
          const boardTab = page.getByRole('radio', { name: '任务看板', exact: true })
          if ((await boardTab.count()) === 0) return 'skipped'
          await boardTab.click({ timeout: 1500, force: true })
          await page.waitForTimeout(350)
          cards = page.locator('[data-task-id]')
        }
        const total = await cards.count()
        if (total === 0) return 'skipped'
        await cards.nth(0).click({ timeout: 1500, force: true })
        await page.waitForTimeout(450)
      }
      await page.keyboard.press('Escape')
      await page.waitForTimeout(200)
      return 'done'
    }
    if (action.kind === 'open-task') {
      let cards = page.locator('[data-task-id]')
      if ((await cards.count()) === 0) {
        const boardTab = page.getByRole('radio', { name: '任务看板', exact: true })
        if ((await boardTab.count()) === 0) return 'skipped'
        await boardTab.click({ timeout: 1500, force: true })
        await page.waitForTimeout(350)
        cards = page.locator('[data-task-id]')
      }
      const total = await cards.count()
      if (total === 0) return 'skipped'
      const drawerOpen = await page.locator('aside').first().isVisible().catch(() => false)
      if (drawerOpen) {
        await page.keyboard.press('Escape')
        await page.waitForTimeout(250)
      }
      await cards.nth(action.taskIndex % total).click({ timeout: 1500, force: true })
      await page.waitForTimeout(450)
      return 'done'
    }
    if (action.kind === 'inject-escape-blocker') {
      await page.evaluate(() => {
        window.addEventListener(
          'keydown',
          (event) => {
            if (event.key !== 'Escape') return
            event.stopImmediatePropagation()
            event.preventDefault()
          },
          true,
        )
      })
      return 'done'
    }
    if (action.kind === 'press') {
      await page.keyboard.press(action.key)
      return 'done'
    }
    if (action.kind === 'scroll') {
      if (action.target === 'main') {
        await page.locator('main').first().evaluate((element, delta) => {
          element.scrollTop += delta
        }, action.delta)
      } else {
        await page.evaluate((delta) => window.scrollBy(0, delta), action.delta)
      }
      return 'done'
    }
    if (action.kind === 'hover') {
      const target = await resolveTarget(page, action)
      if (!target) return 'skipped'
      await target.hover({ timeout: 1200, force: true }).catch(() => {})
      return 'done'
    }
    if (action.kind === 'resize') {
      await page.setViewportSize({ width: action.width, height: action.height })
      return 'done'
    }
    return 'skipped'
  } catch {
    return 'skipped'
  }
}
