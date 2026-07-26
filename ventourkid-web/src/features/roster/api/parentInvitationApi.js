import { axiosClient } from '../../../core/network/axiosClient'

function unwrap(response, fallback) {
  const body = response.data
  if (!body?.success) {
    throw {
      status: body?.status,
      message: body?.message || 'Request failed.',
      details: body?.data ?? body,
    }
  }
  return body.data ?? fallback
}

/**
 * API module for parent invitation management (Track A — Guardian SMS Invitations).
 *
 * Base path: /api/v1/operation-plans/{operationPlanId}/parent-invitations
 */
export const parentInvitationApi = {
  /**
   * Invite parents for selected roster students on an operation plan.
   * @param {string} operationPlanId - UUID of the operation plan
   * @param {string[]} rosterStudentIds - Array of roster student UUIDs to invite
   * @returns {Promise<ParentInvitationBatchResponse>}
   */
  inviteParents: async (operationPlanId, rosterStudentIds) => {
    const response = await axiosClient.post(
      `/v1/operation-plans/${operationPlanId}/parent-invitations`,
      { rosterStudentIds },
    )
    return unwrap(response)
  },

  /**
   * Resend invitations for pending (unactivated) accounts.
   * @param {string} operationPlanId
   * @param {string[]} rosterStudentIds
   * @returns {Promise<ParentInvitationBatchResponse>}
   */
  resendInvitations: async (operationPlanId, rosterStudentIds) => {
    const response = await axiosClient.post(
      `/v1/operation-plans/${operationPlanId}/parent-invitations/resend`,
      { rosterStudentIds },
    )
    return unwrap(response)
  },

  /**
   * List invitation statuses for all students in a plan.
   * @param {string} operationPlanId
   * @returns {Promise<ParentInvitationItemResult[]>}
   */
  listInvitations: async (operationPlanId) => {
    const response = await axiosClient.get(
      `/v1/operation-plans/${operationPlanId}/parent-invitations`,
    )
    return unwrap(response, [])
  },
}

/**
 * API module for field-adult invitation management (Track B — Teacher/AccompanyingParent).
 *
 * Base path: /api/v1/operation-plans/{operationPlanId}/field-invitations
 */
export const fieldInvitationApi = {
  /**
   * Invite field adults for selected accompanying rows.
   * @param {string} operationPlanId
   * @param {string[]} accompanyingIds
   * @returns {Promise<FieldInvitationBatchResponse>}
   */
  inviteFieldAdults: async (operationPlanId, accompanyingIds) => {
    const response = await axiosClient.post(
      `/v1/operation-plans/${operationPlanId}/field-invitations`,
      { accompanyingIds },
    )
    return unwrap(response)
  },

  /**
   * Resend field-adult invitations.
   * @param {string} operationPlanId
   * @param {string[]} accompanyingIds
   * @returns {Promise<FieldInvitationBatchResponse>}
   */
  resendFieldInvitations: async (operationPlanId, accompanyingIds) => {
    const response = await axiosClient.post(
      `/v1/operation-plans/${operationPlanId}/field-invitations/resend`,
      { accompanyingIds },
    )
    return unwrap(response)
  },

  /**
   * List field invitation statuses for all accompanying adults in a plan.
   * @param {string} operationPlanId
   * @returns {Promise<FieldInvitationItemResult[]>}
   */
  listFieldInvitations: async (operationPlanId) => {
    const response = await axiosClient.get(
      `/v1/operation-plans/${operationPlanId}/field-invitations`,
    )
    return unwrap(response, [])
  },
}
