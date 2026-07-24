import { useEffect, useState } from 'react'

import { useAuthStore } from '../../auth/store/authStore'
import { getAiChatbotConfig } from '../api/aiAssistantApi'
import { AI_SUGGESTED_QUESTIONS } from '../types/aiAssistant.types'

const DEFAULT_CONFIG = {
  enabled: true,
  welcomeMessage: 'Hỏi trợ lý VentourKids',
  disclaimer: 'Trợ lý AI chỉ trả lời dựa trên nội dung đã được phê duyệt.',
  suggestedQuestions: AI_SUGGESTED_QUESTIONS,
  audienceLabel: null,
}

export function useAiChatConfig() {
  const accountId = useAuthStore((state) => state.user?.id ?? null)
  const isAuthInitialized = useAuthStore((state) => state.isInitialized)
  const [config, setConfig] = useState(DEFAULT_CONFIG)
  const [loading, setLoading] = useState(true)

  useEffect(() => {
    if (!isAuthInitialized) return

    let active = true

    async function loadConfig() {
      await Promise.resolve()
      if (!active) return
      setLoading(true)

      try {
        const data = await getAiChatbotConfig()
        if (!active) return
        setConfig({
          enabled: data.enabled ?? true,
          welcomeMessage: data.welcomeMessage || DEFAULT_CONFIG.welcomeMessage,
          disclaimer: data.disclaimer || DEFAULT_CONFIG.disclaimer,
          suggestedQuestions: data.suggestedQuestions?.length
            ? data.suggestedQuestions
            : DEFAULT_CONFIG.suggestedQuestions,
          audienceLabel: data.audienceLabel ?? null,
        })
      } catch {
        if (active) setConfig(DEFAULT_CONFIG)
      } finally {
        if (active) setLoading(false)
      }
    }

    void loadConfig()
    return () => {
      active = false
    }
  }, [accountId, isAuthInitialized])

  return { config, loading }
}
