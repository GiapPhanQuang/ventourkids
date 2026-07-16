import { useLocation } from 'react-router-dom'
import {
  Box,
  Fab,
  IconButton,
  Paper,
  Stack,
  Tooltip,
  Typography,
  Zoom,
} from '@mui/material'
import CloseIcon from '@mui/icons-material/Close'
import DeleteOutlineOutlinedIcon from '@mui/icons-material/DeleteOutlineOutlined'
import SmartToyOutlinedIcon from '@mui/icons-material/SmartToyOutlined'

import { useAiChat } from '../hooks/useAiChat'
import { useAiChatConfig } from '../hooks/useAiChatConfig'
import { useAiChatBubbleStore } from '../store/aiChatBubbleStore'
import AiChatPanel from './AiChatPanel'

const HIDDEN_ON_PATHS = ['/login', '/forgot-password', '/reset-password', '/register', '/register/school']

function AiChatBubbleWidget() {
  const location = useLocation()
  const isOpen = useAiChatBubbleStore((state) => state.isOpen)
  const closeChat = useAiChatBubbleStore((state) => state.closeChat)
  const toggleChat = useAiChatBubbleStore((state) => state.toggleChat)
  const { messages, isLoading, sendMessage, clearChat } = useAiChat()
  const { config, loading } = useAiChatConfig()

  if (HIDDEN_ON_PATHS.includes(location.pathname)) {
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
        position: 'fixed',
        right: { xs: 16, sm: 24 },
        zIndex: (theme) => theme.zIndex.tooltip + 2,
      }}
    >
      <Zoom in={isOpen} unmountOnExit>
        <Paper
          elevation={8}
          role="dialog"
          aria-label="Trợ lý AI VentourKids"
          sx={{
            borderRadius: 3,
            display: 'flex',
            flexDirection: 'column',
            height: { xs: 'min(72vh, 560px)', sm: 560 },
            mb: 1.5,
            overflow: 'hidden',
            width: { xs: 'min(calc(100vw - 32px), 380px)', sm: 380 },
          }}
        >
          <Stack
            direction="row"
            alignItems="center"
            justifyContent="space-between"
            sx={{
              bgcolor: 'primary.main',
              color: 'primary.contrastText',
              minHeight: 56,
              px: 2,
            }}
          >
            <Stack direction="row" spacing={1} alignItems="center">
              <SmartToyOutlinedIcon fontSize="small" />
              <Box>
                <Typography fontWeight={700} lineHeight={1.2} variant="subtitle2">
                  Trợ lý VentourKids
                </Typography>
                <Typography sx={{ opacity: 0.9 }} variant="caption">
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
                  <CloseIcon fontSize="small" />
                </IconButton>
              </Tooltip>
            </Stack>
          </Stack>

          <Box
            sx={{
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
      </Zoom>

      <Tooltip title={isOpen ? 'Đóng trợ lý AI' : 'Hỏi trợ lý AI'}>
        <Fab
          aria-expanded={isOpen}
          aria-label={isOpen ? 'Đóng trợ lý AI' : 'Mở trợ lý AI'}
          color="primary"
          onClick={toggleChat}
          sx={{
            boxShadow: 6,
            height: 56,
            width: 56,
          }}
        >
          {isOpen ? <CloseIcon /> : <SmartToyOutlinedIcon />}
        </Fab>
      </Tooltip>
    </Box>
  )
}

export default AiChatBubbleWidget
