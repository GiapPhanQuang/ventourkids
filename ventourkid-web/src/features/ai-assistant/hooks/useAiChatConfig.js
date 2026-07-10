import { useEffect, useState } from 'react'

import { getAiChatbotConfig } from '../api/aiAssistantApi'
import { AI_SUGGESTED_QUESTIONS } from '../types/aiAssistant.types'

const DEFAULT_CONFIG = {
  enabled: true,
  welcomeMessage: 'Hỏi trợ lý VentourKids',
  disclaimer: 'Trợ lý AI chỉ trả lời dựa trên nội dung đã được phê duyệt.',
  suggestedQuestions: AI_SUGGESTED_QUESTIONS,
}

export function useAiChatConfig() {
  const [config, setConfig] = useState(DEFAULT_CONFIG)
  const [loading, setLoading] = useState(true)

  useEffect(() => {
    let active = true

    getAiChatbotConfig()
      .then((data) => {
        if (!active) return
        setConfig({
          enabled: data.enabled ?? true,
          welcomeMessage: data.welcomeMessage || DEFAULT_CONFIG.welcomeMessage,
          disclaimer: data.disclaimer || DEFAULT_CONFIG.disclaimer,
          suggestedQuestions: data.suggestedQuestions?.length
            ? data.suggestedQuestions
            : DEFAULT_CONFIG.suggestedQuestions,
        })
      })
      .catch(() => {
        if (active) setConfig(DEFAULT_CONFIG)
      })
      .finally(() => {
        if (active) setLoading(false)
      })

    return () => {
      active = false
    }
  }, [])

  return { config, loading }
}
