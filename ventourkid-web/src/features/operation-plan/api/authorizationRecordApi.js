import { axiosClient, unwrap } from './operationPlanHttp'

export const AUTHORIZATION_SCOPES = Object.freeze([
  'FACE_ATTENDANCE',
  'MEDIA_VISIBILITY',
  'LIVESTREAM_ACCESS',
  'INDIVIDUAL_TRACKER',
])

export const AUTHORIZATION_SCOPE_LABELS = Object.freeze({
  FACE_ATTENDANCE: 'Điểm danh khuôn mặt',
  MEDIA_VISIBILITY: 'Hiện ảnh/video',
  LIVESTREAM_ACCESS: 'Xem livestream',
  INDIVIDUAL_TRACKER: 'GPS cá nhân',
})

export async function listAuthorizationRecords(operationPlanId, rosterStudentId) {
  const response = await axiosClient.get(
    `/v1/operation-plans/${operationPlanId}/authorization-records`,
    { params: rosterStudentId ? { rosterStudentId } : undefined },
  )
  return unwrap(response, [])
}

/** School Rep (ONLINE) records paper authorizations. */
export async function recordAuthorizationsBySchool(operationPlanId, payload) {
  const response = await axiosClient.post(
    `/v1/operation-plans/${operationPlanId}/authorization-records/school`,
    payload,
  )
  return unwrap(response, [])
}

/** Ops / TM / Sales — OFFLINE schools need schoolConfirmedViaPhone. */
export async function recordAuthorizationsByStaff(operationPlanId, payload) {
  const response = await axiosClient.post(
    `/v1/operation-plans/${operationPlanId}/authorization-records`,
    payload,
  )
  return unwrap(response, [])
}
