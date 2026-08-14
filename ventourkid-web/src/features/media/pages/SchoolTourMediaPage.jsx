import { useEffect, useMemo, useState } from 'react'
import { Link, useParams, useSearchParams } from 'react-router-dom'
import {
  Alert,
  Box,
  CircularProgress,
  Dialog,
  DialogContent,
  FormControl,
  Grid,
  IconButton,
  InputLabel,
  MenuItem,
  Paper,
  Select,
  Stack,
  Typography,
} from '@mui/material'
import CloseIcon from '@mui/icons-material/Close'
import ImageOutlinedIcon from '@mui/icons-material/ImageOutlined'
import { toast } from 'sonner'

import PageHeader from '../../../shared/components/ui/PageHeader'
import { viewableMediaUrl } from '../../../shared/utils/mediaUrl'
import { trackingApi } from '../../tracking/api/trackingApi'
import { listTripMedia } from '../../face-ops/api/faceOpsApi'

function unwrap(response) {
  return response?.data?.data ?? response?.data ?? null
}

function formatDate(value) {
  if (!value) return 'Chưa xếp lịch'
  return new Intl.DateTimeFormat('vi-VN', {
    day: '2-digit',
    month: '2-digit',
    year: 'numeric',
  }).format(new Date(`${value}T00:00:00`))
}

function formatDateTime(value) {
  if (!value) return '-'
  return new Intl.DateTimeFormat('vi-VN', {
    dateStyle: 'medium',
    timeStyle: 'short',
  }).format(new Date(value))
}

