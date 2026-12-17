import { launchBrowser, openBoard, closeSession } from './fuzz/lib/browser.mjs'

const url = process.argv[2] ?? 'http://localhost:5173'
const api = process.argv[3] ?? 'http://localhost:8080'
const viewport = { width: 1440, height: 900 }

const browser = await launchBrowser({ headless: true })
const session = await openBoard(browser, url, { viewport })
const { page, errors } = session

const measure = () =>
  page.evaluate(() => {
    const sections = [...document.querySelectorAll('[data-column]')].map((section) => {
      const list = section.querySelector('[data-column-scroll]')
      const r = section.getBoundingClientRect()
      return {
        column: section.getAttribute('data-column'),
        top: Math.round(r.top),
        bottom: Math.round(r.bottom),
        height: Math.round(r.height),
        scrollTop: list.scrollTop,
        scrollHeight: list.scrollHeight,
        clientHeight: list.clientHeight,
        overflowY: getComputedStyle(list).overflowY,
      }
    })
    return {
      viewportHeight: window.innerHeight,
      docScrollHeight: document.documentElement.scrollHeight,
      bodyScrollHeight: document.body.scrollHeight,
      sections,
    }
  })

try {
  await page.waitForSelector('[data-testid="board-refreshed-at"]', { timeout: 10000 })
  await page.waitForTimeout(1200)

  const before = await measure()
  console.log('视口高度:', before.viewportHeight, '文档高度:', before.docScrollHeight)
  console.log('列高度:', JSON.stringify(before.sections.map((s) => `${s.column}:${s.height}@${s.top}-${s.bottom}`)))
  const pending = before.sections.find((s) => s.column === 'PENDING')
  console.log('PENDING 列:', JSON.stringify(pending))

  const box = await page.locator('[data-column="PENDING"]').boundingBox()
  await page.mouse.move(box.x + box.width / 2, box.y + box.height / 2)
  await page.mouse.wheel(0, 400)
  await page.waitForTimeout(600)

  const after = await measure()
  const moved = after.sections.filter((s) => s.scrollTop > 0).map((s) => `${s.column}=${s.scrollTop}`)
  console.log('滚轮后发生滚动的列:', JSON.stringify(moved))
  console.log('PENDING scrollTop:', after.sections.find((s) => s.column === 'PENDING').scrollTop)
  console.log('页面高度是否仍等于视口:', after.docScrollHeight <= before.viewportHeight + 1)

  const cards = await page.locator('[data-column="PENDING"] [data-task-id]').count()
  console.log('PENDING 卡片数:', cards)

  const ids = await page.evaluate(() =>
    [...document.querySelectorAll('[data-column="PENDING"] [data-select-id]')].map((b) =>
      b.getAttribute('data-select-id'),
    ),
  )
  const pick = ids.slice(0, 3)
  for (const id of pick) {
    await page.click(`[data-select-id="${id}"]`)
  }
  await page.waitForTimeout(400)

  const highlighted = await page.evaluate((picked) =>
    picked.map((id) => {
      const card = document.querySelector(`[data-task-id="${id}"]`)
      return { id: id.slice(0, 8), className: card.className.includes('ring-2') }
    }), pick)
  console.log('选中高亮:', JSON.stringify(highlighted))
  console.log('工具条:', (await page.locator('[data-testid="batch-bar"]').innerText()).replace(/\n/g, ' | '))

  const claimed = await page.evaluate(() => {
    const card = [...document.querySelectorAll('[data-task-id]')].find((c) =>
      c.closest('[data-column="CLAIMED"]'),
    )
    return card?.getAttribute('data-task-id') ?? null
  })
  if (claimed) {
    await page.click(`[data-select-id="${claimed}"]`)
    await page.waitForTimeout(400)
    console.log('加入运行态任务后工具条:', (await page.locator('[data-testid="batch-bar"]').innerText()).replace(/\n/g, ' | '))
    const disabled = await page.evaluate(() => {
      const bar = document.querySelector('[data-testid="batch-bar"]')
      const buttons = [...bar.querySelectorAll('button')]
      return buttons.map((b) => `${(b.textContent ?? '').trim()}:${b.disabled}`)
    })
    console.log('工具条按钮状态:', JSON.stringify(disabled))
    await page.click(`[data-select-id="${claimed}"]`)
    await page.waitForTimeout(300)
  }

  const requestPromise = page.waitForRequest(
    (req) => req.url().includes('/api/tasks/batch-delete') && req.method() === 'POST',
    { timeout: 10000 },
  )
  await page.getByRole('button', { name: '删除所选' }).click()
  await page.waitForTimeout(400)
  await page.getByRole('button', { name: '删除', exact: true }).click()
  const request = await requestPromise
  console.log('批量删除请求体:', request.postData())
  await page.waitForTimeout(1500)

  const remaining = await fetch(`${api}/api/tasks`).then((r) => r.json())
  const stillThere = pick.filter((id) => remaining.some((t) => t.id === id))
  console.log('删除后仍存在的选中任务:', JSON.stringify(stillThere))
  console.log('工具条是否消失:', (await page.locator('[data-testid="batch-bar"]').count()) === 0)
  console.log('页面错误:', errors.length === 0 ? '无' : errors.join(' | '))
} finally {
  await closeSession(session)
  await browser.close()
}
