import { describe, expect, it } from 'vitest'

import { checkpointsForVehicle, mergeCheckpointEvent } from './checkpointProgress'

const checkpoints = [
  {
    id: 'cp-school',
    name: 'Đón học sinh tại trường',
    kind: 'PICKUP',
    progressStatus: 'COMPLETED',
    arrivedAt: '2026-08-30T01:00:00Z',
    vehicleArrivals: [
      { operationVehicleId: 'v1', progressStatus: 'COMPLETED', arrivedAt: '2026-08-30T01:00:00Z', completedAt: '2026-08-30T01:20:00Z' },
      { operationVehicleId: 'v2', progressStatus: 'ARRIVED', arrivedAt: '2026-09-03T02:10:00Z' },
    ],
  },
  {
    id: 'cp-visit',
    name: 'Tham quan địa danh',
    kind: 'NORMAL',
    progressStatus: 'COMPLETED',
    arrivedAt: '2026-08-30T03:00:00Z',
    vehicleArrivals: [
      { operationVehicleId: 'v1', progressStatus: 'COMPLETED', arrivedAt: '2026-08-30T03:00:00Z', completedAt: '2026-08-30T04:00:00Z' },
    ],
  },
  {
    id: 'cp-end',
    name: 'Trả học sinh',
    kind: 'DROPOFF',
    progressStatus: 'ARRIVED',
    arrivedAt: '2026-08-30T06:00:00Z',
    vehicleArrivals: [
      { operationVehicleId: 'v1', progressStatus: 'ARRIVED', arrivedAt: '2026-08-30T06:00:00Z' },
    ],
  },
]

describe('checkpointsForVehicle', () => {
  it('keeps another HDV from inheriting a completed stop', () => {
    const forV2 = checkpointsForVehicle(checkpoints, 'v2')
    expect(forV2.map((item) => item.progressStatus)).toEqual(['ARRIVED', 'CURRENT', 'PENDING'])
    expect(forV2[0].arrivedAt).toBe('2026-09-03T02:10:00Z')
    expect(forV2[1].arrivedAt).toBeNull()
  })

  it('shows the selected vehicle journey, not the tour-wide rollup', () => {
    const forV1 = checkpointsForVehicle(checkpoints, 'v1')
    expect(forV1.map((item) => item.progressStatus)).toEqual(['COMPLETED', 'COMPLETED', 'ARRIVED'])
  })
})

describe('mergeCheckpointEvent', () => {
  it('patches only the vehicle that arrived', () => {
    const next = mergeCheckpointEvent(checkpoints, {
      checkpointId: 'cp-visit',
      operationVehicleId: 'v2',
      progressStatus: 'ARRIVED',
      arrivedAt: '2026-09-03T04:30:00Z',
    })
    const visit = next.find((item) => item.id === 'cp-visit')
    expect(visit.vehicleArrivals).toHaveLength(2)
    expect(visit.vehicleArrivals.find((item) => item.operationVehicleId === 'v2').arrivedAt)
      .toBe('2026-09-03T04:30:00Z')
    expect(checkpointsForVehicle(next, 'v2').map((item) => item.progressStatus))
      .toEqual(['ARRIVED', 'ARRIVED', 'CURRENT'])
  })
})
