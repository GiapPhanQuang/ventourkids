import { env } from '../../../core/config/env'
import { getAppLanguage } from '../../../shared/i18n/languageStore'

function parseSseEvents(buffer) {
  const events = []
    const blocks = buffer.split('\n\n')
  for (const block of blocks) {
    if (!block.trim()) continue
    let eventName = 'message'
    let dataLine = ''
    for (const line of block.split('\n')) {
      if (line.startsWith('event:')) {
        eventName = line.slice('event:'.length).trim()
      } else if (line.startsWith('data:')) {
        dataLine = line.slice('data:'.length).trim()
      }
    }
    if (!dataLine) continue
    try {
      events.push({ event: eventName, data: JSON.parse(dataLine) })
    } catch {
      events.push({ event: eventName, data: dataLine })
    }
  }
  return events
}

/**
 * @param {string} conversationId
 * @param {string} question
 * @param {{
 *   onMeta?: (data: Record<string, unknown>) => void,
 *   onToken?: (text: string) => void,
 *   onDone?: (data: Record<string, unknown>) => void,
 * }} handlers
 */
export async function streamAiMessage(conversationId, question, handlers = {}) {
  const response = await fetch(`${env.apiBaseUrl}/v1/ai/messages/stream`, {
    method: 'POST',
    credentials: 'include',
    headers: {
      'Content-Type': 'application/json',
      Accept: 'text/event-stream',
      'Accept-Language': getAppLanguage(),
    },
    body: JSON.stringify({ conversationId, question }),
  })

  if (!response.ok) {
    const error = new Error('Không thể gửi câu hỏi tới trợ lý AI.')
    error.status = response.status
    throw error
  }

  const reader = response.body?.getReader()
  if (!reader) {
    throw new Error('Trình duyệt không hỗ trợ streaming phản hồi.')
  }

  const decoder = new TextDecoder()
  let buffer = ''

  while (true) {
    const { done, value } = await reader.read()
    if (done) break

    buffer += decoder.decode(value, { stream: true })
    const boundary = buffer.lastIndexOf('\n\n')
    if (boundary === -1) continue

    const chunk = buffer.slice(0, boundary + 2)
    buffer = buffer.slice(boundary + 2)

    for (const event of parseSseEvents(chunk)) {
      if (event.event === 'meta') handlers.onMeta?.(event.data)
      if (event.event === 'token' && event.data?.text) handlers.onToken?.(event.data.text)
      if (event.event === 'done') handlers.onDone?.(event.data)
      if (event.event === 'error') {
        const message = typeof event.data === 'string' ? event.data : event.data?.message
        throw new Error(message || 'Luồng phản hồi AI gặp lỗi.')
      }
    }
  }

  if (buffer.trim()) {
    for (const event of parseSseEvents(buffer)) {
      if (event.event === 'done') handlers.onDone?.(event.data)
    }
  }
}
