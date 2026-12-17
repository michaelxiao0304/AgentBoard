import { runSequence } from './session.mjs'

export async function shrinkSequence(browser, url, sequence, options = {}) {
  const maxTrials = options.maxTrials ?? 80
  const budgetMs = options.budgetMs ?? 10 * 60 * 1000
  const targetProperty = options.property ?? null
  const deadline = Date.now() + budgetMs
  let trials = 0
  let exhausted = false

  const reproduces = async (candidate) => {
    if (candidate.length === 0) return false
    if (trials >= maxTrials || Date.now() > deadline) {
      exhausted = true
      return false
    }
    trials += 1
    const result = await runSequence(browser, url, candidate, options)
    if (!result.violation) return false
    if (!targetProperty) return true
    return result.violation.some((violation) => violation.property === targetProperty)
  }

  let current = sequence.slice()

  const ladder = []
  let length = 1
  while (length < current.length) {
    ladder.push(length)
    length *= 2
  }
  ladder.push(current.length)
  for (const candidate of ladder) {
    if (await reproduces(current.slice(0, candidate))) {
      current = current.slice(0, candidate)
      break
    }
  }

  let granularity = 2
  while (current.length >= 2 && !exhausted) {
    const chunkSize = Math.max(1, Math.floor(current.length / granularity))
    const chunks = []
    for (let start = 0; start < current.length; start += chunkSize) {
      chunks.push(current.slice(start, start + chunkSize))
    }
    let reduced = false
    for (const chunk of chunks) {
      const candidate = current.filter((action) => !chunk.includes(action))
      if (candidate.length === current.length) continue
      if (await reproduces(candidate)) {
        current = candidate
        granularity = Math.max(2, granularity - 1)
        reduced = true
        break
      }
    }
    if (!reduced) {
      if (granularity >= current.length) break
      granularity = Math.min(current.length, granularity * 2)
    }
  }

  return { sequence: current, trials, exhausted }
}
