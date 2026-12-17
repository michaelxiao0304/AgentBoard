export const SCROLLBAR_VISIBLE_MS = 1000

export interface ScrollActivityTimer {
  setTimeout(handler: () => void, ms: number): number
  clearTimeout(id: number): void
}

export interface ScrollActivity {
  touch(): void
  stop(): void
  isActive(): boolean
}

export function createScrollActivity(
  onActiveChange: (active: boolean) => void,
  timer: ScrollActivityTimer,
  delay = SCROLLBAR_VISIBLE_MS,
): ScrollActivity {
  let handle: number | null = null
  let active = false

  const apply = (next: boolean) => {
    if (active === next) return
    active = next
    onActiveChange(next)
  }

  const cancel = () => {
    if (handle === null) return
    timer.clearTimeout(handle)
    handle = null
  }

  return {
    touch() {
      apply(true)
      cancel()
      handle = timer.setTimeout(() => {
        handle = null
        apply(false)
      }, delay)
    },
    stop() {
      cancel()
      apply(false)
    },
    isActive() {
      return active
    },
  }
}
