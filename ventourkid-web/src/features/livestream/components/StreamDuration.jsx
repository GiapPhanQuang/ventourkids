import { useEffect, useRef, useState } from 'react'
import { Typography } from '@mui/material'

/**
 * StreamDuration — Đồng hồ đếm thời gian livestream HH:MM:SS
 * Spec: KTBMS-MEDIA-UI-001 §7.4
 *
 * @param {string|Date|null} startedAt   - Thời điểm bắt đầu (ISO string). Nếu null thì đếm từ 0.
 * @param {'light'|'dark'}   variant     - Màu chữ: light = trắng (trên video), dark = tối
 * @param {string}           fontSize
 */
export default function StreamDuration({ startedAt = null, variant = 'light', fontSize = '14px' }) {
  const [seconds, setSeconds] = useState(() => {
    if (!startedAt) return 0
    return Math.max(0, Math.floor((Date.now() - new Date(startedAt).getTime()) / 1000))
  })

  const intervalRef = useRef(null)

  useEffect(() => {
    intervalRef.current = setInterval(() => {
      if (startedAt) {
        setSeconds(Math.max(0, Math.floor((Date.now() - new Date(startedAt).getTime()) / 1000)))
      } else {
        setSeconds((prev) => prev + 1)
      }
    }, 1000)
    return () => clearInterval(intervalRef.current)
  }, [startedAt])

  const pad = (n) => String(n).padStart(2, '0')
  const h = Math.floor(seconds / 3600)
  const m = Math.floor((seconds % 3600) / 60)
  const s = seconds % 60
  const label = `${pad(h)}:${pad(m)}:${pad(s)}`

  return (
    <Typography
      aria-label={`Thời gian phát: ${label}`}
      component="span"
      sx={{
        color: variant === 'light' ? 'rgba(255,255,255,0.92)' : 'text.primary',
        fontFamily: '"Roboto Mono", "Courier New", monospace',
        fontSize,
        fontWeight: 600,
        letterSpacing: 1,
        lineHeight: 1,
      }}
    >
      {label}
    </Typography>
  )
}
