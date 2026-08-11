import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Chip,
  CircularProgress,
  Grid,
  Paper,
  Stack,
  Typography,
} from '@mui/material'
import DirectionsBusOutlinedIcon from '@mui/icons-material/DirectionsBusOutlined'
import CheckCircleOutlinedIcon from '@mui/icons-material/CheckCircleOutlined'
import WarningAmberOutlinedIcon from '@mui/icons-material/WarningAmberOutlined'
import VerifiedUserOutlinedIcon from '@mui/icons-material/VerifiedUserOutlined'
import CalendarTodayOutlinedIcon from '@mui/icons-material/CalendarTodayOutlined'
import PlayCircleOutlineOutlinedIcon from '@mui/icons-material/PlayCircleOutlineOutlined'
import OndemandVideoOutlinedIcon from '@mui/icons-material/OndemandVideoOutlined'

function formatDate(value) {
  if (!value) return '-'
  return new Intl.DateTimeFormat('vi-VN').format(new Date(value))
}

function SafetyStatusCard({ title, status, isPositive, icon: Icon, helperText }) {
  return (
    <Paper
      elevation={0}
      sx={{
        p: 2,
        borderRadius: 3,
        border: '1px solid',
        borderColor: isPositive ? 'success.light' : 'warning.light',
        bgcolor: isPositive ? 'rgba(16, 185, 129, 0.04)' : 'rgba(245, 158, 11, 0.04)',
        height: '100%',
        display: 'flex',
        flexDirection: 'column',
        justifyContent: 'space-between',
      }}
    >
      <Stack direction="row" spacing={1} sx={{ alignItems: 'center', mb: 1 }}>
        <Box
          sx={{
            width: 32,
            height: 32,
            borderRadius: 1.5,
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'center',
            bgcolor: isPositive ? 'rgba(16, 185, 129, 0.15)' : 'rgba(245, 158, 11, 0.15)',
            color: isPositive ? 'success.main' : 'warning.main',
          }}
        >
          <Icon fontSize="small" />
        </Box>
        <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 700 }}>
          {title}
        </Typography>
      </Stack>

      <Box>
        <Typography
          variant="subtitle2"
          sx={{ fontWeight: 800, color: isPositive ? 'success.dark' : 'warning.dark' }}
        >
          {status}
        </Typography>
        <Typography variant="caption" color="text.secondary" sx={{ display: 'block', mt: 0.5 }}>
          {helperText}
        </Typography>
      </Box>
    </Paper>
  )
}

