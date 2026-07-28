import { useState } from 'react'
import { Box, Button, Chip, Divider, Paper, Stack, Typography } from '@mui/material'
import StopCircleOutlinedIcon from '@mui/icons-material/StopCircleOutlined'
import PersonOutlineOutlinedIcon from '@mui/icons-material/PersonOutlineOutlined'
import DirectionsBusOutlinedIcon from '@mui/icons-material/DirectionsBusOutlined'
import AccessTimeOutlinedIcon from '@mui/icons-material/AccessTimeOutlined'
import SchoolOutlinedIcon from '@mui/icons-material/SchoolOutlined'
import PlaceOutlinedIcon from '@mui/icons-material/PlaceOutlined'
import VisibilityOutlinedIcon from '@mui/icons-material/VisibilityOutlined'
import ExpandMoreOutlinedIcon from '@mui/icons-material/ExpandMoreOutlined'
import ExpandLessOutlinedIcon from '@mui/icons-material/ExpandLessOutlined'
import dayjs from 'dayjs'
import LiveBadge from './LiveBadge'

function MetaDot() {
  return (
    <Typography component="span" sx={{ color: 'text.disabled', fontSize: 13, mx: 0.5 }}>
      ·
    </Typography>
  )
}

function DescriptionBox({ description }) {
  const [expanded, setExpanded] = useState(false)
  const text = description?.trim() || ''
  const isLong = text.length > 160
  const preview = isLong && !expanded ? `${text.slice(0, 160)}…` : text

  return (
    <Box
      sx={{
        bgcolor: '#f2f2f2',
        borderRadius: 2,
        mt: 2,
        overflow: 'hidden',
      }}
    >
      <Box sx={{ px: 2, py: 1.75 }}>
        <Stack
          direction="row"
          spacing={2}
          sx={{ flexWrap: 'wrap', rowGap: 0.5, mb: text ? 1.25 : 0 }}
        >
          <Typography sx={{ fontSize: 13, fontWeight: 700, color: 'text.primary' }}>
            Mô tả
          </Typography>
        </Stack>

        {text ? (
          <>
            <Typography
              sx={{
                color: 'text.primary',
                fontSize: 14,
                lineHeight: 1.6,
                whiteSpace: 'pre-wrap',
                wordBreak: 'break-word',
              }}
            >
              {preview}
            </Typography>
            {isLong && (
              <Button
                onClick={() => setExpanded((v) => !v)}
                size="small"
                endIcon={expanded ? <ExpandLessOutlinedIcon /> : <ExpandMoreOutlinedIcon />}
                sx={{
                  color: 'text.secondary',
                  fontSize: 13,
                  fontWeight: 600,
                  mt: 0.5,
                  px: 0,
                  minWidth: 0,
                  '&:hover': { bgcolor: 'transparent', color: 'text.primary' },
                }}
              >
                {expanded ? 'Thu gọn' : 'Xem thêm'}
              </Button>
            )}
          </>
        ) : (
          <Typography sx={{ color: 'text.secondary', fontSize: 14, fontStyle: 'italic' }}>
            Chưa có mô tả cho phiên livestream này.
          </Typography>
        )}
      </Box>
    </Box>
  )
}

/**
 * SessionInfoCard — Card thông tin phiên livestream bên trái W-LS-02
 * Spec: KTBMS-MEDIA-UI-001 §6.2
 *
 * @param {object}   session        - { tourName, guideName, startedAt, viewerCount, status }
 * @param {boolean}  canStop        - Hiển thị nút Stop Stream (Admin, Tour Manager)
 * @param {Function} onStop         - Callback khi bấm Stop Stream
 * @param {boolean}  stopping       - Loading state của nút Stop
 * @param {'vertical'|'horizontal'} layout - Bố cục card (mặc định vertical)
 */
