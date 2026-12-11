import { useState } from 'react'
import { HugeiconsIcon } from '@hugeicons/react'
import {
  Add01Icon,
  Edit01Icon,
  RefreshIcon,
  Search01Icon,
  Wifi01Icon,
  ToggleOnIcon,
  ToggleOffIcon,
  CheckmarkCircle01Icon,
  CommandLineIcon,
} from '@hugeicons/core-free-icons'
import { GlassButton } from '@/components/liquid-glass'
import {
  GlassDialog,
  GlassDialogClose,
  GlassDialogContent,
  GlassDialogDescription,
  GlassDialogFooter,
  GlassDialogTitle,
  GlassDialogTrigger,
} from '@/components/liquid-glass/glass-dialog'
import type { Agent, CliProtocol, DiscoveredAgent } from '@/types'
import { agentStatusMeta, formatTime } from '@/lib/display'
import { SelectField } from '@/components/SelectField'

const CLI_TYPES = ['CLAUDE_CODE', 'CODEX', 'ANTIGRAVITY', 'ZCODE', 'GEMINI', 'CURSOR', 'CATDESK', 'OTHER']

interface AgentForm {
  name: string
  cliType: string
  description: string
  capabilities: string
  messageContract: string
  systemPrompt: string
  workingDirectory: string
}

const EMPTY_FORM: AgentForm = {
  name: '',
  cliType: 'CLAUDE_CODE',
  description: '',
  capabilities: '',
  messageContract: '',
  systemPrompt: '',
  workingDirectory: '',
}

