import axios from 'axios'

const BASE_URL = '/api/v1/livestreams'

/**
 * Lấy danh sách livestream đang LIVE
 * W-LS-01: Live Operations Panel
 */
export async function getActiveLivestreamSessions() {
  const { data } = await axios.get(`${BASE_URL}/active`)
  return data
}

/**
 * Lấy subscriber token để Viewer xem stream
 * W-LS-02: Viewer Page
 */
export async function getViewerToken(tourId) {
  const { data } = await axios.get(`${BASE_URL}/${tourId}/watch`)
  return data // { token: 'eyJ...' }
}

/**
 * Admin/Manager dừng một stream đang chạy
 */
export async function stopLivestream(tourId) {
  const { data } = await axios.post(`${BASE_URL}/stop`, { tourId })
  return data
}

/**
 * Lấy danh sách chat và reaction của một session
 */
export async function getLivestreamInteractions(tourId) {
  const { data } = await axios.get(`${BASE_URL}/${tourId}/interactions`)
  return data
}

/**
 * Gửi chat hoặc reaction
 * @param {string} tourId
 * @param {'CHAT'|'REACTION'} type
 * @param {string} payload - Nội dung chat hoặc loại reaction (heart, wow, clap...)
 */
export async function sendInteraction(tourId, type, payload) {
  const { data } = await axios.post(`${BASE_URL}/interactions`, {
    tourId,
    type,
    payload,
  })
  return data
}

/**
 * Lấy thông tin chi tiết một phiên livestream theo tourId
 */
export async function getLivestreamSession(tourId) {
  const { data } = await axios.get(`${BASE_URL}/${tourId}/session`)
  return data
}
