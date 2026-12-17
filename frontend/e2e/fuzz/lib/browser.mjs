import { existsSync, readdirSync } from 'node:fs'
import { homedir } from 'node:os'
import path from 'node:path'
import { chromium } from 'playwright-core'

export function resolveChromium() {
  if (process.env.BOARD_CHROME_PATH) return process.env.BOARD_CHROME_PATH
  const cacheRoot = path.join(homedir(), 'Library/Caches/ms-playwright')
  if (!existsSync(cacheRoot)) return undefined
  const candidates = readdirSync(cacheRoot)
    .filter((entry) => entry.startsWith('chromium-'))
    .sort()
    .reverse()
  const relativePaths = [
    'chrome-mac-arm64/Google Chrome for Testing.app/Contents/MacOS/Google Chrome for Testing',
    'chrome-mac/Google Chrome for Testing.app/Contents/MacOS/Google Chrome for Testing',
    'chrome-linux/chrome',
  ]
  for (const directory of candidates) {
    for (const relative of relativePaths) {
      const candidate = path.join(cacheRoot, directory, relative)
      if (existsSync(candidate)) return candidate
    }
  }
  return undefined
}

export async function launchBrowser(options = {}) {
  const executablePath = resolveChromium()
  if (!executablePath) {
    throw new Error('未找到可用的 Chrome 可执行文件，请设置 BOARD_CHROME_PATH')
  }
  return chromium.launch({
    executablePath,
    headless: options.headless ?? true,
    args: ['--no-sandbox', '--disable-dev-shm-usage'],
  })
}

const NETWORK_NOISE = [
  'Failed to load resource',
  'the server responded with a status of',
  'net::ERR_ABORTED',
  'Download the React DevTools',
]

export function isRelevantError(text) {
  if (!text) return false
  return !NETWORK_NOISE.some((pattern) => text.includes(pattern))
}

export async function openBoard(browser, url, options = {}) {
  const context = await browser.newContext({
    viewport: options.viewport ?? { width: 1280, height: 800 },
    locale: 'zh-CN',
  })
  const page = await context.newPage()
  const errors = []
  const navigations = []
  page.on('pageerror', (error) => errors.push(`pageerror: ${error.message}`))
  page.on('console', (message) => {
    if (message.type() !== 'error') return
    const text = message.text()
    if (isRelevantError(text)) errors.push(`console: ${text}`)
  })
  page.on('crash', () => errors.push('page crash'))
  page.on('framenavigated', (frame) => {
    if (frame === page.mainFrame()) navigations.push(frame.url())
  })
  await page.goto(url, { waitUntil: 'domcontentloaded', timeout: 20000 })
  await page.waitForSelector('#root', { timeout: 10000 })
  await page.waitForTimeout(300)
  return { context, page, errors, navigations }
}

export async function closeSession(session) {
  if (!session) return
  await session.context.close().catch(() => {})
}
