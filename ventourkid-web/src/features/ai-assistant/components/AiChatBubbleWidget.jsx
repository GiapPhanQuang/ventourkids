import { MessageCircle, X } from 'lucide-react'
import { AnimatePresence, motion } from 'motion/react'
import { useLocation } from 'react-router-dom'
import {
  Box,
  IconButton,
  Paper,
  Stack,
  Tooltip,
  Typography,
} from '@mui/material'
import DeleteOutlineOutlinedIcon from '@mui/icons-material/DeleteOutlineOutlined'

import { useAiChat } from '../hooks/useAiChat'
import { useAiChatConfig } from '../hooks/useAiChatConfig'
import { useAiChatBubbleStore } from '../store/aiChatBubbleStore'
import AiChatPanel from './AiChatPanel'

const HIDDEN_ON_PATHS = ['/login', '/forgot-password', '/reset-password', '/register', '/register/school']

function isHiddenPath(pathname) {
  if (HIDDEN_ON_PATHS.includes(pathname)) return true
  return pathname.startsWith('/invite/')
}

const THEME = {
  canvas: '#f4f4f5',
  ink: '#0a0a0a',
  border: 'rgba(0,0,0,0.08)',
}

const FAB_SIZE = 52
const PANEL_GAP = 10

const panelMotion = {
  initial: { opacity: 0, y: 10, scale: 0.96 },
  animate: { opacity: 1, y: 0, scale: 1 },
  exit: { opacity: 0, y: 10, scale: 0.96 },
  transition: { duration: 0.22, ease: [0.16, 1, 0.3, 1] },
}

