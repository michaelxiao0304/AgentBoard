export function parseCapabilities(raw: string | null | undefined): string[] {
  if (!raw || !raw.trim()) return []
  try {
    const parsed: unknown = JSON.parse(raw)
    if (Array.isArray(parsed)) {
      return parsed.filter((v): v is string => typeof v === 'string' && v.trim().length > 0)
    }
    return []
  } catch {
    return []
  }
}

export function serializeCapabilities(tags: string[]): string {
  return JSON.stringify([...new Set(tags.map((t) => t.trim()).filter((t) => t.length > 0))])
}

export function mergeCapabilities(tags: string[], normalized: string): string[] {
  if (!normalized) return tags
  return tags.includes(normalized) ? tags : [...tags, normalized]
}

export function normalizeCapability(value: string): string {
  return value.trim().toUpperCase()
}
