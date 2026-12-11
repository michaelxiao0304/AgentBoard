import { useState } from 'react'

const DEFAULT_SCHEMA = `{
  "type": "object",
  "required": ["summary"],
  "properties": {
    "summary": { "type": "string" }
  }
}`

export function CreateTaskDialog({
  open,
  onClose,
  onCreate,
  busy,
  defaultParentId,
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
  }) => Promise<void>
  busy: boolean
  defaultParentId?: string | null
}) {
  const [title, setTitle] = useState('')
  const [taskType, setTaskType] = useState('RESEARCH')
  const [payload, setPayload] = useState('{}')
  const [schema, setSchema] = useState(DEFAULT_SCHEMA)
  const [parentId, setParentId] = useState(defaultParentId ?? '')
  const [actor, setActor] = useState('human')

  if (!open) return null

  const submit = async (event: React.FormEvent) => {
    event.preventDefault()
    await onCreate({
      title,
      taskType,
      payload,
      resultSchema: schema,
      parentTaskId: parentId.trim() || null,
      actor,
    })
    setTitle('')
    setPayload('{}')
    setSchema(DEFAULT_SCHEMA)
    setParentId('')
    onClose()
  }

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/35 backdrop-blur-sm" onClick={onClose}>
      <div
        className="w-full max-w-lg rounded-[2rem] border border-white/15 bg-neutral-50/95 p-6 shadow-2xl dark:bg-neutral-900/95"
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
              <input
                aria-label="任务类型"
                value={taskType}
                onChange={(e) => setTaskType(e.target.value)}
                required
                className="h-11 w-full rounded-xl border border-black/5 bg-white/70 px-4 text-sm outline-none focus:border-blue-400 dark:border-white/10 dark:bg-white/[0.06]"
              />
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
          <Field label="输入 Payload (JSON)">
            <textarea
              aria-label="输入 Payload"
              value={payload}
              onChange={(e) => setPayload(e.target.value)}
              rows={2}
              className="w-full rounded-xl border border-black/5 bg-white/70 p-3 font-mono text-xs outline-none focus:border-blue-400 dark:border-white/10 dark:bg-white/[0.06]"
            />
          </Field>
          <Field label="结果契约 Schema (JSON Schema)">
            <textarea
              aria-label="结果契约"
              value={schema}
              onChange={(e) => setSchema(e.target.value)}
              rows={5}
              className="w-full rounded-xl border border-black/5 bg-white/70 p-3 font-mono text-xs outline-none focus:border-blue-400 dark:border-white/10 dark:bg-white/[0.06]"
            />
          </Field>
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
              disabled={busy}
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

function Field({ label, children }: { label: string; children: React.ReactNode }) {
  return (
    <label className="flex flex-col gap-1.5">
      <span className="text-xs font-medium text-neutral-500 dark:text-neutral-400">{label}</span>
      {children}
    </label>
  )
}
