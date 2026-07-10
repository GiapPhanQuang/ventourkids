import { axiosClient } from '../../../core/network/axiosClient'

const AI_QUERY_TIMEOUT_MS = 60000

/**
 * @param {string} question
 * @returns {Promise<import('../types/aiAssistant.types').AiQueryResponse>}
 */
export async function askAiQuestion(question) {
  const response = await axiosClient.post(
    '/v1/ai/query',
    { question },
    {
      skipAuthRefresh: true,
      timeout: AI_QUERY_TIMEOUT_MS,
    },
  )

  return response.data
}

/**
 * @param {string} sessionId
 * @returns {Promise<{ id: string, sessionId: string }>}
 */
export async function createOrResumeConversation(sessionId) {
  const response = await axiosClient.post(
    '/v1/ai/conversations',
    { sessionId },
    { skipAuthRefresh: true },
  )
  return response.data
}

/**
 * @param {string} sessionId
 * @returns {Promise<{ id: string, sessionId: string, messages: Array<{ id: string, role: string, content: string }> }>}
 */
export async function getConversationBySession(sessionId) {
  const response = await axiosClient.get(`/v1/ai/conversations/${encodeURIComponent(sessionId)}`, {
    skipAuthRefresh: true,
  })
  return response.data
}

/**
 * @returns {Promise<import('../types/aiAssistant.types').AiChatbotPublicConfig>}
 */
export async function getAiChatbotConfig() {
  const response = await axiosClient.get('/v1/ai/config', { skipAuthRefresh: true })
  return response.data
}
