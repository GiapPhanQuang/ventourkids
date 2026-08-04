/**
 * @typedef {Object} AiSuggestedTour
 * @property {string} id
 * @property {string} name
 * @property {string} path
 * @property {string} [priceFrom]
 * @property {string} [destination]
 */

/**
 * @typedef {Object} AiQueryResponse
 * @property {string} answer
 * @property {AiSuggestedTour[]} [suggestedTours]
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
 * @property {AiSuggestedTour[]} [suggestedTours]
 */

export const AI_QUESTION_MAX_LENGTH = 500

export const AI_SUGGESTED_QUESTIONS = [
  'VentourKids là gì?',
  'Làm sao để liên kết tài khoản con?',
  'Quy trình đăng ký tour của nhà trường như thế nào?',
]
