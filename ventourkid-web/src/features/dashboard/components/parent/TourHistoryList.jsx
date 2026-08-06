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
import CheckCircleOutlinedIcon from '@mui/icons-material/CheckCircleOutlined'
import PhotoLibraryOutlinedIcon from '@mui/icons-material/PhotoLibraryOutlined'
import WarningAmberOutlinedIcon from '@mui/icons-material/WarningAmberOutlined'

function formatDate(value) {
  if (!value) return '-'
  return new Intl.DateTimeFormat('vi-VN').format(new Date(value))
}

function retentionDays(tour) {
  const value = tour.media_retention_days_remaining ?? tour.mediaRetentionDaysRemaining
  return typeof value === 'number' ? value : null
}

function TourHistoryList({
  history = [],
  childName = '',
  year = '',
  onYearChange,
  onOpenMedia,
}) {
  const years = Array.from(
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
  ).sort((a, b) => Number(b) - Number(a))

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
              const daysLeft = retentionDays(tour)
              const showWarning = Boolean(
                tour.show_media_retention_banner ?? tour.showMediaRetentionBanner,
              ) && daysLeft != null && daysLeft >= 0
              const tourId = tour.tour_id || tour.tourId

              return (
                <Paper
                  key={tourId || `history-${idx}`}
                  elevation={0}
                  sx={{
                    p: 2,
                    borderRadius: 3,
                    border: '1px solid',
                    borderColor: showWarning ? 'warning.main' : 'divider',
                    bgcolor: 'background.paper',
                    transition: 'all 0.2s ease',
                    '&:hover': {
                      borderColor: 'primary.main',
                      bgcolor: 'rgba(59, 130, 246, 0.02)',
                    },
                  }}
                >
                  <Stack
                    direction={{ xs: 'column', sm: 'row' }}
                    spacing={1.5}
                    sx={{ justifyContent: 'space-between', alignItems: { xs: 'flex-start', sm: 'center' } }}
                  >
                    <Box>
                      <Typography variant="subtitle2" sx={{ fontWeight: 800 }}>
                        {tour.tour_name || tour.tourName || 'Chuyến đi trải nghiệm'}
                      </Typography>
                      <Stack direction="row" spacing={1.5} sx={{ alignItems: 'center', color: 'text.secondary', mt: 0.5 }}>
                        <Stack direction="row" spacing={0.5} sx={{ alignItems: 'center' }}>
                          <CalendarMonthOutlinedIcon sx={{ fontSize: 14 }} />
                          <Typography variant="caption">
                            {formatDate(tour.date || tour.planned_date)}
                          </Typography>
                        </Stack>
                        <Chip
                          size="small"
                          label="Đã hoàn tất"
                          color="success"
                          variant="outlined"
                          sx={{ height: 22, fontWeight: 700, fontSize: '0.68rem' }}
                        />
                      </Stack>
                      {showWarning ? (
                        <Typography variant="caption" color="warning.dark" sx={{ display: 'block', mt: 0.75, fontWeight: 700 }}>
                          Ảnh tour còn {daysLeft} ngày trước khi xóa
                        </Typography>
                      ) : null}
                    </Box>

                    <Stack direction="row" spacing={1} sx={{ alignItems: 'center', flexWrap: 'wrap' }}>
                      <Chip
                        icon={<PhotoLibraryOutlinedIcon style={{ fontSize: 13 }} />}
                        label={`${tour.media_count || 0} media`}
                        size="small"
                        variant="outlined"
                        sx={{ fontWeight: 700, fontSize: '0.7rem' }}
                      />
                      {showWarning ? (
                        <Chip
                          icon={<WarningAmberOutlinedIcon style={{ fontSize: 13 }} />}
                          label={`Còn ${daysLeft} ngày`}
                          size="small"
                          color="warning"
                          sx={{ fontWeight: 700, fontSize: '0.7rem' }}
                        />
                      ) : null}
                      <Chip
                        icon={<CheckCircleOutlinedIcon style={{ fontSize: 13 }} />}
                        label={tour.attendance_status || 'HOÀN TẤT'}
                        size="small"
                        color="success"
                        sx={{ fontWeight: 700, fontSize: '0.7rem' }}
                      />
                      {tourId && onOpenMedia ? (
                        <Button size="small" variant="text" onClick={() => onOpenMedia(tourId)}>
                          Xem media
                        </Button>
                      ) : null}
                    </Stack>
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
