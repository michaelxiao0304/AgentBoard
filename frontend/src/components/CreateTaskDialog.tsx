import { useEffect, useState } from 'react'
import { HugeiconsIcon } from '@hugeicons/react'
import { Add01Icon, ArrowDown01Icon } from '@hugeicons/core-free-icons'
import { buildFollowUp, defaultFollowUpTitle } from '@/lib/followUp'

export function CreateTaskDialog({
  open,
  onClose,
  onCreate,
  busy,
  defaultParentId,
  capabilityTags,
  onAddCapabilityTag,
}: {
  open: boolean
  onClose: () => void
  onCreate: (body: {
    title: string
    taskType: string
    payload: string
    resultSchema: string
    parentTaskId: string | null
    actor: string
    followUp: string | null
  }) => Promise<void>
  busy: boolean
  defaultParentId?: string | null
  capabilityTags: string[]
  onAddCapabilityTag: (name: string) => Promise<string>
}) {
  const [title, setTitle] = useState('')
  const [taskType, setTaskType] = useState('')
  const [payload, setPayload] = useState('')
  const [schema, setSchema] = useState('')
  const [advanced, setAdvanced] = useState(false)
  const [parentId, setParentId] = useState(defaultParentId ?? '')
  const [actor, setActor] = useState('human')
  const [addingTag, setAddingTag] = useState(false)
  const [newTag, setNewTag] = useState('')
  const [tagError, setTagError] = useState<string | null>(null)
  const [followUpEnabled, setFollowUpEnabled] = useState(false)
  const [followUpType, setFollowUpType] = useState('')
  const [followUpTitle, setFollowUpTitle] = useState('')
  const [followUpPayload, setFollowUpPayload] = useState('')

  useEffect(() => {
    if (!open) return
    if (taskType && capabilityTags.includes(taskType)) return
    setTaskType(capabilityTags[0] ?? '')
  }, [open, capabilityTags, taskType])

  useEffect(() => {
    if (!open || !followUpEnabled) return
    if (followUpType && capabilityTags.includes(followUpType)) return
    const fallback = capabilityTags.find((tag) => tag !== taskType) ?? capabilityTags[0] ?? ''
    setFollowUpType(fallback)
  }, [open, followUpEnabled, capabilityTags, followUpType, taskType])

  if (!open) return null

  const submit = async (event: React.FormEvent) => {
    event.preventDefault()
    if (!taskType) return
    if (followUpEnabled && !followUpType) return
    await onCreate({
      title,
      taskType,
      payload,
      resultSchema: schema,
      parentTaskId: parentId.trim() || null,
      actor,
      followUp: buildFollowUp({
        enabled: followUpEnabled,
        taskType: followUpType,
        title: followUpTitle,
        payload: followUpPayload,
      }),
    })
    setTitle('')
    setPayload('')
    setSchema('')
    setAdvanced(false)
    setParentId('')
    setFollowUpEnabled(false)
    setFollowUpTitle('')
    setFollowUpPayload('')
    onClose()
  }

  const addTag = async () => {
    const name = newTag.trim().toUpperCase()
    if (!name) return
    try {
      const stored = await onAddCapabilityTag(name)
      setTaskType(stored)
      setNewTag('')
      setTagError(null)
      setAddingTag(false)
    } catch (err) {
      setTagError(err instanceof Error ? err.message : String(err))
    }
  }

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/35 backdrop-blur-sm" onClick={onClose}>
      <div
        className="max-h-[90vh] w-full max-w-lg overflow-y-auto rounded-[2rem] border border-white/15 bg-neutral-50/95 p-6 shadow-2xl dark:bg-neutral-900/95"
        onClick={(e) => e.stopPropagation()}
      >
        <h2 className="text-lg font-semibold">新建任务</h2>
        <p className="mt-1 text-sm text-neutral-500 dark:text-neutral-400">
          人工提交的任务与 agent 提交的走同一套契约与流水线。
        </p>
        <form className="mt-5 flex flex-col gap-3" onSubmit={submit}>
          <Field label="标题">
            <input
              aria-label="任务标题"
              value={title}
              onChange={(e) => setTitle(e.target.value)}
              placeholder="例如：分析 Q4 销售报告"
              required
              className="h-11 w-full rounded-xl border border-black/5 bg-white/70 px-4 text-sm outline-none focus:border-blue-400 dark:border-white/10 dark:bg-white/[0.06]"
            />
          </Field>
          <div className="grid grid-cols-2 gap-3">
            <Field label="任务类型">
              {capabilityTags.length === 0 ? (
                <input
                  aria-label="任务类型"
                  value={taskType}
                  onChange={(e) => setTaskType(e.target.value.toUpperCase())}
                  placeholder="如 CODING"
                  required
                  className="h-11 w-full rounded-xl border border-black/5 bg-white/70 px-4 text-sm outline-none focus:border-blue-400 dark:border-white/10 dark:bg-white/[0.06]"
                />
              ) : (
                <div className="relative">
                  <select
                    aria-label="任务类型"
                    value={taskType}
                    onChange={(e) => setTaskType(e.target.value)}
                    className="h-11 w-full appearance-none rounded-xl border border-black/5 bg-white/70 pl-4 pr-9 text-sm outline-none focus:border-blue-400 dark:border-white/10 dark:bg-white/[0.06]"
                  >
                    {capabilityTags.map((tag) => (
                      <option key={tag} value={tag}>{tag}</option>
                    ))}
                  </select>
                  <HugeiconsIcon
                    icon={ArrowDown01Icon}
                    className="pointer-events-none absolute right-3 top-1/2 size-4 -translate-y-1/2 opacity-55"
                  />
                </div>
              )}
              {addingTag ? (
                <div className="mt-1.5 flex items-center gap-2">
                  <input
                    aria-label="新增任务类型"
                    value={newTag}
                    onChange={(e) => setNewTag(e.target.value)}
                    onKeyDown={(e) => { if (e.key === 'Enter') { e.preventDefault(); void addTag() } }}
                    placeholder="如 SECURITY"
                    className="h-9 flex-1 rounded-lg border border-black/5 bg-white/70 px-3 text-xs outline-none focus:border-blue-400 dark:border-white/10 dark:bg-white/[0.06]"
                  />
                  <button
                    type="button"
                    onClick={() => void addTag()}
                    className="h-9 rounded-lg bg-blue-600 px-3 text-xs font-medium text-white"
                  >
                    添加
                  </button>
                  <button
                    type="button"
                    onClick={() => { setAddingTag(false); setTagError(null) }}
                    className="h-9 rounded-lg px-2 text-xs text-neutral-500"
                  >
                    取消
                  </button>
                </div>
              ) : (
                <button
                  type="button"
                  aria-label="新增任务类型"
                  onClick={() => setAddingTag(true)}
                  className="mt-1.5 inline-flex items-center gap-1 text-[11px] text-blue-600 hover:underline dark:text-blue-400"
                >
                  <HugeiconsIcon icon={Add01Icon} className="size-3" />
                  没有想要的类型？新增
                </button>
              )}
              {tagError && <span className="text-[11px] text-red-500">{tagError}</span>}
            </Field>
            <Field label="提交人">
              <input
                aria-label="提交人"
                value={actor}
                onChange={(e) => setActor(e.target.value)}
                className="h-11 w-full rounded-xl border border-black/5 bg-white/70 px-4 text-sm outline-none focus:border-blue-400 dark:border-white/10 dark:bg-white/[0.06]"
              />
            </Field>
          </div>
          <Field label="父任务 ID（可选，用于构建因果链）">
            <input
              aria-label="父任务 ID"
              value={parentId}
              onChange={(e) => setParentId(e.target.value)}
              placeholder="留空为根任务"
              className="h-11 w-full rounded-xl border border-black/5 bg-white/70 px-4 font-mono text-xs outline-none focus:border-blue-400 dark:border-white/10 dark:bg-white/[0.06]"
            />
          </Field>
          <Field
            label="任务说明（Prompt）"
            hint="直接写给 Agent 的自然语言说明，不需要 JSON 格式。"
          >
            <textarea
              aria-label="任务说明"
              value={payload}
              onChange={(e) => setPayload(e.target.value)}
              rows={5}
              placeholder="例如：在当前工作目录下创建 hello.txt，内容为一行文本 hello agent board；不要执行任何 git 命令。"
              className="w-full rounded-xl border border-black/5 bg-white/70 p-3 text-sm leading-relaxed outline-none focus:border-blue-400 dark:border-white/10 dark:bg-white/[0.06]"
            />
          </Field>
          <div className="rounded-2xl border border-black/5 bg-white/50 p-3 dark:border-white/10 dark:bg-white/[0.03]">
            <label className="flex items-center gap-2">
              <input
                type="checkbox"
                aria-label="完成后自动派生任务"
                checked={followUpEnabled}
                onChange={(e) => setFollowUpEnabled(e.target.checked)}
                className="size-4 rounded border-black/10 accent-blue-600"
              />
              <span className="text-sm font-medium">完成后自动派生任务</span>
            </label>
            <p className="mt-1 text-[11px] leading-relaxed text-neutral-400">
              本任务结果通过契约校验后，系统自动创建该类型的子任务并广播，由对应能力的 Agent 认领。
            </p>
            {followUpEnabled && (
              <div className="mt-3 flex flex-col gap-3">
                <Field label="派生任务类型">
                  {capabilityTags.length === 0 ? (
                    <input
                      aria-label="派生任务类型"
                      value={followUpType}
                      onChange={(e) => setFollowUpType(e.target.value.toUpperCase())}
                      placeholder="如 REVIEW"
                      className="h-11 w-full rounded-xl border border-black/5 bg-white/70 px-4 text-sm outline-none focus:border-blue-400 dark:border-white/10 dark:bg-white/[0.06]"
                    />
                  ) : (
                    <div className="relative">
                      <select
                        aria-label="派生任务类型"
                        value={followUpType}
                        onChange={(e) => setFollowUpType(e.target.value)}
                        className="h-11 w-full appearance-none rounded-xl border border-black/5 bg-white/70 pl-4 pr-9 text-sm outline-none focus:border-blue-400 dark:border-white/10 dark:bg-white/[0.06]"
                      >
                        {capabilityTags.map((tag) => (
                          <option key={tag} value={tag}>{tag}</option>
                        ))}
                      </select>
                      <HugeiconsIcon
                        icon={ArrowDown01Icon}
                        className="pointer-events-none absolute right-3 top-1/2 size-4 -translate-y-1/2 opacity-55"
                      />
                    </div>
                  )}
                </Field>
                <Field
                  label="派生任务标题（可选）"
                  hint={`留空则默认为「${defaultFollowUpTitle(title || '本任务', followUpType || '该类型')}」`}
                >
                  <input
                    aria-label="派生任务标题"
                    value={followUpTitle}
                    onChange={(e) => setFollowUpTitle(e.target.value)}
                    placeholder="例如：复核上游产出"
                    className="h-11 w-full rounded-xl border border-black/5 bg-white/70 px-4 text-sm outline-none focus:border-blue-400 dark:border-white/10 dark:bg-white/[0.06]"
                  />
                </Field>
                <Field
                  label="派生任务说明（可选）"
                  hint="留给下游 Agent 的自然语言说明；上游任务结果会自动拼进它的 Prompt。"
                >
                  <textarea
                    aria-label="派生任务说明"
                    value={followUpPayload}
                    onChange={(e) => setFollowUpPayload(e.target.value)}
                    rows={3}
                    placeholder="例如：检查上游产出是否满足任务要求，并给出结论。"
                    className="w-full rounded-xl border border-black/5 bg-white/70 p-3 text-sm leading-relaxed outline-none focus:border-blue-400 dark:border-white/10 dark:bg-white/[0.06]"
                  />
                </Field>
              </div>
            )}
          </div>
          <p className="text-[11px] leading-relaxed text-neutral-400">
            结果契约由执行 Agent 决定：优先按 Agent 上「任务类型 = {taskType || '该类型'}」的契约校验，
            其次是 Agent 默认契约；都没有则只要求结果是合法 JSON。
          </p>
          <button
            type="button"
            aria-label="展开高级选项"
            onClick={() => setAdvanced((prev) => !prev)}
            className="self-start text-xs font-medium text-blue-600 hover:underline dark:text-blue-400"
          >
            {advanced ? '收起高级选项' : '高级选项：为该任务单独指定结果契约'}
          </button>
          {advanced && (
            <Field
              label="任务级结果契约 Schema（可选，覆盖 Agent 契约）"
              hint="仅当这个任务需要比 Agent 自身契约更严格的输出要求时才填；留空即完全交给 Agent 决定。"
            >
              <textarea
                aria-label="结果契约"
                value={schema}
                onChange={(e) => setSchema(e.target.value)}
                rows={5}
                placeholder="留空表示使用执行 Agent 的契约"
                className="w-full rounded-xl border border-black/5 bg-white/70 p-3 font-mono text-xs outline-none focus:border-blue-400 dark:border-white/10 dark:bg-white/[0.06]"
              />
            </Field>
          )}
          <div className="mt-2 flex justify-end gap-2">
            <button
              type="button"
              onClick={onClose}
              className="h-11 rounded-xl px-5 text-sm font-medium text-neutral-600 hover:bg-black/5 dark:text-neutral-300 dark:hover:bg-white/10"
            >
              取消
            </button>
            <button
              type="submit"
              disabled={busy || !taskType || (followUpEnabled && !followUpType)}
              className="h-11 rounded-xl bg-blue-600 px-6 text-sm font-medium text-white shadow-lg shadow-blue-600/20 transition hover:bg-blue-700 disabled:opacity-50"
            >
              创建任务
            </button>
          </div>
        </form>
      </div>
    </div>
  )
}

function Field({ label, hint, children }: { label: string; hint?: string; children: React.ReactNode }) {
  return (
    <label className="flex flex-col gap-1.5">
      <span className="text-xs font-medium text-neutral-500 dark:text-neutral-400">{label}</span>
      {hint && <span className="text-[11px] leading-relaxed text-neutral-400">{hint}</span>}
      {children}
    </label>
  )
}
