import { axiosClient } from '../../../core/network/axiosClient'

const BASE_URL = '/v1/livestreams'

/**
 * Lấy danh sách livestream đang LIVE
 * W-LS-01: Live Operations Panel
 */
export async function getActiveLivestreamSessions() {
  const { data } = await axiosClient.get(`${BASE_URL}/active`)
  return data.data
}

/**
 * Lấy subscriber token để Viewer xem stream
 * @param {string} tourId
 * @param {string} [sessionId] — bắt buộc khi tour có nhiều luồng LIVE
 */
export async function getViewerToken(tourId, sessionId) {
  const { data } = await axiosClient.get(`${BASE_URL}/${tourId}/watch`, {
    params: sessionId ? { sessionId } : {},
  })
  return data.data // { sessionId, token, wsUrl }
}

/**
 * Danh sách livestream parent được xem (cross-tour)
 */
export async function getParentActiveLivestreams() {
  const { data } = await axiosClient.get('/v1/parent/livestreams/active')
  return data.data
}

/**
 * Admin/Manager dừng một stream đang chạy
 */
export async function stopLivestream(tourId) {
  const { data } = await axiosClient.post(`${BASE_URL}/${tourId}/stop`)
  return data
}

/**
 * Lấy danh sách chat và reaction của một session
 */
export async function getLivestreamInteractions(sessionId) {
  const { data } = await axiosClient.get(`${BASE_URL}/sessions/${sessionId}/interactions`)
  return data.data.content // Spring Boot Page object has 'content' array
}

/**
 * Gửi chat hoặc reaction
 * @param {string} sessionId
 * @param {'CHAT'|'REACTION'} type
 * @param {string} payload - Nội dung chat hoặc loại reaction (heart, wow, clap...)
 */
export async function sendInteraction(sessionId, type, payload, senderName, senderRole) {
  const { data } = await axiosClient.post(`${BASE_URL}/interactions`, {
    sessionId,
    type,
    payload,
    senderName,
    senderRole,
  })
  return data.data
}

/**
 * Lấy danh sách video đã lưu gần đây trên toàn nền tảng (VOD Replay)
 * W-LS-01: Live Operations Panel
 */
export async function getRecentReplays(limit = 10) {
  const { data } = await axiosClient.get(`${BASE_URL}/replays/recent`, { params: { limit } })
  return data.data // Array of ReplaySessionResponse
}

/**
 * Lấy thông tin chi tiết một phiên livestream theo tourId
 * @param {string} tourId
 * @param {string} [sessionId] — khi tour có nhiều luồng LIVE
 */
export async function getLivestreamSession(tourId, sessionId) {
  const { data } = await axiosClient.get(`${BASE_URL}/${tourId}/session`, {
    params: sessionId ? { sessionId } : {},
  })
  return data
}

/**
 * Lấy danh sách các phiên livestream đã kết thúc của một tour (VOD Replay)
 * W-LS-03: Replay History Page
 */
export async function getReplaySessions(tourId) {
  const { data } = await axiosClient.get(`${BASE_URL}/${tourId}/replays`)
  return data.data // Array of ReplaySessionResponse
}

/**
 * Lấy presigned S3 URL để phát lại video của một phiên
 * W-LS-04: Replay Player Page
 * @returns { presignedUrl, expiresAt, title, startedAt, endedAt, durationSeconds }
 */
export async function getReplayPresignedUrl(sessionId) {
  const { data } = await axiosClient.get(`${BASE_URL}/sessions/${sessionId}/replay-url`)
  return data.data // ReplayUrlResponse
}

