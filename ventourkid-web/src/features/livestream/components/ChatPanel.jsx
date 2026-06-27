import { useEffect, useRef, useState } from 'react'
import { Avatar, Box, IconButton, InputAdornment, OutlinedInput, Stack, Typography, keyframes } from '@mui/material'
import SendRoundedIcon from '@mui/icons-material/SendRounded'

const REACTIONS = [
  { key: 'heart',   emoji: '❤️', label: 'Thả tim' },
  { key: 'wow',     emoji: '😮', label: 'Wow' },
  { key: 'clap',    emoji: '👏', label: 'Vỗ tay' },
  { key: 'smile',   emoji: '😄', label: 'Cười' },
  { key: 'thumbup', emoji: '👍', label: 'Thích' },
]

// Float-up animation cho reaction
const floatUp = keyframes`
  0%   { opacity: 1; transform: translateY(0) scale(1); }
  60%  { opacity: 0.8; transform: translateY(-60px) scale(1.3); }
  100% { opacity: 0; transform: translateY(-100px) scale(0.8); }
`

/**
 * ChatBubble — Hiển thị một tin nhắn
 * Guide = Left (#EDF2F7), Viewer = Right (#BEE3F8)
 * Spec: KTBMS-MEDIA-UI-001 §7.3
 */
function ChatBubble({ message }) {
  const isGuide = message.senderRole === 'TOUR_GUIDE'
  return (
    <Box
      sx={{
        display: 'flex',
        flexDirection: isGuide ? 'row' : 'row-reverse',
        gap: 1,
        mb: 1.5,
      }}
    >
      <Avatar
        sx={{
          bgcolor: isGuide ? '#2B6CB0' : '#38A169',
          flexShrink: 0,
          fontSize: 12,
          height: 30,
          width: 30,
        }}
      >
        {message.senderName?.[0]?.toUpperCase() || '?'}
      </Avatar>
      <Box sx={{ maxWidth: '75%' }}>
        <Typography
          sx={{
            color: 'text.secondary',
            fontSize: 10,
            fontWeight: 600,
            mb: 0.25,
            textAlign: isGuide ? 'left' : 'right',
          }}
        >
          {message.senderName}
        </Typography>
        <Box
          sx={{
            bgcolor: isGuide ? '#EDF2F7' : '#BEE3F8',
            borderRadius: isGuide ? '4px 16px 16px 16px' : '16px 4px 16px 16px',
            px: 1.5,
            py: 1,
          }}
        >
          <Typography sx={{ color: '#1A202C', fontSize: 13, lineHeight: 1.5, wordBreak: 'break-word' }}>
            {message.payload}
          </Typography>
        </Box>
        <Typography
          sx={{
            color: 'text.disabled',
            fontSize: 10,
            mt: 0.25,
            textAlign: isGuide ? 'left' : 'right',
          }}
        >
          {message.timeLabel}
        </Typography>
      </Box>
    </Box>
  )
}

/**
 * FloatingReaction — Icon bay lên fade out khi bấm reaction
 */
function FloatingReaction({ emoji, id }) {
  return (
    <Box
      key={id}
      sx={{
        animation: `${floatUp} 1.2s ease-out forwards`,
        bottom: 8,
        fontSize: 28,
        left: `${20 + Math.random() * 60}%`,
        pointerEvents: 'none',
        position: 'absolute',
        userSelect: 'none',
      }}
    >
      {emoji}
    </Box>
  )
}

/**
 * ChatPanel — Panel chat + reaction cho Viewer Watch Screen
 * Spec: KTBMS-MEDIA-UI-001 §5.2 M-LS-06 và §6.2 W-LS-02
 *
 * @param {Array}    messages          - Danh sách tin nhắn
 * @param {Function} onSendChat        - Gọi khi gửi chat
 * @param {Function} onSendReaction    - Gọi khi bấm reaction
 * @param {boolean}  canSend           - Có thể gửi không
 * @param {boolean}  showReactions     - Hiển thị reaction buttons
 */
