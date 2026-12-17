export const PROPERTY_RULES = [
  { id: 'no-blank-screen', title: '页面不得白屏或空壳', severity: 'critical' },
  { id: 'no-uncaught-error', title: '不得出现未捕获异常或错误浮层', severity: 'critical' },
  { id: 'unexpected-navigation', title: '交互过程不得触发整页导航（状态会丢失）', severity: 'critical' },
  { id: 'single-dialog', title: '同一时刻最多只能有一个业务弹窗（嵌套契约编辑器除外）', severity: 'critical' },
  { id: 'no-duplicate-dialog', title: '同名弹窗不得叠加出两份', severity: 'critical' },
  { id: 'no-duplicate-cards', title: '同一实体不得同时渲染出两份卡片', severity: 'critical' },
  { id: 'single-toast-region', title: 'toast 容器不得重复', severity: 'high' },
  { id: 'max-toast-count', title: 'toast 数量必须有上限', severity: 'medium' },
  { id: 'single-view-visible', title: '三个视图不得同时可见', severity: 'high' },
  { id: 'escape-closes-overlay', title: 'Escape 必须关闭当前弹层（弹窗或抽屉）', severity: 'high' },
  { id: 'no-duplicate-ids', title: 'DOM id 不得重复', severity: 'medium' },
  { id: 'no-horizontal-overflow', title: '不得出现横向溢出', severity: 'medium' },
]

export async function collectViolations() {
  const violations = []
  const isVisible = (element) => {
    if (!element) return false
    const style = window.getComputedStyle(element)
    if (style.display === 'none' || style.visibility === 'hidden') return false
    if (Number(style.opacity) < 0.05) return false
    const rect = element.getBoundingClientRect()
    return rect.width > 0 && rect.height > 0
  }
  const push = (property, detail) => violations.push({ property, detail })

  const overflowingElements = () =>
    Array.from(document.querySelectorAll('main *')).filter((element) => {
      if (element.tagName === 'CANVAS') return false
      if (!isVisible(element)) return false
      const rect = element.getBoundingClientRect()
      return rect.right > window.innerWidth + 4
    })

  const root = document.getElementById('root')
  if (!root || root.children.length === 0) push('no-blank-screen', '根节点没有子元素')
  const visibleText = (document.body.innerText || '').trim()
  if (visibleText.length < 8) push('no-blank-screen', `可见文本过少(${visibleText.length})`)
  const main = document.querySelector('main')
  const mainText = main ? (main.innerText || '').trim() : ''
  if (!main || mainText.length < 12) push('no-blank-screen', `主内容区为空或过少(${mainText.length})`)

  if (document.querySelector('vite-error-overlay')) push('no-uncaught-error', '出现 Vite 错误浮层')

  const dialogs = Array.from(document.querySelectorAll('[role=dialog],[role=alertdialog]')).filter(isVisible)
  const titles = dialogs.map((dialog) => {
    const heading = dialog.querySelector('h1,h2,h3')
    return heading ? heading.innerText.trim() : ''
  })
  const duplicatedTitle = titles.find((title, index) => title && titles.indexOf(title) !== index)
  if (duplicatedTitle) push('no-duplicate-dialog', `同名弹窗叠加: ${duplicatedTitle}`)
  const allowedNesting = ['编辑消息契约']
  const unexpectedDialogs = titles.filter((title) => !allowedNesting.includes(title))
  if (unexpectedDialogs.length > 1) {
    push('single-dialog', `同时存在 ${unexpectedDialogs.length} 个弹窗: ${unexpectedDialogs.join(' / ')}`)
  }

  const agentIds = Array.from(document.querySelectorAll('[data-agent-id]'))
    .filter(isVisible)
    .map((card) => card.getAttribute('data-agent-id'))
  const duplicatedAgent = agentIds.find((id, index) => agentIds.indexOf(id) !== index)
  if (duplicatedAgent) push('no-duplicate-cards', `智能体卡片重复渲染: ${duplicatedAgent}`)

  const taskIds = Array.from(document.querySelectorAll('[data-task-id]'))
    .filter(isVisible)
    .map((card) => card.getAttribute('data-task-id'))
  const duplicatedTask = taskIds.find((id, index) => taskIds.indexOf(id) !== index)
  if (duplicatedTask) push('no-duplicate-cards', `任务卡片重复渲染: ${duplicatedTask}`)

  const messageIds = Array.from(document.querySelectorAll('[data-message-id]'))
    .filter(isVisible)
    .map((item) => item.getAttribute('data-message-id'))
  const duplicatedMessage = messageIds.find((id, index) => messageIds.indexOf(id) !== index)
  if (duplicatedMessage) push('no-duplicate-cards', `消息卡片重复渲染: ${duplicatedMessage}`)

  const toastRegions = Array.from(document.querySelectorAll('[data-slot="toast-region"]')).filter(isVisible)
  if (toastRegions.length > 1) push('single-toast-region', `存在 ${toastRegions.length} 个 toast 区域`)

  const toasts = Array.from(document.querySelectorAll('[data-glass-toast]')).filter(isVisible)
  if (toasts.length > 5) push('max-toast-count', `可见 toast 数量 ${toasts.length} 超过上限 5`)

  const viewHeadings = ['任务看板', '智能体治理', '频道对接']
  const visibleViews = viewHeadings.filter((heading) =>
    Array.from(document.querySelectorAll('main h2')).some(
      (element) => element.innerText.trim() === heading && isVisible(element),
    ),
  )
  if (visibleViews.length > 1) push('single-view-visible', `同时可见多个视图: ${visibleViews.join(' / ')}`)

  const ids = Array.from(document.querySelectorAll('[id]'))
    .map((element) => element.id)
    .filter(Boolean)
  const duplicatedId = ids.find((id, index) => ids.indexOf(id) !== index)
  if (duplicatedId) push('no-duplicate-ids', `重复 DOM id: ${duplicatedId}`)

  const overflowing = overflowingElements()
  if (overflowing.length > 0) {
    await new Promise((resolve) => setTimeout(resolve, 350))
    const persistent = overflowingElements()
    if (persistent.length > 0) {
      const detail = persistent
        .slice(0, 3)
        .map((element) => {
          const rect = element.getBoundingClientRect()
          return `${element.tagName}.${String(element.className || '').slice(0, 40)}(right=${Math.round(rect.right)},w=${Math.round(rect.width)},text=${(element.innerText || '').slice(0, 24)})`
        })
        .join(' | ')
      push('no-horizontal-overflow', `主内容区有 ${persistent.length} 个元素持续超出视口右边界: ${detail}`)
    }
  }
  if (document.documentElement.scrollWidth > window.innerWidth + 8) {
    push('no-horizontal-overflow', `scrollWidth ${document.documentElement.scrollWidth} 超过视口 ${window.innerWidth}`)
  }

  return violations
}

export async function readViolations(page) {
  return page.evaluate(collectViolations)
}
