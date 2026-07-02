import { useState } from 'react'
import { Box, Button, IconButton, Stack, TextField, Typography } from '@mui/material'
import SendOutlinedIcon from '@mui/icons-material/SendOutlined'

import { AI_QUESTION_MAX_LENGTH } from '../types/aiAssistant.types'

function ChatComposer({ compact = false, disabled, onSubmit }) {
  const [question, setQuestion] = useState('')

  const handleSubmit = async (event) => {
    event.preventDefault()
    const value = question.trim()
    if (!value || disabled) return

    setQuestion('')
    await onSubmit(value)
  }

  const handleKeyDown = (event) => {
    if (event.key === 'Enter' && !event.shiftKey) {
      event.preventDefault()
      handleSubmit(event)
    }
  }

  return (
    <Box
      component="form"
      onSubmit={handleSubmit}
      sx={{
        borderTop: compact ? 0 : '1px solid',
        borderColor: 'divider',
        pt: compact ? 1 : 2,
      }}
    >
      <Stack direction="row" spacing={1} alignItems="flex-end">
        <TextField
          fullWidth
          multiline
          maxRows={compact ? 3 : 4}
          minRows={1}
          disabled={disabled}
          placeholder="Nhập câu hỏi của bạn..."
          size={compact ? 'small' : 'medium'}
          value={question}
          onChange={(event) => setQuestion(event.target.value.slice(0, AI_QUESTION_MAX_LENGTH))}
          onKeyDown={handleKeyDown}
          slotProps={{
            htmlInput: {
              maxLength: AI_QUESTION_MAX_LENGTH,
              'aria-label': 'Câu hỏi cho trợ lý AI',
            },
          }}
        />
        <IconButton
          aria-label="Gửi câu hỏi"
          color="primary"
          disabled={disabled || !question.trim()}
          type="submit"
        >
          <SendOutlinedIcon />
        </IconButton>
      </Stack>
      {compact ? (
        <Typography align="right" color="text.secondary" sx={{ mt: 0.5 }} variant="caption">
          {question.length}/{AI_QUESTION_MAX_LENGTH}
        </Typography>
      ) : (
        <>
          <Stack direction="row" justifyContent="space-between" sx={{ mt: 0.75 }}>
            <Typography color="text.secondary" variant="caption">
              Enter để gửi, Shift+Enter để xuống dòng
            </Typography>
            <Typography color="text.secondary" variant="caption">
              {question.length}/{AI_QUESTION_MAX_LENGTH}
            </Typography>
          </Stack>
          <Button
            color="inherit"
            disabled={disabled}
            onClick={() => setQuestion('')}
            size="small"
            sx={{ mt: 0.5, visibility: question ? 'visible' : 'hidden' }}
            type="button"
          >
            Xóa nội dung
          </Button>
        </>
      )}
    </Box>
  )
}

export default ChatComposer
