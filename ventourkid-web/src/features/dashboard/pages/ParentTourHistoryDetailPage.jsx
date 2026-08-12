import { useEffect, useMemo, useState } from 'react'
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Chip,
  CircularProgress,
  Dialog,
  DialogContent,
  Grid,
  IconButton,
  Paper,
  Stack,
  Typography,
} from '@mui/material'
import ArrowBackOutlinedIcon from '@mui/icons-material/ArrowBackOutlined'
import CalendarMonthOutlinedIcon from '@mui/icons-material/CalendarMonthOutlined'
import CheckCircleOutlinedIcon from '@mui/icons-material/CheckCircleOutlined'
import PhotoLibraryOutlinedIcon from '@mui/icons-material/PhotoLibraryOutlined'
import WarningAmberOutlinedIcon from '@mui/icons-material/WarningAmberOutlined'
import CloseIcon from '@mui/icons-material/Close'
import ImageOutlinedIcon from '@mui/icons-material/ImageOutlined'
import OndemandVideoOutlinedIcon from '@mui/icons-material/OndemandVideoOutlined'
import { useLocation, useNavigate, useParams, useSearchParams } from 'react-router-dom'

import { getChildMedia, getChildTourHistory, getChildTours, getLinkedChildren } from '../api/parentDashboardApi'
import { viewableMediaUrl } from '../../../shared/utils/mediaUrl'

function formatDate(value) {
  if (!value) return '-'
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return '-'
  return new Intl.DateTimeFormat('vi-VN', { dateStyle: 'medium' }).format(date)
}

function formatDateTime(value) {
  if (!value) return '-'
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return '-'
  return new Intl.DateTimeFormat('vi-VN', { dateStyle: 'medium', timeStyle: 'short' }).format(date)
}

function attendanceLabel(status) {
  const raw = String(status || 'COMPLETED').toUpperCase()
  if (raw === 'PRESENT' || raw === 'CHECKED_IN') return 'Có mặt'
  if (raw === 'ABSENT') return 'Vắng'
  if (raw === 'PENDING') return 'Chưa điểm danh'
  if (raw === 'COMPLETED' || raw === 'HOÀN TẤT') return 'Hoàn tất'
  return status || 'Hoàn tất'
}

function mediaImageUrl(item) {
  return viewableMediaUrl(
    item.url,
    item.fileUrl,
    item.file_url,
    item.mediaUrl,
    item.media_url,
    item.thumbnailUrl,
    item.thumbnail_url,
  )
}

function InfoTile({ icon: Icon, label, value }) {
  return (
    <Paper
      elevation={0}
      sx={{
        p: 2,
        borderRadius: 3,
        border: '1px solid',
        borderColor: 'divider',
        height: '100%',
      }}
    >
      <Stack direction="row" spacing={1.25} sx={{ alignItems: 'flex-start' }}>
        <Box
          sx={{
            width: 36,
            height: 36,
            borderRadius: 2,
            display: 'grid',
            placeItems: 'center',
            bgcolor: 'grey.50',
            border: '1px solid',
            borderColor: 'divider',
          }}
        >
          <Icon sx={{ fontSize: 18, color: 'text.secondary' }} />
        </Box>
        <Box>
          <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 700 }}>
            {label}
          </Typography>
          <Typography variant="body1" sx={{ fontWeight: 800, mt: 0.25 }}>
            {value}
          </Typography>
        </Box>
      </Stack>
    </Paper>
  )
}