export default function ChatPanel({
  messages = [],
  onSendChat,
  onSendReaction,
  canSend = true,
  showReactions = true,
}) {
  const [input, setInput] = useState('')
  const [floatingReactions, setFloatingReactions] = useState([])
  const bottomRef = useRef(null)

  // Auto scroll xuống cuối khi có message mới
  useEffect(() => {
    bottomRef.current?.scrollIntoView({ behavior: 'smooth' })
  }, [messages.length])

  function handleSend() {
    const text = input.trim()
    if (!text) return
    onSendChat?.(text)
    setInput('')
  }

  function handleKeyDown(e) {
    if (e.key === 'Enter' && !e.shiftKey) {
      e.preventDefault()
      handleSend()
    }
  }

  function handleReaction(reaction) {
    onSendReaction?.(reaction.key)
    const id = Date.now() + Math.random()
    setFloatingReactions((prev) => [...prev, { id, emoji: reaction.emoji }])
    setTimeout(() => {
      setFloatingReactions((prev) => prev.filter((r) => r.id !== id))
    }, 1300)
  }

  return (
    <Box
      sx={{
        borderLeft: '1px solid',
        borderColor: 'divider',
        display: 'flex',
        flexDirection: 'column',
        height: '100%',
        minHeight: 0,
      }}
    >
      {/* Header */}
      <Box sx={{ borderBottom: '1px solid', borderColor: 'divider', px: 2, py: 1.25 }}>
        <Typography sx={{ fontSize: 13, fontWeight: 700, letterSpacing: 0.3 }}>
          💬 Chat trực tiếp
        </Typography>
      </Box>

      {/* Messages */}
      <Box
        sx={{
          flex: 1,
          minHeight: 0,
          overflowY: 'auto',
          p: 2,
          '&::-webkit-scrollbar': { width: 4 },
          '&::-webkit-scrollbar-thumb': { bgcolor: 'divider', borderRadius: 2 },
        }}
      >
        {messages.length === 0 ? (
          <Box sx={{ py: 4, textAlign: 'center' }}>
            <Typography sx={{ color: 'text.disabled', fontSize: 13 }}>
              Chưa có tin nhắn nào. Hãy bắt đầu cuộc trò chuyện!
            </Typography>
          </Box>
        ) : (
          messages.map((msg) => <ChatBubble key={msg.id} message={msg} />)
        )}
        <Box ref={bottomRef} />
      </Box>

      {/* Reaction buttons */}
      {showReactions && (
        <Box
          sx={{
            borderTop: '1px solid',
            borderColor: 'divider',
            display: 'flex',
            gap: 0.5,
            justifyContent: 'center',
            px: 2,
            py: 1,
            position: 'relative',
          }}
        >
          {/* Floating reactions */}
          {floatingReactions.map((r) => (
            <FloatingReaction key={r.id} emoji={r.emoji} id={r.id} />
          ))}

          {REACTIONS.map((r) => (
            <IconButton
              aria-label={r.label}
              key={r.key}
              onClick={() => handleReaction(r)}
              size="small"
              sx={{
                fontSize: 20,
                '&:hover': { bgcolor: 'action.hover', transform: 'scale(1.2)' },
                transition: 'transform 0.15s ease',
              }}
            >
              {r.emoji}
            </IconButton>
          ))}
        </Box>
      )}

      {/* Input */}
      {canSend && (
        <Box sx={{ borderTop: '1px solid', borderColor: 'divider', p: 1.5 }}>
          <OutlinedInput
            aria-label="Nhập tin nhắn"
            endAdornment={
              <InputAdornment position="end">
                <IconButton
                  aria-label="Gửi tin nhắn"
                  disabled={!input.trim()}
                  onClick={handleSend}
                  size="small"
                  sx={{
                    bgcolor: input.trim() ? '#2B6CB0' : 'transparent',
                    color: input.trim() ? '#fff' : 'text.disabled',
                    '&:hover': { bgcolor: '#2558a0' },
                    transition: 'all 0.15s ease',
                  }}
                >
                  <SendRoundedIcon sx={{ fontSize: 16 }} />
                </IconButton>
              </InputAdornment>
            }
            fullWidth
            multiline
            onChange={(e) => setInput(e.target.value)}
            onKeyDown={handleKeyDown}
            placeholder="Nhập tin nhắn..."
            size="small"
            sx={{ fontSize: 13 }}
            value={input}
          />
        </Box>
      )}
    </Box>
  )
}
