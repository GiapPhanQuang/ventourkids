import { Box, Typography } from '@mui/material'
import VisibilityOutlinedIcon from '@mui/icons-material/VisibilityOutlined'

/**
 * ViewerCountBadge — Hiển thị số người xem
 * Spec: KTBMS-MEDIA-UI-001 §7.2
 *
 * @param {number}  count
 * @param {'light'|'dark'} variant  - light = trắng (trên video), dark = tối (trên nền trắng)
 */
export default function ViewerCountBadge({ count = 0, variant = 'dark' }) {
  const color = variant === 'light' ? 'rgba(255,255,255,0.9)' : 'text.secondary'

  return (
    <Box
      aria-label={`${count} người đang xem`}
      sx={{ alignItems: 'center', display: 'inline-flex', gap: 0.5 }}
    >
      <VisibilityOutlinedIcon
        sx={{ color, fontSize: 16 }}
      />
      <Typography
        component="span"
        sx={{ color, fontSize: 13, fontWeight: 600, lineHeight: 1 }}
      >
        {count.toLocaleString('vi-VN')}
      </Typography>
    </Box>
  )
}
