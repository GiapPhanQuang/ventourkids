import {
  Box,
  Chip,
  Paper,
  Stack,
  Typography,
} from '@mui/material'
import DirectionsBusFilledOutlinedIcon from '@mui/icons-material/DirectionsBusFilledOutlined'
import EventAvailableOutlinedIcon from '@mui/icons-material/EventAvailableOutlined'
import PlayCircleOutlineOutlinedIcon from '@mui/icons-material/PlayCircleOutlineOutlined'

function formatDate(value) {
  if (!value) return ''
  return new Intl.DateTimeFormat('vi-VN').format(new Date(value))
}

function bucketLabel(bucket) {
  if (bucket === 'live') return 'Đang diễn ra'
  if (bucket === 'upcoming') return 'Sắp tới / chuẩn bị'
  return 'Tour'
}

function ChildTourSwitcher({ tours = [], selectedTourId = '', onSelect, loading = false }) {
  if (loading || !tours.length) return null

  return (
    <Paper
      elevation={0}
      sx={{
        border: '1px solid',
        borderColor: 'divider',
        borderRadius: 4,
        p: 2,
        mb: 2.5,
        bgcolor: 'grey.50',
      }}
    >
      <Stack direction="row" spacing={1} sx={{ alignItems: 'center', mb: 1.5 }}>
        <DirectionsBusFilledOutlinedIcon color="primary" fontSize="small" />
        <Typography variant="subtitle2" sx={{ fontWeight: 800 }}>
          Chuyến đi của con ({tours.length})
        </Typography>
        <Typography variant="caption" color="text.secondary">
          Chọn tour đang chuẩn bị hoặc đang vận hành
        </Typography>
      </Stack>

      <Stack direction="row" spacing={1} useFlexGap flexWrap="wrap">
        {tours.map((tour) => {
          const id = tour.tour_id || tour.tourId
          const selected = String(id) === String(selectedTourId)
          const bucket = tour.tour_bucket || tour.tourBucket || 'upcoming'
          const isLive = bucket === 'live'
          return (
            <Chip
              key={id}
              clickable
              color={selected ? 'primary' : 'default'}
              variant={selected ? 'filled' : 'outlined'}
              onClick={() => onSelect?.(id)}
              icon={
                isLive ? (
                  <PlayCircleOutlineOutlinedIcon sx={{ fontSize: 18 }} />
                ) : (
                  <EventAvailableOutlinedIcon sx={{ fontSize: 18 }} />
                )
              }
              label={
                <Box sx={{ py: 0.25, maxWidth: 260 }}>
                  <Typography variant="caption" sx={{ fontWeight: 800, display: 'block', lineHeight: 1.2 }}>
                    {tour.tour_name || tour.tourName || 'Chuyến đi'}
                  </Typography>
                  <Typography variant="caption" color={selected ? 'inherit' : 'text.secondary'} sx={{ opacity: 0.9 }}>
                    {bucketLabel(bucket)}
                    {tour.planned_date || tour.plannedDate
                      ? ` · ${formatDate(tour.planned_date || tour.plannedDate)}`
                      : ''}
                  </Typography>
                </Box>
              }
              sx={{
                height: 'auto',
                borderRadius: 3,
                py: 0.75,
                px: 0.5,
                bgcolor: selected ? undefined : 'background.paper',
              }}
            />
          )
        })}
      </Stack>
    </Paper>
  )
}

export default ChildTourSwitcher
