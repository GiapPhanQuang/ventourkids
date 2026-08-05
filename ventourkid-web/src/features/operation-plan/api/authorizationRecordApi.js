import { axiosClient, unwrap } from './operationPlanHttp'

export const AUTHORIZATION_SCOPES = Object.freeze([
  'FACE_ATTENDANCE',
])

export const AUTHORIZATION_SCOPE_LABELS = Object.freeze({
  FACE_ATTENDANCE: 'Điểm danh khuôn mặt',
})

export async function listAuthorizationRecords(operationPlanId, rosterStudentId) {
  const response = await axiosClient.get(
    `/v1/operation-plans/${operationPlanId}/authorization-records`,
    { params: rosterStudentId ? { rosterStudentId } : undefined },
  )
  return unwrap(response, [])
}
