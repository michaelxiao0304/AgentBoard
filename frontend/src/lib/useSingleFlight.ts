import { useRef } from 'react'

export function useSingleFlight() {
  const inFlight = useRef(false)
  return async (task: () => Promise<unknown>) => {
    if (inFlight.current) return
    inFlight.current = true
    try {
      await task()
    } finally {
      inFlight.current = false
    }
  }
}
