import { useCallback, useEffect, useLayoutEffect, useRef, useState } from 'react'
import type { ComponentPropsWithoutRef, PointerEvent as ReactPointerEvent, UIEvent } from 'react'
import { createScrollActivity, SCROLLBAR_VISIBLE_MS } from '@/lib/scrollActivity'
import type { ScrollActivity } from '@/lib/scrollActivity'
import { computeThumbMetrics, scrollTopFromThumbDrag } from '@/lib/scrollThumb'
import type { ThumbMetrics } from '@/lib/scrollThumb'

const HIDDEN_METRICS: ThumbMetrics = { height: 0, offset: 0, scrollable: false }

export function AutoHideScrollArea({
  className = '',
  children,
  onScroll,
  ...props
}: ComponentPropsWithoutRef<'div'>) {
  const scrollRef = useRef<HTMLDivElement | null>(null)
  const activityRef = useRef<ScrollActivity | null>(null)
  const [visible, setVisible] = useState(false)
  const [metrics, setMetrics] = useState<ThumbMetrics>(HIDDEN_METRICS)

  if (activityRef.current === null) {
    activityRef.current = createScrollActivity(
      setVisible,
      {
        setTimeout: (handler, ms) => window.setTimeout(handler, ms),
        clearTimeout: (id) => window.clearTimeout(id),
      },
      SCROLLBAR_VISIBLE_MS,
    )
  }

  const measure = useCallback(() => {
    const el = scrollRef.current
    if (!el) return
    const next = computeThumbMetrics({
      scrollTop: el.scrollTop,
      scrollHeight: el.scrollHeight,
      clientHeight: el.clientHeight,
    })
    setMetrics((current) =>
      current.height === next.height && current.offset === next.offset && current.scrollable === next.scrollable
        ? current
        : next,
    )
  }, [])

  useLayoutEffect(measure)

  useEffect(() => {
    const el = scrollRef.current
    if (!el) return
    const observer = typeof ResizeObserver === 'undefined' ? null : new ResizeObserver(() => measure())
    observer?.observe(el)
    if (observer) {
      for (const child of Array.from(el.children)) observer.observe(child)
    }
    const mutation = new MutationObserver(() => measure())
    mutation.observe(el, { childList: true, subtree: true })
    return () => {
      observer?.disconnect()
      mutation.disconnect()
    }
  })

  useEffect(() => {
    const activity = activityRef.current
    return () => activity?.stop()
  }, [])

  const handleScroll = (event: UIEvent<HTMLDivElement>) => {
    onScroll?.(event)
    activityRef.current?.touch()
    measure()
  }

  const handleThumbPointerDown = (event: ReactPointerEvent<HTMLDivElement>) => {
    const el = scrollRef.current
    if (!el || !metrics.scrollable) return
    event.preventDefault()
    event.stopPropagation()
    const startY = event.clientY
    const startScrollTop = el.scrollTop
    const geometry = {
      thumbHeight: metrics.height,
      scrollHeight: el.scrollHeight,
      clientHeight: el.clientHeight,
    }
    const onMove = (move: PointerEvent) => {
      el.scrollTop = scrollTopFromThumbDrag({
        startScrollTop,
        deltaY: move.clientY - startY,
        ...geometry,
      })
    }
    const onUp = () => {
      window.removeEventListener('pointermove', onMove)
      window.removeEventListener('pointerup', onUp)
      window.removeEventListener('pointercancel', onUp)
    }
    window.addEventListener('pointermove', onMove)
    window.addEventListener('pointerup', onUp)
    window.addEventListener('pointercancel', onUp)
    activityRef.current?.touch()
  }

  return (
    <div className="relative flex min-h-0 min-w-0 flex-1 flex-col">
      <div
        {...props}
        ref={scrollRef}
        onScroll={handleScroll}
        data-scrolling={visible ? 'true' : 'false'}
        className={`auto-hide-scroll ${className}`}
      >
        {children}
      </div>
      {metrics.scrollable && (
        <div
          aria-hidden
          data-scroll-thumb=""
          onPointerDown={handleThumbPointerDown}
          style={{
            height: `${metrics.height}px`,
            transform: `translateY(${metrics.offset}px)`,
            backgroundColor: 'var(--scrollbar-thumb)',
          }}
          className={`absolute right-0.5 top-0 w-1.5 rounded-full transition-opacity duration-300 ${
            visible ? 'cursor-grab opacity-100' : 'pointer-events-none opacity-0'
          }`}
        />
      )}
    </div>
  )
}
