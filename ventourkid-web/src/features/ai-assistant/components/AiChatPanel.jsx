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
    <>
      <ChatMessageList
        audienceLabel={audienceLabel}
        compact={compact}
        isLoading={isLoading}
        messages={messages}
        onSuggestedQuestion={onSuggestedQuestion}
        suggestedQuestions={suggestedQuestions}
        welcomeMessage={welcomeMessage}
      />
      <ChatComposer compact={compact} disabled={disabled || isLoading} onSubmit={onSubmit} />
      {disclaimer ? (
        <Box sx={{ mt: compact ? 1 : 1.25, px: compact ? 0.25 : 0.5 }}>
          <Typography color="text.secondary" sx={{ lineHeight: 1.45 }} variant="caption">
            {disclaimer}
          </Typography>
        </Box>
      ) : null}
    </>
  )
}

export default AiChatPanel
