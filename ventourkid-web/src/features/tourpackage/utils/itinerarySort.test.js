import { describe, expect, test } from 'vitest'

import { compareItineraryItems, reindexSortOrder, sortItinerary, validateItineraryDestinationBlocks } from './itinerarySort'

const item = (overrides) => ({
  id: overrides.id ?? 'id',
  kind: 'NORMAL',
  dayNo: 1,
  timeOfDay: '08:00',
  sortOrder: 0,
  ...overrides,
})

describe('itinerarySort', () => {
  test('sorts NORMAL items by day then time regardless of sortOrder', () => {
    const items = [
      item({ id: 'a', timeOfDay: '14:00', sortOrder: 0 }),
      item({ id: 'b', timeOfDay: '08:00', sortOrder: 1 }),
    ]

    expect(sortItinerary(items).map((it) => it.id)).toEqual(['b', 'a'])
  })

  test('keeps PICKUP first and DROPOFF last', () => {
    const items = [
      item({ id: 'drop', kind: 'DROPOFF', timeOfDay: '17:00', sortOrder: 0 }),
      item({ id: 'late', timeOfDay: '14:00', sortOrder: 1 }),
      item({ id: 'pick', kind: 'PICKUP', timeOfDay: '07:00', sortOrder: 2 }),
      item({ id: 'early', timeOfDay: '08:00', sortOrder: 3 }),
    ]

    expect(sortItinerary(items).map((it) => it.id)).toEqual(['pick', 'early', 'late', 'drop'])
  })

  test('uses sortOrder as tie-breaker for same day and time', () => {
    const left = item({ id: 'second', sortOrder: 2 })
    const right = item({ id: 'first', sortOrder: 1 })

    expect(compareItineraryItems(left, right)).toBeGreaterThan(0)
    expect(sortItinerary([left, right]).map((it) => it.id)).toEqual(['first', 'second'])
  })

  test('reindexSortOrder assigns contiguous sortOrder after sorting', () => {
    const items = [
      item({ id: 'a', timeOfDay: '14:00', sortOrder: 5 }),
      item({ id: 'b', timeOfDay: '08:00', sortOrder: 9 }),
      item({ id: 'pick', kind: 'PICKUP', timeOfDay: '07:00', sortOrder: 2 }),
    ]

    const reindexed = reindexSortOrder(items)

    expect(reindexed.map((it) => it.id)).toEqual(['pick', 'b', 'a'])
    expect(reindexed.map((it) => it.sortOrder)).toEqual([0, 1, 2])
  })

  test('rejects interleaved destinations on the same day', () => {
    const items = [
      item({ id: 'a', destinationName: 'Địa điểm 1', timeOfDay: '08:00' }),
      item({ id: 'b', destinationName: 'Địa điểm 2', timeOfDay: '10:00' }),
      item({ id: 'c', destinationName: 'Địa điểm 1', timeOfDay: '14:00' }),
    ]

    expect(validateItineraryDestinationBlocks(items)).toEqual({
      valid: false,
      message: expect.stringContaining('không được xen kẽ'),
    })
  })

  test('allows contiguous destination blocks on the same day', () => {
    const items = [
      item({ id: 'a', destinationName: 'Địa điểm 1', timeOfDay: '08:00' }),
      item({ id: 'b', destinationName: 'Địa điểm 1', timeOfDay: '14:00' }),
      item({ id: 'c', destinationName: 'Địa điểm 2', timeOfDay: '16:00' }),
    ]

    expect(validateItineraryDestinationBlocks(items)).toEqual({ valid: true })
  })

  test('resets destination blocks across different days', () => {
    const items = [
      item({ id: 'a', destinationName: 'Địa điểm 1', dayNo: 1, timeOfDay: '08:00' }),
      item({ id: 'b', destinationName: 'Địa điểm 2', dayNo: 1, timeOfDay: '10:00' }),
      item({ id: 'c', destinationName: 'Địa điểm 1', dayNo: 2, timeOfDay: '08:00' }),
    ]

    expect(validateItineraryDestinationBlocks(items)).toEqual({ valid: true })
  })
})
