import { displayPersonName } from '../../roster/constants'

export const PARENT_TRIP_LINK_STATUS = {
  LINKED: 'LINKED',
  NOT_LINKED: 'NOT_LINKED',
  ACTIVE: 'ACTIVE',
}

const TRIP_LINK_LABELS = {
  LINKED: 'Đã liên kết',
  NOT_LINKED: 'Chưa liên kết',
  ACTIVE: 'Đang liên kết',
}

export function tripLinkStatusLabel(status) {
  return TRIP_LINK_LABELS[status] || TRIP_LINK_LABELS.ACTIVE
}

export function getParentTripKey(item = {}) {
  return [item.rosterStudentId, item.operationPlanId || item.bookingId]
    .filter(Boolean)
    .join(':')
}

export function getActivityLinkKey(item = {}) {
  return [item.operationPlanId, item.bookingId]
    .filter(Boolean)
    .join(':')
}

export function getDisplayName(item = {}) {
  return displayPersonName(
    item.fullName || item.studentDisplayName || item.displayName,
    item.fullNameMasked,
    'Học sinh',
  )
}

export function normalizeTripCandidate(candidate = {}) {
  const linkStatus = candidate.linkStatus || PARENT_TRIP_LINK_STATUS.NOT_LINKED
  return {
    ...candidate,
    linkStatus,
    childLinkKey: getParentTripKey(candidate),
    activityLinkKey: getActivityLinkKey(candidate),
    studentDisplayName: getDisplayName(candidate),
  }
}

export function normalizeLinkedChild(child = {}) {
  const tripLinkStatus = child.tripLinkStatus || PARENT_TRIP_LINK_STATUS.ACTIVE
  const fullName = getDisplayName(child)
  return {
    ...child,
    childLinkKey: getParentTripKey(child),
    tripLinkStatus,
    fullName,
    displayName: displayPersonName(child.displayName, fullName, fullName),
  }
}

export function normalizeTripCandidates(items) {
  return Array.isArray(items) ? items.map(normalizeTripCandidate) : []
}

export function normalizeLinkedChildren(items) {
  return Array.isArray(items) ? items.map(normalizeLinkedChild) : []
}

export function isLinkedTripCandidate(candidate = {}) {
  return candidate.linkStatus === PARENT_TRIP_LINK_STATUS.LINKED
}
