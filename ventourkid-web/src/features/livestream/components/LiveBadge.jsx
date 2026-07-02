import { Box, Typography, keyframes } from '@mui/material'

// Pulse animation per KTBMS-MEDIA-UI-001 §7.1 §6.6
const pulse = keyframes`
  0%, 100% { opacity: 1; transform: scale(1); }
  50%       { opacity: 0.5; transform: scale(0.85); }
`

const outerPulse = keyframes`
  0%   { box-shadow: 0 0 0 0 rgba(229, 62, 62, 0.55); }
  70%  { box-shadow: 0 0 0 7px rgba(229, 62, 62, 0); }
  100% { box-shadow: 0 0 0 0 rgba(229, 62, 62, 0); }
`

/**
 * LiveBadge — LIVE badge pulsing đỏ
 * Spec: KTBMS-MEDIA-UI-001 §7.1
 *
 * @param {'sm'|'md'} size
 */
export default function LiveBadge({ size = 'md' }) {
  const isSm = size === 'sm'

  return (
    <Box
      aria-label="Đang phát sóng trực tiếp"
      sx={{
        alignItems: 'center',
        animation: `${outerPulse} 1.5s ease-in-out infinite`,
        bgcolor: '#E53E3E',
        borderRadius: '9999px',
        display: 'inline-flex',
        gap: isSm ? 0.5 : 0.75,
        px: isSm ? 1 : 1.25,
        py: isSm ? 0.375 : 0.5,
      }}
    >
      {/* Pulsing dot */}
      <Box
        sx={{
          animation: `${pulse} 1.5s ease-in-out infinite`,
          bgcolor: '#FFFFFF',
          borderRadius: '50%',
          flexShrink: 0,
          height: isSm ? 6 : 8,
          width: isSm ? 6 : 8,
        }}
      />
      <Typography
        component="span"
        sx={{
          color: '#FFFFFF',
          fontSize: isSm ? 10 : 12,
          fontWeight: 700,
          letterSpacing: 0.8,
          lineHeight: 1,
          userSelect: 'none',
        }}
      >
        LIVE
      </Typography>
    </Box>
  )
}
