import { launchBrowser, openBoard, closeSession } from './fuzz/lib/browser.mjs'

const url = process.argv[2] ?? 'http://localhost:5173'
const browser = await launchBrowser({ headless: true })
const session = await openBoard(browser, url, { viewport: { width: 1440, height: 900 } })
const { page } = session

const detect = () =>
  page.evaluate(() => {
    const visible = (el) => {
      if (el.closest('[aria-hidden="true"]')) return false
      const style = getComputedStyle(el)
      if (style.visibility === 'hidden' || style.display === 'none') return false
      const r = el.getBoundingClientRect()
      return r.width > 0 && r.height > 0
    }
    const hosts = [...document.querySelectorAll('[data-glass-host]')].filter(visible)
    const layerRect = (host) => {
      const canvas = host.querySelector('canvas')
      return (canvas ?? host).getBoundingClientRect()
    }
    const out = []
    for (let i = 0; i < hosts.length; i++) {
      for (let j = i + 1; j < hosts.length; j++) {
        const a = layerRect(hosts[i])
        const b = layerRect(hosts[j])
        const ox = Math.min(a.right, b.right) - Math.max(a.left, b.left)
        const oy = Math.min(a.bottom, b.bottom) - Math.max(a.top, b.top)
        if (ox > 0.5 && oy > 0.5) {
          out.push({
            a: (hosts[i].textContent ?? '').trim().slice(0, 14) || hosts[i].getAttribute('aria-label'),
            b: (hosts[j].textContent ?? '').trim().slice(0, 14) || hosts[j].getAttribute('aria-label'),
            overlapX: +ox.toFixed(1),
            overlapY: +oy.toFixed(1),
          })
        }
      }
    }
    return { hosts: hosts.length, overlaps: out }
  })

try {
  await page.waitForSelector('[data-testid="board-refreshed-at"]', { timeout: 10000 })
  await page.waitForTimeout(1200)
  for (const label of ['任务看板', '智能体', '频道']) {
    await page.getByRole('tab', { name: label }).first().click().catch(async () => {
      await page.getByText(label, { exact: true }).first().click()
    })
    await page.waitForTimeout(1200)
    console.log(`=== ${label} ===`)
    console.log(JSON.stringify(await detect()))
  }
} finally {
  await closeSession(session)
  await browser.close()
}
