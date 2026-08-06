const DONE_STATUSES = new Set(['DONE', 'NOT_APPLICABLE'])

export function summarizePrepTasks(prepTasks = []) {
  const tasks = prepTasks || []
  const done = tasks.filter((t) => DONE_STATUSES.has(t.status)).length
  const importantPending = tasks.filter((t) => t.important && !DONE_STATUSES.has(t.status)).length
  const total = tasks.length
  const percent = total > 0 ? Math.round((done / total) * 100) : 0
  const importantTotal = tasks.filter((t) => t.important).length
  const importantDone = tasks.filter((t) => t.important && DONE_STATUSES.has(t.status)).length

  return {
    done,
    total,
    percent,
    importantPending,
    importantTotal,
    importantDone,
    importantPercent: importantTotal > 0 ? Math.round((importantDone / importantTotal) * 100) : 100,
  }
}

export function formatCheckpointTime(checkpoint) {
  if (!checkpoint?.plannedStart) return '—'
  return new Date(checkpoint.plannedStart).toLocaleTimeString('vi-VN', {
    hour: '2-digit',
    minute: '2-digit',
  })
}
