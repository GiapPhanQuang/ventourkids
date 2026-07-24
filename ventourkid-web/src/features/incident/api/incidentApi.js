import { axiosClient } from '../../../core/network/axiosClient'

const FIELD_BASE = '/v1/incidents'
const MANAGEMENT_BASE = '/v1/management/incidents'

// ─── Field-side (Guide / Teacher) ────────────────────────────────────────────

/**
 * List incidents for a tour.
 * UC-INC-01, UC-GUI-03
 * @param {string} tourId
 * @param {string|null} status - IncidentStatus filter
 */
export async function getIncidentsByTour(tourId, status = null) {
  const { data } = await axiosClient.get(FIELD_BASE, {
    params: { tourId, ...(status && { status }) },
  })
  return data.data
}

/**
 * Get full detail of a single incident.
 * @param {string} incidentId
 */
export async function getIncidentById(incidentId) {
  const { data } = await axiosClient.get(`${FIELD_BASE}/${incidentId}`)
  return data.data
}

/**
 * List incidents involving a specific student (UC-PAR-09 parent view).
 * @param {string} studentId
 */
export async function getIncidentsByStudent(studentId) {
  const { data } = await axiosClient.get(`${FIELD_BASE}/by-student/${studentId}`)
  return data.data
}

// ─── Management (Tour Manager) ────────────────────────────────────────────────

/**
 * List incidents for management view.
 * UC-INC-03, UC-INC-04, UC-INC-05
 * @param {Object} filters - { tourId, status }
 */
export async function getManagementIncidents({ tourId, status } = {}) {
  const { data } = await axiosClient.get(MANAGEMENT_BASE, {
    params: {
      ...(tourId && { tourId }),
      ...(status && { status }),
    },
  })
  return data.data
}

/**
 * Acknowledge an incident (UC-INC-03, BR-58).
 * @param {string} incidentId
 */
export async function acknowledgeIncident(incidentId) {
  const { data } = await axiosClient.patch(
    `${MANAGEMENT_BASE}/${incidentId}/acknowledge`
  )
  return data.data
}

/**
 * Escalate an incident severity (UC-INC-04, BR-102).
 * @param {string} incidentId
 * @param {Object} payload - { newSeverity, reason }
 */
export async function escalateIncident(incidentId, payload) {
  const { data } = await axiosClient.patch(
    `${MANAGEMENT_BASE}/${incidentId}/escalate`,
    payload
  )
  return data.data
}

/**
 * Resolve an incident (UC-INC-05, BR-105).
 * @param {string} incidentId
 * @param {Object} payload - { resolutionNote }
 */
export async function resolveIncident(incidentId, payload) {
  const { data } = await axiosClient.patch(
    `${MANAGEMENT_BASE}/${incidentId}/resolve`,
    payload
  )
  return data.data
}

/**
 * Get aggregated incident statistics (UC-INC-06).
 * @param {string|null} tourId
 */
export async function getIncidentStatistics(tourId = null) {
  const { data } = await axiosClient.get(`${MANAGEMENT_BASE}/statistics`, {
    params: { ...(tourId && { tourId }) },
  })
  return data.data
}
