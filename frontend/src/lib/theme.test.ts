import { describe, expect, it, vi } from 'vitest'
import {
  THEME_MODES,
  THEME_STORAGE_KEY,
  applyThemeToDocument,
  normalizeThemeMode,
  resolveTheme,
  type ThemeMode,
} from './theme'

describe('normalizeThemeMode', () => {
  it('returns known modes unchanged', () => {
    for (const mode of THEME_MODES) {
      expect(normalizeThemeMode(mode)).toBe(mode)
    }
  })

  it('falls back to system for invalid, empty or missing values', () => {
    expect(normalizeThemeMode(null)).toBe('system')
    expect(normalizeThemeMode(undefined)).toBe('system')
    expect(normalizeThemeMode('')).toBe('system')
    expect(normalizeThemeMode('auto')).toBe('system')
    expect(normalizeThemeMode('DARK')).toBe('system')
  })
})

describe('resolveTheme', () => {
  it('follows system preference in system mode', () => {
    expect(resolveTheme('system', true)).toBe('dark')
    expect(resolveTheme('system', false)).toBe('light')
  })

  it('honors explicit light and dark regardless of system', () => {
    expect(resolveTheme('light', true)).toBe('light')
    expect(resolveTheme('light', false)).toBe('light')
    expect(resolveTheme('dark', true)).toBe('dark')
    expect(resolveTheme('dark', false)).toBe('dark')
  })

  it('covers every mode with a resolved result', () => {
    for (const mode of THEME_MODES) {
      const resolved: ThemeMode | string = resolveTheme(mode, false)
      expect(['light', 'dark']).toContain(resolved)
    }
  })
})

describe('applyThemeToDocument', () => {
  function makeRoot() {
    const toggle = vi.fn()
    const style = { colorScheme: '' }
    const root = {
      documentElement: { classList: { toggle }, style },
    }
    return { root: root as unknown as Document, toggle, style }
  }

  it('adds dark class and color scheme for dark result', () => {
    const { root, toggle, style } = makeRoot()
    applyThemeToDocument('dark', false, root)
    expect(toggle).toHaveBeenCalledWith('dark', true)
    expect(style.colorScheme).toBe('dark')
  })

  it('removes dark class and sets light color scheme for light result', () => {
    const { root, toggle, style } = makeRoot()
    applyThemeToDocument('system', false, root)
    expect(toggle).toHaveBeenCalledWith('dark', false)
    expect(style.colorScheme).toBe('light')
  })

  it('follows system dark in system mode', () => {
    const { root, toggle, style } = makeRoot()
    applyThemeToDocument('system', true, root)
    expect(toggle).toHaveBeenCalledWith('dark', true)
    expect(style.colorScheme).toBe('dark')
  })
})

describe('theme storage key', () => {
  it('is stable and namespaced', () => {
    expect(THEME_STORAGE_KEY).toBe('agent-board-theme')
  })
})
