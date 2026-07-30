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

const LANDING_NEUTRAL = {
  canvas: '#efefef',
  ink: '#0a0a0a',
  border: 'rgba(0,0,0,0.08)',
}

const FAB_SIZE = 56
const PANEL_GAP = 12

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
        bottom: { xs: 16, sm: 24 },
        height: FAB_SIZE,
        position: 'fixed',
        right: { xs: 16, sm: 24 },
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
                border: `1px solid ${LANDING_NEUTRAL.border}`,
                borderRadius: '18px',
                boxShadow: '0 22px 55px rgba(0,0,0,0.14)',
                display: 'flex',
                flexDirection: 'column',
                height: { xs: 'min(72vh, 560px)', sm: 560 },
                overflow: 'hidden',
                width: { xs: 'min(calc(100vw - 32px), 380px)', sm: 380 },
              }}
            >
              <Stack
                direction="row"
                sx={{
                  alignItems: 'center',
                  justifyContent: 'space-between',
                  bgcolor: LANDING_NEUTRAL.ink,
                  color: '#fff',
                  minHeight: 56,
                  px: 2,
                }}
              >
                <Stack direction="row" spacing={1.25} sx={{ alignItems: 'center' }}>
                  <Box
                    sx={{
                      alignItems: 'center',
                      bgcolor: 'rgba(255,255,255,0.12)',
                      border: '1px solid rgba(255,255,255,0.28)',
                      borderRadius: '999px',
                      display: 'grid',
                      height: 34,
                      placeItems: 'center',
                      width: 34,
                    }}
                  >
                    <MessageCircle size={16} strokeWidth={2.2} />
                  </Box>
                  <Box>
                    <Typography variant="subtitle2" sx={{ fontWeight: 700, lineHeight: 1.2 }}>
                      Trợ lý VentourKids
                    </Typography>
                    <Typography sx={{ opacity: 0.82 }} variant="caption">
                      {config.audienceLabel
                        ? `Đang hỗ trợ: ${config.audienceLabel}`
                        : 'Hỏi đáp từ knowledge base đã phê duyệt'}
                    </Typography>
                  </Box>
                </Stack>
                <Stack direction="row" spacing={0.25}>
                  {messages.length ? (
                    <Tooltip title="Xóa hội thoại">
                      <IconButton
                        aria-label="Xóa hội thoại"
                        color="inherit"
                        disabled={isLoading}
                        onClick={clearChat}
                        size="small"
                      >
                        <DeleteOutlineOutlinedIcon fontSize="small" />
                      </IconButton>
                    </Tooltip>
                  ) : null}
                  <Tooltip title="Đóng">
                    <IconButton aria-label="Đóng trợ lý AI" color="inherit" onClick={closeChat} size="small">
                      <X size={18} strokeWidth={2.2} />
                    </IconButton>
                  </Tooltip>
                </Stack>
              </Stack>

              <Box
                sx={{
                  bgcolor: LANDING_NEUTRAL.canvas,
                  display: 'flex',
                  flex: 1,
                  flexDirection: 'column',
                  minHeight: 0,
                  p: 1.5,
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
            bgcolor: LANDING_NEUTRAL.ink,
            border: isOpen ? '1px solid rgba(255,255,255,0.35)' : '1px solid rgba(255,255,255,0.18)',
            borderRadius: '999px',
            boxShadow: '0 14px 36px rgba(0,0,0,0.22)',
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
          <MessageCircle size={22} strokeWidth={2.2} />
        </Box>
      </Tooltip>
    </Box>
  )
}

export default AiChatBubbleWidget