function operationLabel(operation) {
  const school = operation.schoolName || 'Tour trường'
  const tour = operation.tourName || 'Hoạt động trải nghiệm'
  return `${tour} · ${school} · ${formatDate(operation.tourDate)}`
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

function SchoolTourMediaPage() {
  const { tourId: routeTourId } = useParams()
  const [searchParams, setSearchParams] = useSearchParams()
  const [operations, setOperations] = useState([])
  const [loadingOps, setLoadingOps] = useState(true)
  const [selectedTourId, setSelectedTourId] = useState(routeTourId || searchParams.get('tourId') || '')
  const [mediaItems, setMediaItems] = useState([])
  const [loadingMedia, setLoadingMedia] = useState(false)
  const [activeItem, setActiveItem] = useState(null)

  useEffect(() => {
    let cancelled = false
    setLoadingOps(true)
    trackingApi
      .getOperations({ page: 0, size: 100 })
      .then((response) => {
        if (cancelled) return
        const payload = unwrap(response)
        const content = Array.isArray(payload?.content) ? payload.content : Array.isArray(payload) ? payload : []
        setOperations(content)
        if (!selectedTourId && content.length === 1) {
          const onlyId = content[0].operationPlanId || content[0].id
          if (onlyId) setSelectedTourId(String(onlyId))
        }
      })
      .catch((error) => {
        if (!cancelled) {
          setOperations([])
          toast.error(error?.message || 'Không tải được danh sách tour của trường.')
        }
      })
      .finally(() => {
        if (!cancelled) setLoadingOps(false)
      })
    return () => {
      cancelled = true
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps -- load once on mount
  }, [])

  useEffect(() => {
    if (!selectedTourId) {
      setMediaItems([])
      return
    }
    let cancelled = false
    setLoadingMedia(true)
    listTripMedia(selectedTourId, { filter: 'ALL', page: 0, size: 48 })
      .then((data) => {
        if (cancelled) return
        const content = Array.isArray(data?.content)
          ? data.content
          : Array.isArray(data)
            ? data
            : []
        setMediaItems(content)
      })
      .catch((error) => {
        if (!cancelled) {
          setMediaItems([])
          toast.error(error?.message || 'Không tải được ảnh tour.')
        }
      })
      .finally(() => {
        if (!cancelled) setLoadingMedia(false)
      })
    return () => {
      cancelled = true
    }
  }, [selectedTourId])

  const selectedOperation = useMemo(
    () => operations.find((op) => String(op.operationPlanId || op.id) === String(selectedTourId)),
    [operations, selectedTourId],
  )

  return (
    <Box>
      <PageHeader
        eyebrow="Media"
        title="Ảnh tour của trường"
        description="Xem ảnh/video đã duyệt của các chuyến đi thuộc trường bạn."
      />

      <Stack spacing={2} sx={{ mb: 3, maxWidth: 720 }}>
        {loadingOps ? (
          <CircularProgress size={24} />
        ) : operations.length === 0 ? (
          <Alert severity="info">Trường bạn chưa có tour nào để xem media.</Alert>
        ) : (
          <FormControl fullWidth size="small">
            <InputLabel id="school-media-tour-label">Chọn tour</InputLabel>
            <Select
              labelId="school-media-tour-label"
              label="Chọn tour"
              value={selectedTourId || ''}
              onChange={(event) => {
                const next = event.target.value
                setSelectedTourId(next)
                setSearchParams(next ? { tourId: next } : {})
              }}
            >
              {operations.map((operation) => {
                const id = operation.operationPlanId || operation.id
                return (
                  <MenuItem key={id} value={String(id)}>
                    {operationLabel(operation)}
                  </MenuItem>
                )
              })}
            </Select>
          </FormControl>
        )}

        {selectedTourId ? (
          <Typography variant="body2" color="text.secondary">
            {selectedOperation ? `${selectedOperation.tourName || 'Tour'} · ` : null}
            <Link to={`/tracking?operationPlanId=${selectedTourId}`}>Theo dõi GPS</Link>
            {' · '}
            <Link to={`/tours/${selectedTourId}/livestream`}>Livestream</Link>
            {' · '}
            <Link to={`/attendance/history/${selectedTourId}`}>Lịch sử điểm danh</Link>
          </Typography>
        ) : null}
      </Stack>

      {loadingMedia ? (
        <CircularProgress size={28} />
      ) : !selectedTourId ? null : mediaItems.length === 0 ? (
        <Alert severity="info">Chưa có ảnh/video đã duyệt cho tour này.</Alert>
      ) : (
        <Grid container spacing={2}>
          {mediaItems.map((item) => {
            const photoUrl = mediaImageUrl(item)
            const key = item.id || item.mediaId || photoUrl
            return (
              <Grid key={key} item xs={12} sm={6} md={4} lg={3}>
                <Paper
                  elevation={0}
                  component="button"
                  type="button"
                  onClick={() => setActiveItem(item)}
                  sx={{
                    width: '100%',
                    textAlign: 'left',
                    border: '1px solid',
                    borderColor: 'divider',
                    borderRadius: 2,
                    overflow: 'hidden',
                    cursor: 'pointer',
                    bgcolor: 'background.paper',
                    p: 0,
                  }}
                >
                  {photoUrl ? (
                    <Box
                      component="img"
                      src={photoUrl}
                      alt={item.caption || 'Ảnh tour'}
                      sx={{ width: '100%', height: 180, objectFit: 'cover', display: 'block' }}
                    />
                  ) : (
                    <Box sx={{ height: 180, display: 'grid', placeItems: 'center', bgcolor: 'grey.100' }}>
                      <ImageOutlinedIcon color="disabled" />
                    </Box>
                  )}
                  <Box sx={{ p: 1.25 }}>
                    <Typography variant="body2" sx={{ fontWeight: 700 }} noWrap>
                      {item.caption || 'Khoảnh khắc tour'}
                    </Typography>
                    <Typography variant="caption" color="text.secondary">
                      {formatDateTime(item.taken_at || item.capturedAt || item.createdAt)}
                    </Typography>
                  </Box>
                </Paper>
              </Grid>
            )
          })}
        </Grid>
      )}

      <Dialog open={Boolean(activeItem)} onClose={() => setActiveItem(null)} maxWidth="md" fullWidth>
        <Box sx={{ position: 'relative', bgcolor: '#000' }}>
          <IconButton
            aria-label="Đóng"
            onClick={() => setActiveItem(null)}
            sx={{ position: 'absolute', top: 8, right: 8, color: '#fff', zIndex: 1 }}
          >
            <CloseIcon />
          </IconButton>
          {activeItem && mediaImageUrl(activeItem) ? (
            <Box
              component="img"
              src={mediaImageUrl(activeItem)}
              alt={activeItem.caption || 'Ảnh tour'}
              sx={{ width: '100%', maxHeight: '70vh', objectFit: 'contain', display: 'block' }}
            />
          ) : null}
        </Box>
        {activeItem ? (
          <DialogContent>
            <Typography variant="h6" sx={{ fontWeight: 800 }}>
              {activeItem.caption || 'Khoảnh khắc tour'}
            </Typography>
            <Typography variant="body2" color="text.secondary">
              {formatDateTime(activeItem.taken_at || activeItem.capturedAt || activeItem.createdAt)}
            </Typography>
          </DialogContent>
        ) : null}
      </Dialog>
    </Box>
  )
}

export default SchoolTourMediaPage
