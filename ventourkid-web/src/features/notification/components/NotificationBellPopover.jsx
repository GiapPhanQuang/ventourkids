import { useCallback, useEffect, useState } from 'react'
import {
  Box,
  Button,
  CircularProgress,
  Divider,
  List,
  ListItemButton,
  ListItemText,
  Popover,
  Stack,
  Typography,
} from '@mui/material'
import { useNavigate } from 'react-router-dom'
import { toast } from 'sonner'

import {
  listNotifications,
  markAllNotificationsRead,
  markNotificationRead,
} from '../api/notificationApi'
import { useNotificationBadgeStore } from '../store/notificationBadgeStore'
import { parseUnreadCount } from '../utils/parseUnreadCount'
import { resolveNotificationActionPath } from '../utils/resolveNotificationActionPath'
import { navigateFromNotification } from '../utils/navigateFromNotification'

function formatWhen(iso) {
  if (!iso) return ''
  const date = new Date(iso)
  return date.toLocaleString('vi-VN', {
    day: '2-digit',
    month: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
  })
}

/**
 * Dropdown panel for the header notification bell.
 */
export default function NotificationBellPopover({
  anchorEl,
  open,
  onClose,
  unreadCount,
  onUnreadChange,
}) {
  const navigate = useNavigate()
  const [loading, setLoading] = useState(false)
  const [markingAll, setMarkingAll] = useState(false)
  const items = useNotificationBadgeStore((s) => s.inboxItems)
  const inboxHydrated = useNotificationBadgeStore((s) => s.inboxHydrated)
  const hydrateUnreadCount = useNotificationBadgeStore((s) => s.hydrateUnreadCount)
  const setUnreadCount = useNotificationBadgeStore((s) => s.setUnreadCount)
  const decrementUnread = useNotificationBadgeStore((s) => s.decrementUnread)
  const resetUnread = useNotificationBadgeStore((s) => s.resetUnread)
  const replaceInboxItems = useNotificationBadgeStore((s) => s.replaceInboxItems)
  const markInboxItemRead = useNotificationBadgeStore((s) => s.markInboxItemRead)
  const markInboxAllRead = useNotificationBadgeStore((s) => s.markInboxAllRead)

  const applyUnread = onUnreadChange ?? setUnreadCount

  const load = useCallback((options = {}) => {
    const { showSpinner = true, authoritative = false } = options
    if (showSpinner) setLoading(true)
    listNotifications({ filter: 'ALL', page: 0, size: 8 })
      .then((page) => {
        replaceInboxItems(page?.items ?? [])
        const unread = parseUnreadCount(page?.unreadCount)
        if (unread == null) return
        if (authoritative) applyUnread(unread)
        else hydrateUnreadCount(unread)
      })
      .catch((error) => toast.error(error?.message || 'Không tải được thông báo.'))
      .finally(() => setLoading(false))
  }, [applyUnread, hydrateUnreadCount, replaceInboxItems])

  // Prefetch as soon as the header mounts so SSE items can merge into a live list.
  useEffect(() => {
    load({ showSpinner: !inboxHydrated, authoritative: false })
    // eslint-disable-next-line react-hooks/exhaustive-deps -- one-shot hydrate
  }, [])

  useEffect(() => {
    if (open) load({ showSpinner: false, authoritative: true })
  }, [open, load])

  useEffect(() => {
    const onCreated = () => {
      load({ showSpinner: false, authoritative: false })
    }
    window.addEventListener('notifications-created', onCreated)
    return () => window.removeEventListener('notifications-created', onCreated)
  }, [load])

  const handleOpenItem = async (item) => {
    if (!item.read) {
      try {
        await markNotificationRead(item.recipientId)
        markInboxItemRead(item.recipientId)
        decrementUnread()
      } catch (error) {
        toast.error(error?.message || 'Không đánh dấu đã đọc được.')
      }
    }
    onClose()
    const actionPath = resolveNotificationActionPath(item.payload)
    navigateFromNotification(navigate, actionPath)
  }

  const handleMarkAll = async () => {
    setMarkingAll(true)
    try {
      await markAllNotificationsRead()
      markInboxAllRead()
      resetUnread()
      toast.success('Đã đánh dấu tất cả là đã đọc.')
    } catch (error) {
      toast.error(error?.message || 'Không đánh dấu hết thông báo được.')
    } finally {
      setMarkingAll(false)
    }
  }

  const handleViewAll = () => {
    onClose()
    navigate('/notifications')
  }

  return (
    <Popover
      anchorEl={anchorEl}
      open={open}
      onClose={onClose}
      anchorOrigin={{ vertical: 'bottom', horizontal: 'right' }}
      transformOrigin={{ vertical: 'top', horizontal: 'right' }}
      slotProps={{
        paper: {
          sx: {
            mt: 1,
            width: { xs: 'min(100vw - 24px, 380px)', sm: 380 },
            maxHeight: 480,
            display: 'flex',
            flexDirection: 'column',
          },
        },
      }}
    >
      <Stack
        direction="row"
        sx={{ alignItems: 'center', justifyContent: 'space-between', px: 2, py: 1.25 }}
      >
        <Typography variant="subtitle1" sx={{ fontWeight: 700 }}>
          Thông báo
        </Typography>
        {unreadCount > 0 ? (
          <Button disabled={markingAll} onClick={handleMarkAll} size="small">
            {markingAll ? '...' : 'Đọc tất cả'}
          </Button>
        ) : null}
      </Stack>
      <Divider />

      <Box sx={{ flex: 1, minHeight: 120, overflowY: 'auto' }}>
        {loading && items.length === 0 ? (
          <Box sx={{ display: 'grid', minHeight: 120, placeItems: 'center' }}>
            <CircularProgress size={28} />
          </Box>
        ) : null}

        {!loading && items.length === 0 ? (
          <Box sx={{ px: 2, py: 3 }}>
            <Typography color="text.secondary" variant="body2">
              Chưa có thông báo mới.
            </Typography>
          </Box>
        ) : null}

        {items.length > 0 ? (
          <List disablePadding>
            {items.map((item) => (
              <ListItemButton
                key={item.recipientId}
                alignItems="flex-start"
                onClick={() => handleOpenItem(item)}
                sx={{
                  bgcolor: item.read ? 'transparent' : 'action.hover',
                  borderBottom: '1px solid',
                  borderColor: 'divider',
                }}
              >
                <ListItemText
                  primary={
                    <Typography variant="body2" sx={{ fontWeight: item.read ? 500 : 700 }}>
                      {item.title}
                    </Typography>
                  }
                  secondary={
                    <>
                      <Typography
                        color="text.secondary"
                        component="span"
                        sx={{
                          display: '-webkit-box',
                          overflow: 'hidden',
                          WebkitBoxOrient: 'vertical',
                          WebkitLineClamp: 2,
                        }}
                        variant="caption"
                      >
                        {item.body}
                      </Typography>
                      <Typography color="text.disabled" component="span" variant="caption">
                        {formatWhen(item.createdAt)}
                      </Typography>
                    </>
                  }
                />
              </ListItemButton>
            ))}
          </List>
        ) : null}
      </Box>

      <Divider />
      <Box sx={{ p: 1 }}>
        <Button fullWidth onClick={handleViewAll} size="small">
          Xem tất cả
        </Button>
      </Box>
    </Popover>
  )
}
