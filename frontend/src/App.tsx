import { useCallback, useEffect, useState } from 'react'
import { HugeiconsIcon } from '@hugeicons/react'
import { DashboardSquare01Icon, BotIcon, ConnectIcon, RefreshIcon, Wifi01Icon } from '@hugeicons/core-free-icons'
import { GlassButton, GlassTabs } from '@/components/liquid-glass'
import { toast, GlassToaster } from '@/components/liquid-glass/glass-toast'
import { api } from '@/lib/api'
import type { Agent, ChannelMessage, CliProtocol, Subscription, Task } from '@/types'
import { TaskBoard } from '@/components/TaskBoard'
import { AgentPanel } from '@/components/AgentPanel'
import { ChannelPanel } from '@/components/ChannelPanel'
import { TaskDetail } from '@/components/TaskDetail'
import { CreateTaskDialog } from '@/components/CreateTaskDialog'
import { ThemeSwitcher } from '@/components/ThemeSwitcher'
import {
  THEME_STORAGE_KEY,
  applyThemeToDocument,
  normalizeThemeMode,
  type ThemeMode,
} from '@/lib/theme'

type View = 'board' | 'agents' | 'channels'

export default function App() {
  const [view, setView] = useState<View>('board')
  const [tasks, setTasks] = useState<Task[]>([])
  const [agents, setAgents] = useState<Agent[]>([])
  const [subscriptions, setSubscriptions] = useState<Subscription[]>([])
  const [cliProtocols, setCliProtocols] = useState<Record<string, CliProtocol>>({})
  const [channels, setChannels] = useState<ChannelMessage[]>([])
  const [health, setHealth] = useState<'up' | 'down'>('down')
  const [selected, setSelected] = useState<Task | null>(null)
  const [createOpen, setCreateOpen] = useState(false)
  const [busy, setBusy] = useState(false)
  const [themeMode, setThemeMode] = useState<ThemeMode>(() => {
    if (typeof window === 'undefined') return 'system'
    return normalizeThemeMode(window.localStorage.getItem(THEME_STORAGE_KEY))
  })

  useEffect(() => {
    const media = window.matchMedia('(prefers-color-scheme: dark)')
    const sync = () => applyThemeToDocument(themeMode, media.matches, document)
    sync()
    if (themeMode !== 'system') return
    media.addEventListener('change', sync)
    return () => media.removeEventListener('change', sync)
  }, [themeMode])

  const changeTheme = (mode: ThemeMode) => {
    setThemeMode(mode)
    window.localStorage.setItem(THEME_STORAGE_KEY, mode)
  }

  const load = useCallback(async () => {
    try {
      const [t, a, s, h, p] = await Promise.all([
        api.listTasks(),
        api.listAgents(),
        api.listSubscriptions(),
        api.health(),
        api.cliProtocols(),
      ])
      setTasks(t)
      setAgents(a)
      setSubscriptions(s)
      setCliProtocols(p)
      setHealth(h.status === 'UP' ? 'up' : 'down')
    } catch (error) {
      toast.error('加载失败', {
        description: error instanceof Error ? error.message : String(error),
      })
    }
  }, [])

  useEffect(() => {
    void load()
    const timer = window.setInterval(() => void load(), 8000)
    return () => window.clearInterval(timer)
  }, [load])

  const run = async <T,>(action: () => Promise<T>, success?: string): Promise<T | undefined> => {
    setBusy(true)
    try {
      const result = await action()
      if (success) toast.success(success)
      await load()
      return result
    } catch (error) {
      toast.error('操作失败', {
        description: error instanceof Error ? error.message : String(error),
      })
      return undefined
    } finally {
      setBusy(false)
    }
  }

  return (
    <div className="relative min-h-dvh overflow-hidden bg-[radial-gradient(ellipse_at_top_left,_#dbeafe_0%,_transparent_45%),radial-gradient(ellipse_at_bottom_right,_#fce7f3_0%,_transparent_45%),linear-gradient(135deg,_#f8fafc_0%,_#eef2ff_100%)] dark:bg-[radial-gradient(ellipse_at_top_left,_#1e3a5f_0%,_transparent_45%),radial-gradient(ellipse_at_bottom_right,_#4a2143_0%,_transparent_45%),linear-gradient(135deg,_#0a0a0a_0%,_#171725_100%)]">
      <div className="relative mx-auto flex h-dvh max-w-[1600px] flex-col">
        <header className="flex h-16 shrink-0 items-center gap-4 border-b border-white/20 px-6">
          <div className="flex items-center gap-2.5">
            <span className="flex size-9 items-center justify-center rounded-xl bg-gradient-to-br from-blue-500 to-violet-600 text-white shadow-lg shadow-blue-500/25">
              <HugeiconsIcon icon={DashboardSquare01Icon} className="size-5" />
            </span>
            <div>
              <h1 className="text-base font-semibold leading-tight">Agent Board</h1>
              <p className="text-[11px] text-neutral-500 dark:text-neutral-400">多智能体协作看板</p>
            </div>
          </div>

          <div className="mx-auto">
            <GlassTabs
              aria-label="主导航"
              value={view}
              onValueChange={(v) => setView(v as View)}
              options={[
                { value: 'board', label: '任务看板', icon: <HugeiconsIcon icon={DashboardSquare01Icon} /> },
                { value: 'agents', label: '智能体', icon: <HugeiconsIcon icon={BotIcon} /> },
                { value: 'channels', label: '频道', icon: <HugeiconsIcon icon={ConnectIcon} /> },
              ]}
            />
          </div>

          <div className="flex items-center gap-2">
            <ThemeSwitcher mode={themeMode} onChange={changeTheme} />
            <span className="flex items-center gap-1.5 rounded-full bg-white/60 px-3 py-1.5 text-xs dark:bg-white/10">
              <span className={`size-2 rounded-full ${health === 'up' ? 'bg-emerald-500' : 'bg-rose-500'}`} />
              <HugeiconsIcon icon={Wifi01Icon} className="size-3.5" />
              {health === 'up' ? '后端在线' : '后端离线'}
            </span>
            <GlassButton
              size="sm"
              icon={<HugeiconsIcon icon={RefreshIcon} />}
              className="!px-2"
              onClick={() => void load()}
              aria-label="刷新"
            />
          </div>
        </header>

        <main className="min-h-0 flex-1 p-5">
          {view === 'board' && (
            <TaskBoard
              tasks={tasks}
              onNew={() => setCreateOpen(true)}
              onSelect={(task) => setSelected(task)}
            />
          )}
          {view === 'agents' && (
            <AgentPanel
              agents={agents}
              cliProtocols={cliProtocols}
              busy={busy}
              onRegister={async (body) => { await run(() => api.registerAgent(body), '智能体已注册') }}
              onUpdate={async (id, body) => { await run(() => api.updateAgent(id, body), '智能体已更新') }}
              onDiscover={async () => {
                const result = await api.discoverAgents()
                await load()
                return result
              }}
              onAdopt={async (command) => { await run(() => api.adoptAgent(command), '智能体已添加到看板') }}
              onClone={async (id) => { await run(() => api.cloneAgent(id), '已复制，能力说明已清空，需单独上岗') }}
              onOnline={async (id) => { await run(() => api.agentOnline(id), '已上岗') }}
              onOffline={async (id) => { await run(() => api.agentOffline(id), '已下岗') }}
              onHeartbeat={async (id) => { await run(() => api.agentHeartbeat(id), '心跳已更新') }}
            />
          )}
          {view === 'channels' && (
            <ChannelPanel
              channels={channels}
              subscriptions={subscriptions}
              agents={agents}
              busy={busy}
              onSubscribe={async (body) => { await run(() => api.subscribe(body), '订阅成功') }}
              onUnsubscribe={async (id) => {
                await run(async () => {
                  await api.unsubscribe(id)
                  setSubscriptions((prev) => prev.filter((s) => s.id !== id))
                }, '已取消订阅')
              }}
              onInbound={async (channel, body) => {
                await run(async () => {
                  const message = await api.inbound(channel, body)
                  setChannels((prev) => [message, ...prev])
                }, '消息已入站')
              }}
            />
          )}
        </main>
      </div>

      <CreateTaskDialog
        open={createOpen}
        busy={busy}
        onClose={() => setCreateOpen(false)}
        onCreate={async (body) => { await run(() => api.createTask(body), '任务已创建并广播') }}
      />

      {selected && (
        <TaskDetail
          task={selected}
          agents={agents}
          busy={busy}
          onClose={() => setSelected(null)}
          onAnswer={async (answer) => {
            await run(() => api.answer(selected.id, answer, 'human'), '已回复，任务恢复执行')
            setSelected(null)
          }}
          onTerminate={async (reason) => {
            await run(() => api.terminate(selected.id, reason, 'human'), '任务已终止')
            setSelected(null)
          }}
          onAction={async (action, payload) => {
            const agentId = selected.ownerAgentId ?? ''
            const token = selected.claimToken ?? ''
            if (action === 'start') {
              await run(() => api.start(selected.id, agentId, payload ?? token), '任务开始执行')
            } else if (action === 'submit') {
              await run(() => api.submitResult(selected.id, agentId, token, payload ?? '{}'), '结果已提交')
            } else {
              await run(() => api.heartbeat(selected.id, agentId, token), '租约已续期')
            }
          }}
        />
      )}

      <GlassToaster side="bottom" align="end" title="通知" labels={{ less: '收起', clear: '清除' }} />
    </div>
  )
}