function AiChatBubbleWidget() {
  const location = useLocation()
  const isOpen = useAiChatBubbleStore((state) => state.isOpen)
  const closeChat = useAiChatBubbleStore((state) => state.closeChat)
  const toggleChat = useAiChatBubbleStore((state) => state.toggleChat)
  const { messages, isLoading, sendMessage, clearChat } = useAiChat()
  const { config, loading } = useAiChatConfig()

  if (isHiddenPath(location.pathname)) {
    return null
  }

  if (!loading && !config.enabled) {
    return null
  }

  return (
    <Box
      aria-live="polite"
      sx={{
        bottom: { xs: 14, sm: 22 },
        height: FAB_SIZE,
        position: 'fixed',
        right: { xs: 14, sm: 22 },
        width: FAB_SIZE,
        zIndex: (theme) => theme.zIndex.tooltip + 2,
      }}
    >
      <AnimatePresence>
        {isOpen ? (
          <Box
            component={motion.div}
            key="ai-chat-panel"
            {...panelMotion}
            style={{ transformOrigin: 'bottom right' }}
            sx={{
              bottom: FAB_SIZE + PANEL_GAP,
              position: 'absolute',
              right: 0,
              zIndex: 1,
            }}
          >
            <Paper
              elevation={0}
              role="dialog"
              aria-label="Trợ lý AI VentourKids"
              sx={{
                bgcolor: '#fff',
                border: `1px solid ${THEME.border}`,
                borderRadius: '18px',
                boxShadow: '0 16px 40px rgba(0,0,0,0.16), 0 2px 8px rgba(0,0,0,0.06)',
                display: 'flex',
                flexDirection: 'column',
                height: { xs: 'min(68vh, 520px)', sm: 520 },
                maxHeight: 'calc(100dvh - 100px)',
                overflow: 'hidden',
                width: { xs: 'min(calc(100vw - 28px), 360px)', sm: 360 },
              }}
            >
              <Stack
                direction="row"
                sx={{
                  alignItems: 'center',
                  flexShrink: 0,
                  justifyContent: 'space-between',
                  bgcolor: THEME.ink,
                  color: '#fff',
                  minHeight: 52,
                  px: 1.5,
                  py: 0.75,
                }}
              >
                <Stack direction="row" spacing={1} sx={{ alignItems: 'center', minWidth: 0 }}>
                  <Box
                    sx={{
                      alignItems: 'center',
                      bgcolor: 'rgba(255,255,255,0.12)',
                      border: '1px solid rgba(255,255,255,0.22)',
                      borderRadius: '999px',
                      display: 'grid',
                      flexShrink: 0,
                      height: 30,
                      placeItems: 'center',
                      width: 30,
                    }}
                  >
                    <MessageCircle size={14} strokeWidth={2.2} />
                  </Box>
                  <Box sx={{ minWidth: 0 }}>
                    <Typography
                      sx={{ fontSize: 13.5, fontWeight: 700, lineHeight: 1.2 }}
                    >
                      Trợ lý VentourKids
                    </Typography>
                    <Typography
                      noWrap
                      sx={{ fontSize: 11, lineHeight: 1.25, opacity: 0.78 }}
                    >
                      {config.audienceLabel
                        ? `Đang hỗ trợ: ${config.audienceLabel}`
                        : 'Hỏi đáp từ knowledge base đã phê duyệt'}
                    </Typography>
                  </Box>
                </Stack>
                <Stack direction="row" spacing={0} sx={{ flexShrink: 0, ml: 0.5 }}>
                  {messages.length ? (
                    <Tooltip title="Xóa hội thoại">
                      <IconButton
                        aria-label="Xóa hội thoại"
                        color="inherit"
                        disabled={isLoading}
                        onClick={clearChat}
                        size="small"
                        sx={{ opacity: 0.9 }}
                      >
                        <DeleteOutlineOutlinedIcon sx={{ fontSize: 18 }} />
                      </IconButton>
                    </Tooltip>
                  ) : null}
                  <Tooltip title="Đóng">
                    <IconButton
                      aria-label="Đóng trợ lý AI"
                      color="inherit"
                      onClick={closeChat}
                      size="small"
                      sx={{ opacity: 0.9 }}
                    >
                      <X size={17} strokeWidth={2.2} />
                    </IconButton>
                  </Tooltip>
                </Stack>
              </Stack>

              <Box
                sx={{
                  bgcolor: THEME.canvas,
                  display: 'flex',
                  flex: 1,
                  flexDirection: 'column',
                  minHeight: 0,
                  overflow: 'hidden',
                }}
              >
                <AiChatPanel
                  audienceLabel={config.audienceLabel}
                  compact
                  disclaimer={config.disclaimer}
                  isLoading={isLoading}
                  messages={messages}
                  onSubmit={sendMessage}
                  onSuggestedQuestion={sendMessage}
                  suggestedQuestions={config.suggestedQuestions}
                  welcomeMessage={config.welcomeMessage}
                />
              </Box>
            </Paper>
          </Box>
        ) : null}
      </AnimatePresence>

      <Tooltip title={isOpen ? 'Đóng trợ lý AI' : 'Hỏi trợ lý AI'}>
        <Box
          aria-expanded={isOpen}
          aria-label={isOpen ? 'Đóng trợ lý AI' : 'Mở trợ lý AI'}
          component="button"
          onClick={toggleChat}
          type="button"
          sx={{
            alignItems: 'center',
            bgcolor: THEME.ink,
            border: isOpen ? '1px solid rgba(255,255,255,0.35)' : '1px solid rgba(255,255,255,0.18)',
            borderRadius: '999px',
            boxShadow: '0 12px 28px rgba(0,0,0,0.22)',
            color: '#fff',
            cursor: 'pointer',
            display: 'inline-flex',
            height: FAB_SIZE,
            justifyContent: 'center',
            left: 0,
            position: 'absolute',
            top: 0,
            transition: 'transform 180ms ease, background-color 180ms ease, box-shadow 180ms ease',
            width: FAB_SIZE,
            zIndex: 2,
            '&:hover': {
              bgcolor: '#171717',
              transform: 'translateY(-2px) scale(1.04)',
            },
            '&:active': {
              transform: 'scale(0.97)',
            },
            '&:focus-visible': {
              outline: '2px solid #0a0a0a',
              outlineOffset: 3,
            },
          }}
        >
          <MessageCircle size={20} strokeWidth={2.2} />
        </Box>
      </Tooltip>
    </Box>
  )
}

export default AiChatBubbleWidget
