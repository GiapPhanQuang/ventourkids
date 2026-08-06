import { describe, expect, it } from 'vitest'

import { __testOnly } from './aiStreamApi'

const { takeCompleteSseBlocks, parseSseBlock, parseSseEvents } = __testOnly

describe('aiStreamApi SSE parser', () => {
  it('parses CRLF-delimited done events with full answer', () => {
    const answer = "VentourKids (Kids' Tour Booking and Monitoring System) là nền tảng số"
    const buffer =
      'event:meta\r\ndata:{"conversationId":"abc"}\r\n\r\nevent:done\r\ndata:' +
      JSON.stringify({ answer, grounded: true }) +
      '\r\n\r\n'

    const { blocks, remainder } = takeCompleteSseBlocks(buffer)
    expect(remainder).toBe('')
    expect(blocks).toHaveLength(2)

    const done = parseSseBlock(blocks[1])
    expect(done.event).toBe('done')
    expect(done.data.answer).toBe(answer)
  })

  it('does not drop token events when separators are CRLF', () => {
    const buffer =
      'event:token\r\ndata:{"text":"Vent"}\r\n\r\n' +
      'event:token\r\ndata:{"text":"ourKids"}\r\n\r\n' +
      'event:done\r\ndata:{"answer":"VentourKids full"}\r\n\r\n'

    const events = parseSseEvents(buffer)
    expect(events.map((event) => event.event)).toEqual(['token', 'token', 'done'])
    expect(events[0].data.text).toBe('Vent')
    expect(events[1].data.text).toBe('ourKids')
    expect(events[2].data.answer).toBe('VentourKids full')
  })

  it('concatenates multi-line data fields per SSE spec', () => {
    const block = 'event:done\ndata:{"answer":"line1\\nline2","grounded":true}'
    const event = parseSseBlock(block)
    expect(event.data.answer).toBe('line1\nline2')
  })

  it('keeps incomplete trailing event in remainder until blank line arrives', () => {
    const { blocks, remainder } = takeCompleteSseBlocks('event:token\ndata:{"text":"Vent"}')
    expect(blocks).toHaveLength(0)
    expect(remainder).toContain('Vent')
  })
})
