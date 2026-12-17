import { useState } from 'react'
import { HugeiconsIcon } from '@hugeicons/react'
import { Maximize01Icon } from '@hugeicons/core-free-icons'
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

export function MessageContractField({
  value,
  onChange,
  error,
}: {
  value: string
  onChange: (value: string) => void
  error?: string | null
}) {
  const [open, setOpen] = useState(false)
  const [draft, setDraft] = useState(value)
  const validation = validateJson(draft)

  const openEditor = () => {
    setDraft(value)
    setOpen(true)
  }

  const save = () => {
    if (!validation.valid) return
    onChange(draft)
    setOpen(false)
  }

  return (
    <>
      <div className="relative">
        <input
          aria-label="消息契约"
          readOnly
          title={value || '未配置消息契约'}
          placeholder='消息契约 JSON，点击右下角展开编辑'
          value={value}
          onClick={openEditor}
          className="h-11 w-full cursor-pointer rounded-xl bg-current/8 pl-4 pr-11 text-sm outline-none placeholder:opacity-50"
        />
        <button
          type="button"
          aria-label="展开消息契约编辑"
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
          <GlassDialogTitle>编辑消息契约</GlassDialogTitle>
          <GlassDialogDescription>
            以 JSON 格式定义 agent 的默认结构化输出契约；内容会实时校验，格式非法时无法保存。
            任务未配置「结果契约 Schema」且没有匹配的任务类型契约时，回退按这份契约校验。
          </GlassDialogDescription>
          <textarea
            aria-label="消息契约内容"
            value={draft}
            onChange={(e) => setDraft(e.target.value)}
            rows={12}
            spellCheck={false}
            className="w-full resize-y rounded-xl bg-current/8 px-4 py-3 font-mono text-xs leading-relaxed outline-none placeholder:opacity-50 focus-visible:outline-2 focus-visible:outline-[#3291FF]"
            placeholder={'{\n  "format": "json",\n  "required": ["summary"]\n}'}
          />
          <div className="min-h-5 text-xs">
            {validation.valid ? (
              <span className="text-emerald-600 dark:text-emerald-400">JSON 格式有效</span>
            ) : (
              <span className="text-red-500">JSON 格式无效：{validation.message}</span>
            )}
          </div>
          <GlassDialogFooter>
            <GlassDialogClose type="button">取消</GlassDialogClose>
            <GlassButton
              material="tinted"
              className="bg-blue-600 text-white"
              disabled={!validation.valid}
              onClick={() => {
                const formatted = formatJson(draft)
                if (formatted) setDraft(formatted)
              }}
            >
              格式化
            </GlassButton>
            <GlassDialogClose
              type="button"
              variant="solid"
              disabled={!validation.valid}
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