function ActiveTourCard({
  selectedChild,
  currentTour,
  loading,
  hasActiveLivestream,
  onWatchLive,
  onWatchVod,
  watchingLive,
}) {
  if (loading) {
    return (
      <Card elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 4, mb: 3 }}>
        <CardContent sx={{ p: 4, textAlign: 'center' }}>
          <CircularProgress size={32} sx={{ mb: 2 }} />
          <Typography color="text.secondary" sx={{ fontWeight: 600 }}>
            Đang tải dữ liệu chuyến đi hiện tại...
          </Typography>
        </CardContent>
      </Card>
    )
  }

  if (!selectedChild) {
    return (
      <Card elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 4, mb: 3 }}>
        <CardContent sx={{ p: 4 }}>
          <Alert severity="info" sx={{ borderRadius: 2 }}>
            Vui lòng chọn hoặc liên kết một học sinh để xem chuyến đi đang hoạt động.
          </Alert>
        </CardContent>
      </Card>
    )
  }

  if (!currentTour) {
    return (
      <Card
        elevation={0}
        sx={{
          border: '1px solid',
          borderColor: 'divider',
          borderRadius: 4,
          mb: 3,
          background: 'linear-gradient(180deg, #FFFFFF 0%, #F8FAFC 100%)',
        }}
      >
        <CardContent sx={{ p: 3.5 }}>
          <Stack direction="row" spacing={2} sx={{ alignItems: 'flex-start' }}>
            <Box
              sx={{
                width: 48,
                height: 48,
                borderRadius: 2.5,
                bgcolor: 'grey.100',
                color: 'text.secondary',
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'center',
                flexShrink: 0,
              }}
            >
              <DirectionsBusOutlinedIcon />
            </Box>
            <Box>
              <Typography variant="h6" gutterBottom sx={{ fontWeight: 800 }}>
                Chưa có chuyến đi đang diễn ra
              </Typography>
              <Typography variant="body2" color="text.secondary">
                Học sinh <strong>{selectedChild.fullName}</strong> hiện chưa có chuyến tham quan active nào. Khi nhà trường kích hoạt chuyến đi, thông tin an toàn AI và lịch trình sẽ tự động hiển thị tại đây.
              </Typography>
            </Box>
          </Stack>
        </CardContent>
      </Card>
    )
  }

  const faceStatus = selectedChild.faceEnrollment?.status || 'NOT_ENROLLED'
  const isFaceEnrolled = ['ENROLLED', 'ACTIVE'].includes(faceStatus)
  const isFaceEnrollmentPending = faceStatus === 'ENROLLING'
  const needsFaceRecapture = ['NEEDS_RECAPTURE', 'FAILED'].includes(faceStatus)
  const faceStatusText = isFaceEnrolled
    ? 'ĐÃ ĐĂNG KÝ (ENROLLED)'
    : isFaceEnrollmentPending
      ? 'ĐANG XỬ LÝ ẢNH'
      : 'CHƯA ĐĂNG KÝ'
  const faceStatusHelper = isFaceEnrolled
    ? 'AI sẵn sàng tự động điểm danh & phát hiện khuôn mặt con'
    : isFaceEnrollmentPending
      ? 'Ảnh nhận diện đã được lưu, InsightFace đang xử lý vector khuôn mặt'
      : 'Vui lòng bổ sung ảnh nhận diện để kích hoạt tính năng an toàn AI'
  const displayedFaceStatusText = needsFaceRecapture ? 'CẦN CHỤP LẠI ẢNH' : faceStatusText
  const displayedFaceStatusHelper = needsFaceRecapture
    ? 'Ảnh đã được lưu nhưng InsightFace chưa tạo được vector. Vui lòng chụp lại ảnh rõ mặt, đủ sáng.'
    : faceStatusHelper

  return (
    <Card
      elevation={0}
      sx={{
        border: '1px solid',
        borderColor: 'primary.200',
        borderRadius: 4,
        mb: 3,
        overflow: 'hidden',
        boxShadow: '0 10px 30px -10px rgba(59, 130, 246, 0.1)',
      }}
    >
      {/* Accent Header Ribbon */}
      <Box
        sx={{
          bgcolor: 'primary.main',
          color: 'primary.contrastText',
          px: 3,
          py: 1.5,
          display: 'flex',
          alignItems: 'center',
          justifyContent: 'space-between',
        }}
      >
        <Stack direction="row" spacing={1} sx={{ alignItems: 'center' }}>
          <VerifiedUserOutlinedIcon sx={{ fontSize: 18 }} />
          <Typography variant="subtitle2" sx={{ fontWeight: 700 }}>
            Chuyến tham quan đang hoạt động
          </Typography>
        </Stack>
        <Chip
          label={currentTour.plan_status || currentTour.booking_status || 'ACTIVE'}
          size="small"
          sx={{
            bgcolor: 'rgba(255, 255, 255, 0.2)',
            color: '#fff',
            fontWeight: 800,
            fontSize: '0.7rem',
          }}
        />
      </Box>

      <CardContent sx={{ p: 3 }}>
        <Stack
          direction={{ xs: 'column', sm: 'row' }}
          spacing={2}
          sx={{ justifyContent: 'space-between', alignItems: { xs: 'flex-start', sm: 'center' }, mb: 3 }}
        >
          <Stack direction="row" spacing={2} sx={{ alignItems: 'center' }}>
            <Box
              sx={{
                width: 52,
                height: 52,
                borderRadius: 3,
                bgcolor: 'primary.50',
                color: 'primary.main',
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'center',
                flexShrink: 0,
              }}
            >
              <DirectionsBusOutlinedIcon fontSize="medium" />
            </Box>
            <Box>
              <Typography variant="h6" sx={{ fontWeight: 900 }}>
                {currentTour.tour_name}
              </Typography>
              <Stack direction="row" spacing={1.5} sx={{ alignItems: 'center', color: 'text.secondary', mt: 0.5 }}>
                <Stack direction="row" spacing={0.5} sx={{ alignItems: 'center' }}>
                  <CalendarTodayOutlinedIcon sx={{ fontSize: 14 }} />
                  <Typography variant="caption" sx={{ fontWeight: 600 }}>
                    Khởi hành: {formatDate(currentTour.planned_date)}
                  </Typography>
                </Stack>
                <Typography variant="caption" color="text.disabled">•</Typography>
                <Typography variant="caption" sx={{ fontWeight: 600 }}>
                  Học sinh: {selectedChild.fullName}
                </Typography>
              </Stack>
            </Box>
          </Stack>
        </Stack>

        {/* Bento Safety Grid */}
        <Typography variant="subtitle2" sx={{ fontWeight: 800, mb: 1.5, color: 'text.secondary', textTransform: 'uppercase', fontSize: '0.72rem', letterSpacing: '0.05em' }}>
          Đánh giá mức độ sẵn sàng & an toàn AI
        </Typography>

        <Grid container spacing={2}>
          <Grid item xs={12} sm={6}>
            <SafetyStatusCard
              title="Nhận diện khuôn mặt (Face ID)"
              status={displayedFaceStatusText}
              isPositive={isFaceEnrolled}
              icon={isFaceEnrolled ? CheckCircleOutlinedIcon : WarningAmberOutlinedIcon}
              helperText={displayedFaceStatusHelper}
            />
          </Grid>
          <Grid item xs={12} sm={6}>
            <Paper
              elevation={0}
              sx={{
                p: 2,
                borderRadius: 3,
                border: '1px solid',
                borderColor: hasActiveLivestream ? 'error.light' : 'divider',
                bgcolor: hasActiveLivestream ? 'rgba(239, 68, 68, 0.04)' : 'background.paper',
                height: '100%',
                display: 'flex',
                flexDirection: 'column',
                justifyContent: 'space-between',
              }}
            >
              <Stack direction="row" spacing={1} sx={{ alignItems: 'center', mb: 1 }}>
                <Box
                  sx={{
                    width: 32,
                    height: 32,
                    borderRadius: 1.5,
                    display: 'flex',
                    alignItems: 'center',
                    justifyContent: 'center',
                    bgcolor: hasActiveLivestream ? 'rgba(239, 68, 68, 0.15)' : 'grey.100',
                    color: hasActiveLivestream ? 'error.main' : 'text.secondary',
                  }}
                >
                  <PlayCircleOutlineOutlinedIcon fontSize="small" />
                </Box>
                <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 700 }}>
                  Livestream
                </Typography>
                {hasActiveLivestream && (
                  <Chip label="LIVE" size="small" color="error" sx={{ height: 20, fontWeight: 800, fontSize: '0.65rem' }} />
                )}
              </Stack>
              <Box>
                <Typography variant="subtitle2" sx={{ fontWeight: 800, mb: 1 }}>
                  {hasActiveLivestream ? 'Đang có phiên phát sóng' : 'Chưa có livestream'}
                </Typography>
                <Stack direction="row" spacing={1} sx={{ flexWrap: 'wrap' }}>
                  <Button
                    variant={hasActiveLivestream ? 'contained' : 'outlined'}
                    color="error"
                    size="small"
                    startIcon={watchingLive ? <CircularProgress size={16} color="inherit" /> : <PlayCircleOutlineOutlinedIcon />}
                    disabled={!hasActiveLivestream || watchingLive}
                    onClick={onWatchLive}
                    sx={{ fontWeight: 700 }}
                  >
                    Xem live
                  </Button>
                  <Button
                    variant="outlined"
                    size="small"
                    startIcon={<OndemandVideoOutlinedIcon />}
                    disabled={!currentTour?.tour_id && !currentTour?.tourId}
                    onClick={onWatchVod}
                    sx={{ fontWeight: 700 }}
                  >
                    Xem VOD
                  </Button>
                </Stack>
              </Box>
            </Paper>
          </Grid>
        </Grid>
      </CardContent>
    </Card>
  )
}

export default ActiveTourCard
