import { HugeiconsIcon } from '@hugeicons/react'
import { Add01Icon, ArrowRight01Icon, InformationCircleIcon } from '@hugeicons/core-free-icons'
import { GlassButton } from '@/components/liquid-glass'
import type { Task, TaskStatus } from '@/types'
import { formatTime, taskStatusMeta } from '@/lib/display'

const COLUMNS: TaskStatus[] = ['PENDING', 'CLAIMED', 'RUNNING', 'BLOCKED', 'DONE', 'FAILED', 'TERMINATED']

export function TaskBoard({
  tasks,
  onNew,
  onSelect,
}: {
  tasks: Task[]
  onNew: () => void
  onSelect: (task: Task) => void
}) {
  return (
    <div className="flex min-h-0 flex-col gap-4">
      <div className="flex items-center justify-between gap-3">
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

      <div className="grid min-h-0 flex-1 grid-cols-2 gap-3 overflow-auto lg:grid-cols-4 xl:grid-cols-7">
        {COLUMNS.map((status) => {
          const meta = taskStatusMeta[status]
          const columnTasks = tasks.filter((t) => t.status === status)
          return (
            <section
              key={status}
              className="flex min-h-[16rem] flex-col rounded-2xl border border-white/10 bg-white/5 p-3 dark:bg-white/[0.04]"
            >
              <header className="mb-3 flex items-center gap-2 px-1">
                <span className={`size-2 rounded-full ${meta.dot}`} />
                <span className="text-sm font-medium">{meta.label}</span>
                <span className="ml-auto rounded-full bg-black/5 px-2 py-0.5 text-xs tabular-nums dark:bg-white/10">
                  {columnTasks.length}
                </span>
              </header>
              <div className="flex flex-col gap-2">
                {columnTasks.length === 0 && (
                  <p className="rounded-xl border border-dashed border-white/10 px-3 py-6 text-center text-xs text-neutral-400">
                    暂无任务
                  </p>
                )}
                {columnTasks.map((task) => (
                  <button
                    key={task.id}
                    onClick={() => onSelect(task)}
                    className="group rounded-xl border border-black/5 bg-white/70 p-3 text-left shadow-sm transition hover:-translate-y-0.5 hover:border-blue-400/40 hover:shadow-md dark:border-white/10 dark:bg-white/[0.06]"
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
                      {task.parentTaskId && (
                        <span className="rounded-md bg-violet-500/10 px-1.5 py-0.5 text-[10px] text-violet-600 dark:text-violet-300">
                          下游任务
                        </span>
                      )}
                      {task.question && (
                        <span className="rounded-md bg-amber-500/10 px-1.5 py-0.5 text-[10px] text-amber-600 dark:text-amber-300">
                          有提问
                        </span>
                      )}
                    </div>
                    <div className="mt-2 flex items-center justify-between text-[10px] text-neutral-400">
                      <span className="truncate">
                        {task.ownerAgentId ? `agent ${task.ownerAgentId.slice(0, 8)}` : '无人认领'}
                      </span>
                      <span>{formatTime(task.createdAt)}</span>
                    </div>
                  </button>
                ))}
              </div>
            </section>
          )
        })}
      </div>

      <p className="flex items-center gap-1.5 text-xs text-neutral-400">
        <HugeiconsIcon icon={InformationCircleIcon} className="size-3.5" />
        下游任务须在父任务结果通过 schema 校验后才可认领；校验失败的结果会熔断其所有后代任务，阻止错误级联。
      </p>
    </div>
  )
}
