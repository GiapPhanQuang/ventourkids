/** PICKUP always first, DROPOFF always last; NORMAL stops follow day/time. */
export const KIND_RANK = { PICKUP: 0, NORMAL: 1, DROPOFF: 2 }

export const ITINERARY_DESTINATION_INTERLEAVED_MESSAGE =
  'Lịch trình không hợp lệ: trong cùng một ngày, không được xen kẽ hoạt động giữa các địa điểm. Hãy hoàn thành tất cả hoạt động tại một địa điểm trước khi chuyển sang địa điểm khác.'

export function itineraryDestinationKey(item) {
  if (item.destinationId) return String(item.destinationId)
  if (item.destinationName) return item.destinationName
  return ''
}

export function compareItineraryItems(a, b) {
  const rankA = KIND_RANK[a.kind] ?? 1
  const rankB = KIND_RANK[b.kind] ?? 1

  if (rankA === 0 && rankB !== 0) return -1
  if (rankB === 0 && rankA !== 0) return 1
  if (rankA === 2 && rankB !== 2) return 1
  if (rankB === 2 && rankA !== 2) return -1

  const day = (a.dayNo ?? 1) - (b.dayNo ?? 1)
  if (day !== 0) return day

  const time = (a.timeOfDay ?? '').localeCompare(b.timeOfDay ?? '')
  if (time !== 0) return time

  const kind = rankA - rankB
  if (kind !== 0) return kind

  return (a.sortOrder ?? 0) - (b.sortOrder ?? 0)
}

export function sortItinerary(items) {
  return [...items].sort(compareItineraryItems)
}

/** Re-sort by timeline and assign contiguous sortOrder values for API payloads. */
export function reindexSortOrder(items) {
  return sortItinerary(items).map((item, index) => ({
    ...item,
    sortOrder: index,
  }))
}

/**
 * Within each day, NORMAL stops must form contiguous destination blocks in timeline order.
 * Revisiting a destination after visiting another on the same day is invalid.
 */
export function validateItineraryDestinationBlocks(items) {
  const normalItems = sortItinerary((items ?? []).filter((item) => (item.kind ?? 'NORMAL') === 'NORMAL'))
  const byDay = new Map()

  for (const item of normalItems) {
    const day = item.dayNo ?? 1
    if (!byDay.has(day)) byDay.set(day, [])
    byDay.get(day).push(item)
  }

  for (const dayItems of byDay.values()) {
    const sorted = sortItinerary(dayItems)
    let currentDest = null
    const finished = new Set()

    for (const item of sorted) {
      const dest = itineraryDestinationKey(item)
      if (!dest) continue

      if (dest !== currentDest) {
        if (finished.has(dest)) {
          return { valid: false, message: ITINERARY_DESTINATION_INTERLEAVED_MESSAGE }
        }
        if (currentDest) finished.add(currentDest)
        currentDest = dest
      }
    }
  }

  return { valid: true }
}
