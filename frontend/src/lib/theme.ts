export type ThemeMode = 'light' | 'dark' | 'system'

export type ResolvedTheme = 'light' | 'dark'

export const THEME_STORAGE_KEY = 'agent-board-theme'

export const THEME_MODES: ThemeMode[] = ['light', 'dark', 'system']

export function normalizeThemeMode(value: string | null | undefined): ThemeMode {
  return value === 'light' || value === 'dark' || value === 'system' ? value : 'system'
}

export function resolveTheme(mode: ThemeMode, systemDark: boolean): ResolvedTheme {
  if (mode === 'system') {
    return systemDark ? 'dark' : 'light'
  }
  return mode
}

export function applyThemeToDocument(mode: ThemeMode, systemDark: boolean, root: Document): void {
  const resolved = resolveTheme(mode, systemDark)
  root.documentElement.classList.toggle('dark', resolved === 'dark')
  root.documentElement.style.colorScheme = resolved
}
