/**
 * @typedef {Object} AiSourceItem
 * @property {string} section
 * @property {string} question
 */

/**
 * @typedef {Object} AiQueryResponse
 * @property {string} answer
 * @property {boolean} grounded
 * @property {string} sourceDisclaimer
 * @property {AiSourceItem[]} sources
 */

/**
 * @typedef {Object} ChatMessage
 * @property {string} id
 * @property {'user' | 'assistant'} role
 * @property {string} content
 * @property {boolean} [grounded]
 * @property {string} [sourceDisclaimer]
 * @property {AiSourceItem[]} [sources]
 */

export const AI_QUESTION_MAX_LENGTH = 500

export const AI_SUGGESTED_QUESTIONS = [
  'VentourKids là gì?',
  'Làm sao để liên kết tài khoản con?',
  'Quy trình đăng ký tour của nhà trường như thế nào?',
]
