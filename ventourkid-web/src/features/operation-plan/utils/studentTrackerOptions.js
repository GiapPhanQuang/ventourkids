export function formatVehicleLabel(v) {
  if (!v) return 'xe trong plan'
  const label = v.externalLabel || v.vehicleType || 'Xe'
  const plate = v.plateNumber ? ` ${v.plateNumber}` : ''
  const typeHint = v.externalLabel && v.vehicleType ? ` · ${v.vehicleType}` : ''
  return `${label}${plate}${typeHint}`.trim()
}

/**
 * Tracker picker for SELECTED_STUDENT — mirrors VehiclesTab semantics:
 * live vehicle assignment > reserved on another vehicle slot > registry IN_USE > available.
 */
export function buildStudentTrackerOptions({ trackers, plan, assignments, currentStudentId }) {
  const reservedByVehicle = new Map()
  for (const vehicle of plan?.vehicles || []) {
    if (!vehicle.trackerDeviceCode) continue
    reservedByVehicle.set(String(vehicle.trackerDeviceCode).toUpperCase(), formatVehicleLabel(vehicle))
  }

  const liveByDeviceCode = new Map()
  for (const assignment of assignments || []) {
    if (!assignment.active || !assignment.deviceCode) continue
    liveByDeviceCode.set(String(assignment.deviceCode).toUpperCase(), assignment)
  }

  return (trackers || []).map((tracker) => {
    const code = tracker.deviceCode || ''
    const codeUpper = code.toUpperCase()
    const live = liveByDeviceCode.get(codeUpper)
    let disabled = false
    let label = code

    if (live?.targetType === 'VEHICLE') {
      const vehicle = (plan?.vehicles || []).find((v) => v.id === live.operationVehicleId)
      disabled = true
      label += ` · đang gắn xe ${formatVehicleLabel(vehicle)}`
    } else if (
      live?.targetType === 'SELECTED_STUDENT'
      && live.rosterStudentId
      && live.rosterStudentId !== currentStudentId
    ) {
      disabled = true
      label += ' · đang gắn HS khác'
    } else if (tracker.status === 'IN_USE') {
      disabled = true
      label += ' · đang sử dụng (không gắn được)'
    } else if (reservedByVehicle.has(codeUpper)) {
      disabled = true
      label += ` · đã gán ${reservedByVehicle.get(codeUpper)} trong plan`
    } else if (tracker.status === 'AVAILABLE') {
      label += ' · sẵn sàng'
    }

    return { ...tracker, deviceCode: code, disabled, label }
  })
}
