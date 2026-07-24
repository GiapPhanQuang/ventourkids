const GUEST_SESSION_KEY = 'ventourkids.ai.chat.guestSessionId'
const ACCOUNT_SESSION_KEY_PREFIX = 'ventourkids.ai.chat.accountSession.'

function createId() {
  return globalThis.crypto?.randomUUID?.() ?? `${Date.now()}-${Math.random().toString(16).slice(2)}`
}

function createGuestSessionId() {
  return `g-${createId()}`
}

function createAccountSessionId(accountId) {
  return `a-${accountId}`
}

function createClearedAccountSessionId(accountId) {
  return `a-${accountId}-x-${createId().slice(0, 8)}`
}

function accountSessionStorageKey(accountId) {
  return `${ACCOUNT_SESSION_KEY_PREFIX}${accountId}`
}

function readStoredAccountSessionId(accountId) {
  if (typeof window === 'undefined' || !accountId) return null
  const stored = window.localStorage.getItem(accountSessionStorageKey(accountId))
  return stored?.startsWith(`a-${accountId}`) ? stored : null
}

function persistAccountSessionId(accountId, sessionId) {
  if (typeof window === 'undefined' || !accountId) return
  window.localStorage.setItem(accountSessionStorageKey(accountId), sessionId)
}

/**
 * Stable session for the current auth context.
 * Guest: anonymous id in localStorage. Logged-in: per-account id (no guest history).
 */
export function resolveChatSessionId(accountId) {
  if (accountId) {
    return readStoredAccountSessionId(accountId) ?? createAccountSessionId(accountId)
  }
  if (typeof window === 'undefined') return ''
  const existing = window.localStorage.getItem(GUEST_SESSION_KEY)
  if (existing?.startsWith('g-')) {
    return existing
  }
  const created = createGuestSessionId()
  window.localStorage.setItem(GUEST_SESSION_KEY, created)
  return created
}

/** New conversation in the current auth context (clear chat). */
export function resetChatSession(accountId) {
  if (accountId) {
    const sessionId = createClearedAccountSessionId(accountId)
    persistAccountSessionId(accountId, sessionId)
    return sessionId
  }
  if (typeof window === 'undefined') return ''
  const created = createGuestSessionId()
  window.localStorage.setItem(GUEST_SESSION_KEY, created)
  return created
}

/** After logout: discard prior guest id so the next visitor does not inherit chat. */
export function rotateGuestSessionAfterLogout() {
  if (typeof window === 'undefined') return ''
  const created = createGuestSessionId()
  window.localStorage.setItem(GUEST_SESSION_KEY, created)
  return created
}
