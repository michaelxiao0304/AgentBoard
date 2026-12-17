export function formatRefreshedAt(value: number | null, now: number = Date.now()): string {
  if (value === null || !Number.isFinite(value)) return '尚未刷新'
  const seconds = Math.max(0, Math.round((now - value) / 1000))
  if (seconds < 5) return '刚刚'
  if (seconds < 60) return `${seconds} 秒前`
  const minutes = Math.floor(seconds / 60)
  if (minutes < 60) return `${minutes} 分钟前`
  const hours = Math.floor(minutes / 60)
  if (hours < 24) return `${hours} 小时前`
  return `${Math.floor(hours / 24)} 天前`
}
