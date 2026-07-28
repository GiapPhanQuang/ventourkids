import { axiosClient } from '../../../core/network/axiosClient'
import { getTrackerByCode, listTrackers } from '../../resource/api/trackerApi'

const unwrap = (response) => response?.data?.data

/** Same gps_devices table as VehiclesTab tracker picker. */
export async function listAvailableGpsDevices() {
  try {
    return (await listTrackers({ status: 'AVAILABLE' })) || []
  } catch {
    return []
  }
}

/**
 * Assign SELECTED_STUDENT GPS via tracking assignments API.
 * Resolves device id from tracker registry (gps_devices).
 */
export async function assignSelectedStudentTracker({
  deviceCode,
  operationPlanId,
  rosterStudentId,
  selectedTrackerReason,
  schoolConfirmedAuthorization,
}) {
  const tracker = await getTrackerByCode(deviceCode.trim())
  const deviceId = tracker?.id
  if (!deviceId) {
    throw new Error(`Không tìm thấy thiết bị GPS với mã ${deviceCode}`)
  }
  const response = await axiosClient.post('/v1/tracking/assignments', {
    deviceId,
    deviceCode: deviceCode.trim(),
    operationPlanId,
    targetType: 'SELECTED_STUDENT',
    rosterStudentId,
    targetId: rosterStudentId,
    selectedTrackerReason,
    schoolConfirmedAuthorization,
  })
  return unwrap(response)
}

export async function listPlanTrackerAssignments(operationPlanId) {
  const response = await axiosClient.get(`/v1/tracking/assignments/operations/${operationPlanId}`)
  return unwrap(response) || []
}

export async function unassignTracker(assignmentId) {
  const response = await axiosClient.delete(`/v1/tracking/assignments/${assignmentId}`)
  return unwrap(response)
}
