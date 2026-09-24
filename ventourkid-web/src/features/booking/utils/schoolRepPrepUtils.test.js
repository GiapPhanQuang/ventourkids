import { describe, expect, it } from 'vitest'

import {
  buildVehicleSeatingBoard,
  formatExecutionSummary,
  previewCheckpoints,
  sortPlanItemsChronologically,
  summarizePrepTasks,
} from './schoolRepPrepUtils'

describe('schoolRepPrepUtils', () => {
  it('summarizePrepTasks computes percent and important pending', () => {
    const summary = summarizePrepTasks([
      { status: 'DONE', important: true },
      { status: 'TODO', important: true },
      { status: 'NOT_APPLICABLE', important: false },
    ])
    expect(summary).toMatchObject({
      done: 2,
      total: 3,
      percent: 67,
      importantPending: 1,
      importantTotal: 2,
      importantDone: 1,
    })
  })

  it('summarizePrepTasks treats an empty checklist as complete', () => {
    expect(summarizePrepTasks([])).toMatchObject({
      done: 0,
      total: 0,
      percent: 100,
      importantDone: 0,
      importantTotal: 0,
      importantPercent: 100,
    })
    expect(summarizePrepTasks(null).percent).toBe(100)
  })

  it('buildVehicleSeatingBoard groups students and accompanying by vehicle', () => {
    const vehicles = [
      { id: 'v1', plateNumber: '51A-1' },
      { id: 'v2', plateNumber: '51A-2' },
    ]
    const students = [
      { id: 's1', fullName: 'A', operationVehicleId: 'v1' },
      { id: 's2', fullName: 'B', operationVehicleId: null },
      { id: 's3', fullName: 'C', operationVehicleId: 'v2' },
    ]
    const accompanying = [
      { id: 'a1', fullName: 'GV', operationVehicleId: 'v1', participantRole: 'TEACHER' },
      { id: 'g1', fullName: 'HDV', operationVehicleId: 'v1', participantRole: 'TOUR_GUIDE' },
      { id: 'a2', fullName: 'PH', operationVehicleId: null, participantRole: 'PARENT' },
    ]

    const board = buildVehicleSeatingBoard(vehicles, students, accompanying)

    expect(board.vehicles[0].students.map((s) => s.id)).toEqual(['s1'])
    expect(board.vehicles[0].accompanying.map((a) => a.id)).toEqual(['a1'])
    expect(board.vehicles[1].students.map((s) => s.id)).toEqual(['s3'])
    expect(board.unassigned.students.map((s) => s.id)).toEqual(['s2'])
    expect(board.unassigned.accompanying.map((a) => a.id)).toEqual(['a2'])
  })

  it('previewCheckpoints returns first N sorted by sortOrder', () => {
    const preview = previewCheckpoints(
      [
        { id: 'c3', sortOrder: 3, name: 'C' },
        { id: 'c1', sortOrder: 1, name: 'A' },
        { id: 'c2', sortOrder: 2, name: 'B' },
        { id: 'c4', sortOrder: 4, name: 'D' },
      ],
      2,
    )
    expect(preview.map((c) => c.id)).toEqual(['c1', 'c2'])
  })

  it('formatExecutionSummary renders status and vehicle progress', () => {
    expect(
      formatExecutionSummary({
        status: 'IN_PROGRESS',
        completedVehicles: 1,
        totalVehicles: 3,
      }),
    ).toBe('Đang thực hiện · 1/3 xe')
  })

  it('sortPlanItemsChronologically orders by plannedStart then sortOrder', () => {
    const sorted = sortPlanItemsChronologically([
      { id: 'headcount', plannedStart: '2026-08-26T07:00:00+07:00', sortOrder: 99, title: 'Sĩ số thực tế' },
      { id: 'later', plannedStart: '2026-08-26T08:00:00+07:00', sortOrder: 2, title: 'Điểm danh rời' },
      { id: 'pickup', plannedStart: '2026-08-26T07:00:00+07:00', sortOrder: 1, title: 'Điểm danh đón' },
      { id: 'inspect', plannedStart: '2026-08-26T07:00:00+07:00', sortOrder: 0, title: 'Kiểm tra xe' },
    ])
    expect(sorted.map((i) => i.id)).toEqual(['inspect', 'pickup', 'headcount', 'later'])
  })
})
