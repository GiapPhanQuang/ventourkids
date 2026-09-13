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
import DeleteOutlineIcon from '@mui/icons-material/DeleteOutlined'
import DownloadOutlinedIcon from '@mui/icons-material/DownloadOutlined'
import ImageOutlinedIcon from '@mui/icons-material/ImageOutlined'
import { toast } from 'sonner'

import Button from '../../../shared/components/ui/Button'
import ConfirmDialog from '../../../shared/components/ConfirmDialog'
import PageHeader from '../../../shared/components/ui/PageHeader'
import { viewableMediaUrl } from '../../../shared/utils/mediaUrl'
import { trackingApi } from '../../tracking/api/trackingApi'
import { findOperationPlanQueue } from '../../operation-plan/api/operationPlanApi'
import { deleteTripMedia, downloadTripMediaFile, listTripMedia } from '../../face-ops/api/faceOpsApi'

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
  const date = operation.tourDate || operation.plannedDate
  return `${tour} · ${school} · ${formatDate(date)}`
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

function triggerBlobDownload(blob, filename) {
  const objectUrl = URL.createObjectURL(blob)
  const anchor = document.createElement('a')
  anchor.href = objectUrl
  anchor.download = filename || 'tour-media.jpg'
  document.body.appendChild(anchor)
  anchor.click()
  anchor.remove()
  URL.revokeObjectURL(objectUrl)
}

/** Normalize queue / tracking rows to a common picker shape. */
function normalizeTourOption(row) {
  const id = row.operationPlanId || row.id
  if (!id) return null
  return {
    id: String(id),
    operationPlanId: String(id),
    schoolName: row.schoolName || null,
    tourName: row.tourName || null,
    tourDate: row.tourDate || row.plannedDate || null,
    plannedDate: row.plannedDate || row.tourDate || null,
    status: row.status || null,
  }
}

async function loadSchoolTours() {
  const response = await trackingApi.getOperations({ page: 0, size: 100 })
  const payload = unwrap(response)
  const content = Array.isArray(payload?.content)
    ? payload.content
    : Array.isArray(payload)
      ? payload
      : []
  return content.map(normalizeTourOption).filter(Boolean)
}

/**
 * Staff (TM/Ops) use operation-plan queue — tracking list is too narrow for TM
 * (only claimed / unclaimed READY tours), which often yields an empty media picker.
 */
async function loadStaffTours() {
  const plans = await findOperationPlanQueue({})
  const list = Array.isArray(plans) ? plans : []
  return list
    .map(normalizeTourOption)
    .filter(Boolean)
    .sort((a, b) => {
      const aDate = a.tourDate ? new Date(a.tourDate).getTime() : 0
      const bDate = b.tourDate ? new Date(b.tourDate).getTime() : 0
      return bDate - aDate
    })
}

const AUDIENCE_COPY = {
  school: {
    title: 'Ảnh tour của trường',
    description: 'Xem ảnh/video đã duyệt của các chuyến đi thuộc trường bạn.',
    emptyOps: 'Trường bạn chưa có tour nào để xem media.',
    loadOpsError: 'Không tải được danh sách tour của trường.',
    selectLabelId: 'school-media-tour-label',
  },
  staff: {
    title: 'Ảnh tour',
    description:
      'Xem ảnh/video đã duyệt theo từng chuyến (operation plan). Không dùng trang này để duyệt media.',
    emptyOps: 'Chưa có kế hoạch vận hành nào trong hệ thống để chọn.',
    loadOpsError: 'Không tải được danh sách kế hoạch vận hành.',
    selectLabelId: 'staff-media-tour-label',
  },
}

/**
 * Shared approved-media gallery for school-rep and staff (TM/Ops).
 * School: tracking operations (school-scoped). Staff: operation-plan queue.
 */
