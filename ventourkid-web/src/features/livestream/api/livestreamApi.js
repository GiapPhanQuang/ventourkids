import axios from 'axios'

const BASE_URL = '/api/v1/livestreams'

/**
 * Lấy danh sách livestream đang LIVE
 * W-LS-01: Live Operations Panel
 */
export async function getActiveLivestreamSessions() {
  const { data } = await axios.get(`${BASE_URL}/active`)
  return data.data
}

/**
 * Lấy subscriber token để Viewer xem stream
 * W-LS-02: Viewer Page
 */
export async function getViewerToken(tourId) {
  const { data } = await axios.get(`${BASE_URL}/${tourId}/watch`)
  return data.data // { sessionId, token, wsUrl }
}

/**
 * Admin/Manager dừng một stream đang chạy
 */
export async function stopLivestream(tourId) {
  const { data } = await axios.post(`${BASE_URL}/${tourId}/stop`)
  return data
}

/**
 * Lấy danh sách chat và reaction của một session
 */
export async function getLivestreamInteractions(sessionId) {
  const { data } = await axios.get(`${BASE_URL}/sessions/${sessionId}/interactions`)
  return data.data.content // Spring Boot Page object has 'content' array
}

/**
 * Gửi chat hoặc reaction
 * @param {string} sessionId
 * @param {'CHAT'|'REACTION'} type
 * @param {string} payload - Nội dung chat hoặc loại reaction (heart, wow, clap...)
 */
export async function sendInteraction(sessionId, type, payload, senderName, senderRole) {
  const { data } = await axios.post(`${BASE_URL}/interactions`, {
    sessionId,
    type,
    payload,
    senderName,
    senderRole,
  })
  return data.data
}

/**
 * Lấy thông tin chi tiết một phiên livestream theo tourId
 */
export async function getLivestreamSession(tourId) {
  const { data } = await axios.get(`${BASE_URL}/${tourId}/session`)
  return data
}
