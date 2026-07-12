/**
 * @typedef {Object} AiQueryResponse
 * @property {string} answer
 */

/**
 * @typedef {Object} AiChatbotPublicConfig
 * @property {boolean} enabled
 * @property {string} welcomeMessage
 * @property {string} disclaimer
 * @property {string[]} suggestedQuestions
 * @property {string | null} [audienceLabel]
 */

/**
 * @typedef {Object} ChatMessage
 * @property {string} id
 * @property {'user' | 'assistant'} role
 * @property {string} content
 */

export const AI_QUESTION_MAX_LENGTH = 500

export const AI_SUGGESTED_QUESTIONS = [
  'VentourKids là gì?',
  'Làm sao để liên kết tài khoản con?',
  'Quy trình đăng ký tour của nhà trường như thế nào?',
]
