import { useState } from 'react'
import { HugeiconsIcon } from '@hugeicons/react'
import { Add01Icon, Delete01Icon, Mail01Icon } from '@hugeicons/core-free-icons'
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
import type { Agent, ChannelMessage, Subscription } from '@/types'
import { formatTime } from '@/lib/display'
import { SelectField } from '@/components/SelectField'
import { useSingleFlight } from '@/lib/useSingleFlight'
import { SubmitDialogClose } from '@/components/SubmitDialogClose'

const CHANNELS = ['wecom', 'feishu', 'wechat']

export function ChannelPanel({
  channels,
  subscriptions,
  agents,
  onSubscribe,
  onUnsubscribe,
  onInbound,
  busy,
}: {
  channels: ChannelMessage[]
  subscriptions: Subscription[]
  agents: Agent[]
  onSubscribe: (body: { channelType: string; agentId: string; taskTypes: string[] }) => Promise<void>
  onUnsubscribe: (id: string) => Promise<void>
  onInbound: (channel: string, body: {
    externalId: string
    sender: string
    content: string
    signature: string
  }) => Promise<void>
  busy: boolean
}) {
  const [channelType, setChannelType] = useState('wecom')
  const [agentId, setAgentId] = useState('')
  const [taskTypes, setTaskTypes] = useState('')
  const [inboundChannel, setInboundChannel] = useState('wecom')
  const singleFlight = useSingleFlight()
  const [sender, setSender] = useState('')
  const [content, setContent] = useState('')
  const [signature, setSignature] = useState('')

  const agentName = (id: string) => agents.find((a) => a.id === id)?.name ?? id.slice(0, 8)

  return (
    <div className="flex min-h-0 flex-col gap-4">
      <div className="flex items-center justify-between gap-3">
        <div>
          <h2 className="text-xl font-semibold tracking-tight">频道对接</h2>
          <p className="mt-0.5 text-sm text-neutral-500 dark:text-neutral-400">
            企微 / 飞书 / 个微 适配器 · 订阅广播后上岗，外部消息转任务
          </p>
        </div>
        <div className="flex gap-5">
          <GlassDialog>
            <GlassDialogTrigger
              icon={<HugeiconsIcon icon={Mail01Icon} />}
              iconPosition="start"
            >
              模拟入站消息
            </GlassDialogTrigger>
            <GlassDialogContent>
              <GlassDialogTitle>模拟频道入站消息</GlassDialogTitle>
              <GlassDialogDescription>
                向适配器发送一条消息，将按契约转换为看板任务。签名需与频道 token 一致。
              </GlassDialogDescription>
              <form
                method="dialog"
                className="flex flex-col gap-3"
                onSubmit={async () => {
                  await singleFlight(async () => {
                    await onInbound(inboundChannel, {
                      externalId: `sim-${Date.now()}`,
                      sender,
                      content,
                      signature,
                    })
                    setSender('')
                    setContent('')
                  })
                }}
              >
                <SelectField
                  aria-label="频道"
                  value={inboundChannel}
                  onChange={(e) => setInboundChannel(e.target.value)}
                >
                  {CHANNELS.map((c) => <option key={c} value={c}>{c}</option>)}
                </SelectField>
                <input
                  aria-label="发送者"
                  placeholder="发送者"
                  value={sender}
                  onChange={(e) => setSender(e.target.value)}
                  required
                  className="h-11 rounded-xl bg-current/8 px-4 text-sm outline-none placeholder:opacity-50"
                />
                <input
                  aria-label="签名 token"
                  placeholder="签名 token"
                  value={signature}
                  onChange={(e) => setSignature(e.target.value)}
                  required
                  className="h-11 rounded-xl bg-current/8 px-4 text-sm outline-none placeholder:opacity-50"
                />
                <textarea
                  aria-label="消息内容"
                  placeholder="消息内容"
                  value={content}
                  onChange={(e) => setContent(e.target.value)}
                  required
                  rows={3}
                  className="rounded-xl bg-current/8 px-4 py-3 text-sm outline-none placeholder:opacity-50"
                />
                <GlassDialogFooter>
                  <GlassDialogClose type="button">取消</GlassDialogClose>
                  <SubmitDialogClose variant="solid" disabled={busy}>发送</SubmitDialogClose>
                </GlassDialogFooter>
              </form>
            </GlassDialogContent>
          </GlassDialog>

          <GlassDialog>
            <GlassDialogTrigger
              material="tinted"
              className="bg-blue-600 text-white"
              icon={<HugeiconsIcon icon={Add01Icon} />}
              iconPosition="start"
            >
              订阅广播
            </GlassDialogTrigger>
            <GlassDialogContent>
              <GlassDialogTitle>订阅任务广播</GlassDialogTitle>
              <GlassDialogDescription>
                agent 订阅某类任务后，看板发任务时会广播通知；留空表示订阅全部类型。
              </GlassDialogDescription>
              <form
                method="dialog"
                className="flex flex-col gap-3"
                onSubmit={async () => {
                  await singleFlight(async () => {
                    await onSubscribe({
                      channelType,
                      agentId,
                      taskTypes: taskTypes.split(',').map((s) => s.trim()).filter(Boolean),
                    })
                    setTaskTypes('')
                  })
                }}
              >
                <SelectField
                  aria-label="频道"
                  value={channelType}
                  onChange={(e) => setChannelType(e.target.value)}
                >
                  {CHANNELS.map((c) => <option key={c} value={c}>{c}</option>)}
                </SelectField>
                <SelectField
                  aria-label="智能体"
                  value={agentId}
                  onChange={(e) => setAgentId(e.target.value)}
                  required
                >
                  <option value="">选择智能体</option>
                  {agents.map((a) => <option key={a.id} value={a.id}>{a.name}</option>)}
                </SelectField>
                <input
                  aria-label="任务类型"
                  placeholder="任务类型，逗号分隔；留空为全部"
                  value={taskTypes}
                  onChange={(e) => setTaskTypes(e.target.value)}
                  className="h-11 rounded-xl bg-current/8 px-4 text-sm outline-none placeholder:opacity-50"
                />
                <GlassDialogFooter>
                  <GlassDialogClose type="button">取消</GlassDialogClose>
                  <SubmitDialogClose variant="solid" disabled={busy || !agentId}>订阅</SubmitDialogClose>
                </GlassDialogFooter>
              </form>
            </GlassDialogContent>
          </GlassDialog>
        </div>
      </div>

      <div className="grid min-h-0 flex-1 grid-cols-1 gap-3 overflow-auto lg:grid-cols-2">
        <section className="flex flex-col rounded-2xl border border-white/10 bg-white/5 p-4 dark:bg-white/[0.04]">
          <h3 className="mb-3 text-sm font-semibold">广播订阅（{subscriptions.length}）</h3>
          <div className="flex flex-col gap-2">
            {subscriptions.length === 0 && (
              <p className="rounded-xl border border-dashed border-white/10 px-3 py-8 text-center text-xs text-neutral-400">
                暂无订阅
              </p>
            )}
            {subscriptions.map((sub) => (
              <div
                key={sub.id}
                className="flex items-center gap-3 rounded-xl border border-black/5 bg-white/60 p-3 dark:border-white/10 dark:bg-white/[0.05]"
              >
                <span className="rounded-md bg-blue-500/10 px-2 py-1 text-[10px] font-medium text-blue-600 dark:text-blue-300">
                  {sub.channelType}
                </span>
                <div className="min-w-0 flex-1">
                  <p className="truncate text-sm font-medium">{agentName(sub.agentId)}</p>
                  <p className="text-[11px] text-neutral-400">
                    任务类型：{sub.taskTypes === '*' ? '全部' : sub.taskTypes}
                  </p>
                </div>
                <GlassButton
                  size="sm"
                  icon={<HugeiconsIcon icon={Delete01Icon} />}
                  className="!px-2"
                  onClick={() => onUnsubscribe(sub.id)}
                  disabled={busy}
                />
              </div>
            ))}
          </div>
        </section>

        <section className="flex flex-col rounded-2xl border border-white/10 bg-white/5 p-4 dark:bg-white/[0.04]">
          <h3 className="mb-3 text-sm font-semibold">入站消息（{channels.length}）</h3>
          <div className="flex flex-col gap-2">
            {channels.length === 0 && (
              <p className="rounded-xl border border-dashed border-white/10 px-3 py-8 text-center text-xs text-neutral-400">
                暂无消息
              </p>
            )}
            {channels.map((msg) => (
              <div
                key={msg.id}
                data-message-id={msg.id}
                className="rounded-xl border border-black/5 bg-white/60 p-3 dark:border-white/10 dark:bg-white/[0.05]"
              >
                <div className="flex items-center gap-2 text-[11px] text-neutral-500 dark:text-neutral-400">
                  <span className="rounded-md bg-black/5 px-1.5 py-0.5 dark:bg-white/10">{msg.channelType}</span>
                  <span>{msg.sender}</span>
                  <span className={`ml-auto rounded-md px-1.5 py-0.5 ${
                    msg.status === 'LINKED'
                      ? 'bg-emerald-500/10 text-emerald-600 dark:text-emerald-300'
                      : 'bg-slate-500/10 text-slate-600 dark:text-slate-300'
                  }`}>{msg.status}</span>
                </div>
                <p className="mt-2 line-clamp-2 text-sm">{msg.content}</p>
                <p className="mt-1.5 text-[10px] text-neutral-400">
                  {formatTime(msg.createdAt)} · {msg.taskId ? `任务 ${msg.taskId.slice(0, 8)}` : '未建任务'}
                </p>
              </div>
            ))}
          </div>
        </section>
      </div>
    </div>
  )
}
