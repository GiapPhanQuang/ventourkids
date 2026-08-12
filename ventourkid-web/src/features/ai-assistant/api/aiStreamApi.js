import { env } from '../../../core/config/env'
import { getAppLanguage } from '../../../shared/i18n/languageStore'

/**
 * Normalize CRLF and split complete SSE event blocks.
 * Spring/proxies may use \r\n; naive split on \n\n alone fails (boundary never found).
 */
function takeCompleteSseBlocks(buffer) {
  const normalized = buffer.replace(/\r\n/g, '\n').replace(/\r/g, '\n')
  const parts = normalized.split('\n\n')
  const remainder = parts.pop() ?? ''
  return { blocks: parts.filter((block) => block.trim()), remainder }
}

function parseSseBlock(block) {
  let eventName = 'message'
  const dataLines = []
  for (const rawLine of block.split('\n')) {
    const line = rawLine.replace(/^\uFEFF/, '')
    if (line.startsWith('event:')) {
      eventName = line.slice('event:'.length).trim()
    } else if (line.startsWith('data:')) {
      // SSE spec: optional single leading space after "data:"
      const value = line.slice('data:'.length)
      dataLines.push(value.startsWith(' ') ? value.slice(1) : value)
    }
  }
  if (dataLines.length === 0) {
    return null
  }
  const dataRaw = dataLines.join('\n')
  try {
    return { event: eventName, data: JSON.parse(dataRaw) }
  } catch {
    return { event: eventName, data: dataRaw }
  }
}

function parseSseEvents(buffer) {
  const { blocks } = takeCompleteSseBlocks(`${buffer}\n\n`)
  return blocks.map(parseSseBlock).filter(Boolean)
}

function dispatchSseEvent(event, handlers) {
  if (!event) return
  if (event.event === 'meta') handlers.onMeta?.(event.data)
  if (event.event === 'token') {
    const text = typeof event.data === 'string' ? event.data : event.data?.text
    if (text) handlers.onToken?.(String(text))
  }
  if (event.event === 'done') handlers.onDone?.(event.data)
  if (event.event === 'error') {
    const message = typeof event.data === 'string' ? event.data : event.data?.message
    throw new Error(message || 'Luồng phản hồi AI gặp lỗi.')
  }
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
    const { blocks, remainder } = takeCompleteSseBlocks(buffer)
    buffer = remainder

    for (const block of blocks) {
      dispatchSseEvent(parseSseBlock(block), handlers)
    }
  }

  buffer += decoder.decode()
  if (buffer.trim()) {
    for (const event of parseSseEvents(buffer)) {
      dispatchSseEvent(event, handlers)
    }
  }
}

export const __testOnly = {
  takeCompleteSseBlocks,
  parseSseBlock,
  parseSseEvents,
}
