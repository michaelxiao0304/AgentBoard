import { useEffect, useState } from 'react'
import { HugeiconsIcon } from '@hugeicons/react'
import {
  ArrowRight01Icon,
  Cancel01Icon,
  CheckmarkCircle01Icon,
  Delete02Icon,
  GitBranchIcon,
  Message01Icon,
  QuestionIcon,
  PlayIcon,
  RefreshIcon,
  UserCheck01Icon,
} from '@hugeicons/core-free-icons'
import { GlassButton, GlassTabs } from '@/components/liquid-glass'
import { api } from '@/lib/api'
import type {
  Agent,
  AuditLog,
  CliMessage,
  ContractInfo,
  Lineage,
  Task,
  TaskResult,
  TaskStatus,
  TaskSummary,
} from '@/types'
import { formatTime, prettyJson, taskStatusMeta } from '@/lib/display'
import { parseFollowUp } from '@/lib/followUp'
import { PromptDialog } from '@/components/PromptDialog'
import { ConfirmDialog } from '@/components/ConfirmDialog'
import { SelectField } from '@/components/SelectField'

const DELETABLE: TaskStatus[] = ['PENDING', 'DONE', 'FAILED', 'TERMINATED']

const CONTRACT_SOURCE: Record<ContractInfo['source'], { label: string; chip: string }> = {
  TASK: {
    label: '任务级契约（覆盖 Agent）',
    chip: 'bg-blue-500/10 text-blue-600 dark:text-blue-300',
  },
  AGENT_TYPE: {
    label: `Agent 类型契约`,
    chip: 'bg-emerald-500/10 text-emerald-600 dark:text-emerald-300',
  },
  AGENT: {
    label: 'Agent 默认契约',
    chip: 'bg-amber-500/10 text-amber-600 dark:text-amber-300',
  },
  NONE: {
    label: '未配置',
    chip: 'bg-neutral-500/10 text-neutral-500 dark:text-neutral-400',
  },
}

