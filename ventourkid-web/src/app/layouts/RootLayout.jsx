import { Outlet } from 'react-router-dom'

import AiChatBubbleWidget from '../../features/ai-assistant/components/AiChatBubbleWidget'

function RootLayout() {
  return (
    <>
      <Outlet />
      <AiChatBubbleWidget />
    </>
  )
}

export default RootLayout
