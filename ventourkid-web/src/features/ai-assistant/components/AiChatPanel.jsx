import { Box, Typography } from '@mui/material'

import ChatComposer from './ChatComposer'
import ChatMessageList from './ChatMessageList'

function AiChatPanel({
  audienceLabel,
  compact = false,
  disabled,
  disclaimer,
  isLoading,
  messages,
  onSubmit,
  onSuggestedQuestion,
  suggestedQuestions,
  welcomeMessage,
}) {
  return (
    <Box
      sx={{
        display: 'flex',
        flex: 1,
        flexDirection: 'column',
        minHeight: 0,
        overflow: 'hidden',
        width: '100%',
      }}
    >
      <Box sx={{ display: 'flex', flex: 1, flexDirection: 'column', minHeight: 0, px: compact ? 1.25 : 0, pt: compact ? 1 : 0 }}>
        <ChatMessageList
          audienceLabel={audienceLabel}
          compact={compact}
          isLoading={isLoading}
          messages={messages}
          onSuggestedQuestion={onSuggestedQuestion}
          suggestedQuestions={suggestedQuestions}
          welcomeMessage={welcomeMessage}
        />
      </Box>

      <Box
        sx={{
          bgcolor: compact ? '#fff' : 'transparent',
          borderTop: compact ? '1px solid rgba(0,0,0,0.06)' : 0,
          flexShrink: 0,
          px: compact ? 1.25 : 0,
          pb: compact ? 1 : 0,
          pt: compact ? 1 : 0,
        }}
      >
        <ChatComposer compact={compact} disabled={disabled || isLoading} onSubmit={onSubmit} />
        {disclaimer ? (
          <Typography
            color="text.secondary"
            sx={{
              fontSize: compact ? 10 : undefined,
              lineHeight: 1.35,
              mt: compact ? 0.65 : 1.25,
              px: compact ? 0.15 : 0.5,
              whiteSpace: 'normal',
              wordBreak: 'break-word',
            }}
            variant="caption"
          >
            {disclaimer}
          </Typography>
        ) : null}
      </Box>
    </Box>
  )
}

export default AiChatPanel
