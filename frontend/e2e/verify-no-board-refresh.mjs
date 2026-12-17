import { launchBrowser, openBoard, closeSession } from './fuzz/lib/browser.mjs'

const url = process.argv[2] ?? 'http://localhost:5173'
const browser = await launchBrowser({ headless: true })
const session = await openBoard(browser, url)
const { page, errors } = session

try {
  await page.waitForSelector('[data-testid="board-refreshed-at"]', { timeout: 10000 })
  await page.waitForTimeout(800)

  const boardButtons = await page.evaluate(() =>
    [...document.querySelectorAll('button')]
      .map((b) => (b.textContent ?? '').trim())
      .filter((t) => t.includes('刷新')),
  )
  console.log('看板上含「刷新」文案的按钮:', JSON.stringify(boardButtons))

  const visible = await page.evaluate(() => {
    const el = document.querySelector('[data-testid="board-refresh"]')
    return el ? '仍存在' : '已移除'
  })
  console.log('board-refresh 按钮:', visible)

  const before = await page.evaluate(() => document.querySelector('[data-testid="board-refreshed-at"]')?.textContent)
  let hits = 0
  page.on('request', (req) => {
    if (req.url().includes('/api/tasks') && req.method() === 'GET') hits += 1
  })
  await page.click('[aria-label="刷新"]')
  await page.waitForTimeout(1500)
  const after = await page.evaluate(() => document.querySelector('[data-testid="board-refreshed-at"]')?.textContent)
  console.log('顶栏刷新触发 /api/tasks 次数:', hits)
  console.log('刷新前:', before, '→ 刷新后:', after)
  console.log('页面错误:', errors.length === 0 ? '无' : errors.join(' | '))
} finally {
  await closeSession(session)
  await browser.close()
}
