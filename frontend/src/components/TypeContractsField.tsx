import { useState } from 'react'
import { HugeiconsIcon } from '@hugeicons/react'
import { Add01Icon, Delete02Icon, Maximize01Icon } from '@hugeicons/core-free-icons'
import { GlassButton } from '@/components/liquid-glass'
import {
  GlassDialog,
  GlassDialogClose,
  GlassDialogContent,
  GlassDialogDescription,
  GlassDialogFooter,
  GlassDialogTitle,
} from '@/components/liquid-glass/glass-dialog'
import { formatJson, validateJson } from '@/lib/json'

interface Row {
  type: string
  schema: string
}

function parseRows(value: string): Row[] {
  if (!value.trim()) return []
  try {
    const parsed = JSON.parse(value) as Record<string, unknown>
    return Object.entries(parsed).map(([type, schema]) => ({
      type,
      schema: typeof schema === 'string' ? schema : JSON.stringify(schema, null, 2),
    }))
  } catch {
    return []
  }
}

function summarize(value: string): string {
  const rows = parseRows(value)
  if (rows.length === 0) return ''
  return `已配置 ${rows.length} 类：${rows.map((r) => r.type).join('、')}`
}

export function TypeContractsField({
  value,
  onChange,
  taskTypes,
  error,
}: {
  value: string
  onChange: (value: string) => void
  taskTypes: string[]
  error?: string | null
}) {
  const [open, setOpen] = useState(false)
  const [rows, setRows] = useState<Row[]>([])

  const openEditor = () => {
    setRows(parseRows(value))
    setOpen(true)
  }

  const invalidRow = rows.find((row) => !row.type.trim() || !validateJson(row.schema).valid)
  const duplicated = new Set(rows.map((r) => r.type.trim().toUpperCase()))
  const hasDuplicate = duplicated.size !== rows.length

  const update = (index: number, patch: Partial<Row>) =>
    setRows((prev) => prev.map((row, i) => (i === index ? { ...row, ...patch } : row)))

  const save = () => {
    if (invalidRow || hasDuplicate) return
    const map: Record<string, string> = {}
    for (const row of rows) {
      map[row.type.trim().toUpperCase()] = row.schema.trim()
    }
    onChange(Object.keys(map).length === 0 ? '' : JSON.stringify(map, null, 2))
    setOpen(false)
  }

  const summary = summarize(value)

  return (
    <>
      <div className="relative">
        <input
          aria-label="按任务类型的契约"
          readOnly
          title={summary || '未配置按任务类型的契约'}
          placeholder="按任务类型配置输出契约（可选），点击右下角展开编辑"
          value={summary}
          onClick={openEditor}
          className="h-11 w-full cursor-pointer rounded-xl bg-current/8 pl-4 pr-11 text-sm outline-none placeholder:opacity-50"
        />
        <button
          type="button"
          aria-label="展开按任务类型契约编辑"
          title="展开多行编辑"
          onClick={openEditor}
          className="absolute right-1.5 top-1.5 grid size-8 place-items-center rounded-lg text-neutral-500 hover:bg-slate-200/70 hover:text-neutral-800 dark:text-neutral-400 dark:hover:bg-white/10 dark:hover:text-white"
        >
          <HugeiconsIcon icon={Maximize01Icon} className="size-4" />
        </button>
        {error && <p className="mt-1 text-xs text-red-500">{error}</p>}
      </div>

      <GlassDialog open={open} onOpenChange={(next) => { if (!next) setOpen(false) }}>
        <GlassDialogContent>
          <GlassDialogTitle>按任务类型配置结果契约</GlassDialogTitle>
          <GlassDialogDescription>
            Agent 提交结果时的校验顺序：任务级契约 → 这里按任务类型匹配的契约 → Agent 默认消息契约 → 不校验。
            任务类型不区分大小写；未列出的类型回退到默认消息契约。
          </GlassDialogDescription>

          <datalist id="type-contract-options">
            {taskTypes.map((type) => (
              <option key={type} value={type} />
            ))}
          </datalist>

          <div className="flex max-h-[46vh] flex-col gap-3 overflow-auto pr-1">
            {rows.length === 0 && (
              <p className="rounded-xl border border-dashed border-black/10 p-3 text-xs text-neutral-400 dark:border-white/10">
                暂无类型契约，点击下方「新增类型」添加。
              </p>
            )}
            {rows.map((row, index) => {
              const validation = validateJson(row.schema)
              return (
                <div
                  key={index}
                  className="flex flex-col gap-2 rounded-xl border border-black/5 p-3 dark:border-white/10"
                >
                  <div className="flex items-center gap-2">
                    <input
                      aria-label={`任务类型 ${index + 1}`}
                      list="type-contract-options"
                      placeholder="任务类型，如 CODING"
                      value={row.type}
                      onChange={(e) => update(index, { type: e.target.value })}
                      className="h-9 flex-1 rounded-lg bg-current/8 px-3 font-mono text-xs outline-none"
                    />
                    <button
                      type="button"
                      aria-label={`删除类型 ${row.type || index + 1}`}
                      onClick={() => setRows((prev) => prev.filter((_, i) => i !== index))}
                      className="grid size-8 place-items-center rounded-lg text-neutral-500 hover:bg-red-500/10 hover:text-red-500"
                    >
                      <HugeiconsIcon icon={Delete02Icon} className="size-4" />
                    </button>
                  </div>
                  <textarea
                    aria-label={`契约 ${row.type || index + 1}`}
                    value={row.schema}
                    onChange={(e) => update(index, { schema: e.target.value })}
                    rows={5}
                    spellCheck={false}
                    placeholder={'{\n  "type": "object",\n  "required": ["summary"]\n}'}
                    className="w-full resize-y rounded-lg bg-current/8 px-3 py-2 font-mono text-xs leading-relaxed outline-none focus-visible:outline-2 focus-visible:outline-[#3291FF]"
                  />
                  <div className="flex items-center justify-between text-[11px]">
                    {validation.valid ? (
                      <span className="text-emerald-600 dark:text-emerald-400">JSON 格式有效</span>
                    ) : (
                      <span className="text-red-500">JSON 格式无效：{validation.message}</span>
                    )}
                    <button
                      type="button"
                      className="text-neutral-400 hover:text-neutral-700 dark:hover:text-neutral-200"
                      onClick={() => {
                        const formatted = formatJson(row.schema)
                        if (formatted) update(index, { schema: formatted })
                      }}
                    >
                      格式化
                    </button>
                  </div>
                </div>
              )
            })}
          </div>

          <div className="min-h-5 text-xs">
            {hasDuplicate && <span className="text-red-500">存在重复的任务类型</span>}
            {!hasDuplicate && invalidRow && (
              <span className="text-red-500">任务类型不能为空，且契约必须是合法 JSON</span>
            )}
          </div>

          <GlassDialogFooter>
            <GlassButton
              material="tinted"
              onClick={() => setRows((prev) => [...prev, { type: '', schema: '{\n  "type": "object"\n}' }])}
            >
              <HugeiconsIcon icon={Add01Icon} className="size-4" />
              新增类型
            </GlassButton>
            <GlassDialogClose type="button">取消</GlassDialogClose>
            <GlassDialogClose
              type="button"
              variant="solid"
              disabled={Boolean(invalidRow) || hasDuplicate}
              onClick={save}
            >
              保存
            </GlassDialogClose>
          </GlassDialogFooter>
        </GlassDialogContent>
      </GlassDialog>
    </>
  )
}
