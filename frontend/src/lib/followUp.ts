export interface FollowUpDraft {
  enabled: boolean
  taskType: string
  title: string
  payload: string
}

export interface FollowUpConfig {
  taskType: string
  title: string | null
  payload: string | null
}

export function buildFollowUp(draft: FollowUpDraft): string | null {
  if (!draft.enabled) return null
  const taskType = draft.taskType.trim().toUpperCase()
  if (!taskType) return null
  const config: Record<string, string> = { taskType }
  const title = draft.title.trim()
  if (title) config.title = title
  const payload = draft.payload.trim()
  if (payload) config.payload = payload
  return JSON.stringify(config)
}

export function parseFollowUp(raw: string | null | undefined): FollowUpConfig | null {
  if (!raw || !raw.trim()) return null
  try {
    const parsed: unknown = JSON.parse(raw)
    if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) return null
    const record = parsed as Record<string, unknown>
    const taskType = typeof record.taskType === 'string' ? record.taskType.trim().toUpperCase() : ''
    if (!taskType) return null
    const title = typeof record.title === 'string' && record.title.trim() ? record.title.trim() : null
    const payload =
      typeof record.payload === 'string' && record.payload.trim() ? record.payload.trim() : null
    return { taskType, title, payload }
  } catch {
    return null
  }
}

export function defaultFollowUpTitle(parentTitle: string, taskType: string): string {
  return `${parentTitle} · ${taskType.trim().toUpperCase()}`
}
