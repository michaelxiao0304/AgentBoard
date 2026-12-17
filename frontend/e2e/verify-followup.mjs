import { launchBrowser, openBoard, closeSession } from './fuzz/lib/browser.mjs'

const url = process.argv[2] ?? 'http://localhost:5173'

const browser = await launchBrowser({ headless: true })
const session = await openBoard(browser, url)
const { page, errors } = session

const posts = []
page.on('request', (req) => {
  if (req.method() === 'POST') posts.push(`${req.method()} ${req.url()}`)
})

let created = null
let failure = null

try {
  await page.getByRole('button', { name: '新建任务' }).first().click()
  await page.waitForSelector('[aria-label="任务标题"]', { timeout: 10000 })
  await page.fill('[aria-label="任务标题"]', '前端派生验证任务')
  await page.fill('[aria-label="任务说明"]', '用于验证派生配置 UI')

  await page.locator('[aria-label="完成后自动派生任务"]').check()
  const select = page.locator('[aria-label="派生任务类型"]')
  await select.waitFor({ state: 'visible', timeout: 5000 })
  await select.selectOption('REVIEW')
  await page.fill('[aria-label="派生任务标题"]', '复核前端派生验证')
  await page.fill('[aria-label="派生任务说明"]', '检查上游产出')

  const responsePromise = page
    .waitForResponse((res) => res.url().includes('/api/tasks') && res.request().method() === 'POST', {
      timeout: 15000,
    })
    .catch(() => null)

  await page.getByRole('button', { name: '创建任务' }).first().click()
  const response = await responsePromise

  if (!response) {
    failure = '未收到 POST /api/tasks 响应'
    console.log('失败:', failure)
    console.log('捕获到的 POST:', posts.join(' | ') || '无')
    console.log('对话框仍可见:', await page.locator('[aria-label="任务标题"]').isVisible())
    console.log(
      '按钮禁用:',
      await page.getByRole('button', { name: '创建任务' }).first().isDisabled(),
    )
    const bodyText = await page.locator('body').innerText()
    console.log('页面可见文本片段:', bodyText.slice(0, 400).replace(/\n+/g, ' / '))
  } else {
    const body = JSON.parse(response.request().postData() ?? '{}')
    created = await response.json()
    console.log('提交 taskType:', body.taskType)
    console.log('提交 followUp:', body.followUp)
    console.log('创建返回 followUp:', created.followUp)
  }

  await page.waitForTimeout(1000)
  console.log('页面错误数:', errors.length)
  if (errors.length) console.log(errors.slice(0, 3).join('\n'))
} catch (e) {
  failure = e instanceof Error ? e.message : String(e)
  console.log('脚本异常:', failure)
} finally {
  await closeSession(session)
  await browser.close()
}

if (created?.id) {
  const del = await fetch(`http://localhost:8080/api/tasks/${created.id}?operator=human`, {
    method: 'DELETE',
  })
  console.log('清理临时任务 HTTP', del.status)
}

await new Promise((resolve) => setTimeout(resolve, 300))
process.exit(failure ? 1 : 0)
