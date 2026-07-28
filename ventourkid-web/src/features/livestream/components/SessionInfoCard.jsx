import { Box, Button, Chip, Divider, Paper, Stack, Typography } from '@mui/material'
import StopCircleOutlinedIcon from '@mui/icons-material/StopCircleOutlined'
import PersonOutlineOutlinedIcon from '@mui/icons-material/PersonOutlineOutlined'
import DirectionsBusOutlinedIcon from '@mui/icons-material/DirectionsBusOutlined'
import AccessTimeOutlinedIcon from '@mui/icons-material/AccessTimeOutlined'
import SchoolOutlinedIcon from '@mui/icons-material/SchoolOutlined'
import PlaceOutlinedIcon from '@mui/icons-material/PlaceOutlined'
import VisibilityOutlinedIcon from '@mui/icons-material/VisibilityOutlined'
import dayjs from 'dayjs'
import LiveBadge from './LiveBadge'

/**
 * SessionInfoCard — Card thông tin phiên livestream bên trái W-LS-02
 * Spec: KTBMS-MEDIA-UI-001 §6.2
 *
 * @param {object}   session        - { tourName, guideName, startedAt, viewerCount, status }
 * @param {boolean}  canStop        - Hiển thị nút Stop Stream (Admin, Tour Manager)
 * @param {Function} onStop         - Callback khi bấm Stop Stream
 * @param {boolean}  stopping       - Loading state của nút Stop
 */
export default function SessionInfoCard({
  session = {},
  canStop = false,
  onStop,
  stopping = false,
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

  const rows = [
    {
      icon: DirectionsBusOutlinedIcon,
      label: 'Tour',
      value: tourName || session.title || '—',
    },
    schoolName && {
      icon: SchoolOutlinedIcon,
      label: 'Trường',
      value: schoolName,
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
      icon: PersonOutlineOutlinedIcon,
      label: 'Hướng dẫn viên',
      value: guideName || '—',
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
      <Box
        sx={{
          alignItems: 'center',
          bgcolor: '#0F1C2C',
          display: 'flex',
          gap: 1.5,
          px: 2,
          py: 1.5,
        }}
      >
        <Typography sx={{ color: '#FFFFFF', flex: 1, fontSize: 13, fontWeight: 700 }}>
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
