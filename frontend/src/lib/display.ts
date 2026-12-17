import type { AgentStatus, TaskStatus } from '@/types'

export const taskStatusMeta: Record<
  TaskStatus,
  { label: string; dot: string; chip: string }
> = {
  PENDING: { label: '待认领', dot: 'bg-slate-400', chip: 'bg-slate-100 text-slate-700 dark:bg-slate-700/40 dark:text-slate-200' },
  CLAIMED: { label: '已认领', dot: 'bg-sky-500', chip: 'bg-sky-100 text-sky-700 dark:bg-sky-500/20 dark:text-sky-300' },
  RUNNING: { label: '执行中', dot: 'bg-amber-500', chip: 'bg-amber-100 text-amber-700 dark:bg-amber-500/20 dark:text-amber-300' },
  BLOCKED: { label: '待人工答复', dot: 'bg-violet-500', chip: 'bg-violet-100 text-violet-700 dark:bg-violet-500/20 dark:text-violet-300' },
  DONE: { label: '已完成', dot: 'bg-emerald-500', chip: 'bg-emerald-100 text-emerald-700 dark:bg-emerald-500/20 dark:text-emerald-300' },
  FAILED: { label: '校验失败', dot: 'bg-rose-500', chip: 'bg-rose-100 text-rose-700 dark:bg-rose-500/20 dark:text-rose-300' },
  TERMINATED: { label: '已终止', dot: 'bg-zinc-500', chip: 'bg-zinc-200 text-zinc-700 dark:bg-zinc-600/40 dark:text-zinc-300' },
}

export const agentStatusMeta: Record<
  AgentStatus,
  { label: string; dot: string }
> = {
  DISCOVERED: { label: '已发现', dot: 'bg-slate-300 dark:bg-slate-500' },
  ONLINE: { label: '在线', dot: 'bg-emerald-500' },
  BUSY: { label: '忙碌', dot: 'bg-amber-500' },
  OFFLINE: { label: '离线', dot: 'bg-slate-700 dark:bg-slate-300' },
}

export function formatTime(value: string | null): string {
  if (!value) return '—'
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return value
  return date.toLocaleString('zh-CN', {
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
  })
}

export function prettyJson(value: string | null): string {
  if (!value) return '—'
  try {
    return JSON.stringify(JSON.parse(value), null, 2)
  } catch {
    return value
  }
}
