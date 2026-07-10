const SESSION_KEY = 'ventourkids.ai.chat.sessionId'
const CONVERSATION_KEY = 'ventourkids.ai.chat.conversationId'

export function getOrCreateSessionId() {
  if (typeof window === 'undefined') return ''
  const existing = window.localStorage.getItem(SESSION_KEY)
  if (existing) return existing
  const created = globalThis.crypto?.randomUUID?.() ?? `${Date.now()}-${Math.random().toString(16).slice(2)}`
  window.localStorage.setItem(SESSION_KEY, created)
  return created
}

export function resetChatSession() {
  if (typeof window === 'undefined') return
  const created = globalThis.crypto?.randomUUID?.() ?? `${Date.now()}-${Math.random().toString(16).slice(2)}`
  window.localStorage.setItem(SESSION_KEY, created)
  window.localStorage.removeItem(CONVERSATION_KEY)
  return created
}

export function saveConversationId(conversationId) {
  if (typeof window === 'undefined' || !conversationId) return
  window.localStorage.setItem(CONVERSATION_KEY, conversationId)
}

export function loadConversationId() {
  if (typeof window === 'undefined') return null
  return window.localStorage.getItem(CONVERSATION_KEY)
}