export function TaskDetail({
  task,
  agents,
  onClose,
  onAnswer,
  onTerminate,
  onAction,
  onClaim,
  onDelete,
  onSelectTask,
  onBindSession,
  busy,
}: {
  task: Task
  agents: Agent[]
  onClose: () => void
  onAnswer: (answer: string) => Promise<void>
  onTerminate: (reason: string) => Promise<void>
  onAction: (action: 'start' | 'heartbeat' | 'submit', payload?: string) => Promise<void>
  onClaim: (agentId: string) => Promise<string | undefined>
  onDelete: () => Promise<void>
  onSelectTask: (taskId: string) => void
  onBindSession: (conversationId: string) => Promise<void>
  busy: boolean
}) {
  const [tab, setTab] = useState('overview')
  const [lineage, setLineage] = useState<Lineage | null>(null)
  const [results, setResults] = useState<TaskResult[]>([])
  const [audit, setAudit] = useState<AuditLog[]>([])
  const [contract, setContract] = useState<ContractInfo | null>(null)
  const [messages, setMessages] = useState<CliMessage[] | null>(null)
  const [messagesError, setMessagesError] = useState<string | null>(null)
  const [loadingMessages, setLoadingMessages] = useState(false)
  const [answer, setAnswer] = useState('')
  const [reason, setReason] = useState('')
  const [resultPayload, setResultPayload] = useState('{\n  "summary": ""\n}')
  const [agentToken, setAgentToken] = useState('')
  const [claimAgentId, setClaimAgentId] = useState('')
  const [manualConversation, setManualConversation] = useState('')

  const claimable = agents.filter((a) => a.status === 'ONLINE' || a.status === 'BUSY')
  const canDelete = DELETABLE.includes(task.status)
  const descendantCount = lineage?.descendants.length ?? 0
  const canBindSession = !task.conversationId && Boolean(task.claimToken) && Boolean(task.ownerAgentId)
  const nodesById = new Map((lineage?.nodes ?? []).map((node) => [node.id, node]))
  const contractSource = contract ? CONTRACT_SOURCE[contract.source] : null
  const effectiveSchema = contract?.schema ?? task.resultSchema
  const followUp = parseFollowUp(task.followUp)

  useEffect(() => {
    let alive = true
    setMessages(null)
    setMessagesError(null)
    api.lineage(task.id).then((d) => alive && setLineage(d)).catch(() => {})
    api.results(task.id).then((d) => alive && setResults(d)).catch(() => {})
    api.audit(task.id).then((d) => alive && setAudit(d)).catch(() => {})
    api.contract(task.id).then((d) => alive && setContract(d)).catch(() => {})
    return () => { alive = false }
  }, [task.id])

  useEffect(() => {
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key !== 'Escape') return
      if (document.querySelector('[role=dialog]')) return
      onClose()
    }
    window.addEventListener('keydown', onKeyDown)
    return () => window.removeEventListener('keydown', onKeyDown)
  }, [onClose])

  const loadMessages = async () => {
    if (!task.ownerAgentId || !task.conversationId) return
    setLoadingMessages(true)
    setMessagesError(null)
    try {
      setMessages(await api.cliMessages(task.ownerAgentId, task.conversationId))
    } catch (error) {
      setMessagesError(error instanceof Error ? error.message : String(error))
    } finally {
      setLoadingMessages(false)
    }
  }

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
              { value: 'session', label: '会话' },
              { value: 'audit', label: '审计' },
            ]}
          />
        </div>

        <div className="min-h-0 flex-1 overflow-auto px-6 py-5">
          {tab === 'overview' && (
            <div className="flex flex-col gap-5">
              <section>
                <h3 className="mb-2 text-xs font-semibold uppercase tracking-wide text-neutral-400">任务说明（Prompt）</h3>
                {task.payload && task.payload.trim() ? (
                  <p className="whitespace-pre-wrap break-words rounded-xl border border-black/5 bg-white/70 p-3 text-xs leading-relaxed dark:border-white/10 dark:bg-white/[0.05]">
                    {task.payload}
                  </p>
                ) : (
                  <p className="rounded-xl border border-dashed border-black/10 p-3 text-xs text-neutral-400 dark:border-white/10">
                    未填写任务说明
                  </p>
                )}
              </section>

              <section>
                <h3 className="mb-2 text-xs font-semibold uppercase tracking-wide text-neutral-400">完成后自动派生</h3>
                {followUp ? (
                  <div className="rounded-xl border border-black/5 bg-white/70 p-3 text-xs leading-relaxed dark:border-white/10 dark:bg-white/[0.05]">
                    <p>
                      本任务结果通过契约校验后，自动创建类型为
                      <span className="mx-1 rounded bg-blue-500/10 px-1.5 py-0.5 font-mono text-[11px] text-blue-600 dark:text-blue-400">
                        {followUp.taskType}
                      </span>
                      的子任务并广播。
                    </p>
                    <p className="mt-1 text-neutral-500 dark:text-neutral-400">
                      子任务标题：{followUp.title ?? `${task.title} · ${followUp.taskType}`}
                    </p>
                    {followUp.payload && (
                      <p className="mt-1 whitespace-pre-wrap break-words text-neutral-500 dark:text-neutral-400">
                        子任务说明：{followUp.payload}
                      </p>
                    )}
                  </div>
                ) : (
                  <p className="rounded-xl border border-dashed border-black/10 p-3 text-xs text-neutral-400 dark:border-white/10">
                    未配置派生：任务完成后不会自动创建下游任务。
                  </p>
                )}
              </section>

              <section>
                <div className="mb-2 flex items-center justify-between gap-2">
                  <h3 className="text-xs font-semibold uppercase tracking-wide text-neutral-400">结果契约 Schema</h3>
                  {contractSource && (
                    <span className={`rounded-md px-2 py-0.5 text-[10px] font-medium ${contractSource.chip}`}>
                      {contractSource.label}
                    </span>
                  )}
                </div>
                <p className="mb-2 text-[11px] leading-relaxed text-neutral-500 dark:text-neutral-400">
                  结果契约决定 Agent 提交结果时怎么校验：通过则任务置为「已完成」，下游任务才允许认领；
                  失败则任务置为「校验失败」，并沿血缘链终止所有下游，避免错误结果级联放大。
                  契约由执行 Agent 决定：优先按 Agent 上「任务类型 = {task.taskType}」的契约，
                  其次是 Agent 默认契约；任务级契约仅在需要更严格要求时覆盖；都没有则只要求结果是合法 JSON。
                </p>
                {effectiveSchema ? (
                  <pre className="overflow-auto rounded-xl border border-black/5 bg-white/70 p-3 text-xs dark:border-white/10 dark:bg-white/[0.05]">
                    {prettyJson(effectiveSchema)}
                  </pre>
                ) : (
                  <p className="rounded-xl border border-dashed border-black/10 p-3 text-xs text-neutral-400 dark:border-white/10">
                    未配置结果契约：仅校验结果是否为合法 JSON，不做字段约束。
                  </p>
                )}
              </section>

              <section className="grid grid-cols-2 gap-3 text-xs">
                <Info label="认领 Agent" value={owner?.name ?? task.ownerAgentId ?? '—'} />
                <Info label="最近心跳" value={formatTime(task.heartbeatAt)} />
                <Info label="租约到期" value={formatTime(task.leaseExpiresAt)} />
                <Info label="版本" value={String(task.version)} />
                <Info label="会话 ID" value={task.conversationId ?? '—'} mono />
                <Info label="Session ID" value={task.sessionId ?? '—'} mono />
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
                      <PromptDialog
                        triggerIcon={PlayIcon}
                        triggerText="开始执行"
                        title="开始执行任务"
                        description="输入认领时返回的租约 token。"
                        fieldLabel="租约 token"
                        fieldPlaceholder="claim token"
                        value={agentToken}
                        onChange={setAgentToken}
                        submitText="开始"
                        onSubmit={() => onAction('start', agentToken)}
                      />

                      <GlassButton
                        size="sm"
                        icon={<HugeiconsIcon icon={CheckmarkCircle01Icon} />}
                        onClick={() => onAction('submit', resultPayload)}
                        disabled={busy || task.status !== 'RUNNING'}
                      >
                        提交结果
                      </GlassButton>

                      <PromptDialog
                        triggerIcon={Cancel01Icon}
                        triggerText="终止任务"
                        title="终止这个任务？"
                        description="终止会留下审计记录，执行不可恢复。"
                        fieldLabel="终止原因"
                        fieldPlaceholder="终止原因"
                        value={reason}
                        onChange={setReason}
                        submitText="终止"
                        destructive
                        onSubmit={() => onTerminate(reason)}
                      />
                    </>
                  )}

                  {task.status === 'BLOCKED' && (
                    <PromptDialog
                      triggerIcon={QuestionIcon}
                      triggerText="回答问题"
                      title="回答 Agent 提问"
                      description="回复后任务从「待人工答复」恢复为「执行中」。"
                      fieldLabel="回复内容"
                      fieldPlaceholder="回复内容"
                      value={answer}
                      onChange={setAnswer}
                      submitText="回复"
                      multiline
                      onSubmit={() => onAnswer(answer)}
                    />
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

              <section className="flex flex-col gap-2 border-t border-white/10 pt-4">
                <h3 className="mb-1 text-xs font-semibold uppercase tracking-wide text-neutral-400">任务操作</h3>

                {task.status === 'PENDING' && (
                  <div className="flex flex-col gap-2">
                    <label className="text-[11px] text-neutral-400">指派给已上岗的 Agent</label>
                    <div className="flex items-center gap-2">
                      <SelectField
                        aria-label="认领 Agent"
                        className="flex-1"
                        value={claimAgentId}
                        onChange={(e) => setClaimAgentId(e.target.value)}
                      >
                        <option value="">选择 Agent</option>
                        {claimable.map((a) => (
                          <option key={a.id} value={a.id}>
                            {a.name}（{a.status}）
                          </option>
                        ))}
                      </SelectField>
                      <GlassButton
                        size="sm"
                        icon={<HugeiconsIcon icon={UserCheck01Icon} />}
                        disabled={busy || !claimAgentId}
                        onClick={async () => {
                          const token = await onClaim(claimAgentId)
                          if (token) setAgentToken(token)
                        }}
                      >
                        认领
                      </GlassButton>
                    </div>
                    {claimable.length === 0 && (
                      <p className="text-[11px] text-amber-600 dark:text-amber-300">
                        当前没有已上岗的 Agent，请先到「智能体」页面上岗。
                      </p>
                    )}
                    {task.parentTaskId && (
                      <p className="text-[11px] text-neutral-400">
                        该任务有上游依赖，父任务结果通过契约校验后才能认领。
                      </p>
                    )}
                  </div>
                )}

                {canDelete && (
                  <div className="flex flex-wrap gap-2">
                    <ConfirmDialog
                      triggerIcon={Delete02Icon}
                      triggerText="删除任务"
                      title="删除这个任务？"
                      description={
                        descendantCount > 0
                          ? `将连同 ${descendantCount} 个下游任务及其结果一并删除，操作不可恢复。`
                          : '任务及其已提交的结果将被移除，审计记录保留；操作不可恢复。'
                      }
                      submitText="删除"
                      destructive
                      disabled={busy}
                      onSubmit={() => void onDelete()}
                    />
                  </div>
                )}

                {!canDelete && task.status !== 'PENDING' && (
                  <p className="text-[11px] text-neutral-400">
                    任务处于运行态，需先终止后才能删除。
                  </p>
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
                <Chain ids={lineage?.ancestors ?? []} nodes={nodesById} empty="无父任务" onSelect={onSelectTask} />
              </section>
              <section>
                <h3 className="mb-2 flex items-center gap-1.5 text-sm font-semibold">
                  <HugeiconsIcon icon={GitBranchIcon} className="size-4" /> 当前任务
                </h3>
                <div className="rounded-xl border border-blue-400/40 bg-blue-500/5 px-3 py-2">
                  <p className="truncate text-xs font-medium">{task.title}</p>
                  <p className="mt-0.5 font-mono text-[10px] text-neutral-400">
                    {task.id.slice(0, 8)} · {task.taskType} · {meta.label}
                  </p>
                </div>
              </section>
              <section>
                <h3 className="mb-2 flex items-center gap-1.5 text-sm font-semibold">
                  <HugeiconsIcon icon={GitBranchIcon} className="size-4" /> 后代链
                </h3>
                <Chain ids={lineage?.descendants ?? []} nodes={nodesById} empty="无下游任务" onSelect={onSelectTask} />
              </section>
              <p className="rounded-xl border border-blue-400/20 bg-blue-500/5 p-3 text-xs text-neutral-600 dark:text-neutral-300">
                点击任一节点可打开对应任务详情，查看它的执行状态、结果与审计。血缘在任务创建与改挂父节点时进行环检测；
                结果校验失败会沿后代链熔断，避免错误结果级联放大。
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

          {tab === 'session' && (
            <div className="flex flex-col gap-4">
              <section>
                <h3 className="mb-2 flex items-center gap-1.5 text-sm font-semibold">
                  <HugeiconsIcon icon={Message01Icon} className="size-4" /> CLI 会话
                </h3>
                {task.conversationId ? (
                  <div className="grid grid-cols-1 gap-2 text-xs">
                    <Info label="Conversation ID" value={task.conversationId} mono />
                    <Info label="Session ID" value={task.sessionId ?? '—'} mono />
                    <Info label="执行 Agent" value={owner?.name ?? task.ownerAgentId ?? '—'} />
                  </div>
                ) : (
                  <p className="rounded-xl border border-dashed border-black/10 p-3 text-xs text-neutral-400 dark:border-white/10">
                    该任务尚未绑定 CLI 会话。agent worker 投递任务后会自动回写会话 ID；
                    手工在外部终端跑的会话，可用下方入口补录。
                  </p>
                )}
              </section>

              {canBindSession && (
                <section>
                  <PromptDialog
                    triggerIcon={Message01Icon}
                    triggerText="补录会话 ID"
                    title="补录 CLI 会话 ID"
                    description="填写该任务在 CLI 侧的真实 conversationId，便于回看完整对话。"
                    fieldLabel="Conversation ID"
                    fieldPlaceholder="例如 78bdec18-4a33-4f02-acd7-a2d9c9669868"
                    value={manualConversation}
                    onChange={setManualConversation}
                    submitText="绑定"
                    disabled={busy}
                    onSubmit={() => void onBindSession(manualConversation.trim())}
                  />
                </section>
              )}

              {task.conversationId && task.ownerAgentId && (
                <section className="flex flex-col gap-2">
                  <GlassButton
                    size="sm"
                    icon={<HugeiconsIcon icon={RefreshIcon} />}
                    onClick={() => void loadMessages()}
                    disabled={loadingMessages}
                  >
                    {loadingMessages ? '加载中…' : '拉取会话对话'}
                  </GlassButton>
                  {messagesError && (
                    <p className="rounded-xl bg-rose-500/10 p-2 text-xs text-rose-600 dark:text-rose-300">
                      拉取失败：{messagesError}
                    </p>
                  )}
                  {messages && messages.length === 0 && (
                    <p className="text-xs text-neutral-400">该会话暂无消息</p>
                  )}
                  {messages && messages.length > 0 && (
                    <p className="text-[11px] text-neutral-400">{describeMessages(messages)}</p>
                  )}
                  {messages?.map((message, index) => (
                    <MessageCard key={message.id ?? index} message={message} />
                  ))}
                </section>
              )}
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

function Info({ label, value, mono = false }: { label: string; value: string; mono?: boolean }) {
  return (
    <div className="rounded-xl border border-black/5 bg-white/60 p-3 dark:border-white/10 dark:bg-white/[0.04]">
      <dt className="text-[11px] text-neutral-400">{label}</dt>
      <dd className={`mt-1 truncate font-medium ${mono ? 'font-mono text-[11px]' : ''}`} title={value}>
        {value}
      </dd>
    </div>
  )
}

function Chain({
  ids,
  nodes,
  empty,
  onSelect,
}: {
  ids: string[]
  nodes: Map<string, TaskSummary>
  empty: string
  onSelect: (taskId: string) => void
}) {
  if (ids.length === 0) return <p className="text-sm text-neutral-400">{empty}</p>
  return (
    <div className="flex flex-col gap-2">
      {ids.map((id) => {
        const node = nodes.get(id)
        const meta = node ? taskStatusMeta[node.status] : null
        return (
          <button
            key={id}
            type="button"
            onClick={() => onSelect(id)}
            className="group flex w-full items-center gap-2 rounded-xl border border-black/5 bg-white/70 px-3 py-2 text-left transition hover:border-blue-400 hover:bg-blue-500/5 dark:border-white/10 dark:bg-white/[0.05]"
          >
            <span className={`size-2 shrink-0 rounded-full ${meta?.dot ?? 'bg-neutral-400'}`} />
            <span className="min-w-0 flex-1">
              <span className="block truncate text-xs font-medium">{node?.title ?? '（任务已不存在）'}</span>
              <span className="block truncate font-mono text-[10px] text-neutral-400">
                {id.slice(0, 8)} · {node?.taskType ?? '—'} · {meta?.label ?? '—'}
              </span>
            </span>
            <HugeiconsIcon
              icon={ArrowRight01Icon}
              className="size-3.5 shrink-0 text-neutral-400 opacity-0 transition group-hover:opacity-100"
            />
          </button>
        )
      })}
    </div>
  )
}

function parseCustomData(raw: string | null): Record<string, unknown> | null {
  if (!raw) return null
  try {
    const parsed = JSON.parse(raw)
    return parsed && typeof parsed === 'object' ? (parsed as Record<string, unknown>) : null
  } catch {
    return null
  }
}

function describeMessages(messages: CliMessage[]): string {
  const replies = messages.filter((m) => m.content && m.content.trim()).length
  const tools = messages.filter((m) => m.role === 'tool').length
  const reasoning = messages.filter((m) => !m.content?.trim() && m.reasoning).length
  const system = messages.filter((m) => m.customType).length
  const parts = [`共 ${messages.length} 条消息`]
  if (replies) parts.push(`${replies} 条正文`)
  if (tools) parts.push(`${tools} 条工具调用`)
  if (reasoning) parts.push(`${reasoning} 条思考过程`)
  if (system) parts.push(`${system} 条系统记录`)
  return parts.join(' · ')
}

function MessageCard({ message }: { message: CliMessage }) {
  const [showReasoning, setShowReasoning] = useState(false)
  const data = parseCustomData(message.customData)
  const isTool = message.role === 'tool'
  const files = Array.isArray(data?.files)
    ? (data?.files as { path?: string; status?: string; size?: number }[])
    : []
  const durationMs = typeof data?.durationMs === 'number' ? data.durationMs : null

  const title = isTool
    ? `工具调用 · ${message.toolName ?? '未知工具'}`
    : message.customType === 'artifact_round_summary'
      ? '本轮产物汇总'
      : message.customType === 'agent_duration'
        ? '执行耗时'
        : (message.role ?? 'unknown')

  const chipClass = isTool
    ? 'bg-violet-500/10 text-violet-600 dark:text-violet-300'
    : message.customType
      ? 'bg-blue-500/10 text-blue-600 dark:text-blue-300'
      : message.role === 'assistant'
        ? 'bg-emerald-500/10 text-emerald-600 dark:text-emerald-300'
        : 'bg-neutral-500/10 text-neutral-500 dark:text-neutral-400'

  const hasBody = Boolean(
    message.content?.trim() || message.reasoning || message.toolResult || files.length || durationMs !== null,
  )

  return (
    <article className="rounded-xl border border-black/5 bg-white/70 p-3 text-xs dark:border-white/10 dark:bg-white/[0.05]">
      <div className="flex items-center gap-2">
        <span className={`rounded-md px-2 py-0.5 text-[10px] font-medium ${chipClass}`}>{title}</span>
        {isTool && message.toolStatus && (
          <span
            className={`rounded-md px-2 py-0.5 text-[10px] ${
              message.toolStatus === 'error'
                ? 'bg-rose-500/10 text-rose-600 dark:text-rose-300'
                : 'bg-emerald-500/10 text-emerald-600 dark:text-emerald-300'
            }`}
          >
            {message.toolStatus}
          </span>
        )}
        {message.finished && <span className="text-[10px] text-neutral-400">已完成</span>}
      </div>

      {message.content?.trim() && (
        <p className="mt-2 whitespace-pre-wrap break-words leading-relaxed">{message.content}</p>
      )}

      {files.length > 0 && (
        <ul className="mt-2 flex flex-col gap-1">
          {files.map((file, index) => (
            <li key={index} className="break-all font-mono text-[11px] text-neutral-600 dark:text-neutral-300">
              {file.path ?? '—'} · {file.status === 'A' ? '新增' : (file.status ?? '—')}
              {typeof file.size === 'number' ? ` · ${file.size} B` : ''}
            </li>
          ))}
        </ul>
      )}

      {durationMs !== null && (
        <p className="mt-2 text-neutral-600 dark:text-neutral-300">{(durationMs / 1000).toFixed(1)} 秒</p>
      )}

      {message.toolResult && (
        <pre className="mt-2 overflow-auto rounded-lg bg-black/5 p-2 text-[11px] dark:bg-black/20">
          {message.toolResult}
        </pre>
      )}

      {message.reasoning && (
        <div className="mt-2">
          <button
            type="button"
            onClick={() => setShowReasoning((value) => !value)}
            className="text-[11px] text-blue-600 hover:underline dark:text-blue-300"
          >
            {showReasoning ? '收起思考过程' : '展开思考过程'}
          </button>
          {showReasoning && (
            <p className="mt-1 max-h-60 overflow-auto whitespace-pre-wrap break-words rounded-lg bg-black/5 p-2 text-[11px] leading-relaxed text-neutral-600 dark:bg-black/20 dark:text-neutral-300">
              {message.reasoning}
            </p>
          )}
        </div>
      )}

      {!hasBody && <p className="mt-2 text-neutral-400">（无文本内容）</p>}
    </article>
  )
}
