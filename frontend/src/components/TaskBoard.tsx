import { useEffect, useState } from 'react'
import { HugeiconsIcon } from '@hugeicons/react'
import {
  Add01Icon,
  ArrowRight01Icon,
  Cancel01Icon,
  Delete02Icon,
  InformationCircleIcon,
  Tick02Icon,
} from '@hugeicons/core-free-icons'
import { GlassButton } from '@/components/liquid-glass'
import { AutoHideScrollArea } from '@/components/AutoHideScrollArea'
import { ConfirmDialog } from '@/components/ConfirmDialog'
import type { TaskStatus, TaskSummary } from '@/types'
import { formatTime, taskStatusMeta } from '@/lib/display'
import { formatRefreshedAt } from '@/lib/refresh'
import { isDeletable, pruneSelection, splitSelection, toggleSelection } from '@/lib/selection'

const COLUMNS: TaskStatus[] = ['PENDING', 'CLAIMED', 'RUNNING', 'BLOCKED', 'DONE', 'FAILED', 'TERMINATED']

export function TaskBoard({
  tasks,
  onNew,
  onSelect,
  refreshedAt = null,
  onBatchDelete,
}: {
  tasks: TaskSummary[]
  onNew: () => void
  onSelect: (task: TaskSummary) => void
  refreshedAt?: number | null
  onBatchDelete?: (ids: string[]) => Promise<boolean>
}) {
  const [selectedIds, setSelectedIds] = useState<string[]>([])

  useEffect(() => {
    setSelectedIds((current) => pruneSelection(current, tasks))
  }, [tasks])

  const { blocked } = splitSelection(tasks, selectedIds)
  const canDelete = selectedIds.length > 0 && blocked.length === 0

  const remove = async () => {
    if (!onBatchDelete || !canDelete) return
    const ok = await onBatchDelete(selectedIds)
    if (ok) setSelectedIds([])
  }

  return (
    <div className="flex h-full min-h-0 flex-col gap-4">
      <div className="flex shrink-0 items-center justify-between gap-3">
        <div>
          <h2 className="text-xl font-semibold tracking-tight">任务看板</h2>
          <p className="mt-0.5 text-sm text-neutral-500 dark:text-neutral-400">
            共 {tasks.length} 个任务 · 点击卡片查看详情、血缘与人工干预
          </p>
        </div>
        <GlassButton
          material="tinted"
          className="bg-blue-600 text-white"
          icon={<HugeiconsIcon icon={Add01Icon} />}
          iconPosition="start"
          onClick={onNew}
        >
          新建任务
        </GlassButton>
      </div>

      {selectedIds.length > 0 && (
        <div
          className="flex shrink-0 flex-wrap items-center gap-3 rounded-2xl border border-blue-500/30 bg-blue-500/10 px-3 py-2 text-xs"
          data-testid="batch-bar"
        >
          <span className="font-medium">已选 {selectedIds.length} 个任务</span>
          {blocked.length > 0 && (
            <span className="text-amber-600 dark:text-amber-400">
              其中 {blocked.length} 个正在执行（已认领/执行中/等待答复），不能删除
            </span>
          )}
          <div className="ml-auto flex items-center gap-5">
            <GlassButton
              size="sm"
              icon={<HugeiconsIcon icon={Cancel01Icon} />}
              iconPosition="start"
              onClick={() => setSelectedIds([])}
            >
              取消选择
            </GlassButton>
            {canDelete && onBatchDelete ? (
              <ConfirmDialog
                triggerIcon={Delete02Icon}
                triggerText="删除所选"
                title={`删除选中的 ${selectedIds.length} 个任务？`}
                description="所选任务及其下游任务、已提交结果将一并移除，审计记录保留；操作不可恢复。"
                submitText="删除"
                destructive
                onSubmit={() => void remove()}
              />
            ) : (
              <GlassButton size="sm" disabled>
                删除所选
              </GlassButton>
            )}
          </div>
        </div>
      )}

      <p className="shrink-0 text-xs text-neutral-400" data-testid="board-refreshed-at">
        状态更新于 {formatRefreshedAt(refreshedAt)}
      </p>

      <div className="grid min-h-0 flex-1 grid-cols-2 grid-rows-4 gap-3 lg:grid-cols-4 lg:grid-rows-2 xl:grid-cols-7 xl:grid-rows-1">
        {COLUMNS.map((status) => {
          const meta = taskStatusMeta[status]
          const columnTasks = tasks.filter((t) => t.status === status)
          return (
            <section
              key={status}
              data-column={status}
              className="flex min-h-0 flex-col overflow-hidden rounded-2xl border border-white/10 bg-white/5 p-3 dark:bg-white/[0.04]"
            >
              <header className="mb-3 flex shrink-0 items-center gap-2 px-1">
                <span className={`size-2 rounded-full ${meta.dot}`} />
                <span className="text-sm font-medium">{meta.label}</span>
                <span className="ml-auto rounded-full bg-black/5 px-2 py-0.5 text-xs tabular-nums dark:bg-white/10">
                  {columnTasks.length}
                </span>
              </header>
              <AutoHideScrollArea
                className="flex min-h-0 flex-1 flex-col gap-2 overflow-y-auto overscroll-contain p-1"
                data-column-scroll={status}
              >
                {columnTasks.length === 0 && (
                  <p className="rounded-xl border border-dashed border-white/10 px-3 py-6 text-center text-xs text-neutral-400">
                    暂无任务
                  </p>
                )}
                {columnTasks.map((task) => {
                  const selected = selectedIds.includes(task.id)
                  return (
                    <div key={task.id} className="relative shrink-0">
                      <button
                        data-task-id={task.id}
                        onClick={() => onSelect(task)}
                        className={`group w-full rounded-xl border p-3 pr-9 text-left shadow-sm transition hover:-translate-y-0.5 hover:shadow-md ${
                          selected
                            ? 'border-blue-500 bg-blue-50/90 ring-2 ring-blue-500 dark:bg-blue-500/20'
                            : 'border-black/5 bg-white/70 hover:border-blue-400/40 dark:border-white/10 dark:bg-white/[0.06]'
                        }`}
                      >
                        <div className="flex items-start gap-1.5">
                          <p className="line-clamp-2 flex-1 text-sm font-medium leading-snug">{task.title}</p>
                          <HugeiconsIcon
                            icon={ArrowRight01Icon}
                            className="mt-0.5 size-3.5 shrink-0 text-neutral-300 opacity-0 transition group-hover:opacity-100"
                          />
                        </div>
                        <div className="mt-2 flex flex-wrap items-center gap-1.5">
                          <span className="rounded-md bg-black/5 px-1.5 py-0.5 text-[10px] font-medium dark:bg-white/10">
                            {task.taskType}
                          </span>
                          {task.question && (
                            <span className="rounded-md bg-amber-500/10 px-1.5 py-0.5 text-[10px] text-amber-600 dark:text-amber-300">
                              有提问
                            </span>
                          )}
                        </div>
                        <div className="mt-2 flex items-center justify-between gap-1 text-[10px] text-neutral-400">
                          <span className="min-w-0 truncate" title={task.ownerAgentId ?? '无人认领'}>
                            {task.ownerAgentId ? task.ownerAgentId.slice(0, 6) : '无人认领'}
                          </span>
                          <span className="shrink-0 whitespace-nowrap">{formatTime(task.createdAt)}</span>
                        </div>
                      </button>
                      <button
                        type="button"
                        data-select-id={task.id}
                        aria-label={`选择任务 ${task.title}`}
                        aria-pressed={selected}
                        title={isDeletable(task.status) ? '选择以批量删除' : '执行中的任务不能删除'}
                        onClick={(event) => {
                          event.stopPropagation()
                          setSelectedIds((current) => toggleSelection(current, task.id))
                        }}
                        className={`absolute right-2 top-2 flex size-5 items-center justify-center rounded-md border transition ${
                          selected
                            ? 'border-blue-600 bg-blue-600 text-white'
                            : 'border-neutral-300 bg-white/80 text-transparent hover:border-blue-400 dark:border-white/25 dark:bg-white/10'
                        }`}
                      >
                        <HugeiconsIcon icon={Tick02Icon} className="size-3.5" />
                      </button>
                    </div>
                  )
                })}
              </AutoHideScrollArea>
            </section>
          )
        })}
      </div>

      <p className="flex shrink-0 items-center gap-1.5 text-xs text-neutral-400">
        <HugeiconsIcon icon={InformationCircleIcon} className="size-3.5" />
        下游任务须在父任务结果通过 schema 校验后才可认领；校验失败的结果会熔断其所有后代任务，阻止错误级联。
      </p>
    </div>
  )
}
