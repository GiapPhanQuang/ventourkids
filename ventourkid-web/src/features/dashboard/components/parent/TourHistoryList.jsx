import {
  Box,
  Card,
  CardContent,
  Chip,
  Paper,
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

function TourHistoryList({ history = [] }) {
  return (
    <Card elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 4 }}>
      <CardContent sx={{ p: 3 }}>
        <Stack direction="row" spacing={1} sx={{ alignItems: 'center', mb: 2.5 }}>
          <HistoryOutlinedIcon color="primary" />
          <Typography variant="h6" sx={{ fontWeight: 800 }}>
            Lịch sử chuyến đi đã tham gia ({history.length})
          </Typography>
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
              Các chuyến tham quan đã hoàn thành của học sinh sẽ được lưu trữ và báo cáo chi tiết tại đây.
            </Typography>
          </Box>
        ) : (
          <Stack spacing={1.5}>
            {history.map((tour, idx) => {
              const daysLeft = retentionDays(tour)
              const showWarning = Boolean(
                tour.show_media_retention_banner ?? tour.showMediaRetentionBanner,
              ) && daysLeft != null && daysLeft >= 0

              return (
                <Paper
                  key={tour.tour_id || `history-${idx}`}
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
                        {tour.tour_name || 'Chuyến đi trải nghiệm'}
                      </Typography>
                      <Stack direction="row" spacing={1.5} sx={{ alignItems: 'center', color: 'text.secondary', mt: 0.5 }}>
                        <Stack direction="row" spacing={0.5} sx={{ alignItems: 'center' }}>
                          <CalendarMonthOutlinedIcon sx={{ fontSize: 14 }} />
                          <Typography variant="caption">
                            {formatDate(tour.date)}
                          </Typography>
                        </Stack>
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
