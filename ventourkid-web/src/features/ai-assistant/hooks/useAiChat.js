import { useCallback, useState } from 'react'
import { toast } from 'sonner'

import { askAiQuestion } from '../api/aiAssistantApi'
import { aiQuerySchema } from '../schemas/aiQuerySchema'

function createMessageId() {
  return globalThis.crypto?.randomUUID?.() ?? `${Date.now()}-${Math.random().toString(16).slice(2)}`
}

export function useAiChat() {
  const [messages, setMessages] = useState([])
  const [isLoading, setIsLoading] = useState(false)

  const sendMessage = useCallback(async (rawQuestion) => {
    const parsed = aiQuerySchema.safeParse({ question: rawQuestion })
    if (!parsed.success) {
      toast.error(parsed.error.issues[0]?.message || 'Câu hỏi không hợp lệ.')
      return
    }

    if (isLoading) return

    const question = parsed.data.question
    const userMessage = {
      id: createMessageId(),
      role: 'user',
      content: question,
    }

    setMessages((current) => [...current, userMessage])
    setIsLoading(true)

    try {
      const response = await askAiQuestion(question)
      const assistantMessage = {
        id: createMessageId(),
        role: 'assistant',
        content: response.answer,
        grounded: response.grounded,
        sourceDisclaimer: response.sourceDisclaimer,
        sources: response.sources ?? [],
      }
      setMessages((current) => [...current, assistantMessage])
    } catch (error) {
      toast.error(error.message || 'Không thể gửi câu hỏi. Vui lòng thử lại.')
    } finally {
      setIsLoading(false)
    }
  }, [isLoading])

  const clearChat = useCallback(() => {
    setMessages([])
  }, [])

  return {
    messages,
    isLoading,
    sendMessage,
    clearChat,
  }
}