export default function SessionInfoCard({
  session = {},
  canStop = false,
  onStop,
  stopping = false,
  layout = 'vertical',
}) {
  const {
    tourName,
    schoolName,
    guideName,
    vehicleLabel,
    checkpointName,
    startedAt,
    viewerCount = 0,
    status = 'LIVE',
  } = session

  const displayTourName = tourName || 'Chuyến đi'
  const displayTitle = session.title?.trim() || displayTourName
  const showTourSubtitle = session.title?.trim() && tourName && session.title.trim() !== tourName

  const startedLabel = startedAt
    ? dayjs(startedAt).format('DD/MM/YYYY [lúc] HH:mm')
    : null

  const detailTiles = [
    {
      icon: PersonOutlineOutlinedIcon,
      label: 'Hướng dẫn viên',
      value: guideName || '—',
    },
    vehicleLabel && {
      icon: DirectionsBusOutlinedIcon,
      label: 'Xe / Nhóm',
      value: vehicleLabel,
    },
    checkpointName && {
      icon: PlaceOutlinedIcon,
      label: 'Điểm tham quan',
      value: checkpointName,
    },
    {
      icon: AccessTimeOutlinedIcon,
      label: 'Bắt đầu lúc',
      value: startedAt ? dayjs(startedAt).format('HH:mm — DD/MM/YYYY') : '—',
    },
    {
      icon: VisibilityOutlinedIcon,
      label: 'Đang xem',
      value: `${viewerCount.toLocaleString('vi-VN')} người`,
    },
  ].filter(Boolean)

  const rows = [
    {
      icon: DirectionsBusOutlinedIcon,
      label: 'Tour',
      value: displayTourName,
    },
    schoolName && {
      icon: SchoolOutlinedIcon,
      label: 'Trường',
      value: schoolName,
    },
    ...detailTiles,
  ]

  const headerSx = {
    alignItems: 'center',
    bgcolor: 'background.paper',
    borderBottom: '1px solid',
    borderColor: 'divider',
    display: 'flex',
    gap: 1.5,
    px: 2,
    py: 1.25,
  }

  if (layout === 'horizontal') {
    return (
      <Paper
        elevation={0}
        sx={{
          border: '1px solid',
          borderColor: 'divider',
          borderRadius: 2,
          overflow: 'hidden',
        }}
      >
        <Box sx={{ p: { xs: 2, sm: 2.5 } }}>
          {/* Tiêu đề phiên — kiểu YouTube */}
          <Stack
            direction="row"
            spacing={1.5}
            sx={{ alignItems: 'flex-start', justifyContent: 'space-between', gap: 1.5 }}
          >
            <Box sx={{ flex: 1, minWidth: 0 }}>
              <Typography
                component="h2"
                sx={{
                  color: 'text.primary',
                  fontSize: { xs: 20, sm: 22 },
                  fontWeight: 800,
                  letterSpacing: '-0.02em',
                  lineHeight: 1.25,
                  mb: 1.25,
                  wordBreak: 'break-word',
                }}
              >
                {displayTitle}
              </Typography>

              {/* Dòng meta: LIVE · viewers · thời gian */}
              <Stack
                direction="row"
                spacing={0.5}
                sx={{ alignItems: 'center', flexWrap: 'wrap', rowGap: 0.75, mb: 1 }}
              >
                {status === 'LIVE' ? (
                  <LiveBadge size="sm" />
                ) : (
                  <Chip label={status} size="small" sx={{ fontSize: 10, fontWeight: 700, height: 22 }} />
                )}
                <MetaDot />
                <Typography sx={{ color: 'text.secondary', fontSize: 13, fontWeight: 500 }}>
                  {viewerCount.toLocaleString('vi-VN')} người đang xem
                </Typography>
                {startedLabel && (
                  <>
                    <MetaDot />
                    <Typography sx={{ color: 'text.secondary', fontSize: 13 }}>
                      {startedLabel}
                    </Typography>
                  </>
                )}
              </Stack>

              {/* Tour · trường · HDV · xe · điểm */}
              {(() => {
                const parts = []
                if (showTourSubtitle) parts.push(displayTourName)
                if (schoolName) parts.push(schoolName)
                if (guideName) parts.push(`HDV: ${guideName}`)
                if (vehicleLabel) parts.push(vehicleLabel)
                if (checkpointName) parts.push(checkpointName)
                if (parts.length === 0) return null
                return (
                  <Typography sx={{ color: 'text.secondary', fontSize: 13, lineHeight: 1.55 }}>
                    {parts.map((part, i) => (
                      <span key={part}>
                        {i > 0 && <MetaDot />}
                        {part}
                      </span>
                    ))}
                  </Typography>
                )
              })()}
            </Box>

            {canStop && (
              <Button
                aria-label="Dừng livestream"
                disabled={stopping || status !== 'LIVE'}
                loading={stopping}
                onClick={onStop}
                size="small"
                startIcon={<StopCircleOutlinedIcon />}
                sx={{
                  bgcolor: '#E53E3E',
                  color: '#FFFFFF',
                  flexShrink: 0,
                  fontSize: 12,
                  fontWeight: 700,
                  '&:hover': { bgcolor: '#C53030' },
                  '&.Mui-disabled': { bgcolor: 'action.disabledBackground', color: 'text.disabled' },
                }}
                variant="contained"
              >
                Dừng Stream
              </Button>
            )}
          </Stack>

          {/* Mô tả — hộp xám kiểu YouTube */}
          <DescriptionBox description={session.description} />
        </Box>
      </Paper>
    )
  }

  return (
    <Paper
      elevation={0}
      sx={{
        border: '1px solid',
        borderColor: 'divider',
        borderRadius: 2,
        overflow: 'hidden',
        height: '100%',
        display: 'flex',
        flexDirection: 'column',
      }}
    >
      {/* Header */}
      <Box sx={headerSx}>
        <Typography sx={{ color: 'text.primary', flex: 1, fontSize: 13, fontWeight: 700 }}>
          {session.title || 'Thông tin phiên'}
        </Typography>
        {status === 'LIVE' ? (
          <LiveBadge size="sm" />
        ) : (
          <Chip
            label={status}
            size="small"
            sx={{ fontSize: 10, fontWeight: 700 }}
          />
        )}
      </Box>

      {session.description && (
        <>
          <Divider />
          <Box sx={{ px: 2, py: 1.5, bgcolor: '#f8fafc' }}>
            <Typography sx={{ fontSize: 12, color: 'text.secondary' }}>
              {session.description}
            </Typography>
          </Box>
        </>
      )}

      <Divider />

      {/* Info rows */}
      <Box sx={{ flex: 1, p: 2 }}>
        <Stack spacing={2}>
          {rows.map(({ icon: Icon, label, value }) => (
            <Stack direction="row" key={label} spacing={1.5} sx={{ alignItems: 'flex-start' }}>
              <Icon sx={{ color: 'text.secondary', fontSize: 18, mt: 0.1 }} />
              <Box>
                <Typography sx={{ color: 'text.secondary', fontSize: 10, fontWeight: 700, letterSpacing: 0.8, mb: 0.25, textTransform: 'uppercase' }}>
                  {label}
                </Typography>
                <Typography sx={{ fontSize: 13, fontWeight: 600 }}>
                  {value}
                </Typography>
              </Box>
            </Stack>
          ))}
        </Stack>
      </Box>

      {/* Stop Stream button — chỉ Admin/Manager */}
      {canStop && (
        <>
          <Divider />
          <Box sx={{ p: 2 }}>
            <Button
              aria-label="Dừng livestream"
              disabled={stopping || status !== 'LIVE'}
              fullWidth
              loading={stopping}
              onClick={onStop}
              size="small"
              startIcon={<StopCircleOutlinedIcon />}
              sx={{
                bgcolor: '#E53E3E',
                color: '#FFFFFF',
                fontSize: 12,
                fontWeight: 700,
                '&:hover': { bgcolor: '#C53030' },
                '&.Mui-disabled': { bgcolor: 'action.disabledBackground', color: 'text.disabled' },
              }}
              variant="contained"
            >
              Dừng Stream
            </Button>
          </Box>
        </>
      )}
    </Paper>
  )
}
