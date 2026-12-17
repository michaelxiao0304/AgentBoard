import type { TaskStatus, TaskSummary } from '@/types'

export const DELETABLE_STATUSES: TaskStatus[] = ['PENDING', 'DONE', 'FAILED', 'TERMINATED']

export function isDeletable(status: TaskStatus): boolean {
  return DELETABLE_STATUSES.includes(status)
}

export function splitSelection(
  tasks: TaskSummary[],
  selectedIds: string[],
): { deletable: TaskSummary[]; blocked: TaskSummary[] } {
  const selected = new Set(selectedIds)
  const deletable: TaskSummary[] = []
  const blocked: TaskSummary[] = []
  for (const task of tasks) {
    if (!selected.has(task.id)) continue
    if (isDeletable(task.status)) deletable.push(task)
    else blocked.push(task)
  }
  return { deletable, blocked }
}

export function pruneSelection(selectedIds: string[], tasks: TaskSummary[]): string[] {
  if (selectedIds.length === 0) return selectedIds
  const alive = new Set(tasks.map((task) => task.id))
  const kept = selectedIds.filter((id) => alive.has(id))
  return kept.length === selectedIds.length ? selectedIds : kept
}

export function toggleSelection(selectedIds: string[], id: string): string[] {
  return selectedIds.includes(id)
    ? selectedIds.filter((current) => current !== id)
    : [...selectedIds, id]
}
