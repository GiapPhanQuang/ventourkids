import { create } from 'zustand'

import { parseUnreadCount } from '../utils/parseUnreadCount'

/**
 * Single source of truth for the header notification badge.
 * Avoids dual SSE connections + CustomEvent races fighting over unreadCount.
 */
export const useNotificationBadgeStore = create((set, get) => ({
  unreadCount: 0,
  hydrated: false,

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
