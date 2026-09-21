import { describe, expect, it } from 'vitest'

import { isSalesTransferLocked, isTerminalPlan } from './salesAssignment'

describe('salesAssignment', () => {
  it('locks sales transfer after contract is signed or booking is confirmed', () => {
    expect(isSalesTransferLocked({ status: 'PROPOSAL_SENT', salesTransferLocked: true })).toBe(true)
    expect(isSalesTransferLocked({ status: 'CONFIRMED' })).toBe(true)
    expect(isSalesTransferLocked({ status: 'ONGOING' })).toBe(true)
    expect(isSalesTransferLocked({ status: 'COMPLETED' })).toBe(true)
    expect(isSalesTransferLocked({ status: 'IN_CONSULTATION', operationPlanStatus: 'CANCELLED' })).toBe(true)
  })

  it('allows sales transfer before sign/finalize', () => {
    expect(isSalesTransferLocked({ status: 'PENDING' })).toBe(false)
    expect(isSalesTransferLocked({ status: 'IN_CONSULTATION' })).toBe(false)
    expect(isSalesTransferLocked({ status: 'PROPOSAL_SENT', salesTransferLocked: false })).toBe(false)
    expect(isSalesTransferLocked({ status: 'ACCEPTED' })).toBe(false)
  })

  it('keeps operator terminal lock separate from sales-only signed lock', () => {
    expect(isTerminalPlan({ status: 'CONFIRMED' })).toBe(false)
    expect(isTerminalPlan({ status: 'PROPOSAL_SENT', salesTransferLocked: true })).toBe(false)
    expect(isTerminalPlan({ status: 'COMPLETED' })).toBe(true)
  })
})
