/**
 * Sĩ số cam kết theo đề xuất/hợp đồng (ưu tiên proposal đã chấp nhận),
 * fallback booking.expectedStudentCount khi chưa có version.
 */
export function resolveContractedStudentCount({ booking, proposal } = {}) {
  const fromProposal = proposal?.numberOfStudents
  if (fromProposal != null && fromProposal !== '') return Number(fromProposal)
  const fromBooking = booking?.expectedStudentCount
  if (fromBooking != null && fromBooking !== '') return Number(fromBooking)
  return null
}

/** Ví dụ: 40/30 — đã import / theo hợp đồng. */
export function formatImportedVsContracted(imported, contracted) {
  const n = imported ?? 0
  if (contracted == null) return `${n}`
  return `${n}/${contracted}`
}

export function rosterCountDiffers(imported, contracted) {
  return contracted != null && Number(imported ?? 0) !== Number(contracted)
}
