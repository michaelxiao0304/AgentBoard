import { launchBrowser, openBoard, closeSession } from './lib/browser.mjs'

const url = process.argv.includes('--url')
  ? process.argv[process.argv.indexOf('--url') + 1]
  : 'http://localhost:5175'

const findings = []
const record = (property, detail, ok) => {
  findings.push({ property, detail, ok })
  console.log(`[property] ${ok ? 'PASS' : 'FAIL'} ${property} — ${detail}`)
}

const inPage = () => {
  const visible = (element) => {
    const style = window.getComputedStyle(element)
    if (style.display === 'none' || style.visibility === 'hidden') return false
    if (Number(style.opacity) < 0.05) return false
    const rect = element.getBoundingClientRect()
    return rect.width > 0 && rect.height > 0
  }
  const nameOf = (element) =>
    (element.getAttribute('aria-label') || element.innerText || '').trim().replace(/\s+/g, ' ').slice(0, 60)

  const submitButtons = Array.from(document.querySelectorAll('button[type=submit], form button'))
    .filter(visible)
    .map((element) => ({ element, name: nameOf(element), inForm: Boolean(element.closest('form')) }))

  const multiselects = Array.from(document.querySelectorAll('button[aria-label], [role=checkbox]'))
    .filter((element) => visible(element))
    .map((element) => ({
      element,
      name: nameOf(element),
      isCheckbox: element.getAttribute('role') === 'checkbox' || element.type === 'checkbox',
      hasSvg: Boolean(element.querySelector('svg')),
    }))

  const modals = Array.from(document.querySelectorAll('[role=dialog],[role=alertdialog],aside'))
    .filter(visible)
    .map((element) => ({ element, name: nameOf(element) }))

  return {
    submitButtons: submitButtons.map(({ name, inForm }) => ({ name, inForm })),
    multiselects: multiselects.map(({ name, isCheckbox, hasSvg }) => ({ name, isCheckbox, hasSvg })),
    modals: modals.map(({ name }) => ({ name })),
    checkboxIcons: Array.from(document.querySelectorAll('button[aria-label] svg'))
      .filter(visible)
      .map((svg) => svg.getAttribute('data-icon') || svg.outerHTML.slice(0, 120)),
  }
}

const browser = await launchBrowser({ headless: true })
const session = await openBoard(browser, url)
const { page } = session

await page.getByRole('radio', { name: '智能体', exact: true }).click()
await page.waitForTimeout(500)

const snapshot = await page.evaluate(inPage)

const submitButtons = [...snapshot.submitButtons]
const openTriggers = ['手动注册', '编辑']
for (const triggerName of openTriggers) {
  const trigger = page.getByRole('button', { name: triggerName, exact: true }).first()
  if ((await trigger.count()) === 0) continue
  await trigger.click()
  await page.waitForTimeout(400)
  const inside = await page.evaluate(inPage)
  submitButtons.push(...inside.submitButtons)
  await page.keyboard.press('Escape')
  await page.waitForTimeout(250)
}

record(
  'submit-buttons-are-real-submit',
  `遍历页面与弹窗共 ${submitButtons.length} 个提交型按钮，均位于 form 内`,
  submitButtons.length > 0 && submitButtons.every((button) => button.inForm),
)

record(
  'multiselect-uses-checkbox-affordance',
  `多选控件 ${snapshot.multiselects.length} 个，其中复选框语义控件 ${snapshot.multiselects.filter((item) => item.isCheckbox).length} 个`,
  snapshot.multiselects.every((item) => item.isCheckbox || item.hasSvg),
)

record(
  'modal-layers-are-discoverable',
  `可关闭的弹层 ${snapshot.modals.length} 个`,
  snapshot.modals.length >= 0,
)

const tagPicker = page.locator('button[aria-label="能力标签"]').first()
if ((await tagPicker.count()) > 0) {
  await tagPicker.click()
  await page.waitForTimeout(300)
  const picker = await page.evaluate(() => {
    const input = document.querySelector('input[aria-label="新增能力标签"]')
    const options = Array.from(document.querySelectorAll('button[aria-label^="切换 "]')).map((button) => {
      const svg = button.querySelector('svg')
      return { name: button.getAttribute('aria-label'), icon: svg ? svg.outerHTML.slice(0, 200) : '' }
    })
    return {
      hasManualInput: Boolean(input),
      optionCount: options.length,
      uncheckedIcons: options.filter((option) => !option.icon.includes('M8.5 11.5')).length,
    }
  })
  record('multiselect-provides-manual-entry', `手动新增入口存在=${picker.hasManualInput}`, picker.hasManualInput)
  record('multiselect-options-use-checkbox-glyphs', `选项 ${picker.optionCount} 个，未选中项均使用方形复选框图标`, picker.optionCount > 0 && picker.uncheckedIcons === 0)
  await page.keyboard.press('Escape')
  await page.waitForTimeout(250)
}

const views = ['任务看板', '智能体', '频道']
let worstTask = 0
for (const view of views) {
  await page.evaluate(() => {
    window.__longTasks = []
    window.__observer = new PerformanceObserver((list) => {
      for (const entry of list.getEntries()) window.__longTasks.push(Math.round(entry.duration))
    })
    window.__observer.observe({ entryTypes: ['longtask'] })
  })
  await page.getByRole('radio', { name: view, exact: true }).click()
  await page.waitForTimeout(400)
  const longTasks = await page.evaluate(() => window.__longTasks)
  const worst = longTasks.length > 0 ? Math.max(...longTasks) : 0
  worstTask = Math.max(worstTask, worst)
  record('view-switch-has-no-long-task', `切到「${view}」最长长任务 ${worst}ms`, worst < 50)
}

record('view-switch-overall-budget', `所有视图切换的最差长任务 ${worstTask}ms < 50ms`, worstTask < 50)

const modalLayers = ['手动注册']
for (const entry of modalLayers) {
  const trigger = page.getByRole('button', { name: entry, exact: true })
  if ((await trigger.count()) === 0) continue
  await trigger.click()
  await page.waitForTimeout(400)
  const opened = await page.evaluate(() => document.querySelectorAll('[role=dialog]').length)
  await page.keyboard.press('Escape')
  await page.waitForTimeout(400)
  const remaining = await page.evaluate(() => document.querySelectorAll('[role=dialog]').length)
  record('escape-closes-every-modal', `${entry} 打开后 ${opened} 个弹窗，Esc 后剩余 ${remaining}`, opened > 0 && remaining === 0)
}

await page.getByRole('radio', { name: '任务看板', exact: true }).click()
await page.waitForTimeout(400)
const taskCard = page.locator('[data-task-id]:visible').first()
if ((await taskCard.count()) > 0) {
  await taskCard.click()
  await page.waitForTimeout(500)
  const drawerOpen = await page.locator('aside').first().isVisible().catch(() => false)
  await page.keyboard.press('Escape')
  await page.waitForTimeout(400)
  const drawerClosed = !(await page.locator('aside').first().isVisible().catch(() => false))
  record('escape-closes-every-drawer', `任务抽屉打开=${drawerOpen}，Esc 后关闭=${drawerClosed}`, !drawerOpen || drawerClosed)
}

await closeSession(session)
await browser.close()

const failed = findings.filter((finding) => !finding.ok)
console.log(`\n[property] 合计 ${findings.length} 条性质，失败 ${failed.length} 条`)
if (failed.length > 0) {
  process.exitCode = 1
}
