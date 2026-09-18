function sameId(left, right) {
  if (left == null || right == null) return false
  return String(left) === String(right)
}

function applyCurrentPending(checkpoints) {
  let markedCurrent = false
  return checkpoints.map((checkpoint) => {
    const status = String(checkpoint.progressStatus || '').toUpperCase()
    if (status === 'COMPLETED') {
      return { ...checkpoint, progressStatus: 'COMPLETED' }
    }
    if (status === 'ARRIVED') {
      return { ...checkpoint, progressStatus: 'ARRIVED' }
    }
    if (!markedCurrent) {
      markedCurrent = true
      return { ...checkpoint, progressStatus: 'CURRENT' }
    }
    return { ...checkpoint, progressStatus: 'PENDING' }
  })
}

/**
 * Snapshot checkpoints roll up every vehicle. When an HDV/vehicle is selected,
 * rebuild stop status from that vehicle's arrivals only.
 */
export function checkpointsForVehicle(checkpoints = [], operationVehicleId) {
  const list = Array.isArray(checkpoints) ? checkpoints : []
  if (!operationVehicleId) {
    return applyCurrentPending(list.map((checkpoint) => ({ ...checkpoint })))
  }

  return applyCurrentPending(list.map((checkpoint) => {
    const arrivals = Array.isArray(checkpoint.vehicleArrivals) ? checkpoint.vehicleArrivals : []
    const mine = arrivals.find((arrival) => sameId(arrival.operationVehicleId, operationVehicleId))
    const completedAt = mine?.completedAt || null
    const arrivedAt = mine?.arrivedAt || null
    let progressStatus = null
    if (completedAt || String(mine?.progressStatus || '').toUpperCase() === 'COMPLETED') {
      progressStatus = 'COMPLETED'
    } else if (arrivedAt || String(mine?.progressStatus || '').toUpperCase() === 'ARRIVED') {
      progressStatus = 'ARRIVED'
    }
    return {
      ...checkpoint,
      progressStatus,
      arrivedAt,
      completedAt,
      vehicleArrivals: mine ? [mine] : [],
    }
  }))
}

export function mergeCheckpointEvent(checkpoints = [], value) {
  if (!value?.checkpointId) return checkpoints
  return checkpoints.map((item) => {
    if (!sameId(item.id, value.checkpointId)) return item
    const vehicleId = value.operationVehicleId
    const arrivals = Array.isArray(item.vehicleArrivals) ? [...item.vehicleArrivals] : []
    if (!vehicleId) {
      return {
        ...item,
        progressStatus: value.progressStatus ?? item.progressStatus,
        arrivedAt: value.arrivedAt ?? value.recordedAt ?? item.arrivedAt,
        completedAt: value.completedAt ?? item.completedAt,
        candidate: value.candidate ?? item.candidate,
        candidateAt: value.recordedAt ?? item.candidateAt,
      }
    }
    const index = arrivals.findIndex((arrival) => sameId(arrival.operationVehicleId, vehicleId))
    const previous = index >= 0 ? arrivals[index] : {}
    const nextArrival = {
      ...previous,
      operationVehicleId: vehicleId,
      vehicleLabel: value.vehicleLabel || previous.vehicleLabel || 'Xe',
      arrivedAt: value.arrivedAt ?? previous.arrivedAt,
      completedAt: value.completedAt ?? previous.completedAt,
      source: value.source ?? previous.source,
      progressStatus: value.progressStatus ?? previous.progressStatus,
    }
    const nextArrivals = [...arrivals]
    if (index >= 0) nextArrivals[index] = nextArrival
    else nextArrivals.push(nextArrival)
    return { ...item, vehicleArrivals: nextArrivals }
  })
}
