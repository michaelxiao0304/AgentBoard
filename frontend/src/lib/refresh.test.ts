import { describe, expect, it } from 'vitest'
import { formatRefreshedAt } from './refresh'

const NOW = Date.UTC(2026, 11, 17, 6, 0, 0)

describe('formatRefreshedAt', () => {
  it('reports never refreshed before the first load', () => {
    expect(formatRefreshedAt(null, NOW)).toBe('尚未刷新')
  })

  it('treats a non-finite timestamp as never refreshed', () => {
    expect(formatRefreshedAt(Number.NaN, NOW)).toBe('尚未刷新')
  })

  it('collapses anything under five seconds to 刚刚', () => {
    expect(formatRefreshedAt(NOW, NOW)).toBe('刚刚')
    expect(formatRefreshedAt(NOW - 4_000, NOW)).toBe('刚刚')
  })

  it('counts seconds below a minute', () => {
    expect(formatRefreshedAt(NOW - 5_000, NOW)).toBe('5 秒前')
    expect(formatRefreshedAt(NOW - 59_000, NOW)).toBe('59 秒前')
  })

  it('counts minutes below an hour', () => {
    expect(formatRefreshedAt(NOW - 60_000, NOW)).toBe('1 分钟前')
    expect(formatRefreshedAt(NOW - 59 * 60_000, NOW)).toBe('59 分钟前')
  })

  it('counts hours below a day', () => {
    expect(formatRefreshedAt(NOW - 60 * 60_000, NOW)).toBe('1 小时前')
    expect(formatRefreshedAt(NOW - 23 * 60 * 60_000, NOW)).toBe('23 小时前')
  })

  it('counts days beyond a day', () => {
    expect(formatRefreshedAt(NOW - 24 * 60 * 60_000, NOW)).toBe('1 天前')
    expect(formatRefreshedAt(NOW - 3 * 24 * 60 * 60_000, NOW)).toBe('3 天前')
  })

  it('never reports a negative age when the clock runs backwards', () => {
    expect(formatRefreshedAt(NOW + 10_000, NOW)).toBe('刚刚')
  })
})
