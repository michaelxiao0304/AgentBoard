export const MIN_THUMB_PX = 28

export interface ThumbMetrics {
  height: number
  offset: number
  scrollable: boolean
}

export function computeThumbMetrics(input: {
  scrollTop: number
  scrollHeight: number
  clientHeight: number
}): ThumbMetrics {
  const { scrollTop, scrollHeight, clientHeight } = input
  const range = scrollHeight - clientHeight
  if (range <= 0 || clientHeight <= 0) {
    return { height: 0, offset: 0, scrollable: false }
  }
  const rawHeight = Math.round((clientHeight / scrollHeight) * clientHeight)
  const height = Math.min(clientHeight, Math.max(MIN_THUMB_PX, rawHeight))
  const track = clientHeight - height
  if (track <= 0) {
    return { height, offset: 0, scrollable: true }
  }
  const ratio = Math.min(1, Math.max(0, scrollTop / range))
  return { height, offset: Math.round(ratio * track), scrollable: true }
}

export function scrollTopFromThumbDrag(input: {
  startScrollTop: number
  deltaY: number
  thumbHeight: number
  scrollHeight: number
  clientHeight: number
}): number {
  const { startScrollTop, deltaY, thumbHeight, scrollHeight, clientHeight } = input
  const range = scrollHeight - clientHeight
  const track = clientHeight - thumbHeight
  if (range <= 0 || track <= 0) return startScrollTop
  const next = startScrollTop + (deltaY / track) * range
  return Math.min(range, Math.max(0, next))
}
