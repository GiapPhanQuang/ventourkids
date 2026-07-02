import { Button, Paper } from '@mui/material'
import DeleteOutlineOutlinedIcon from '@mui/icons-material/DeleteOutlineOutlined'

import AppPageHeader from '../../../shared/components/AppPageHeader'
import ChatComposer from '../components/ChatComposer'
import ChatMessageList from '../components/ChatMessageList'
import { useAiChat } from '../hooks/useAiChat'

function AiAssistantPage({ showPageHeader = true }) {
  const { messages, isLoading, sendMessage, clearChat } = useAiChat()

  return (
    <>
      {showPageHeader ? (
        <AppPageHeader
          title="Trợ lý AI"
          description="Hỏi đáp về quy trình, chính sách và hướng dẫn sử dụng VentourKids. Câu trả lời chỉ dựa trên knowledge base đã phê duyệt."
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
        <ChatMessageList
          isLoading={isLoading}
          messages={messages}
          onSuggestedQuestion={sendMessage}
        />
        <ChatComposer disabled={isLoading} onSubmit={sendMessage} />
      </Paper>
    </>
  )
}

export default AiAssistantPage