export function AgentPanel({
  agents,
  cliProtocols,
  onRegister,
  onUpdate,
  onDiscover,
  onAdopt,
  onOnline,
  onOffline,
  onHeartbeat,
  busy,
}: {
  agents: Agent[]
  cliProtocols: Record<string, CliProtocol>
  onRegister: (body: AgentForm) => Promise<void>
  onUpdate: (id: string, body: AgentForm) => Promise<void>
  onDiscover: () => Promise<DiscoveredAgent[]>
  onAdopt: (command: string) => Promise<void>
  onOnline: (id: string) => Promise<void>
  onOffline: (id: string) => Promise<void>
  onHeartbeat: (id: string) => Promise<void>
  busy: boolean
}) {
  const [form, setForm] = useState<AgentForm>(EMPTY_FORM)
  const [editing, setEditing] = useState<Agent | null>(null)
  const [discovered, setDiscovered] = useState<DiscoveredAgent[]>([])
  const [scanned, setScanned] = useState(false)

  const set = (key: keyof AgentForm, value: string) =>
    setForm((prev) => ({ ...prev, [key]: value }))

  const openCreate = () => {
    setForm(EMPTY_FORM)
  }

  const openEdit = (agent: Agent) => {
    setEditing(agent)
    setForm({
      name: agent.name,
      cliType: agent.cliType,
      description: agent.description ?? '',
      capabilities: agent.capabilities ?? '',
      messageContract: agent.messageContract ?? '',
      systemPrompt: agent.systemPrompt ?? '',
      workingDirectory: agent.workingDirectory ?? '',
    })
  }

  const scan = async () => {
    const result = await onDiscover()
    setDiscovered(result)
    setScanned(true)
  }

  const detectedCount = discovered.filter((d) => d.detected).length

  return (
    <div className="flex min-h-0 flex-col gap-4">
      <div className="flex items-center justify-between gap-3">
        <div>
          <h2 className="text-xl font-semibold tracking-tight">智能体治理</h2>
          <p className="mt-0.5 text-sm text-neutral-500 dark:text-neutral-400">
            扫描本机 CLI 智能体、上岗/下岗与消息契约配置 · 共 {agents.length} 个已添加到看板
          </p>
        </div>
        <div className="flex gap-2">
          <GlassButton
            icon={<HugeiconsIcon icon={Search01Icon} />}
            iconPosition="start"
            onClick={() => void scan()}
            disabled={busy}
          >
            扫描本机
          </GlassButton>
          <GlassDialog>
            <GlassDialogTrigger
              material="tinted"
              className="bg-blue-600 text-white"
              icon={<HugeiconsIcon icon={Add01Icon} />}
              iconPosition="start"
              onClick={openCreate}
            >
              手动注册
            </GlassDialogTrigger>
            <GlassDialogContent>
              <GlassDialogTitle>手动注册智能体</GlassDialogTitle>
              <GlassDialogDescription>
                扫描未发现时也可手动添加；注册后处于「已发现」，需上岗才能领取任务。
              </GlassDialogDescription>
              <form
                method="dialog"
                className="flex flex-col gap-3"
                onSubmit={async (event) => {
                  event.preventDefault()
                  await onRegister(form)
                }}
              >
                <input
                  aria-label="智能体名称"
                  placeholder="名称，如 Research PA"
                  value={form.name}
                  onChange={(e) => set('name', e.target.value)}
                  required
                  autoComplete="off"
                  className="h-11 rounded-xl bg-current/8 px-4 text-sm outline-none placeholder:opacity-50 focus-visible:outline-2 focus-visible:outline-[#3291FF]"
                />
                <SelectField
                  aria-label="CLI 类型"
                  value={form.cliType}
                  onChange={(e) => set('cliType', e.target.value)}
                >
                  {CLI_TYPES.map((t) => (
                    <option key={t} value={t}>{t}</option>
                  ))}
                </SelectField>
                <input
                  aria-label="能力描述"
                  placeholder="能力描述"
                  value={form.description}
                  onChange={(e) => set('description', e.target.value)}
                  className="h-11 rounded-xl bg-current/8 px-4 text-sm outline-none placeholder:opacity-50"
                />
                <input
                  aria-label="能力标签"
                  placeholder='能力标签，如 ["RESEARCH","WRITING"]'
                  value={form.capabilities}
                  onChange={(e) => set('capabilities', e.target.value)}
                  className="h-11 rounded-xl bg-current/8 px-4 text-sm outline-none placeholder:opacity-50"
                />
                <input
                  aria-label="消息契约"
                  placeholder='消息契约 JSON，如 {"format":"json"}'
                  value={form.messageContract}
                  onChange={(e) => set('messageContract', e.target.value)}
                  className="h-11 rounded-xl bg-current/8 px-4 text-sm outline-none placeholder:opacity-50"
                />
                <input
                  aria-label="默认工作目录"
                  placeholder="默认工作目录，如 /Users/xiaobin/.catpaw/desk_default_workspace"
                  value={form.workingDirectory}
                  onChange={(e) => set('workingDirectory', e.target.value)}
                  className="h-11 rounded-xl bg-current/8 px-4 font-mono text-xs outline-none placeholder:opacity-50"
                />
                <textarea
                  aria-label="System Prompt"
                  placeholder="System Prompt：定义该 agent 的角色与输出约束"
                  value={form.systemPrompt}
                  onChange={(e) => set('systemPrompt', e.target.value)}
                  rows={3}
                  className="rounded-xl bg-current/8 px-4 py-3 text-sm outline-none placeholder:opacity-50"
                />
                <GlassDialogFooter>
                  <GlassDialogClose type="button">取消</GlassDialogClose>
                  <GlassDialogClose type="submit" variant="solid" disabled={busy}>
                    注册
                  </GlassDialogClose>
                </GlassDialogFooter>
              </form>
            </GlassDialogContent>
          </GlassDialog>
        </div>
      </div>

      {scanned && (
        <section className="rounded-2xl border border-white/10 bg-white/5 p-4 dark:bg-white/[0.04]">
          <div className="mb-3 flex items-center justify-between gap-2">
            <h3 className="text-sm font-semibold">
              本机扫描结果 · 检测到 {detectedCount} 个 CLI 智能体
            </h3>
            <GlassButton
              size="sm"
              icon={<HugeiconsIcon icon={RefreshIcon} />}
              className="!px-2"
              onClick={() => void scan()}
              disabled={busy}
              aria-label="重新扫描"
            />
          </div>
          <div className="grid grid-cols-1 gap-2 md:grid-cols-2 xl:grid-cols-3">
            {discovered.map((item) => (
              <div
                key={item.command}
                className="flex flex-col gap-2 rounded-xl border border-black/5 bg-white/60 p-3 dark:border-white/10 dark:bg-white/[0.05]"
              >
                <div className="flex items-center gap-2">
                  <span className={`size-2 shrink-0 rounded-full ${item.detected ? 'bg-emerald-500' : 'bg-neutral-400'}`} />
                  <span className="text-sm font-medium">{item.displayName}</span>
                  {item.registered && (
                    <span className="ml-auto flex items-center gap-1 rounded-md bg-blue-500/10 px-1.5 py-0.5 text-[10px] text-blue-600 dark:text-blue-300">
                      <HugeiconsIcon icon={CheckmarkCircle01Icon} className="size-3" />
                      已添加
                    </span>
                  )}
                </div>
                <p className="text-[11px] text-neutral-500 dark:text-neutral-400">
                  {item.cliType} · 命令 <code className="rounded bg-black/5 px-1 dark:bg-white/10">{item.command}</code>
                </p>
                {item.detected ? (
                  <p className="truncate text-[10px] text-neutral-400" title={item.path ?? ''}>
                    {item.path}
                    {item.version ? ` · ${item.version}` : ''}
                  </p>
                ) : (
                  <p className="text-[10px] text-neutral-400">未在 PATH 中检测到</p>
                )}
                <p className="truncate font-mono text-[10px] text-neutral-400" title={item.defaultWorkingDirectory}>
                  工作目录 {item.defaultWorkingDirectory}
                </p>
                <GlassButton
                  size="sm"
                  icon={<HugeiconsIcon icon={Add01Icon} />}
                  disabled={!item.detected || item.registered || busy}
                  onClick={() => void onAdopt(item.command)}
                >
                  {item.registered ? '已在看板' : '添加到看板'}
                </GlassButton>
              </div>
            ))}
          </div>
        </section>
      )}

      <div className="grid min-h-0 flex-1 grid-cols-1 gap-3 overflow-auto md:grid-cols-2 xl:grid-cols-3">
        {agents.length === 0 && (
          <p className="col-span-full rounded-2xl border border-dashed border-white/15 py-16 text-center text-sm text-neutral-400">
            尚无智能体，点击「扫描本机」发现 CLI agent，或「手动注册」添加
          </p>
        )}
        {agents.map((agent) => {
          const meta = agentStatusMeta[agent.status]
          const cliProtocol = agent.cliCommand ? cliProtocols[agent.cliCommand] ?? null : null
          return (
            <article
              key={agent.id}
              className="flex flex-col rounded-2xl border border-white/10 bg-white/5 p-4 dark:bg-white/[0.04]"
            >
              <div className="flex items-start gap-2">
                <span className={`mt-1.5 size-2.5 shrink-0 rounded-full ${meta.dot}`} />
                <div className="min-w-0 flex-1">
                  <h3 className="truncate text-sm font-semibold">{agent.name}</h3>
                  <p className="mt-0.5 text-xs text-neutral-500 dark:text-neutral-400">
                    {agent.cliType} · {meta.label}
                    {agent.cliCommand ? ` · ${agent.cliCommand}` : ''}
                  </p>
                </div>
                <span className={`rounded-md px-2 py-0.5 text-[10px] ${meta.dot}`}>
                  <span className="sr-only">{meta.label}</span>
                </span>
              </div>

              <p className="mt-3 line-clamp-2 text-xs text-neutral-600 dark:text-neutral-300">
                {agent.description || '未提供描述'}
              </p>

              {agent.cliPath && (
                <p
                  className="mt-2 truncate rounded-lg bg-current/6 px-2.5 py-1.5 font-mono text-[10px] text-neutral-500 dark:text-neutral-400"
                  title={agent.cliPath}
                >
                  {agent.cliPath}
                </p>
              )}

              <dl className="mt-3 space-y-1.5 text-[11px]">
                <div className="flex justify-between gap-2">
                  <dt className="text-neutral-400">能力</dt>
                  <dd className="max-w-[70%] truncate text-right">{agent.capabilities || '—'}</dd>
                </div>
                <div className="flex justify-between gap-2">
                  <dt className="text-neutral-400">消息契约</dt>
                  <dd className="max-w-[70%] truncate text-right">{agent.messageContract || '—'}</dd>
                </div>
                <div className="flex justify-between gap-2">
                  <dt className="text-neutral-400">System Prompt</dt>
                  <dd className="max-w-[70%] truncate text-right">{agent.systemPrompt || '—'}</dd>
                </div>
                <div className="flex justify-between gap-2">
                  <dt className="text-neutral-400">最近心跳</dt>
                  <dd className="text-right">{formatTime(agent.lastSeenAt)}</dd>
                </div>
              </dl>

              <div className="mt-4 flex flex-wrap gap-2 border-t border-white/10 pt-3">
                <GlassButton
                  size="sm"
                  icon={<HugeiconsIcon icon={ToggleOnIcon} />}
                  disabled={agent.status === 'ONLINE' || agent.status === 'BUSY' || busy}
                  onClick={() => onOnline(agent.id)}
                >
                  上岗
                </GlassButton>
                <GlassButton
                  size="sm"
                  icon={<HugeiconsIcon icon={ToggleOffIcon} />}
                  disabled={agent.status === 'OFFLINE' || busy}
                  onClick={() => onOffline(agent.id)}
                >
                  下岗
                </GlassButton>
                <GlassButton
                  size="sm"
                  icon={<HugeiconsIcon icon={Wifi01Icon} />}
                  disabled={agent.status === 'OFFLINE' || busy}
                  onClick={() => onHeartbeat(agent.id)}
                >
                  心跳
                </GlassButton>
                {cliProtocol && (
                  <GlassDialog>
                    <GlassDialogTrigger
                      size="sm"
                      icon={<HugeiconsIcon icon={CommandLineIcon} />}
                    >
                      命令配置
                    </GlassDialogTrigger>
                    <GlassDialogContent>
                      <GlassDialogTitle>{agent.name} · 命令配置</GlassDialogTitle>
                      <GlassDialogDescription>
                        服务端按此协议派发命令；根据用法发送对应指令并解析结果。
                      </GlassDialogDescription>
                      <div className="flex flex-col gap-3 text-xs">
                        <div>
                          <p className="mb-1 text-neutral-400">执行文件</p>
                          <pre className="whitespace-pre-wrap break-all rounded-lg bg-current/8 px-3 py-2 font-mono text-[11px]">
                            {agent.cliPath || cliProtocol.executable}
                          </pre>
                        </div>
                        {agent.workingDirectory && (
                          <div>
                            <p className="mb-1 text-neutral-400">默认工作目录</p>
                            <pre className="whitespace-pre-wrap break-all rounded-lg bg-current/8 px-3 py-2 font-mono text-[11px]">
                              {agent.workingDirectory}
                            </pre>
                          </div>
                        )}
                        <div>
                          <p className="mb-1 text-neutral-400">命令用法</p>
                          <pre className="whitespace-pre-wrap break-all rounded-lg bg-current/8 px-3 py-2 font-mono text-[11px] leading-relaxed">
                            {cliProtocol.usage}
                          </pre>
                        </div>
                      </div>
                      <GlassDialogFooter>
                        <GlassDialogClose type="button">关闭</GlassDialogClose>
                      </GlassDialogFooter>
                    </GlassDialogContent>
                  </GlassDialog>
                )}
                <GlassDialog>
                  <GlassDialogTrigger
                    size="sm"
                    icon={<HugeiconsIcon icon={Edit01Icon} />}
                    onClick={() => openEdit(agent)}
                  >
                    编辑
                  </GlassDialogTrigger>
                  <GlassDialogContent>
                    <GlassDialogTitle>编辑智能体</GlassDialogTitle>
                    <GlassDialogDescription>
                      修改名称、CLI 类型、能力、消息契约、默认工作目录与 System Prompt，保存后立即生效。
                    </GlassDialogDescription>
                    <form
                      method="dialog"
                      className="flex flex-col gap-3"
                      onSubmit={async (event) => {
                        event.preventDefault()
                        if (editing) {
                          await onUpdate(editing.id, form)
                          setEditing(null)
                        }
                      }}
                    >
                      <input
                        aria-label="智能体名称"
                        placeholder="名称"
                        value={form.name}
                        onChange={(e) => set('name', e.target.value)}
                        required
                        className="h-11 rounded-xl bg-current/8 px-4 text-sm outline-none placeholder:opacity-50"
                      />
                      <SelectField
                        aria-label="CLI 类型"
                        value={form.cliType}
                        onChange={(e) => set('cliType', e.target.value)}
                      >
                        {CLI_TYPES.map((t) => (
                          <option key={t} value={t}>{t}</option>
                        ))}
                      </SelectField>
                      <input
                        aria-label="能力描述"
                        placeholder="能力描述"
                        value={form.description}
                        onChange={(e) => set('description', e.target.value)}
                        className="h-11 rounded-xl bg-current/8 px-4 text-sm outline-none placeholder:opacity-50"
                      />
                      <input
                        aria-label="能力标签"
                        placeholder='能力标签，如 ["RESEARCH","WRITING"]'
                        value={form.capabilities}
                        onChange={(e) => set('capabilities', e.target.value)}
                        className="h-11 rounded-xl bg-current/8 px-4 text-sm outline-none placeholder:opacity-50"
                      />
                      <input
                        aria-label="消息契约"
                        placeholder='消息契约 JSON'
                        value={form.messageContract}
                        onChange={(e) => set('messageContract', e.target.value)}
                        className="h-11 rounded-xl bg-current/8 px-4 text-sm outline-none placeholder:opacity-50"
                      />
                      <input
                        aria-label="默认工作目录"
                        placeholder="默认工作目录，如 /Users/xiaobin/.catpaw/desk_default_workspace"
                        value={form.workingDirectory}
                        onChange={(e) => set('workingDirectory', e.target.value)}
                        className="h-11 rounded-xl bg-current/8 px-4 font-mono text-xs outline-none placeholder:opacity-50"
                      />
                      <textarea
                        aria-label="System Prompt"
                        placeholder="System Prompt：定义该 agent 的角色与输出约束"
                        value={form.systemPrompt}
                        onChange={(e) => set('systemPrompt', e.target.value)}
                        rows={4}
                        className="rounded-xl bg-current/8 px-4 py-3 text-sm outline-none placeholder:opacity-50"
                      />
                      <GlassDialogFooter>
                        <GlassDialogClose type="button">取消</GlassDialogClose>
                        <GlassDialogClose type="submit" variant="solid" disabled={busy}>
                          保存
                        </GlassDialogClose>
                      </GlassDialogFooter>
                    </form>
                  </GlassDialogContent>
                </GlassDialog>
              </div>
            </article>
          )
        })}
      </div>
    </div>
  )
}
