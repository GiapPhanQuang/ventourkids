const DONE_STATUSES = new Set(['DONE', 'NOT_APPLICABLE'])

export function summarizePrepTasks(prepTasks = []) {
  const tasks = prepTasks || []
  const done = tasks.filter((t) => DONE_STATUSES.has(t.status)).length
  const importantPending = tasks.filter((t) => t.important && !DONE_STATUSES.has(t.status)).length
  const total = tasks.length
  const percent = total > 0 ? Math.round((done / total) * 100) : 100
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

export function formatPlanInstant(value) {
  if (!value) return '—'
  return new Date(value).toLocaleString('vi-VN', {
    day: '2-digit',
    month: '2-digit',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  })
}

const EXECUTION_STATUS_LABELS = {
  NOT_STARTED: 'Chưa thực hiện',
  IN_PROGRESS: 'Đang thực hiện',
  COMPLETED: 'Đã hoàn thành',
  PARTIAL: 'Một phần',
}

export function formatExecutionSummary(summary) {
  if (!summary) return null
  const statusLabel = EXECUTION_STATUS_LABELS[summary.status] || summary.status || '—'
  const vehicleProgress =
    typeof summary.completedVehicles === 'number' && typeof summary.totalVehicles === 'number'
      ? `${summary.completedVehicles}/${summary.totalVehicles} xe`
      : null
  const parts = [statusLabel]
  if (vehicleProgress) parts.push(vehicleProgress)
  if (summary.scheduleWarning) parts.push(summary.scheduleWarning)
  return parts.join(' · ')
}

/**
 * Group students + accompanying adults by operationVehicleId for read-only seating board.
 * Vehicles without assignments still appear (empty lists). Unassigned go into `unassigned`.
 */
export function buildVehicleSeatingBoard(vehicles = [], students = [], accompanying = []) {
  const vehicleList = vehicles || []
  const byVehicle = new Map(
    vehicleList.map((v) => [
      v.id,
      {
        vehicle: v,
        students: [],
        accompanying: [],
      },
    ]),
  )

  const unassigned = { students: [], accompanying: [] }

  for (const student of students || []) {
    const vid = student.operationVehicleId
    if (vid && byVehicle.has(vid)) {
      byVehicle.get(vid).students.push(student)
    } else {
      unassigned.students.push(student)
    }
  }

  for (const person of accompanying || []) {
    if (person.participantRole === 'TOUR_GUIDE') continue
    const vid = person.operationVehicleId
    if (vid && byVehicle.has(vid)) {
      byVehicle.get(vid).accompanying.push(person)
    } else {
      unassigned.accompanying.push(person)
    }
  }

  return {
    vehicles: vehicleList.map((v) => byVehicle.get(v.id)),
    unassigned,
  }
}

/** Sort plan items chronologically (plannedStart), then sortOrder for same timestamp. */
export function sortPlanItemsChronologically(planItems = []) {
  return (planItems || []).slice().sort((a, b) => {
    const aStart = a?.plannedStart ? new Date(a.plannedStart).getTime() : Number.POSITIVE_INFINITY
    const bStart = b?.plannedStart ? new Date(b.plannedStart).getTime() : Number.POSITIVE_INFINITY
    if (aStart !== bStart) return aStart - bStart
    return (a?.sortOrder ?? 0) - (b?.sortOrder ?? 0)
  })
}

/** First N checkpoints sorted by sortOrder for booking-tab preview. */
export function previewCheckpoints(checkpoints = [], limit = 3) {
  return (checkpoints || [])
    .slice()
    .sort((a, b) => (a.sortOrder ?? 0) - (b.sortOrder ?? 0))
    .slice(0, limit)
}
