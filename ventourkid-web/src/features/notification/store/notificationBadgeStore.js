import { create } from 'zustand'

import { parseUnreadCount } from '../utils/parseUnreadCount'

const MAX_INBOX_ITEMS = 12

function sameRecipient(left, right) {
  return String(left ?? '') === String(right ?? '')
}

function createdMs(item) {
  const parsed = Date.parse(item?.createdAt ?? '')
  return Number.isFinite(parsed) ? parsed : 0
}

function withLiveTimestamp(item) {
  if (item?.createdAt) return item
  return { ...item, createdAt: new Date().toISOString() }
}

function mergeInboxItems(existing, incoming) {
  const byId = new Map()
  for (const row of existing) {
    if (row?.recipientId) byId.set(String(row.recipientId), row)
  }
  for (const row of incoming) {
    if (row?.recipientId) byId.set(String(row.recipientId), row)
  }
  return [...byId.values()]
    .sort((a, b) => createdMs(b) - createdMs(a))
    .slice(0, MAX_INBOX_ITEMS)
}

/**
 * Single source of truth for the header notification badge + live inbox preview.
 * Avoids dual SSE connections + CustomEvent races fighting over unreadCount.
 */
export const useNotificationBadgeStore = create((set, get) => ({
  unreadCount: 0,
  hydrated: false,
  inboxItems: [],
  inboxHydrated: false,

  /** Absolute set (mark-read, mark-all, trusted REST hydrate). */
  setUnreadCount: (value) => {
    const next = parseUnreadCount(value)
    if (next == null) return
    set({ unreadCount: next, hydrated: true })
  },

  /** Increase-only (NOTIFICATION_CREATED / demo create). */
  bumpUnreadCount: (value) => {
    const parsed = parseUnreadCount(value)
    if (parsed == null) return
    set((state) => ({
      unreadCount: Math.max(state.unreadCount, parsed),
      hydrated: true,
    }))
  },

  /** Guarantee at least +1 from current (demo button). */
  incrementUnread: () => {
    set((state) => ({
      unreadCount: state.unreadCount + 1,
      hydrated: true,
    }))
  },

  decrementUnread: () => {
    set((state) => ({
      unreadCount: Math.max(0, state.unreadCount - 1),
    }))
  },

  resetUnread: () => set({ unreadCount: 0, hydrated: true }),

  clearInbox: () => set({ inboxItems: [], inboxHydrated: false }),

  replaceInboxItems: (items) => {
    const incoming = Array.isArray(items) ? items : []
    set((state) => ({
      inboxItems: mergeInboxItems(state.inboxItems, incoming),
      inboxHydrated: true,
    }))
  },

  prependInboxItem: (item) => {
    if (!item) return
    const recipientId = item.recipientId ?? item.id ?? item.notificationId
    if (!recipientId) return
    const normalized = item.recipientId ? item : { ...item, recipientId }
    set((state) => ({
      inboxItems: mergeInboxItems(state.inboxItems, [withLiveTimestamp(normalized)]),
      inboxHydrated: true,
    }))
  },

  markInboxItemRead: (recipientId) => {
    set((state) => ({
      inboxItems: state.inboxItems.map((row) => (
        sameRecipient(row.recipientId, recipientId) ? { ...row, read: true } : row
      )),
    }))
  },

  markInboxAllRead: () => {
    set((state) => ({
      inboxItems: state.inboxItems.map((row) => (row.read ? row : { ...row, read: true })),
    }))
  },

  /** Initial CONNECTED / first REST — do not clobber a higher live count. */
  hydrateUnreadCount: (value) => {
    const parsed = parseUnreadCount(value)
    if (parsed == null) return
    const { hydrated, unreadCount } = get()
    if (!hydrated) {
      set({ unreadCount: parsed, hydrated: true })
      return
    }
    set({ unreadCount: Math.max(unreadCount, parsed) })
  },
}))
