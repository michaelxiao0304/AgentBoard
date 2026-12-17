import { launchBrowser, openBoard, closeSession } from './fuzz/lib/browser.mjs'

const url = process.argv[2] ?? 'http://localhost:5173'
const api = process.argv[3] ?? 'http://localhost:8080'

const post = async (path, body) => {
  const r = await fetch(`${api}${path}`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: body === undefined ? undefined : JSON.stringify(body),
  })
  const text = await r.text()
  return { status: r.status, body: text ? JSON.parse(text) : null }
}

const created = await post('/api/tasks', {
  title: '刷新验证临时任务',
  taskType: 'CODING',
  payload: '用于验证手动刷新按钮的状态即时性',
  resultSchema: '',
  parentTaskId: null,
  actor: 'human',
})
const taskId = created.body.id
console.log('临时任务:', taskId.slice(0, 8), created.body.status)

const browser = await launchBrowser({ headless: true })
const session = await openBoard(browser, url)
const { page, errors } = session

const columnOf = async () =>
  page.evaluate((id) => {
    const card = document.querySelector(`[data-task-id="${id}"]`)
    if (!card) return '不在看板上'
    const section = card.closest('section')
    return section?.querySelector('header span:nth-child(2)')?.textContent ?? '未知列'
  }, taskId)

try {
  await page.waitForSelector('[aria-label="刷新"]', { timeout: 10000 })
  console.log('页面加载后所在列:', await columnOf())

  const claim = await post(`/api/tasks/${taskId}/claim`, { agentId: process.argv[4] })
  console.log('后端已认领, HTTP', claim.status, '→ 页面未刷新时仍显示:', await columnOf())

  await page.click('[aria-label="刷新"]')
  await page.waitForTimeout(1200)
  console.log('点击刷新后所在列:', await columnOf())
  console.log('页面错误:', errors.length === 0 ? '无' : errors.join(' | '))
} finally {
  await closeSession(session)
  await browser.close()
  await post(`/api/tasks/${taskId}/terminate`, { reason: 'refresh verification cleanup', operator: 'human' })
  const del = await fetch(`${api}/api/tasks/${taskId}?operator=human`, { method: 'DELETE' })
  console.log('清理临时任务 HTTP', del.status)
}
