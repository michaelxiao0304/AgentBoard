import { readFileSync } from 'node:fs'
import { parseArgs } from 'node:util'
import { launchBrowser } from './lib/browser.mjs'
import { runSequence } from './lib/session.mjs'

const parsed = parseArgs({
  options: {
    url: { type: 'string', default: 'http://localhost:5174' },
    actions: { type: 'string', required: true },
    settle: { type: 'string', default: '60' },
  },
})

const url = parsed.values.url
const sequence = JSON.parse(readFileSync(parsed.values.actions, 'utf8'))
const browser = await launchBrowser({ headless: true })
const result = await runSequence(browser, url, sequence, { settleMs: Number(parsed.values.settle) })
await browser.close()

if (result.violation) {
  console.log('[replay] 复现成功，违规:')
  for (const item of result.violation) console.log(`  - ${item.property}: ${item.detail}`)
  process.exitCode = 1
} else {
  console.log('[replay] 未复现违规')
  process.exitCode = 0
}
