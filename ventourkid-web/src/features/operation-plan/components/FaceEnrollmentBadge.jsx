/* eslint-disable react-refresh/only-export-components */
/** Face enrollment status labels for operator operation-plan UI. */

export const FACE_ENROLLMENT_STATUS = {
  ACTIVE: 'ACTIVE',
  ENROLLING: 'ENROLLING',
  NEEDS_RECAPTURE: 'NEEDS_RECAPTURE',
  NOT_ENROLLED: 'NOT_ENROLLED',
}

const FACE_STATUS_META = {
  ACTIVE: {
    label: 'Đủ',
    className: 'bg-emerald-50 text-emerald-800',
    short: 'Đủ',
  },
  ENROLLING: {
    label: 'Đang xử lý',
    className: 'bg-sky-50 text-sky-800',
    short: 'Xử lý',
  },
  NEEDS_RECAPTURE: {
    label: 'Cần chụp lại',
    className: 'bg-amber-50 text-amber-800',
    short: 'Chụp lại',
  },
  NOT_ENROLLED: {
    label: 'Thiếu',
    className: 'bg-rose-50 text-rose-800',
    short: 'Thiếu',
  },
}

export function faceEnrollmentMeta(status) {
  return FACE_STATUS_META[status] || FACE_STATUS_META.NOT_ENROLLED
}

export function isFaceEnrollmentComplete(status) {
  return status === FACE_ENROLLMENT_STATUS.ACTIVE
}

export function FaceEnrollmentBadge({ status, compact = false }) {
  const meta = faceEnrollmentMeta(status)
  return (
    <span
      className={`inline-flex rounded px-1.5 py-0.5 text-[10px] font-medium ${meta.className}`}
      title={meta.label}
    >
      {compact ? meta.short : meta.label}
    </span>
  )
}

export default FaceEnrollmentBadge
