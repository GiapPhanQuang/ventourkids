import { useCallback, useEffect, useRef, useState } from 'react'
import { toast } from 'sonner'

import { useAuthStore } from '../../auth/store/authStore'
import { createOrResumeConversation, getConversationBySession } from '../api/aiAssistantApi'
import { streamAiMessage } from '../api/aiStreamApi'
import { aiQuerySchema } from '../schemas/aiQuerySchema'
import {
  resetChatSession,
  resolveChatSessionId,
  rotateGuestSessionAfterLogout,
} from '../utils/chatConversationStorage'

function createMessageId() {
  return globalThis.crypto?.randomUUID?.() ?? `${Date.now()}-${Math.random().toString(16).slice(2)}`
}

function mapServerMessage(message) {
  return {
    id: message.id || createMessageId(),
    role: message.role?.toLowerCase() === 'user' ? 'user' : 'assistant',
    content: message.content || '',
  }
}

function resolveErrorMessage(error) {
  const status = error?.status ?? error?.response?.status
  if (status === 429) {
    return 'Bạn đang gửi câu hỏi quá nhanh. Vui lòng thử lại sau ít phút.'
  }
  if (status === 503) {
    return 'Trợ lý AI đang khởi tạo kiến thức. Vui lòng thử lại sau.'
  }
  return error?.message || 'Không thể gửi câu hỏi. Vui lòng thử lại.'
}

export function useAiChat() {
  const accountId = useAuthStore((state) => state.user?.id ?? null)
  const isAuthInitialized = useAuthStore((state) => state.isInitialized)

  const [messages, setMessages] = useState([])
  const [conversationId, setConversationId] = useState(null)
  const [isBootstrapping, setIsBootstrapping] = useState(true)
  const [isLoading, setIsLoading] = useState(false)

  const previousAccountIdRef = useRef(accountId)

  useEffect(() => {
    if (!isAuthInitialized) return

    let active = true
    const previousAccountId = previousAccountIdRef.current
    previousAccountIdRef.current = accountId

    if (previousAccountId && !accountId) {
      rotateGuestSessionAfterLogout()
    }

    async function bootstrapConversation() {
      await Promise.resolve()
      if (!active) return

      setIsBootstrapping(true)
      setMessages([])
      setConversationId(null)

      try {
        const sessionId = accountId
          ? resolveChatSessionId(accountId)
          : resolveChatSessionId(null)

        const conversation = await createOrResumeConversation(sessionId)
        if (!active) return

        setConversationId(conversation.id)

        const detail = await getConversationBySession(sessionId)
        if (!active) return

        setMessages((detail.messages || []).map(mapServerMessage))
      } catch {
        if (active) {
          toast.error('Không thể tải hội thoại AI. Vui lòng tải lại trang.')
        }
      } finally {
        if (active) {
          setIsBootstrapping(false)
        }
      }
    }

    void bootstrapConversation()
    return () => {
      active = false
    }
  }, [accountId, isAuthInitialized])

  const sendMessage = useCallback(async (rawQuestion) => {
    const parsed = aiQuerySchema.safeParse({ question: rawQuestion })
    if (!parsed.success) {
      toast.error(parsed.error.issues[0]?.message || 'Câu hỏi không hợp lệ.')
      return
    }

    if (isLoading || isBootstrapping || !conversationId) return

    const question = parsed.data.question
    const userMessage = {
      id: createMessageId(),
      role: 'user',
      content: question,
    }
    const assistantMessageId = createMessageId()

    setMessages((current) => [
      ...current,
      userMessage,
      { id: assistantMessageId, role: 'assistant', content: '' },
    ])
    setIsLoading(true)

    try {
      await streamAiMessage(conversationId, question, {
        onToken: (text) => {
          setMessages((current) => current.map((message) => (
            message.id === assistantMessageId
              ? { ...message, content: `${message.content}${text}` }
              : message
          )))
        },
        onDone: (payload) => {
          const answer = payload?.answer
          if (!answer) return
          setMessages((current) => current.map((message) => (
            message.id === assistantMessageId
              ? { ...message, content: answer }
              : message
          )))
        },
      })
    } catch (error) {
      setMessages((current) => current.filter((message) => message.id !== assistantMessageId))
      toast.error(resolveErrorMessage(error))
    } finally {
      setIsLoading(false)
    }
  }, [conversationId, isBootstrapping, isLoading])

  const clearChat = useCallback(async () => {
    if (isLoading) return

    try {
      const sessionId = resetChatSession(accountId)
      const conversation = await createOrResumeConversation(sessionId)
      setConversationId(conversation.id)
      setMessages([])
    } catch {
      toast.error('Không thể bắt đầu hội thoại mới. Vui lòng thử lại.')
    }
  }, [accountId, isLoading])

  return {
    messages,
    isLoading: isLoading || isBootstrapping || !isAuthInitialized,
    sendMessage,
    clearChat,
  }
}
