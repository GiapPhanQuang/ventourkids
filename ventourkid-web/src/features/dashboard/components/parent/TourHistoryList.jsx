import { useMemo } from 'react'
import {
  Box,
  Button,
  Card,
  CardContent,
  Chip,
  FormControl,
  InputLabel,
  MenuItem,
  Paper,
  Select,
  Stack,
  Typography,
} from '@mui/material'
import HistoryOutlinedIcon from '@mui/icons-material/HistoryOutlined'
import CalendarMonthOutlinedIcon from '@mui/icons-material/CalendarMonthOutlined'
import ChevronRightOutlinedIcon from '@mui/icons-material/ChevronRightOutlined'
import { useNavigate } from 'react-router-dom'

function formatDate(value) {
  if (!value) return '-'
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return '-'
  return new Intl.DateTimeFormat('vi-VN').format(date)
}

function tourIdOf(tour) {
  return tour?.tour_id || tour?.tourId || ''
}

function tourNameOf(tour) {
  return tour?.tour_name || tour?.tourName || 'Chuyến đi trải nghiệm'
}

function TourHistoryList({
  history = [],
  childName = '',
  rosterStudentId = '',
  year = '',
  onYearChange,
}) {
  const navigate = useNavigate()

  const years = useMemo(
    () =>
      Array.from(
        new Set(
          history
            .map((tour) => {
              const raw = tour.date || tour.planned_date || tour.completed_at
              if (!raw) return null
              const d = new Date(raw)
              return Number.isNaN(d.getTime()) ? null : String(d.getFullYear())
            })
            .filter(Boolean),
        ),
      ).sort((a, b) => Number(b) - Number(a)),
    [history],
  )

  const openDetail = (tour) => {
    const tourId = tourIdOf(tour)
    if (!tourId || !rosterStudentId) return
    navigate(`/parent/tours/${tourId}/history?child=${encodeURIComponent(rosterStudentId)}`, {
      state: {
        tour,
        childName,
      },
    })
  }

  return (
    <Card elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 4, mt: 3 }}>
      <CardContent sx={{ p: 3 }}>
        <Stack
          direction={{ xs: 'column', sm: 'row' }}
          spacing={1.5}
          sx={{ alignItems: { xs: 'flex-start', sm: 'center' }, justifyContent: 'space-between', mb: 2.5 }}
        >
          <Stack direction="row" spacing={1} sx={{ alignItems: 'center' }}>
            <HistoryOutlinedIcon color="primary" />
            <Box>
              <Typography variant="h6" sx={{ fontWeight: 800 }}>
                Lịch sử chuyến đi đã tham gia ({history.length})
              </Typography>
              {childName ? (
                <Typography variant="caption" color="text.secondary">
                  Của học sinh: {childName}
                </Typography>
              ) : null}
            </Box>
          </Stack>

          <FormControl size="small" sx={{ minWidth: 140 }}>
            <InputLabel id="tour-history-year">Năm</InputLabel>
            <Select
              labelId="tour-history-year"
              label="Năm"
              value={year || ''}
              onChange={(event) => onYearChange?.(event.target.value)}
            >
              <MenuItem value="">Tất cả</MenuItem>
              {years.map((item) => (
                <MenuItem key={item} value={item}>
                  {item}
                </MenuItem>
              ))}
              {!years.includes(String(new Date().getFullYear())) ? (
                <MenuItem value={String(new Date().getFullYear())}>{new Date().getFullYear()}</MenuItem>
              ) : null}
            </Select>
          </FormControl>
        </Stack>

        {history.length === 0 ? (
          <Box
            sx={{
              py: 5,
              px: 3,
              textAlign: 'center',
              bgcolor: 'grey.50',
              borderRadius: 3,
              border: '1px dashed',
              borderColor: 'divider',
            }}
          >
            <HistoryOutlinedIcon sx={{ fontSize: 44, color: 'grey.400', mb: 1 }} />
            <Typography variant="subtitle2" gutterBottom sx={{ fontWeight: 800 }}>
              Chưa có lịch sử chuyến đi hoàn tất
            </Typography>
            <Typography variant="body2" color="text.secondary">
              Các chuyến tham quan đã hoàn thành của học sinh sẽ được lưu trữ tại đây.
            </Typography>
          </Box>
        ) : (
          <Stack spacing={1.5}>
            {history.map((tour, idx) => {
              const tourId = tourIdOf(tour)
              return (
                <Paper
                  key={tourId || `history-${idx}`}
                  elevation={0}
                  role="button"
                  tabIndex={0}
                  onClick={() => openDetail(tour)}
                  onKeyDown={(event) => {
                    if (event.key === 'Enter' || event.key === ' ') {
                      event.preventDefault()
                      openDetail(tour)
                    }
                  }}
                  sx={{
                    p: 2,
                    borderRadius: 3,
                    border: '1px solid',
                    borderColor: 'divider',
                    bgcolor: 'background.paper',
                    cursor: tourId && rosterStudentId ? 'pointer' : 'default',
                    transition: 'all 0.2s ease',
                    '&:hover': {
                      borderColor: 'primary.main',
                      bgcolor: 'rgba(59, 130, 246, 0.04)',
                      boxShadow: '0 8px 20px -12px rgba(15, 23, 42, 0.25)',
                    },
                  }}
                >
                  <Stack
                    direction={{ xs: 'column', sm: 'row' }}
                    spacing={1.5}
                    sx={{ justifyContent: 'space-between', alignItems: { xs: 'flex-start', sm: 'center' } }}
                  >
                    <Box sx={{ minWidth: 0 }}>
                      <Typography variant="subtitle2" sx={{ fontWeight: 800 }}>
                        {tourNameOf(tour)}
                      </Typography>
                      <Stack direction="row" spacing={1.5} sx={{ alignItems: 'center', color: 'text.secondary', mt: 0.5 }}>
                        <Stack direction="row" spacing={0.5} sx={{ alignItems: 'center' }}>
                          <CalendarMonthOutlinedIcon sx={{ fontSize: 14 }} />
                          <Typography variant="caption">{formatDate(tour.date || tour.planned_date)}</Typography>
                        </Stack>
                        <Chip
                          size="small"
                          label="Đã hoàn tất"
                          color="success"
                          variant="outlined"
                          sx={{ height: 22, fontWeight: 700, fontSize: '0.68rem' }}
                        />
                      </Stack>
                    </Box>

                    <Button
                      size="small"
                      variant="contained"
                      endIcon={<ChevronRightOutlinedIcon />}
                      disabled={!tourId || !rosterStudentId}
                      onClick={(event) => {
                        event.stopPropagation()
                        openDetail(tour)
                      }}
                    >
                      Xem chi tiết
                    </Button>
                  </Stack>
                </Paper>
              )
            })}
          </Stack>
        )}
      </CardContent>
    </Card>
  )
}

export default TourHistoryList
