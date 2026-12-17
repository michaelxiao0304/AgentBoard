import { mkdirSync } from 'node:fs'
import path from 'node:path'
import { launchBrowser, openBoard, closeSession } from './fuzz/lib/browser.mjs'

const url = process.argv[2] ?? 'http://localhost:5173'
const outDir = process.argv[3] ?? path.resolve('.workbuddy/screens')
mkdirSync(outDir, { recursive: true })

const browser = await launchBrowser({ headless: true })
const session = await openBoard(browser, url)
const { page, errors } = session

try {
  await page.waitForSelector('[data-column-scroll="PENDING"]', { timeout: 10000 })

  const filled = await page.evaluate(() => {
    const el = document.querySelector('[data-column-scroll="PENDING"]')
    for (let i = 0; i < 24; i += 1) {
      const card = document.createElement('div')
      card.className = 'shrink-0 rounded-xl border border-black/5 bg-white/70 p-3 text-sm'
      card.textContent = `滚动验证卡片 ${i + 1}`
      el.appendChild(card)
    }
    return { scrollHeight: el.scrollHeight, clientHeight: el.clientHeight }
  })
  console.log('列内容高度:', JSON.stringify(filled))

  const column = page.locator('[data-column-scroll="PENDING"]')
  const box = await column.boundingBox()
  const state = () =>
    page.evaluate(() => {
      const el = document.querySelector('[data-column-scroll="PENDING"]')
      const thumb = document.querySelector('[data-column-scroll="PENDING"] ~ [data-scroll-thumb]')
      const style = thumb ? getComputedStyle(thumb) : null
      return {
        attr: el.getAttribute('data-scrolling'),
        scrollTop: Math.round(el.scrollTop),
        nativeScrollbarWidth: el.offsetWidth - el.clientWidth,
        thumbExists: Boolean(thumb),
        thumbOpacity: style ? Number(style.opacity) : null,
        thumbHeight: thumb ? Math.round(thumb.getBoundingClientRect().height) : null,
        thumbTop: thumb ? Math.round(thumb.getBoundingClientRect().top - el.getBoundingClientRect().top) : null,
      }
    })

  const idle0 = await state()
  console.log('初始:', JSON.stringify(idle0))
  await page.screenshot({ path: path.join(outDir, 'scroll-idle-before.png'), clip: box })

  await page.mouse.move(box.x + box.width / 2, box.y + box.height / 2)
  await page.mouse.wheel(0, 240)
  await page.waitForTimeout(400)
  const scrolling = await state()
  console.log('滚动中:', JSON.stringify(scrolling))
  await page.screenshot({ path: path.join(outDir, 'scroll-active.png'), clip: box })

  await page.waitForTimeout(500)
  const stillScrolling = await state()
  console.log('滚动后 900ms:', JSON.stringify(stillScrolling))

  await page.waitForTimeout(900)
  const idle1 = await state()
  console.log('停留后:', JSON.stringify(idle1))
  await page.screenshot({ path: path.join(outDir, 'scroll-idle-after.png'), clip: box })

  await page.mouse.wheel(0, 240)
  await page.waitForTimeout(400)
  const again = await state()
  console.log('再次滚动:', JSON.stringify(again))

  const thumb = page.locator('[data-column-scroll="PENDING"] ~ [data-scroll-thumb]')
  const thumbBox = await thumb.boundingBox()
  await page.mouse.move(thumbBox.x + thumbBox.width / 2, thumbBox.y + thumbBox.height / 2)
  await page.mouse.down()
  await page.mouse.move(thumbBox.x + thumbBox.width / 2, thumbBox.y + thumbBox.height / 2 + 120, { steps: 6 })
  await page.mouse.up()
  await page.waitForTimeout(200)
  const dragged = await state()
  console.log('拖动滑块后:', JSON.stringify(dragged))

  const ok =
    idle0.attr === 'false' &&
    idle0.thumbOpacity === 0 &&
    idle0.nativeScrollbarWidth === 0 &&
    scrolling.attr === 'true' &&
    scrolling.thumbOpacity === 1 &&
    scrolling.thumbTop > idle0.thumbTop &&
    stillScrolling.attr === 'true' &&
    idle1.attr === 'false' &&
    idle1.thumbOpacity === 0 &&
    again.attr === 'true' &&
    dragged.scrollTop > again.scrollTop

  console.log('判定:', ok ? '通过' : '失败')
  console.log('页面错误:', errors.length === 0 ? '无' : errors.join(' | '))
  if (!ok) process.exitCode = 1
} finally {
  await closeSession(session)
  await browser.close()
}
