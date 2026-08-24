/**
 * TypeScript-style JSDoc type definitions for the Incident feature (Epic 17).
 *
 * @typedef {Object} IncidentSummary
 * @property {string} id
 * @property {string} tourId
 * @property {string|null} tourInstanceId
 * @property {string|null} tourName
 * @property {string|null} schoolName
 * @property {string|null} reporterName
 * @property {string} reporterRole
 * @property {IncidentType} incidentType
 * @property {IncidentSeverity} severity
 * @property {IncidentStatus} status
 * @property {string} title
 * @property {string} incidentTime       - ISO-8601 string
 * @property {string|null} locationText
 * @property {number} affectedStudentCount
 * @property {string} createdAt          - ISO-8601 string
 * @property {string} updatedAt          - ISO-8601 string
 */

/**
 * @typedef {Object} IncidentDetail
 * @property {string} id
 * @property {string} tourId
 * @property {string|null} tourInstanceId
 * @property {string} reporterId
 * @property {string} reporterRole
 * @property {string|null} tourName
 * @property {string|null} schoolName
 * @property {string|null} reporterName
 * @property {IncidentType} incidentType
 * @property {IncidentSeverity} severity
 * @property {IncidentStatus} status
 * @property {string} title
 * @property {string|null} description
 * @property {string} incidentTime
 * @property {string|null} locationText
 * @property {number|null} latitude
 * @property {number|null} longitude
 * @property {string[]} affectedStudentIds
 * @property {{ id: string, displayName: string }[]|null} affectedStudents
 * @property {string|null} lastCheckpointId
 * @property {string|null} acknowledgedBy
 * @property {string|null} acknowledgedAt
 * @property {string|null} resolvedBy
 * @property {string|null} resolvedAt
 * @property {string|null} resolutionNote
 * @property {boolean} offlineCreated
 * @property {IncidentEvidence[]} evidences
 * @property {Object|null} operationalContextSnapshot
 * @property {string} createdAt
 * @property {string} updatedAt
 */

/**
 * @typedef {Object} IncidentEvidence
 * @property {string} id
 * @property {string} incidentId
 * @property {EvidenceType} evidenceType
 * @property {string|null} fileUrl
 * @property {string|null} noteContent
 * @property {string|null} description
 * @property {string} uploadedBy
 * @property {string} uploadedAt
 */

/**
 * @typedef {Object} IncidentStatistics
 * @property {number} totalIncidents
 * @property {Record<string,number>} countByStatus
 * @property {Record<string,number>} countBySeverity
 * @property {Record<string,number>} countByType
 * @property {number} avgResolutionMinutes
 */

// ─── Enums ────────────────────────────────────────────────────────────────────

/** @enum {string} */
export const IncidentType = {
  MEDICAL: 'MEDICAL',
  BEHAVIORAL: 'BEHAVIORAL',
  INJURY: 'INJURY',
  LOST_STUDENT: 'LOST_STUDENT',
  DELAY: 'DELAY',
  PROPERTY_DAMAGE: 'PROPERTY_DAMAGE',
  OTHER: 'OTHER',
}

/** @enum {string} */
export const IncidentSeverity = {
  LOW: 'LOW',
  MEDIUM: 'MEDIUM',
  HIGH: 'HIGH',
  CRITICAL: 'CRITICAL',
}

/** @enum {string} */
export const IncidentStatus = {
  OPEN: 'OPEN',
  ACKNOWLEDGED: 'ACKNOWLEDGED',
  ESCALATED: 'ESCALATED',
  RESOLVED: 'RESOLVED',
  CLOSED: 'CLOSED',
}

/** @enum {string} */
export const EvidenceType = {
  IMAGE: 'IMAGE',
  VIDEO: 'VIDEO',
  NOTE: 'NOTE',
  TRACKER_SNAPSHOT: 'TRACKER_SNAPSHOT',
  ATTENDANCE_SNAPSHOT: 'ATTENDANCE_SNAPSHOT',
  DOCUMENT: 'DOCUMENT',
}

// ─── UI display helpers ───────────────────────────────────────────────────────

export const INCIDENT_TYPE_LABELS = {
  [IncidentType.MEDICAL]: 'Y tế',
  [IncidentType.BEHAVIORAL]: 'Hành vi',
  [IncidentType.INJURY]: 'Chấn thương',
  [IncidentType.LOST_STUDENT]: '⚠ Mất học sinh',
  [IncidentType.DELAY]: 'Trễ lịch trình',
  [IncidentType.PROPERTY_DAMAGE]: 'Hư hỏng tài sản',
  [IncidentType.OTHER]: 'Khác',
}

export const INCIDENT_SEVERITY_COLORS = {
  [IncidentSeverity.LOW]: '#4CAF50',
  [IncidentSeverity.MEDIUM]: '#FF9800',
  [IncidentSeverity.HIGH]: '#F44336',
  [IncidentSeverity.CRITICAL]: '#9C27B0',
}

export const INCIDENT_SEVERITY_LABELS = {
  [IncidentSeverity.LOW]: 'Thấp',
  [IncidentSeverity.MEDIUM]: 'Trung bình',
  [IncidentSeverity.HIGH]: 'Cao',
  [IncidentSeverity.CRITICAL]: 'Khẩn cấp',
}

export const INCIDENT_STATUS_LABELS = {
  [IncidentStatus.OPEN]: 'Mới',
  [IncidentStatus.ACKNOWLEDGED]: 'Đã tiếp nhận',
  [IncidentStatus.ESCALATED]: 'Đã leo thang',
  [IncidentStatus.RESOLVED]: 'Đã giải quyết',
  [IncidentStatus.CLOSED]: 'Đã đóng',
}

export const INCIDENT_STATUS_COLORS = {
  [IncidentStatus.OPEN]: '#2196F3',
  [IncidentStatus.ACKNOWLEDGED]: '#FF9800',
  [IncidentStatus.ESCALATED]: '#F44336',
  [IncidentStatus.RESOLVED]: '#4CAF50',
  [IncidentStatus.CLOSED]: '#9E9E9E',
}

export const REPORTER_ROLE_LABELS = {
  TOUR_GUIDE: 'Hướng dẫn viên',
  TEACHER: 'Giáo viên',
  TOUR_MANAGER: 'Quản lý tour',
  TOUR_OPERATOR_STAFF: 'Vận hành tour',
  ADMIN: 'Quản trị',
}