export default function TourMediaGalleryPage({ audience = 'school' }) {
  const copy = AUDIENCE_COPY[audience] || AUDIENCE_COPY.school
  const { tourId: routeTourId } = useParams()
  const [searchParams, setSearchParams] = useSearchParams()
  const [operations, setOperations] = useState([])
  const [loadingOps, setLoadingOps] = useState(true)
  const [selectedTourId, setSelectedTourId] = useState(routeTourId || searchParams.get('tourId') || '')
  const [mediaItems, setMediaItems] = useState([])
  const [loadingMedia, setLoadingMedia] = useState(false)
  const [activeItem, setActiveItem] = useState(null)
  const [downloading, setDownloading] = useState(false)
  const [deleteOpen, setDeleteOpen] = useState(false)
  const [deleting, setDeleting] = useState(false)

  const handleDownloadActive = async () => {
    if (!activeItem) return
    const mediaId = activeItem.id || activeItem.mediaId
    if (!mediaId) {
      toast.error('Không xác định được media để tải.')
      return
    }
    setDownloading(true)
    try {
      const { blob, filename } = await downloadTripMediaFile(mediaId)
      triggerBlobDownload(blob, filename)
      toast.success('Đã tải ảnh về máy.')
    } catch (error) {
      toast.error(error?.message || 'Không tải được ảnh. Thử lại hoặc kiểm tra quyền xem media.')
    } finally {
      setDownloading(false)
    }
  }

  const handleConfirmDelete = async () => {
    if (!activeItem) return
    const mediaId = activeItem.id || activeItem.mediaId
    if (!mediaId) {
      toast.error('Không xác định được media để xoá.')
      return
    }
    setDeleting(true)
    try {
      await deleteTripMedia(mediaId)
      setMediaItems((prev) => prev.filter((item) => (item.id || item.mediaId) !== mediaId))
      setDeleteOpen(false)
      setActiveItem(null)
      toast.success('Đã xoá ảnh.')
    } catch (error) {
      toast.error(error?.message || 'Không xoá được ảnh.')
    } finally {
      setDeleting(false)
    }
  }

  useEffect(() => {
    if (routeTourId && routeTourId !== selectedTourId) {
      setSelectedTourId(routeTourId)
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps -- sync deep-link param only
  }, [routeTourId])

  useEffect(() => {
    let cancelled = false
    setLoadingOps(true)
    const loader = audience === 'staff' ? loadStaffTours() : loadSchoolTours()
    loader
      .then((content) => {
        if (cancelled) return
        setOperations(content)
        if (!selectedTourId && content.length === 1) {
          setSelectedTourId(content[0].operationPlanId)
        }
      })
      .catch((error) => {
        if (!cancelled) {
          setOperations([])
          toast.error(error?.message || copy.loadOpsError)
        }
      })
      .finally(() => {
        if (!cancelled) setLoadingOps(false)
      })
    return () => {
      cancelled = true
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps -- load once on mount / audience
  }, [audience])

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

  const workspaceLink =
    audience === 'staff' && selectedTourId
      ? `/operator/operation-plans/${selectedTourId}`
      : null

  return (
    <Box>
      <PageHeader eyebrow="Media" title={copy.title} description={copy.description} />

      <Stack spacing={2} sx={{ mb: 3, maxWidth: 720 }}>
        {loadingOps ? (
          <CircularProgress size={24} />
        ) : operations.length === 0 && !selectedTourId ? (
          <Alert severity="info">{copy.emptyOps}</Alert>
        ) : (
          <FormControl fullWidth size="small">
            <InputLabel id={copy.selectLabelId}>Chọn tour</InputLabel>
            <Select
              labelId={copy.selectLabelId}
              label="Chọn tour"
              value={selectedTourId || ''}
              onChange={(event) => {
                const next = event.target.value
                setSelectedTourId(next)
                setSearchParams(next ? { tourId: next } : {})
              }}
            >
              {selectedTourId &&
              !operations.some((op) => String(op.operationPlanId || op.id) === String(selectedTourId)) ? (
                <MenuItem value={String(selectedTourId)}>
                  Tour {String(selectedTourId).slice(0, 8)}…
                </MenuItem>
              ) : null}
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
            <Link to={`/tracking?operationPlanId=${selectedTourId}`}>Theo dõi HDV</Link>
            {' · '}
            <Link to={`/attendance/history/${selectedTourId}`}>Lịch sử điểm danh</Link>
            {workspaceLink ? (
              <>
                {' · '}
                <Link to={workspaceLink}>Workspace vận hành</Link>
              </>
            ) : null}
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
            <Stack
              direction={{ xs: 'column', sm: 'row' }}
              spacing={1.5}
              sx={{ alignItems: { sm: 'center' }, justifyContent: 'space-between' }}
            >
              <Box sx={{ minWidth: 0 }}>
                <Typography variant="h6" sx={{ fontWeight: 800 }}>
                  {activeItem.caption || 'Khoảnh khắc tour'}
                </Typography>
                <Typography variant="body2" color="text.secondary">
                  {formatDateTime(activeItem.taken_at || activeItem.capturedAt || activeItem.createdAt)}
                </Typography>
              </Box>
              <Button
                size="sm"
                variant="outline"
                disabled={downloading || !mediaImageUrl(activeItem)}
                icon={<DownloadOutlinedIcon sx={{ fontSize: 16 }} />}
                onClick={handleDownloadActive}
              >
                {downloading ? 'Đang tải…' : 'Tải ảnh'}
              </Button>
              {activeItem.canDelete ? (
                <Button
                  size="sm"
                  variant="outline"
                  disabled={deleting}
                  icon={<DeleteOutlineIcon sx={{ fontSize: 16 }} />}
                  onClick={() => setDeleteOpen(true)}
                >
                  Xoá ảnh
                </Button>
              ) : null}
            </Stack>
          </DialogContent>
        ) : null}
      </Dialog>

      <ConfirmDialog
        open={deleteOpen}
        title="Xoá ảnh này?"
        description="Ảnh sẽ bị gỡ khỏi timeline tour. Hành động không hoàn tác."
        confirmText={deleting ? 'Đang xoá…' : 'Xoá ảnh'}
        cancelText="Quay lại"
        onClose={() => {
          if (!deleting) setDeleteOpen(false)
        }}
        onConfirm={handleConfirmDelete}
      />
    </Box>
  )
}
