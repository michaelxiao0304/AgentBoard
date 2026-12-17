import { describe, expect, it } from 'vitest'
import { computeThumbMetrics, MIN_THUMB_PX, scrollTopFromThumbDrag } from '@/lib/scrollThumb'

describe('computeThumbMetrics', () => {
  it('内容不足时不显示滑块', () => {
    expect(computeThumbMetrics({ scrollTop: 0, scrollHeight: 300, clientHeight: 500 })).toEqual({
      height: 0,
      offset: 0,
      scrollable: false,
    })
  })

  it('刚好填满时不显示滑块', () => {
    expect(computeThumbMetrics({ scrollTop: 0, scrollHeight: 500, clientHeight: 500 }).scrollable).toBe(false)
  })

  it('高度按可视占比计算', () => {
    const metrics = computeThumbMetrics({ scrollTop: 0, scrollHeight: 1000, clientHeight: 500 })
    expect(metrics.scrollable).toBe(true)
    expect(metrics.height).toBe(250)
    expect(metrics.offset).toBe(0)
  })

  it('超长内容使用最小滑块高度', () => {
    const metrics = computeThumbMetrics({ scrollTop: 0, scrollHeight: 100000, clientHeight: 500 })
    expect(metrics.height).toBe(MIN_THUMB_PX)
  })

  it('滑块高度不超过可视高度', () => {
    const metrics = computeThumbMetrics({ scrollTop: 0, scrollHeight: 600, clientHeight: 500 })
    expect(metrics.height).toBeLessThanOrEqual(500)
  })

  it('滚动到顶部与底部时偏移正确', () => {
    const base = { scrollHeight: 1000, clientHeight: 500 }
    const top = computeThumbMetrics({ ...base, scrollTop: 0 })
    const bottom = computeThumbMetrics({ ...base, scrollTop: 500 })
    expect(top.offset).toBe(0)
    expect(bottom.offset).toBe(500 - bottom.height)
  })

  it('滚动超出范围时偏移被夹紧', () => {
    const base = { scrollHeight: 1000, clientHeight: 500 }
    expect(computeThumbMetrics({ ...base, scrollTop: 9999 }).offset).toBe(500 - computeThumbMetrics({ ...base, scrollTop: 500 }).height)
    expect(computeThumbMetrics({ ...base, scrollTop: -50 }).offset).toBe(0)
  })

  it('偏移随滚动线性变化', () => {
    const base = { scrollHeight: 2000, clientHeight: 500 }
    const mid = computeThumbMetrics({ ...base, scrollTop: 750 })
    const end = computeThumbMetrics({ ...base, scrollTop: 1500 })
    expect(mid.offset).toBe(Math.round(end.offset / 2))
  })
})

describe('scrollTopFromThumbDrag', () => {
  const geometry = { thumbHeight: 250, scrollHeight: 1000, clientHeight: 500 }

  it('拖到最底部对应最大滚动位置', () => {
    expect(scrollTopFromThumbDrag({ startScrollTop: 0, deltaY: 250, ...geometry })).toBe(500)
  })

  it('拖动一半对应一半滚动距离', () => {
    expect(scrollTopFromThumbDrag({ startScrollTop: 0, deltaY: 125, ...geometry })).toBe(250)
  })

  it('结果夹紧在合法范围内', () => {
    expect(scrollTopFromThumbDrag({ startScrollTop: 0, deltaY: -400, ...geometry })).toBe(0)
    expect(scrollTopFromThumbDrag({ startScrollTop: 500, deltaY: 400, ...geometry })).toBe(500)
  })

  it('从中间位置起拖', () => {
    expect(scrollTopFromThumbDrag({ startScrollTop: 250, deltaY: 125, ...geometry })).toBe(500)
  })

  it('不可滚动时保持原位置', () => {
    expect(
      scrollTopFromThumbDrag({ startScrollTop: 0, deltaY: 100, thumbHeight: 0, scrollHeight: 400, clientHeight: 500 }),
    ).toBe(0)
  })
})
