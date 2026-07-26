import { useEffect, useRef } from 'react'
import { Box, Chip, CircularProgress, Stack, Typography } from '@mui/material'
import LightbulbOutlinedIcon from '@mui/icons-material/LightbulbOutlined'

import ChatMessageBubble from './ChatMessageBubble'

function ChatMessageList({
  audienceLabel,
  compact = false,
  messages,
  isLoading,
  onSuggestedQuestion,
  welcomeMessage,
  suggestedQuestions = [],
}) {
  const bottomRef = useRef(null)

  useEffect(() => {
    bottomRef.current?.scrollIntoView({ behavior: 'smooth' })
  }, [messages, isLoading])

  if (!messages.length) {
    return (
      <Box
        sx={{
          alignItems: 'center',
          display: 'flex',
          flex: 1,
          flexDirection: 'column',
          justifyContent: 'center',
          px: compact ? 1 : 2,
          py: compact ? 2 : 4,
          textAlign: 'center',
        }}
      >
        <Box
          sx={{
            alignItems: 'center',
            bgcolor: compact ? '#fff' : 'primary.light',
            border: compact ? '1px solid rgba(0,0,0,0.08)' : 0,
            borderRadius: '50%',
            color: compact ? '#0a0a0a' : 'primary.main',
            display: 'flex',
            height: 56,
            justifyContent: 'center',
            mb: 2,
            width: 56,
          }}
        >
          <LightbulbOutlinedIcon />
        </Box>
        <Typography variant={compact ? 'subtitle1' : 'h6'} sx={{ fontWeight: 700 }}>
          {welcomeMessage || 'Hỏi trợ lý VentourKids'}
        </Typography>
        {audienceLabel ? (
          <Chip
            color={compact ? 'default' : 'primary'}
            label={audienceLabel}
            size="small"
            sx={compact ? { mt: 1, bgcolor: '#fff', borderColor: 'rgba(0,0,0,0.12)' } : { mt: 1 }}
            variant="outlined"
          />
        ) : null}
        <Stack
          direction="column"
          spacing={1}
          sx={{
            alignItems: 'stretch',
            mt: compact ? 2 : 3,
            width: '100%',
            maxWidth: compact ? '100%' : 520,
            px: compact ? 0.25 : 0,
          }}
        >
          {suggestedQuestions.map((question) => (
            <Chip
              key={question}
              clickable
              disabled={isLoading}
              label={question}
              onClick={() => onSuggestedQuestion(question)}
              size={compact ? 'small' : 'medium'}
              sx={{
                bgcolor: compact ? '#fff' : undefined,
                borderColor: compact ? 'rgba(0,0,0,0.1)' : undefined,
                borderRadius: compact ? '14px' : undefined,
                height: 'auto',
                justifyContent: 'flex-start',
                width: '100%',
                '&:hover': compact ? { bgcolor: '#f5f5f5' } : undefined,
                '& .MuiChip-label': {
                  display: 'block',
                  py: compact ? 0.75 : 1,
                  textAlign: 'left',
                  whiteSpace: 'normal',
                },
              }}
              variant="outlined"
            />
          ))}
        </Stack>
      </Box>
    )
  }

  return (
    <Box sx={{ flex: 1, overflowY: 'auto', px: { xs: 0.5, sm: 1 }, py: 1 }}>
      {messages.map((message) => (
        <ChatMessageBubble key={message.id} compact={compact} message={message} />
      ))}

      {isLoading ? (
        <Stack direction="row" spacing={1} sx={{ alignItems: 'center', color: 'text.secondary', mb: 2, ml: 5 }}>
          <CircularProgress size={16} />
          <Typography variant="caption">Đang tìm câu trả lời...</Typography>
        </Stack>
      ) : null}

      <div ref={bottomRef} />
    </Box>
  )
}

export default ChatMessageList
