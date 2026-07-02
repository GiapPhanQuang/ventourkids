import { Box, Paper, Typography } from '@mui/material'
import SmartToyOutlinedIcon from '@mui/icons-material/SmartToyOutlined'
import PersonOutlineOutlinedIcon from '@mui/icons-material/PersonOutlineOutlined'

import AiSourceMeta from './AiSourceMeta'

function ChatMessageBubble({ compact = false, message }) {
  const isUser = message.role === 'user'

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

      <Paper
        elevation={0}
        sx={{
          bgcolor: isUser ? 'primary.main' : 'background.paper',
          border: isUser ? 0 : '1px solid',
          borderColor: 'divider',
          color: isUser ? 'primary.contrastText' : 'text.primary',
          maxWidth: compact ? '92%' : { xs: '100%', sm: '78%' },
          px: compact ? 1.25 : 2,
          py: compact ? 1 : 1.5,
        }}
      >
        <Typography sx={{ whiteSpace: 'pre-wrap', wordBreak: 'break-word' }} variant="body2">
          {message.content}
        </Typography>

        {!isUser ? (
          <AiSourceMeta
            grounded={message.grounded}
            sourceDisclaimer={message.sourceDisclaimer}
            sources={message.sources}
          />
        ) : null}
      </Paper>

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
