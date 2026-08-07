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
          justifyContent: compact ? 'flex-start' : 'center',
          minHeight: 0,
          overflowY: 'auto',
          px: compact ? 0.25 : 2,
          py: compact ? 0.75 : 4,
          textAlign: 'center',
        }}
      >
        <Box
          sx={{
            alignItems: 'center',
            bgcolor: compact ? '#fff' : 'primary.light',
            border: compact ? '1px solid rgba(0,0,0,0.07)' : 0,
            borderRadius: '50%',
            boxShadow: compact ? '0 1px 3px rgba(0,0,0,0.04)' : undefined,
            color: compact ? '#0a0a0a' : 'primary.main',
            display: 'flex',
            flexShrink: 0,
            height: compact ? 40 : 56,
            justifyContent: 'center',
            mb: compact ? 1.1 : 2,
            width: compact ? 40 : 56,
          }}
        >
          <LightbulbOutlinedIcon sx={{ fontSize: compact ? 20 : 24 }} />
        </Box>

        <Typography
          sx={{
            color: 'text.primary',
            fontSize: compact ? 13 : undefined,
            fontWeight: 600,
            lineHeight: 1.4,
            maxWidth: '100%',
            px: compact ? 0.5 : 0,
          }}
          variant={compact ? 'body2' : 'h6'}
        >
          {welcomeMessage || 'Hỏi trợ lý VentourKids'}
        </Typography>

        {audienceLabel ? (
          <Chip
            color={compact ? 'default' : 'primary'}
            label={audienceLabel}
            size="small"
            sx={
              compact
                ? {
                    bgcolor: '#fff',
                    borderColor: 'rgba(0,0,0,0.1)',
                    fontSize: 11,
                    fontWeight: 600,
                    height: 22,
                    mt: 0.85,
                  }
                : { mt: 1 }
            }
            variant="outlined"
          />
        ) : null}

        {suggestedQuestions.length ? (
          <Stack
            direction="column"
            spacing={compact ? 0.65 : 1}
            sx={{
              alignItems: 'stretch',
              mt: compact ? 1.5 : 3,
              width: '100%',
              maxWidth: compact ? '100%' : 520,
            }}
          >
            <Typography
              color="text.secondary"
              sx={{
                fontSize: compact ? 11 : undefined,
                fontWeight: 600,
                letterSpacing: 0.2,
                mb: compact ? 0.15 : 0,
                textAlign: 'left',
              }}
              variant="caption"
            >
              Gợi ý câu hỏi
            </Typography>
            {suggestedQuestions.map((question) => (
              <Chip
                key={question}
                clickable
                disabled={isLoading}
                label={question}
                onClick={() => onSuggestedQuestion(question)}
                size="small"
                sx={{
                  bgcolor: compact ? '#fff' : undefined,
                  borderColor: compact ? 'rgba(0,0,0,0.09)' : undefined,
                  borderRadius: compact ? '12px' : undefined,
                  boxShadow: compact ? '0 1px 2px rgba(0,0,0,0.03)' : undefined,
                  height: 'auto',
                  justifyContent: 'flex-start',
                  transition: 'background-color 140ms ease, border-color 140ms ease',
                  width: '100%',
                  '&:hover': compact
                    ? { bgcolor: '#fafafa', borderColor: 'rgba(0,0,0,0.16)' }
                    : undefined,
                  '& .MuiChip-label': {
                    display: 'block',
                    fontSize: compact ? 12.5 : undefined,
                    lineHeight: 1.4,
                    py: compact ? 0.7 : 1,
                    textAlign: 'left',
                    whiteSpace: 'normal',
                  },
                }}
                variant="outlined"
              />
            ))}
          </Stack>
        ) : null}
      </Box>
    )
  }

  return (
    <Box
      sx={{
        flex: 1,
        minHeight: 0,
        overflowY: 'auto',
        px: compact ? 0.15 : { xs: 0.5, sm: 1 },
        py: compact ? 0.5 : 1,
        scrollbarWidth: 'thin',
      }}
    >
      {messages.map((message) => (
        <ChatMessageBubble key={message.id} compact={compact} message={message} />
      ))}

      {isLoading ? (
        <Stack
          direction="row"
          spacing={1}
          sx={{ alignItems: 'center', color: 'text.secondary', mb: 1.5, ml: compact ? 0.5 : 5 }}
        >
          <CircularProgress size={14} thickness={5} />
          <Typography sx={{ fontSize: 12 }} variant="caption">
            Đang tìm câu trả lời...
          </Typography>
        </Stack>
      ) : null}

      <div ref={bottomRef} />
    </Box>
  )
}

export default ChatMessageList
