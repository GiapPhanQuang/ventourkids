import { useEffect, useRef } from 'react'
import { Box, Chip, CircularProgress, Stack, Typography } from '@mui/material'
import LightbulbOutlinedIcon from '@mui/icons-material/LightbulbOutlined'

import { AI_SUGGESTED_QUESTIONS } from '../types/aiAssistant.types'
import ChatMessageBubble from './ChatMessageBubble'

function ChatMessageList({ compact = false, messages, isLoading, onSuggestedQuestion }) {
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
            bgcolor: 'primary.light',
            borderRadius: '50%',
            color: 'primary.main',
            display: 'flex',
            height: 56,
            justifyContent: 'center',
            mb: 2,
            width: 56,
          }}
        >
          <LightbulbOutlinedIcon />
        </Box>
        <Typography fontWeight={700} variant={compact ? 'subtitle1' : 'h6'}>
          Hỏi trợ lý VentourKids
        </Typography>
        <Typography color="text.secondary" sx={{ maxWidth: compact ? 300 : 520, mt: 1 }} variant="body2">
          {compact
            ? 'Đặt câu hỏi về quy trình và chính sách VentourKids.'
            : 'Trợ lý chỉ trả lời dựa trên nội dung knowledge base đã được phê duyệt. Hãy đặt câu hỏi về quy trình, chính sách hoặc hướng dẫn sử dụng nền tảng.'}
        </Typography>
        <Stack direction="row" flexWrap="wrap" gap={1} justifyContent="center" sx={{ mt: compact ? 2 : 3 }}>
          {AI_SUGGESTED_QUESTIONS.map((question) => (
            <Chip
              key={question}
              clickable
              disabled={isLoading}
              label={question}
              onClick={() => onSuggestedQuestion(question)}
              size={compact ? 'small' : 'medium'}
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
        <Stack direction="row" spacing={1} alignItems="center" sx={{ color: 'text.secondary', mb: 2, ml: 5 }}>
          <CircularProgress size={16} />
          <Typography variant="caption">Đang tìm câu trả lời...</Typography>
        </Stack>
      ) : null}

      <div ref={bottomRef} />
    </Box>
  )
}

export default ChatMessageList
