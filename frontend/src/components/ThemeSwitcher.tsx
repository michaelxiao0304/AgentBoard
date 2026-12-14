import { HugeiconsIcon } from '@hugeicons/react'
import { SunIcon, MoonIcon, ComputerIcon } from '@hugeicons/core-free-icons'
import type { ThemeMode } from '@/lib/theme'

const OPTIONS: { value: ThemeMode; label: string; icon: typeof SunIcon }[] = [
  { value: 'light', label: '浅色', icon: SunIcon },
  { value: 'dark', label: '深色', icon: MoonIcon },
  { value: 'system', label: '跟随系统', icon: ComputerIcon },
]

export function ThemeSwitcher({
  mode,
  onChange,
}: {
  mode: ThemeMode
  onChange: (mode: ThemeMode) => void
}) {
  return (
    <div
      role="group"
      aria-label="主题模式"
      className="flex items-center gap-0.5 rounded-full border border-slate-300/80 bg-white/70 p-0.5 shadow-sm dark:border-white/20 dark:bg-black/30"
    >
      {OPTIONS.map((option) => {
        const active = mode === option.value
        return (
          <button
            key={option.value}
            type="button"
            title={option.label}
            aria-label={option.label}
            aria-pressed={active}
            onClick={() => onChange(option.value)}
            className={`grid size-7 place-items-center rounded-full outline-none transition-colors focus-visible:ring-2 focus-visible:ring-[#3291FF] ${
              active
                ? 'bg-blue-600 text-white shadow-sm'
                : 'text-neutral-500 hover:bg-slate-200/70 hover:text-neutral-800 dark:text-neutral-400 dark:hover:bg-white/10 dark:hover:text-white'
            }`}
          >
            <HugeiconsIcon icon={option.icon} className="size-3.5" />
          </button>
        )
      })}
    </div>
  )
}
