import { useEffect, useRef, useState } from 'react'
import { HugeiconsIcon } from '@hugeicons/react'
import { Add01Icon, CheckmarkSquare01Icon, SquareIcon } from '@hugeicons/core-free-icons'
import {
  mergeCapabilities,
  normalizeCapability,
  parseCapabilities,
  serializeCapabilities,
} from '@/lib/capabilities'

export function CapabilityPicker({
  value,
  options,
  disabled,
  onChange,
  onAddOption,
}: {
  value: string
  options: string[]
  disabled?: boolean
  onChange: (value: string) => void
  onAddOption: (name: string) => Promise<string>
}) {
  const [open, setOpen] = useState(false)
  const [input, setInput] = useState('')
  const [error, setError] = useState<string | null>(null)
  const rootRef = useRef<HTMLDivElement>(null)
  const selected = parseCapabilities(value)

  useEffect(() => {
    if (!open) return
    const onPointerDown = (event: MouseEvent) => {
      if (rootRef.current && !rootRef.current.contains(event.target as Node)) {
        setOpen(false)
      }
    }
    document.addEventListener('mousedown', onPointerDown)
    return () => document.removeEventListener('mousedown', onPointerDown)
  }, [open])

  const toggle = (tag: string) => {
    const next = selected.includes(tag)
      ? selected.filter((t) => t !== tag)
      : [...selected, tag]
    onChange(serializeCapabilities(next))
  }

  const addCustom = async () => {
    const name = normalizeCapability(input)
    if (!name) return
    try {
      const stored = await onAddOption(name)
      onChange(serializeCapabilities(mergeCapabilities(selected, stored)))
      setInput('')
      setError(null)
    } catch (err) {
      setError(err instanceof Error ? err.message : String(err))
    }
  }

  return (
    <div ref={rootRef} className="relative">
      <button
        type="button"
        aria-label="能力标签"
        disabled={disabled}
        onClick={() => setOpen((v) => !v)}
        className="flex min-h-11 w-full flex-wrap items-center gap-1.5 rounded-xl bg-current/8 px-3 py-2 text-sm outline-none focus-visible:outline-2 focus-visible:outline-[#3291FF] disabled:opacity-40"
      >
        {selected.length === 0 ? (
          <span className="opacity-50">选择或输入能力标签</span>
        ) : (
          selected.map((tag) => (
            <span
              key={tag}
              className="rounded-md bg-blue-600/15 px-2 py-0.5 text-xs font-medium text-blue-700 dark:text-blue-300"
            >
              {tag}
            </span>
          ))
        )}
      </button>

      {open && (
        <div className="absolute z-50 mt-1 w-full rounded-xl border border-slate-300 bg-white p-2 shadow-xl dark:border-white/20 dark:bg-slate-900">
          <div className="flex gap-1.5 border-b border-slate-200 pb-2 dark:border-white/10">
            <input
              aria-label="新增能力标签"
              placeholder="输入新标签，回车或点添加"
              value={input}
              onChange={(e) => setInput(e.target.value)}
              onKeyDown={(e) => {
                if (e.key === 'Enter') {
                  e.preventDefault()
                  void addCustom()
                }
              }}
              className="h-9 min-w-0 flex-1 rounded-lg bg-current/8 px-3 text-sm outline-none placeholder:opacity-50"
            />
            <button
              type="button"
              aria-label="添加能力标签"
              disabled={disabled || !input.trim()}
              onClick={() => void addCustom()}
              className="flex h-9 shrink-0 items-center gap-1 rounded-lg bg-blue-600 px-3 text-xs font-medium text-white disabled:opacity-40"
            >
              <HugeiconsIcon icon={Add01Icon} className="size-3.5" />
              添加
            </button>
          </div>
          {error && <p className="mt-1 px-2 text-xs text-red-500">{error}</p>}
          <div className="mt-2 flex max-h-60 flex-col gap-1 overflow-y-auto">
            {options.map((tag) => {
              const checked = selected.includes(tag)
              return (
                <button
                  key={tag}
                  type="button"
                  aria-label={`切换 ${tag}`}
                  onClick={() => toggle(tag)}
                  className="flex items-center gap-2 rounded-lg px-2 py-1.5 text-left text-sm hover:bg-slate-100 dark:hover:bg-white/10"
                >
                  <HugeiconsIcon
                    icon={checked ? CheckmarkSquare01Icon : SquareIcon}
                    className={`size-4 ${checked ? 'text-blue-600 dark:text-blue-400' : 'text-neutral-400'}`}
                  />
                  {tag}
                </button>
              )
            })}
            {options.length === 0 && (
              <p className="px-2 py-1 text-xs text-neutral-400">暂无可选项，可在上方输入新增</p>
            )}
          </div>
        </div>
      )}
    </div>
  )
}
