import { useEffect, useState } from 'react'
import { HugeiconsIcon } from '@hugeicons/react'
import { Cancel01Icon, CheckmarkCircle01Icon, GitBranchIcon, QuestionIcon, PlayIcon } from '@hugeicons/core-free-icons'
import { GlassButton, GlassTabs } from '@/components/liquid-glass'
import {
  GlassDialog,
  GlassDialogClose,
  GlassDialogContent,
  GlassDialogDescription,
  GlassDialogFooter,
  GlassDialogTitle,
  GlassDialogTrigger,
} from '@/components/liquid-glass/glass-dialog'
import { api } from '@/lib/api'
import type { Agent, AuditLog, Lineage, Task, TaskResult } from '@/types'
import { formatTime, prettyJson, taskStatusMeta } from '@/lib/display'

export function TaskDetail({
  task,
  agents,
  onClose,
  onAnswer,
  onTerminate,
  onAction,
  busy,
}: {
  task: Task
  agents: Agent[]
  onClose: () => void
  onAnswer: (answer: string) => Promise<void>
  onTerminate: (reason: string) => Promise<void>
  onAction: (action: 'start' | 'heartbeat' | 'submit', payload?: string) => Promise<void>
  busy: boolean
}) {
  const [tab, setTab] = useState('overview')
  const [lineage, setLineage] = useState<Lineage | null>(null)
  const [results, setResults] = useState<TaskResult[]>([])
  const [audit, setAudit] = useState<AuditLog[]>([])
  const [answer, setAnswer] = useState('')
  const [reason, setReason] = useState('')
  const [resultPayload, setResultPayload] = useState('{\n  "summary": ""\n}')
  const [agentToken, setAgentToken] = useState('')

  useEffect(() => {
    let alive = true
    api.lineage(task.id).then((d) => alive && setLineage(d)).catch(() => {})
    api.results(task.id).then((d) => alive && setResults(d)).catch(() => {})
    api.audit(task.id).then((d) => alive && setAudit(d)).catch(() => {})
    return () => { alive = false }
  }, [task.id])

  const meta = taskStatusMeta[task.status]
  const owner = agents.find((a) => a.id === task.ownerAgentId)

  return (
    <div className="fixed inset-0 z-40 flex justify-end bg-black/30 backdrop-blur-sm" onClick={onClose}>
      <aside
        className="flex h-full w-full max-w-xl flex-col border-l border-white/10 bg-neutral-50 shadow-2xl dark:bg-neutral-950"
        onClick={(e) => e.stopPropagation()}
      >
        <header className="flex items-start gap-3 border-b border-white/10 px-6 py-5">
          <div className="min-w-0 flex-1">
            <div className="flex items-center gap-2">
              <span className={`size-2 rounded-full ${meta.dot}`} />
              <span className={`rounded-md px-2 py-0.5 text-[11px] font-medium ${meta.chip}`}>{meta.label}</span>
              <span className="text-[11px] text-neutral-400">{task.taskType}</span>
            </div>
            <h2 className="mt-2 text-lg font-semibold leading-snug">{task.title}</h2>
            <p className="mt-1 font-mono text-[10px] text-neutral-400">ID {task.id}</p>
          </div>
          <GlassButton size="sm" className="!px-2" onClick={onClose} aria-label="关闭">
            <HugeiconsIcon icon={Cancel01Icon} />
          </GlassButton>
        </header>

        <div className="border-b border-white/10 px-6 py-3">
          <GlassTabs
            aria-label="任务详情"
            value={tab}
            onValueChange={setTab}
            options={[
              { value: 'overview', label: '概览' },
              { value: 'lineage', label: '血缘' },
              { value: 'results', label: '结果' },
              { value: 'audit', label: '审计' },
            ]}
          />
        </div>

        <div className="min-h-0 flex-1 overflow-auto px-6 py-5">
          {tab === 'overview' && (
            <div className="flex flex-col gap-5">
              <section>
                <h3 className="mb-2 text-xs font-semibold uppercase tracking-wide text-neutral-400">输入 Payload</h3>
                <pre className="overflow-auto rounded-xl border border-black/5 bg-white/70 p-3 text-xs dark:border-white/10 dark:bg-white/[0.05]">
                  {prettyJson(task.payload)}
                </pre>
              </section>
              <section>
                <h3 className="mb-2 text-xs font-semibold uppercase tracking-wide text-neutral-400">结果契约 Schema</h3>
                <pre className="overflow-auto rounded-xl border border-black/5 bg-white/70 p-3 text-xs dark:border-white/10 dark:bg-white/[0.05]">
                  {prettyJson(task.resultSchema)}
                </pre>
              </section>

              <section className="grid grid-cols-2 gap-3 text-xs">
                <Info label="认领 Agent" value={owner?.name ?? task.ownerAgentId ?? '—'} />
                <Info label="最近心跳" value={formatTime(task.heartbeatAt)} />
                <Info label="租约到期" value={formatTime(task.leaseExpiresAt)} />
                <Info label="版本" value={String(task.version)} />
              </section>

              {task.question && (
                <section className="rounded-xl border border-violet-400/30 bg-violet-500/5 p-4">
                  <h3 className="flex items-center gap-1.5 text-sm font-semibold text-violet-700 dark:text-violet-300">
                    <HugeiconsIcon icon={QuestionIcon} className="size-4" />
                    Agent 提问
                  </h3>
                  <p className="mt-2 text-sm">{task.question}</p>
                  {task.answer && (
                    <p className="mt-2 rounded-lg bg-white/60 p-2 text-xs dark:bg-white/5">
                      人工回复：{task.answer}
                    </p>
                  )}
                </section>
              )}

              <section className="flex flex-col gap-2 border-t border-white/10 pt-4">
                <h3 className="mb-1 text-xs font-semibold uppercase tracking-wide text-neutral-400">人工干预</h3>
                <div className="flex flex-wrap gap-2">
                  {(task.status === 'CLAIMED' || task.status === 'RUNNING') && (
                    <>
                      <GlassDialog>
                        <GlassDialogTrigger size="sm" icon={<HugeiconsIcon icon={PlayIcon} />} iconPosition="start">
                          开始执行
                        </GlassDialogTrigger>
                        <GlassDialogContent>
                          <GlassDialogTitle>开始执行任务</GlassDialogTitle>
                          <GlassDialogDescription>输入认领时返回的租约 token。</GlassDialogDescription>
                          <form method="dialog" className="flex flex-col gap-3" onSubmit={(e) => {
                            e.preventDefault()
                            onAction('start', agentToken)
                          }}>
                            <input
                              aria-label="租约 token"
                              placeholder="claim token"
                              value={agentToken}
                              onChange={(e) => setAgentToken(e.target.value)}
                              required
                              className="h-11 rounded-xl bg-current/8 px-4 font-mono text-xs outline-none"
                            />
                            <GlassDialogFooter>
                              <GlassDialogClose type="button">取消</GlassDialogClose>
                              <GlassDialogClose type="submit" variant="solid">开始</GlassDialogClose>
                            </GlassDialogFooter>
                          </form>
                        </GlassDialogContent>
                      </GlassDialog>

                      <GlassButton
                        size="sm"
                        icon={<HugeiconsIcon icon={CheckmarkCircle01Icon} />}
                        onClick={() => onAction('submit', resultPayload)}
                        disabled={busy || task.status !== 'RUNNING'}
                      >
                        提交结果
                      </GlassButton>

                      <GlassDialog>
                        <GlassDialogTrigger size="sm" icon={<HugeiconsIcon icon={Cancel01Icon} />} iconPosition="start">
                          终止任务
                        </GlassDialogTrigger>
                        <GlassDialogContent>
                          <GlassDialogTitle>终止这个任务？</GlassDialogTitle>
                          <GlassDialogDescription>终止会留下审计记录，执行不可恢复。</GlassDialogDescription>
                          <form method="dialog" className="flex flex-col gap-3" onSubmit={(e) => {
                            e.preventDefault()
                            onTerminate(reason)
                          }}>
                            <input
                              aria-label="终止原因"
                              placeholder="终止原因"
                              value={reason}
                              onChange={(e) => setReason(e.target.value)}
                              required
                              className="h-11 rounded-xl bg-current/8 px-4 text-sm outline-none"
                            />
                            <GlassDialogFooter>
                              <GlassDialogClose type="button">取消</GlassDialogClose>
                              <GlassDialogClose type="submit" variant="destructive">终止</GlassDialogClose>
                            </GlassDialogFooter>
                          </form>
                        </GlassDialogContent>
                      </GlassDialog>
                    </>
                  )}

                  {task.status === 'BLOCKED' && (
                    <GlassDialog>
                      <GlassDialogTrigger size="sm" icon={<HugeiconsIcon icon={QuestionIcon} />} iconPosition="start">
                        回答问题
                      </GlassDialogTrigger>
                      <GlassDialogContent>
                        <GlassDialogTitle>回答 Agent 提问</GlassDialogTitle>
                        <GlassDialogDescription>回复后任务从「待人工答复」恢复为「执行中」。</GlassDialogDescription>
                        <form method="dialog" className="flex flex-col gap-3" onSubmit={(e) => {
                          e.preventDefault()
                          onAnswer(answer)
                        }}>
                          <textarea
                            aria-label="回复内容"
                            placeholder="回复内容"
                            value={answer}
                            onChange={(e) => setAnswer(e.target.value)}
                            required
                            rows={3}
                            className="rounded-xl bg-current/8 px-4 py-3 text-sm outline-none"
                          />
                          <GlassDialogFooter>
                            <GlassDialogClose type="button">取消</GlassDialogClose>
                            <GlassDialogClose type="submit" variant="solid">回复</GlassDialogClose>
                          </GlassDialogFooter>
                        </form>
                      </GlassDialogContent>
                    </GlassDialog>
                  )}
                </div>

                {(task.status === 'CLAIMED' || task.status === 'RUNNING' || task.status === 'BLOCKED') && (
                  <div className="mt-2">
                    <label className="mb-1 block text-[11px] text-neutral-400">提交结果 Payload（须符合 Schema）</label>
                    <textarea
                      aria-label="结果 Payload"
                      value={resultPayload}
                      onChange={(e) => setResultPayload(e.target.value)}
                      rows={4}
                      className="w-full rounded-xl border border-black/5 bg-white/70 p-3 font-mono text-xs outline-none dark:border-white/10 dark:bg-white/[0.05]"
                    />
                  </div>
                )}
              </section>
            </div>
          )}

          {tab === 'lineage' && (
            <div className="flex flex-col gap-5">
              <section>
                <h3 className="mb-2 flex items-center gap-1.5 text-sm font-semibold">
                  <HugeiconsIcon icon={GitBranchIcon} className="size-4" /> 祖先链
                </h3>
                <Chain ids={lineage?.ancestors ?? []} empty="无父任务" />
              </section>
              <section>
                <h3 className="mb-2 flex items-center gap-1.5 text-sm font-semibold">
                  <HugeiconsIcon icon={GitBranchIcon} className="size-4" /> 后代链
                </h3>
                <Chain ids={lineage?.descendants ?? []} empty="无下游任务" />
              </section>
              <p className="rounded-xl border border-blue-400/20 bg-blue-500/5 p-3 text-xs text-neutral-600 dark:text-neutral-300">
                血缘在任务创建与改挂父节点时进行环检测；结果校验失败会沿后代链熔断，避免错误结果级联放大。
              </p>
            </div>
          )}

          {tab === 'results' && (
            <div className="flex flex-col gap-3">
              {results.length === 0 && <p className="text-sm text-neutral-400">尚无结果提交</p>}
              {results.map((r) => (
                <article key={r.id} className="rounded-xl border border-black/5 bg-white/70 p-3 dark:border-white/10 dark:bg-white/[0.05]">
                  <div className="flex items-center gap-2 text-xs">
                    <span className={`rounded-md px-2 py-0.5 ${
                      r.schemaValid
                        ? 'bg-emerald-500/10 text-emerald-600 dark:text-emerald-300'
                        : 'bg-rose-500/10 text-rose-600 dark:text-rose-300'
                    }`}>
                      {r.schemaValid ? '契约通过' : '契约失败'}
                    </span>
                    <span className="text-neutral-400">{formatTime(r.createdAt)}</span>
                  </div>
                  <pre className="mt-2 overflow-auto rounded-lg bg-black/5 p-2 text-xs dark:bg-black/20">{prettyJson(r.payload)}</pre>
                </article>
              ))}
            </div>
          )}

          {tab === 'audit' && (
            <div className="flex flex-col gap-2">
              {audit.length === 0 && <p className="text-sm text-neutral-400">无审计记录</p>}
              {audit.map((log) => (
                <div key={log.id} className="flex items-start gap-3 rounded-xl border border-black/5 bg-white/70 p-3 text-xs dark:border-white/10 dark:bg-white/[0.05]">
                  <span className="mt-0.5 rounded-md bg-blue-500/10 px-2 py-0.5 font-medium text-blue-600 dark:text-blue-300">
                    {log.action}
                  </span>
                  <div className="min-w-0 flex-1">
                    <p className="text-neutral-600 dark:text-neutral-300">
                      操作者 {log.actor}{log.detail ? ` · ${log.detail}` : ''}
                    </p>
                    <p className="mt-0.5 text-[10px] text-neutral-400">{formatTime(log.createdAt)}</p>
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>
      </aside>
    </div>
  )
}

function Info({ label, value }: { label: string; value: string }) {
  return (
    <div className="rounded-xl border border-black/5 bg-white/60 p-3 dark:border-white/10 dark:bg-white/[0.04]">
      <dt className="text-[11px] text-neutral-400">{label}</dt>
      <dd className="mt-1 truncate font-medium">{value}</dd>
    </div>
  )
}

function Chain({ ids, empty }: { ids: string[]; empty: string }) {
  if (ids.length === 0) return <p className="text-sm text-neutral-400">{empty}</p>
  return (
    <div className="flex flex-wrap items-center gap-2">
      {ids.map((id, i) => (
        <span key={id} className="flex items-center gap-2">
          {i > 0 && <span className="text-neutral-300">→</span>}
          <code className="rounded-md bg-black/5 px-2 py-1 text-xs dark:bg-white/10">{id.slice(0, 8)}</code>
        </span>
      ))}
    </div>
  )
}
