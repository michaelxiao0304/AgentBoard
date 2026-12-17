export type JsonValidation = { valid: boolean; message: string | null }

export function validateJson(text: string): JsonValidation {
  if (!text.trim()) {
    return { valid: true, message: null }
  }
  try {
    JSON.parse(text)
    return { valid: true, message: null }
  } catch (error) {
    const message = error instanceof Error ? error.message : String(error)
    return { valid: false, message }
  }
}

export function formatJson(text: string): string | null {
  try {
    return JSON.stringify(JSON.parse(text), null, 2)
  } catch {
    return null
  }
}
