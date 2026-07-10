import { Button, Paper, Typography } from '@mui/material'
import DeleteOutlineOutlinedIcon from '@mui/icons-material/DeleteOutlineOutlined'

import AppPageHeader from '../../../shared/components/AppPageHeader'
import AiChatPanel from '../components/AiChatPanel'
import { useAiChat } from '../hooks/useAiChat'
import { useAiChatConfig } from '../hooks/useAiChatConfig'

function AiAssistantPage({ showPageHeader = true }) {
  const { messages, isLoading, sendMessage, clearChat } = useAiChat()
  const { config, loading } = useAiChatConfig()

  if (!loading && !config.enabled) {
    return (
      <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', p: 3 }}>
        <Typography color="text.secondary">
          Trợ lý AI hiện đang tạm dừng theo cấu hình hệ thống.
        </Typography>
      </Paper>
    )
  }

  return (
    <>
      {showPageHeader ? (
        <AppPageHeader
          title="Trợ lý AI"
          description="Hỏi đáp về quy trình, chính sách và hướng dẫn sử dụng VentourKids."
          action={
            messages.length ? (
              <Button
                color="inherit"
                disabled={isLoading}
                onClick={clearChat}
                startIcon={<DeleteOutlineOutlinedIcon />}
                variant="outlined"
              >
                Xóa hội thoại
              </Button>
            ) : null
          }
        />
      ) : null}

      <Paper
        elevation={0}
        sx={{
          border: '1px solid',
          borderColor: 'divider',
          display: 'flex',
          flexDirection: 'column',
          minHeight: showPageHeader ? { xs: '62vh', md: '68vh' } : { xs: '72vh', md: '78vh' },
          p: { xs: 2, md: 2.5 },
        }}
      >
        <AiChatPanel
          audienceLabel={config.audienceLabel}
          disclaimer={config.disclaimer}
          isLoading={isLoading}
          messages={messages}
          onSubmit={sendMessage}
          onSuggestedQuestion={sendMessage}
          suggestedQuestions={config.suggestedQuestions}
          welcomeMessage={config.welcomeMessage}
        />
      </Paper>
    </>
  )
}

export default AiAssistantPage
