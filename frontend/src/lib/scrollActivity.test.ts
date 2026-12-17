import { describe, expect, it, vi } from 'vitest'
import { createScrollActivity, SCROLLBAR_VISIBLE_MS } from '@/lib/scrollActivity'

function fakeTimer() {
  const pending = new Map<number, { handler: () => void; ms: number }>()
  let nextId = 1
  return {
    timer: {
      setTimeout(handler: () => void, ms: number) {
        const id = nextId++
        pending.set(id, { handler, ms })
        return id
      },
      clearTimeout(id: number) {
        pending.delete(id)
      },
    },
    fire() {
      const entries = [...pending.entries()]
      pending.clear()
      for (const [, entry] of entries) entry.handler()
    },
    pendingCount() {
      return pending.size
    },
    delays() {
      return [...pending.values()].map((entry) => entry.ms)
    },
  }
}

describe('createScrollActivity', () => {
  it('滚动时激活，停留后自动隐藏', () => {
    const changes: boolean[] = []
    const clock = fakeTimer()
    const activity = createScrollActivity((active) => changes.push(active), clock.timer)

    expect(activity.isActive()).toBe(false)

    activity.touch()
    expect(activity.isActive()).toBe(true)
    expect(changes).toEqual([true])
    expect(clock.delays()).toEqual([SCROLLBAR_VISIBLE_MS])

    clock.fire()
    expect(activity.isActive()).toBe(false)
    expect(changes).toEqual([true, false])
  })

  it('连续滚动只重置计时器，不重复触发状态变化', () => {
    const changes: boolean[] = []
    const clock = fakeTimer()
    const activity = createScrollActivity((active) => changes.push(active), clock.timer)

    activity.touch()
    activity.touch()
    activity.touch()
    expect(changes).toEqual([true])
    expect(clock.pendingCount()).toBe(1)

    clock.fire()
    expect(changes).toEqual([true, false])
  })

  it('自定义停留时长生效', () => {
    const clock = fakeTimer()
    const activity = createScrollActivity(() => {}, clock.timer, 300)

    activity.touch()
    expect(clock.delays()).toEqual([300])
  })

  it('stop 立即隐藏并取消计时器', () => {
    const changes: boolean[] = []
    const clock = fakeTimer()
    const activity = createScrollActivity((active) => changes.push(active), clock.timer)

    activity.touch()
    activity.stop()
    expect(clock.pendingCount()).toBe(0)
    expect(changes).toEqual([true, false])

    activity.stop()
    expect(changes).toEqual([true, false])
  })

  it('隐藏后再次滚动重新激活', () => {
    const changes: boolean[] = []
    const clock = fakeTimer()
    const activity = createScrollActivity((active) => changes.push(active), clock.timer)

    activity.touch()
    clock.fire()
    activity.touch()
    expect(changes).toEqual([true, false, true])
  })

  it('使用注入的计时器而非全局', () => {
    const spy = vi.spyOn(globalThis, 'setTimeout')
    const clock = fakeTimer()
    const activity = createScrollActivity(() => {}, clock.timer)
    activity.touch()
    expect(spy).not.toHaveBeenCalled()
    spy.mockRestore()
  })
})
