import { useCallback, useEffect, useRef, useState } from 'react'
import {
  Box,
  Button,
  Chip,
  CircularProgress,
  List,
  ListItemButton,
  ListItemText,
  Stack,
  Typography,
} from '@mui/material'
import { useNavigate } from 'react-router-dom'
import { toast } from 'sonner'

import AppEmptyView from '../../../shared/components/AppEmptyView'
import AppPageHeader from '../../../shared/components/AppPageHeader'
import {
  createDemoNotification,
  getUnreadNotificationCount,
  listNotifications,
  markAllNotificationsRead,
  markNotificationRead,
} from '../api/notificationApi'
import { useNotificationBadgeStore } from '../store/notificationBadgeStore'
import { parseUnreadCount } from '../utils/parseUnreadCount'
import { resolveNotificationActionPath } from '../utils/resolveNotificationActionPath'
import { navigateFromNotification } from '../utils/navigateFromNotification'

const FILTERS = [
  { value: 'ALL', label: 'Tất cả' },
  { value: 'UNREAD', label: 'Chưa đọc' },
  { value: 'ACTIVITY', label: 'Hoạt động' },
  { value: 'SAFETY', label: 'An toàn' },
]

const PRIORITY_COLOR = {
  LOW: 'default',
  NORMAL: 'default',
  HIGH: 'warning',
  CRITICAL: 'error',
}

function formatWhen(iso) {
  if (!iso) return ''
  const date = new Date(iso)
  return date.toLocaleString('vi-VN', {
    day: '2-digit',
    month: '2-digit',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  })
}

