import { useEffect } from 'react'
import { Navigate } from 'react-router-dom'

import { useAiChatBubbleStore } from '../store/aiChatBubbleStore'

function AiAssistantLauncherPage({ redirectTo = '/home' }) {
  const openChat = useAiChatBubbleStore((state) => state.openChat)

  useEffect(() => {
    openChat()
  }, [openChat])

  return <Navigate replace to={redirectTo} />
}

export default AiAssistantLauncherPage
