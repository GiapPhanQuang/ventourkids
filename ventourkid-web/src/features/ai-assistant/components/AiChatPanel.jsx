import ChatComposer from './ChatComposer'
import ChatMessageList from './ChatMessageList'

function AiChatPanel({ compact = false, disabled, isLoading, messages, onSubmit, onSuggestedQuestion }) {
  return (
    <>
      <ChatMessageList
        compact={compact}
        isLoading={isLoading}
        messages={messages}
        onSuggestedQuestion={onSuggestedQuestion}
      />
      <ChatComposer compact={compact} disabled={disabled || isLoading} onSubmit={onSubmit} />
    </>
  )
}

export default AiChatPanel
