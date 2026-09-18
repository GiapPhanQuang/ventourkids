import { Box, Chip, Paper, Stack, Typography } from '@mui/material'
import SmartToyOutlinedIcon from '@mui/icons-material/SmartToyOutlined'
import PersonOutlineOutlinedIcon from '@mui/icons-material/PersonOutlineOutlined'
import { Link as RouterLink } from 'react-router-dom'

import { useAiChatBubbleStore } from '../store/aiChatBubbleStore'

function formatTourChipLabel(tour) {
  if (!tour?.name) return 'Xem tour'
  if (tour.priceFrom) {
    try {
      const amount = Number(tour.priceFrom)
      if (!Number.isNaN(amount)) {
        return `${tour.name} · ${amount.toLocaleString('vi-VN')}đ`
      }
    } catch {
      // fall through
    }
  }
  return tour.name
}

function ChatMessageBubble({ compact = false, message }) {
  const isUser = message.role === 'user'
  const closeChat = useAiChatBubbleStore((state) => state.closeChat)
  const suggestedTours = Array.isArray(message.suggestedTours) ? message.suggestedTours : []

  return (
    <Box
      sx={{
        display: 'flex',
        justifyContent: isUser ? 'flex-end' : 'flex-start',
        gap: compact ? 0.5 : 1,
        mb: compact ? 1.25 : 2,
      }}
    >
      {!isUser && !compact ? (
        <Box
          sx={{
            alignItems: 'center',
            bgcolor: 'primary.main',
            borderRadius: '50%',
            color: 'primary.contrastText',
            display: 'flex',
            flexShrink: 0,
            height: 32,
            justifyContent: 'center',
            mt: 0.5,
            width: 32,
          }}
        >
          <SmartToyOutlinedIcon sx={{ fontSize: 18 }} />
        </Box>
      ) : null}

      <Box sx={{ maxWidth: compact ? '92%' : { xs: '100%', sm: '78%' }, minWidth: 0 }}>
        <Paper
          elevation={0}
          sx={{
            bgcolor: isUser ? (compact ? '#0a0a0a' : 'primary.main') : (compact ? '#fff' : 'background.paper'),
            border: isUser ? 0 : '1px solid',
            borderColor: compact ? 'rgba(0,0,0,0.07)' : 'divider',
            borderRadius: compact ? (isUser ? '14px 14px 4px 14px' : '14px 14px 14px 4px') : undefined,
            boxShadow: compact && !isUser ? '0 1px 2px rgba(0,0,0,0.04)' : undefined,
            color: isUser ? '#fff' : 'text.primary',
            px: compact ? 1.35 : 2,
            py: compact ? 0.95 : 1.5,
          }}
        >
          <Typography
            sx={{ fontSize: compact ? 13 : undefined, lineHeight: 1.5, whiteSpace: 'pre-wrap', wordBreak: 'break-word' }}
            variant="body2"
          >
            {message.content}
          </Typography>
        </Paper>

        {!isUser && suggestedTours.length > 0 ? (
          <Stack direction="column" spacing={0.75} sx={{ mt: 1 }}>
            <Typography color="text.secondary" sx={{ px: 0.25 }} variant="caption">
              Tour gợi ý — bấm để xem chi tiết
            </Typography>
            <Stack direction="row" spacing={0.75} sx={{ flexWrap: 'wrap', gap: 0.75 }}>
              {suggestedTours.map((tour) => (
                <Chip
                  key={`${tour.id}-${tour.path}`}
                  clickable
                  component={RouterLink}
                  label={`Xem chi tiết: ${formatTourChipLabel(tour)}`}
                  onClick={() => closeChat?.()}
                  size="small"
                  sx={{
                    bgcolor: compact ? '#fff' : 'background.paper',
                    borderColor: compact ? 'rgba(0,0,0,0.12)' : 'divider',
                    height: 'auto',
                    maxWidth: '100%',
                    '& .MuiChip-label': {
                      display: 'block',
                      py: 0.5,
                      whiteSpace: 'normal',
                    },
                  }}
                  to={tour.path || `/tour-packages/${tour.id}`}
                  variant="outlined"
                />
              ))}
            </Stack>
          </Stack>
        ) : null}
      </Box>

      {isUser && !compact ? (
        <Box
          sx={{
            alignItems: 'center',
            bgcolor: 'grey.200',
            borderRadius: '50%',
            color: 'text.secondary',
            display: 'flex',
            flexShrink: 0,
            height: 32,
            justifyContent: 'center',
            mt: 0.5,
            width: 32,
          }}
        >
          <PersonOutlineOutlinedIcon sx={{ fontSize: 18 }} />
        </Box>
      ) : null}
    </Box>
  )
}

export default ChatMessageBubble