function ParentTourHistoryDetailPage() {
  const navigate = useNavigate()
  const location = useLocation()
  const { tourId } = useParams()
  const [searchParams] = useSearchParams()
  const rosterStudentId = searchParams.get('child') || ''
  const seededTour = location.state?.tour || null
  const seededChildName = location.state?.childName || ''

  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [childName, setChildName] = useState(seededChildName)
  const [tour, setTour] = useState(seededTour)
  const [mediaList, setMediaList] = useState([])
  const [mediaTotal, setMediaTotal] = useState(0)
  const [activeMedia, setActiveMedia] = useState(null)
  const [mediaError, setMediaError] = useState('')

  useEffect(() => {
    let active = true
    if (!tourId || !rosterStudentId) {
      setLoading(false)
      setError('Thiếu thông tin học sinh hoặc chuyến đi.')
      return undefined
    }

    setLoading(true)
    setError('')
    setMediaError('')

    Promise.allSettled([
      getLinkedChildren(),
      getChildTourHistory(rosterStudentId),
      getChildTours(rosterStudentId),
      getChildMedia(rosterStudentId, { tourId, page: 0, size: 48 }),
    ])
      .then(([childrenResult, historyResult, toursResult, mediaResult]) => {
        if (!active) return

        if (childrenResult.status === 'fulfilled') {
          const children = Array.isArray(childrenResult.value) ? childrenResult.value : []
          const child = children.find((item) => String(item.rosterStudentId) === String(rosterStudentId))
          if (child) {
            setChildName(child.fullName || child.displayName || child.maskedFullName || seededChildName)
          }
        }

        const historyRows =
          historyResult.status === 'fulfilled' && Array.isArray(historyResult.value)
            ? historyResult.value
            : []
        const toursPayload = toursResult.status === 'fulfilled' ? toursResult.value : null
        const pastRows = Array.isArray(toursPayload?.past) ? toursPayload.past : []
        const matched =
          historyRows.find((item) => String(item.tour_id || item.tourId) === String(tourId))
          || pastRows.find((item) => String(item.tour_id || item.tourId) === String(tourId))
          || seededTour

        if (matched) {
          setTour(matched)
        } else {
          setError('Không tìm thấy chuyến đi này trong lịch sử của học sinh.')
        }

        if (mediaResult.status === 'fulfilled') {
          const raw = mediaResult.value
          const media = Array.isArray(raw) ? raw : Array.isArray(raw?.media) ? raw.media : []
          setMediaList(media)
          setMediaTotal(raw?.total ?? media.length)
        } else {
          setMediaList([])
          setMediaTotal(0)
          setMediaError('Không tải được media của chuyến này (có thể đã hết hạn lưu trữ).')
        }
      })
      .finally(() => {
        if (active) setLoading(false)
      })

    return () => {
      active = false
    }
  }, [rosterStudentId, seededChildName, seededTour, tourId])

  const daysLeft = useMemo(() => {
    const value = tour?.media_retention_days_remaining ?? tour?.mediaRetentionDaysRemaining
    return typeof value === 'number' ? value : null
  }, [tour])

  const showRetentionWarning =
    Boolean(tour?.show_media_retention_banner ?? tour?.showMediaRetentionBanner) &&
    daysLeft != null &&
    daysLeft >= 0

  if (loading) {
    return (
      <Stack sx={{ alignItems: 'center', justifyContent: 'center', py: 10 }} spacing={2}>
        <CircularProgress size={36} />
        <Typography color="text.secondary" sx={{ fontWeight: 600 }}>
          Đang tải chi tiết chuyến đi…
        </Typography>
      </Stack>
    )
  }

  return (
    <Box sx={{ maxWidth: 980, mx: 'auto', pb: 4 }}>
      <Stack direction="row" spacing={1.5} sx={{ alignItems: 'center', mb: 3 }}>
        <Button
          startIcon={<ArrowBackOutlinedIcon />}
          onClick={() => navigate('/dashboard')}
          variant="text"
        >
          Quay lại dashboard
        </Button>
      </Stack>

      {error ? (
        <Alert severity="warning" sx={{ mb: 3, borderRadius: 3 }}>
          {error}
        </Alert>
      ) : null}

      <Card elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 4, mb: 3 }}>
        <CardContent sx={{ p: { xs: 2.5, sm: 3.5 } }}>
          <Stack spacing={1} sx={{ mb: 3 }}>
            <Typography variant="overline" color="text.secondary" sx={{ fontWeight: 800, letterSpacing: 1 }}>
              Lịch sử chuyến đi
            </Typography>
            <Typography variant="h4" sx={{ fontWeight: 800, lineHeight: 1.2 }}>
              {tour?.tour_name || tour?.tourName || 'Chuyến đi trải nghiệm'}
            </Typography>
            {childName ? (
              <Typography variant="body2" color="text.secondary">
                Học sinh: <strong>{childName}</strong>
              </Typography>
            ) : null}
            <Stack direction="row" spacing={1} sx={{ flexWrap: 'wrap', pt: 0.5 }}>
              <Chip label="Đã hoàn tất" color="success" size="small" sx={{ fontWeight: 700 }} />
              <Chip
                label={attendanceLabel(tour?.attendance_status || tour?.attendanceStatus)}
                size="small"
                variant="outlined"
                sx={{ fontWeight: 700 }}
              />
            </Stack>
          </Stack>

          <Grid container spacing={2}>
            <Grid item xs={12} sm={6} md={4}>
              <InfoTile
                icon={CalendarMonthOutlinedIcon}
                label="Ngày tour"
                value={formatDate(tour?.date || tour?.planned_date || tour?.completed_at)}
              />
            </Grid>
            <Grid item xs={12} sm={6} md={4}>
              <InfoTile
                icon={CheckCircleOutlinedIcon}
                label="Điểm danh"
                value={attendanceLabel(tour?.attendance_status || tour?.attendanceStatus)}
              />
            </Grid>
            <Grid item xs={12} sm={6} md={4}>
              <InfoTile
                icon={PhotoLibraryOutlinedIcon}
                label="Media đã duyệt"
                value={`${mediaTotal || tour?.media_count || 0} ảnh/video`}
              />
            </Grid>
          </Grid>

          {showRetentionWarning ? (
            <Alert severity="warning" icon={<WarningAmberOutlinedIcon />} sx={{ mt: 2.5, borderRadius: 3 }}>
              Ảnh tour còn {daysLeft} ngày trước khi xóa. Hãy xem và lưu lại những khoảnh khắc quan trọng.
            </Alert>
          ) : (
            <Typography variant="body2" color="text.secondary" sx={{ mt: 2.5 }}>
              Dữ liệu realtime và livestream live không còn khả dụng sau khi tour đóng. Chỉ còn lịch sử và media
              trong thời hạn lưu trữ.
            </Typography>
          )}

          {tourId ? (
            <Button
              sx={{ mt: 2.5 }}
              variant="outlined"
              startIcon={<OndemandVideoOutlinedIcon />}
              onClick={() => navigate(`/tours/${tourId}/livestream/history`)}
            >
              Xem lại livestream (VOD)
            </Button>
          ) : null}
        </CardContent>
      </Card>

      <Card elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 4 }}>
        <CardContent sx={{ p: { xs: 2.5, sm: 3.5 } }}>
          <Stack direction="row" spacing={1} sx={{ alignItems: 'center', mb: 2.5 }}>
            <PhotoLibraryOutlinedIcon color="primary" />
            <Typography variant="h6" sx={{ fontWeight: 800 }}>
              Media của chuyến ({mediaList.length})
            </Typography>
          </Stack>

          {mediaError ? (
            <Alert severity="info" sx={{ mb: 2, borderRadius: 3 }}>
              {mediaError}
            </Alert>
          ) : null}

          {mediaList.length === 0 ? (
            <Box
              sx={{
                py: 6,
                textAlign: 'center',
                borderRadius: 3,
                bgcolor: 'grey.50',
                border: '1px dashed',
                borderColor: 'divider',
              }}
            >
              <ImageOutlinedIcon sx={{ fontSize: 44, color: 'grey.400', mb: 1 }} />
              <Typography variant="subtitle2" sx={{ fontWeight: 800 }}>
                Chưa có media đã duyệt
              </Typography>
              <Typography variant="body2" color="text.secondary" sx={{ mt: 0.5 }}>
                Ảnh/video gắn với học sinh trong chuyến này sẽ hiện tại đây khi còn trong thời hạn lưu trữ.
              </Typography>
            </Box>
          ) : (
            <Grid container spacing={1.5}>
              {mediaList.map((item, index) => {
                const photoUrl = mediaImageUrl(item)
                const key = item.id || item.media_id || `media-${index}`
                return (
                  <Grid item xs={6} sm={4} md={3} key={key}>
                    <Paper
                      elevation={0}
                      component="button"
                      type="button"
                      onClick={() => setActiveMedia(item)}
                      sx={{
                        width: '100%',
                        p: 0,
                        border: '1px solid',
                        borderColor: 'divider',
                        borderRadius: 3,
                        overflow: 'hidden',
                        cursor: 'pointer',
                        bgcolor: 'background.paper',
                        textAlign: 'left',
                        '&:hover': { borderColor: 'primary.main' },
                      }}
                    >
                      {photoUrl ? (
                        <Box
                          component="img"
                          src={photoUrl}
                          alt={item.caption || 'Media tour'}
                          sx={{ width: '100%', aspectRatio: '1 / 1', objectFit: 'cover', display: 'block' }}
                        />
                      ) : (
                        <Box
                          sx={{
                            aspectRatio: '1 / 1',
                            display: 'grid',
                            placeItems: 'center',
                            bgcolor: 'grey.100',
                            color: 'text.secondary',
                          }}
                        >
                          <ImageOutlinedIcon />
                        </Box>
                      )}
                      <Box sx={{ p: 1.25 }}>
                        <Typography variant="caption" color="text.secondary" noWrap sx={{ display: 'block' }}>
                          {formatDateTime(item.taken_at || item.capturedAt || item.created_at)}
                        </Typography>
                      </Box>
                    </Paper>
                  </Grid>
                )
              })}
            </Grid>
          )}
        </CardContent>
      </Card>

      <Dialog open={Boolean(activeMedia)} onClose={() => setActiveMedia(null)} maxWidth="md" fullWidth>
        <Box sx={{ position: 'relative', bgcolor: '#0f172a' }}>
          <IconButton
            onClick={() => setActiveMedia(null)}
            sx={{ position: 'absolute', top: 8, right: 8, zIndex: 2, color: 'white' }}
          >
            <CloseIcon />
          </IconButton>
          {activeMedia && mediaImageUrl(activeMedia) ? (
            <Box
              component="img"
              src={mediaImageUrl(activeMedia)}
              alt={activeMedia.caption || 'Media'}
              sx={{ width: '100%', maxHeight: '75vh', objectFit: 'contain', display: 'block' }}
            />
          ) : null}
          <DialogContent sx={{ bgcolor: '#1e293b', color: 'white' }}>
            <Typography variant="subtitle1" sx={{ fontWeight: 700 }}>
              {activeMedia?.caption || 'Khoảnh khắc chuyến tham quan'}
            </Typography>
            <Typography variant="body2" sx={{ color: '#94a3b8', mt: 0.5 }}>
              {formatDateTime(activeMedia?.taken_at || activeMedia?.capturedAt || activeMedia?.created_at)}
            </Typography>
          </DialogContent>
        </Box>
      </Dialog>
    </Box>
  )
}

export default ParentTourHistoryDetailPage