function NotificationsPage() {
  const navigate = useNavigate()
  const [filter, setFilter] = useState('ALL')
  const [page, setPage] = useState({ items: [], totalPages: 0, unreadCount: 0 })
  const [loading, setLoading] = useState(true)
  const [markingAll, setMarkingAll] = useState(false)
  const [creatingDemo, setCreatingDemo] = useState(false)
  const loadSeqRef = useRef(0)
  const filterRef = useRef(filter)

  const badgeUnread = useNotificationBadgeStore((s) => s.unreadCount)
  const bumpUnreadCount = useNotificationBadgeStore((s) => s.bumpUnreadCount)
  const setUnreadCount = useNotificationBadgeStore((s) => s.setUnreadCount)
  const decrementUnread = useNotificationBadgeStore((s) => s.decrementUnread)
  const resetUnread = useNotificationBadgeStore((s) => s.resetUnread)
  const badgeUnreadRef = useRef(badgeUnread)

  useEffect(() => {
    filterRef.current = filter
  }, [filter])

  useEffect(() => {
    badgeUnreadRef.current = badgeUnread
  }, [badgeUnread])

  // Keep page chip in sync with the global badge store.
  useEffect(() => {
    setPage((prev) => (
      prev.unreadCount === badgeUnread ? prev : { ...prev, unreadCount: badgeUnread }
    ))
  }, [badgeUnread])

  const load = useCallback((options = {}) => {
    const { showSpinner = true } = options
    const seq = ++loadSeqRef.current
    if (showSpinner) setLoading(true)
    return listNotifications({ filter: filterRef.current, page: 0, size: 30 })
      .then((nextPage) => {
        if (seq !== loadSeqRef.current) return
        setPage((prev) => ({
          ...nextPage,
          // Badge store owns unread; don't let list REST clobber it downward.
          unreadCount: Math.max(
            prev.unreadCount ?? 0,
            badgeUnreadRef.current,
            parseUnreadCount(nextPage?.unreadCount) ?? 0,
          ),
        }))
      })
      .catch((error) => toast.error(error?.message || 'Không tải được thông báo.'))
      .finally(() => {
        if (seq === loadSeqRef.current && showSpinner) setLoading(false)
      })
  }, [])

  useEffect(() => {
    load({ showSpinner: true })
  }, [filter, load])

  // Inbox listens to the layout SSE fan-out — no second EventSource.
  useEffect(() => {
    const onCreated = (event) => {
      const message = event?.detail
      const created = message?.notification
      const sseUnread = parseUnreadCount(message?.unreadCount)
      if (sseUnread != null) bumpUnreadCount(sseUnread)
      if (created) {
        setPage((prev) => {
          const exists = prev.items.some((row) => row.recipientId === created.recipientId)
          if (exists) return prev
          return {
            ...prev,
            items: [created, ...prev.items],
            unreadCount: Math.max(
              prev.unreadCount ?? 0,
              sseUnread ?? 0,
              badgeUnreadRef.current,
            ),
          }
        })
      }
      load({ showSpinner: false })
    }
    const onUnread = (event) => {
      const next = parseUnreadCount(event?.detail?.unreadCount)
      if (next != null) setUnreadCount(next)
    }
    window.addEventListener('notifications-created', onCreated)
    window.addEventListener('notifications-unread-updated', onUnread)
    return () => {
      window.removeEventListener('notifications-created', onCreated)
      window.removeEventListener('notifications-unread-updated', onUnread)
    }
  }, [bumpUnreadCount, load, setUnreadCount])

  const handleOpen = async (item) => {
    if (!item.read) {
      try {
        await markNotificationRead(item.recipientId)
        decrementUnread()
        setPage((prev) => ({
          ...prev,
          unreadCount: Math.max(0, (prev.unreadCount ?? 0) - 1),
          items: prev.items.map((row) =>
            row.recipientId === item.recipientId ? { ...row, read: true } : row,
          ),
        }))
      } catch (error) {
        toast.error(error?.message || 'Không đánh dấu đã đọc được.')
      }
    }
    const actionPath = resolveNotificationActionPath(item.payload)
    if (actionPath && actionPath !== '/notifications') {
      navigateFromNotification(navigate, actionPath)
    }
  }

  const handleMarkAllRead = async () => {
    setMarkingAll(true)
    try {
      await markAllNotificationsRead()
      resetUnread()
      setPage((prev) => ({
        ...prev,
        unreadCount: 0,
        items: prev.items.map((row) => ({ ...row, read: true })),
      }))
      toast.success('Đã đánh dấu tất cả là đã đọc.')
    } catch (error) {
      toast.error(error?.message || 'Không đánh dấu hết thông báo được.')
    } finally {
      setMarkingAll(false)
    }
  }

  const handleCreateDemo = async () => {
    setCreatingDemo(true)
    try {
      const before = useNotificationBadgeStore.getState().unreadCount
      await createDemoNotification({
        title: 'Demo thông báo',
        body: 'Skeleton SSE notification — kiểm tra badge realtime.',
        priority: 'HIGH',
        category: 'ACTIVITY',
        actionPath: '/notifications',
      })
      toast.success('Đã tạo demo notification.')

      const countData = await getUnreadNotificationCount().catch(() => null)
      const server = parseUnreadCount(countData?.unreadCount) ?? 0
      // Guaranteed +1 even if SSE/REST under-reports; never double-count.
      bumpUnreadCount(Math.max(before + 1, server))

      await load({ showSpinner: false })
    } catch (error) {
      toast.error(error?.message || 'Không tạo demo được.')
    } finally {
      setCreatingDemo(false)
    }
  }

  return (
    <>
      <AppPageHeader
        title="Thông báo"
        description="Hộp thư in-app realtime (SSE). Dùng nút Demo để kiểm tra skeleton."
        action={
          <Stack direction="row" sx={{ gap: 1 }}>
            <Button disabled={creatingDemo} onClick={handleCreateDemo} size="small" variant="contained">
              {creatingDemo ? 'Đang tạo...' : 'Tạo demo'}
            </Button>
            {page.unreadCount > 0 ? (
              <Button disabled={markingAll} onClick={handleMarkAllRead} size="small" variant="outlined">
                {markingAll ? 'Đang xử lý...' : 'Đánh dấu tất cả đã đọc'}
              </Button>
            ) : null}
          </Stack>
        }
      />

      <Stack direction="row" sx={{ flexWrap: 'wrap', gap: 1, mb: 2 }}>
        {FILTERS.map((option) => (
          <Chip
            key={option.value}
            clickable
            color={filter === option.value ? 'primary' : 'default'}
            label={option.label}
            onClick={() => setFilter(option.value)}
            variant={filter === option.value ? 'filled' : 'outlined'}
          />
        ))}
        {page.unreadCount > 0 ? (
          <Chip color="error" label={`${page.unreadCount} chưa đọc`} size="small" sx={{ ml: 'auto' }} />
        ) : null}
      </Stack>

      {loading ? (
        <Box sx={{ display: 'grid', minHeight: 200, placeItems: 'center' }}>
          <CircularProgress size={32} />
        </Box>
      ) : null}

      {!loading && page.items.length === 0 ? (
        <AppEmptyView
          title="Chưa có thông báo"
          description="Bấm “Tạo demo” hoặc đợi domain khác gọi NotificationService."
        />
      ) : null}

      {!loading && page.items.length > 0 ? (
        <List
          sx={{
            bgcolor: 'background.paper',
            border: '1px solid',
            borderColor: 'divider',
            borderRadius: 2,
          }}
        >
          {page.items.map((item) => (
            <ListItemButton
              key={item.recipientId}
              onClick={() => handleOpen(item)}
              sx={{
                borderBottom: '1px solid',
                borderColor: 'divider',
                bgcolor: item.read ? 'inherit' : 'action.hover',
                '&:last-child': { borderBottom: 0 },
              }}
            >
              <ListItemText
                primary={
                  <Stack direction="row" sx={{ alignItems: 'center', flexWrap: 'wrap', gap: 1 }}>
                    <Typography variant="subtitle2" sx={{ fontWeight: item.read ? 500 : 700 }}>
                      {item.title}
                    </Typography>
                    {!item.read ? <Chip color="primary" label="Mới" size="small" /> : null}
                    <Chip
                      color={PRIORITY_COLOR[item.priority] ?? 'default'}
                      label={item.priority}
                      size="small"
                      variant="outlined"
                    />
                  </Stack>
                }
                secondary={
                  <>
                    <Typography color="text.secondary" component="span" sx={{ display: 'block', mt: 0.5 }}>
                      {item.body}
                    </Typography>
                    <Typography color="text.disabled" component="span" sx={{ display: 'block', mt: 0.75 }} variant="caption">
                      {formatWhen(item.createdAt)}
                    </Typography>
                  </>
                }
              />
            </ListItemButton>
          ))}
        </List>
      ) : null}
    </>
  )
}

export default NotificationsPage
