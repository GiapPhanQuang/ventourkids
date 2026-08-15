import { useEffect, useMemo, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import {
  Alert,
  Box,
  Button,
  Chip,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  IconButton,
  LinearProgress,
  MenuItem,
  Paper,
  Stack,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TablePagination,
  TableRow,
  TextField,
  Tooltip,
  Typography,
} from '@mui/material'
import CheckCircleOutlineOutlinedIcon from '@mui/icons-material/CheckCircleOutlineOutlined'
import CloseOutlinedIcon from '@mui/icons-material/CloseOutlined'
import ArticleOutlinedIcon from '@mui/icons-material/ArticleOutlined'
import CollectionsOutlinedIcon from '@mui/icons-material/CollectionsOutlined'
import PermMediaOutlinedIcon from '@mui/icons-material/PermMediaOutlined'
import RefreshOutlinedIcon from '@mui/icons-material/RefreshOutlined'
import VisibilityOutlinedIcon from '@mui/icons-material/VisibilityOutlined'
import { toast } from 'sonner'

import { getMediaReviewQueue, moderateMedia, retryMediaFaceProcessing } from '../api/adminManagementApi'

const PAGE_SIZE_OPTIONS = [10, 20, 50]

const MEDIA_TYPE_LABELS = {
  IMAGE: 'Ảnh',
  VIDEO: 'Video',
}

const MEDIA_STATUS_LABELS = {
  APPROVED: 'Đã duyệt',
  DELETED: 'Đã xóa',
  HIDDEN: 'Đã ẩn',
  PENDING_REVIEW: 'Chờ duyệt',
  REJECTED: 'Đã từ chối',
}

const FACE_STATUS_LABELS = {
  COMPLETED: 'Đã xử lý',
  FAILED: 'Xử lý lỗi',
  NOT_REQUIRED: 'Không cần xử lý',
  NOT_STARTED: 'Chưa xử lý',
  PROCESSING: 'Đang xử lý',
}

const ROLE_LABELS = {
  ADMIN: 'Quản trị viên',
  PARENT: 'Phụ huynh',
  TEACHER: 'Giáo viên',
  TOUR_GUIDE: 'Hướng dẫn viên',
  TOUR_MANAGER: 'Quản lý tour',
  TOUR_OPERATOR_STAFF: 'Điều hành tour',
}

function formatDate(value) {
  if (!value) return '-'
  return new Date(value).toLocaleString()
}

function mediaTypeLabel(value) {
  return MEDIA_TYPE_LABELS[value] || value || 'Media'
}

function mediaStatusLabel(value) {
  return MEDIA_STATUS_LABELS[value] || value || 'Chờ duyệt'
}

function faceStatusLabel(value) {
  return FACE_STATUS_LABELS[value] || value || 'Chưa xử lý'
}

function roleLabel(value) {
  return ROLE_LABELS[value] || value || 'Người tải lên'
}

function faceErrorLabel(value) {
  if (!value) return ''
  if (value === 'InsightFace recognition failed') return 'InsightFace không nhận diện được khuôn mặt trong media'
  if (value === 'InsightFace embedding failed') return 'InsightFace không xử lý được ảnh enrollment'
  if (value === 'No face matches') return 'Không có khuôn mặt khớp'
  return value
}

function faceStatusColor(status) {
  if (status === 'COMPLETED') return 'success'
  if (status === 'FAILED') return 'error'
  if (status === 'PROCESSING') return 'warning'
  return 'default'
}

function matchLabel(match) {
  if (!match.studentId && !match.studentDisplayName) {
    if (match.matchStatus === 'UNKNOWN') {
      return 'Khuôn mặt không khớp roster'
    }
    return 'Không rõ học sinh'
  }
  const name = match.studentDisplayName || match.studentId
  const confidence = match.confidence == null ? null : `${Math.round(Number(match.confidence) * 100)}%`
  if (match.matchStatus === 'LOW_CONFIDENCE' && confidence) {
    return `${name} (độ tin thấp ${confidence})`
  }
  return confidence ? `${name} (${confidence})` : name
}

function faceMatchSummary(matches = []) {
  if (!matches.length) {
    return null
  }
  const matched = matches.filter((match) => match.matchStatus === 'MATCHED').length
  const lowConfidence = matches.filter((match) => match.matchStatus === 'LOW_CONFIDENCE').length
  if (matched === 0 && lowConfidence === 0) {
    return `Phát hiện ${matches.length} khuôn mặt, chưa khớp học sinh nào trong tour`
  }
  return `Phát hiện ${matches.length} khuôn mặt, khớp ${matched} học sinh${lowConfidence ? `, ${lowConfidence} nghi ngờ` : ''}`
}

const FACE_MATCH_STATUS_ORDER = {
  MATCHED: 0,
  LOW_CONFIDENCE: 1,
  UNKNOWN: 2,
}

function sortedFaceMatches(matches = []) {
  return [...matches].sort((a, b) => {
    const statusA = FACE_MATCH_STATUS_ORDER[a.matchStatus] ?? 9
    const statusB = FACE_MATCH_STATUS_ORDER[b.matchStatus] ?? 9
    if (statusA !== statusB) return statusA - statusB
    return Number(b.confidence || 0) - Number(a.confidence || 0)
  })
}

function safeNumber(value) {
  const number = Number(value)
  return Number.isFinite(number) ? number : null
}

function parseBoundingBox(value) {
  if (!value) return null

  let box = value
  if (typeof value === 'string') {
    const trimmed = value.trim()
    if (!trimmed) return null
    try {
      box = JSON.parse(trimmed)
    } catch {
      const numbers = trimmed.match(/-?\d+(?:\.\d+)?/g)?.map(Number)
      if (!numbers || numbers.length < 4) return null
      box = numbers
    }
  }

  if (Array.isArray(box)) {
    const [first, second, third, fourth] = box.map(safeNumber)
    if ([first, second, third, fourth].some((number) => number == null)) return null
    return third > first && fourth > second
      ? { x1: first, y1: second, x2: third, y2: fourth }
      : { x1: first, y1: second, x2: first + third, y2: second + fourth }
  }

  if (typeof box !== 'object') return null
  const left = safeNumber(box.x1 ?? box.left ?? box.xMin ?? box.x_min ?? box.x)
  const top = safeNumber(box.y1 ?? box.top ?? box.yMin ?? box.y_min ?? box.y)
  const right = safeNumber(box.x2 ?? box.right ?? box.xMax ?? box.x_max)
  const bottom = safeNumber(box.y2 ?? box.bottom ?? box.yMax ?? box.y_max)
  const width = safeNumber(box.width ?? box.w)
  const height = safeNumber(box.height ?? box.h)

  if (left == null || top == null) return null
  if (right != null && bottom != null) {
    return { x1: left, y1: top, x2: right, y2: bottom }
  }
  if (width != null && height != null) {
    return { x1: left, y1: top, x2: left + width, y2: top + height }
  }
  return null
}

function normalizeFaceBox(rawBox, imageSize) {
  if (!rawBox) return null
  const values = [rawBox.x1, rawBox.y1, rawBox.x2, rawBox.y2]
  if (values.some((value) => !Number.isFinite(value))) return null

  const isNormalized = values.every((value) => value >= 0 && value <= 1)
  if (!isNormalized && (!imageSize?.width || !imageSize?.height)) return null

  const imageWidth = isNormalized ? 1 : imageSize.width
  const imageHeight = isNormalized ? 1 : imageSize.height
  const rawLeft = Math.max(0, Math.min(rawBox.x1, rawBox.x2))
  const rawTop = Math.max(0, Math.min(rawBox.y1, rawBox.y2))
  const rawRight = Math.min(imageWidth, Math.max(rawBox.x1, rawBox.x2))
  const rawBottom = Math.min(imageHeight, Math.max(rawBox.y1, rawBox.y2))
  const rawWidth = rawRight - rawLeft
  const rawHeight = rawBottom - rawTop
  if (rawWidth <= 0 || rawHeight <= 0) return null

  const horizontalPadding = Math.max(rawWidth * 0.22, imageWidth * 0.008)
  const verticalPadding = Math.max(rawHeight * 0.22, imageHeight * 0.01)
  const left = Math.max(0, rawLeft - horizontalPadding)
  const top = Math.max(0, rawTop - verticalPadding)
  const right = Math.min(imageWidth, rawRight + horizontalPadding)
  const bottom = Math.min(imageHeight, rawBottom + verticalPadding)
  const width = right - left
  const height = bottom - top
  if (width <= 0 || height <= 0) return null

  return {
    height: (height / imageHeight) * 100,
    left: (left / imageWidth) * 100,
    top: (top / imageHeight) * 100,
    width: (width / imageWidth) * 100,
  }
}

function faceBoxColor(status) {
  if (status === 'MATCHED') return '#22c55e'
  if (status === 'LOW_CONFIDENCE') return '#f59e0b'
  return '#38bdf8'
}

function MediaPreview({ item }) {
  const boxSx = {
    alignItems: 'center',
    bgcolor: 'grey.100',
    border: '1px solid',
    borderColor: 'divider',
    borderRadius: 1,
    display: 'flex',
    height: 132,
    justifyContent: 'center',
    overflow: 'hidden',
    width: 176,
  }

  if (item.mediaType === 'IMAGE' && item.fileUrl) {
    return (
      <Box sx={boxSx}>
        <Box
          alt={item.caption || item.id}
          component="img"
          src={item.fileUrl}
          sx={{ height: '100%', objectFit: 'cover', width: '100%' }}
        />
      </Box>
    )
  }

  if (item.mediaType === 'VIDEO' && item.fileUrl) {
    return (
      <Box sx={boxSx}>
        <Box
          component="video"
          controls
          src={item.fileUrl}
          sx={{ height: '100%', width: '100%' }}
        />
      </Box>
    )
  }

  return (
    <Box sx={boxSx}>
      <Typography color="text.secondary" variant="body2">Không có bản xem trước</Typography>
    </Box>
  )
}

function MediaDetailPreview({ item }) {
  const [imageSize, setImageSize] = useState(null)
  const sortedMatches = sortedFaceMatches(item.faceMatches || [])
  const overlays = sortedMatches
    .map((match) => ({
      match,
      box: normalizeFaceBox(parseBoundingBox(match.boundingBox), imageSize),
    }))
    .filter((overlay) => overlay.box)

  if (item.mediaType === 'IMAGE' && item.fileUrl) {
    return (
      <Stack spacing={1.5}>
        <Box
          sx={{
            alignItems: 'center',
            bgcolor: 'grey.100',
            border: '1px solid',
            borderColor: 'divider',
            borderRadius: 1,
            display: 'flex',
            justifyContent: 'center',
            p: 1,
            width: '100%',
          }}
        >
          <Box sx={{ display: 'inline-block', maxWidth: '100%', position: 'relative' }}>
            <Box
              alt={item.caption || item.id}
              component="img"
              onLoad={(event) => {
                setImageSize({
                  height: event.currentTarget.naturalHeight,
                  width: event.currentTarget.naturalWidth,
                })
              }}
              src={item.fileUrl}
              sx={{
                bgcolor: 'common.black',
                borderRadius: 1,
                display: 'block',
                height: 'auto',
                maxHeight: { xs: '56vh', md: '64vh' },
                maxWidth: '100%',
                width: 'auto',
              }}
            />
            {overlays.map(({ match, box }) => {
              const color = faceBoxColor(match.matchStatus)
              const labelOutsideTop = box.top >= 6
              return (
                <Box
                  key={match.id || `${match.studentId}-${match.confidence}-${match.boundingBox}`}
                  sx={{
                    border: '3px solid',
                    borderColor: color,
                    borderRadius: 0.75,
                    boxShadow: '0 0 0 1px rgba(0, 0, 0, 0.35)',
                    height: `${box.height}%`,
                    left: `${box.left}%`,
                    pointerEvents: 'none',
                    position: 'absolute',
                    top: `${box.top}%`,
                    width: `${box.width}%`,
                  }}
                >
                  <Box
                    sx={{
                      bgcolor: color,
                      borderRadius: 0.5,
                      bottom: labelOutsideTop ? 'auto' : -30,
                      color: match.matchStatus === 'LOW_CONFIDENCE' ? 'grey.900' : 'common.white',
                      fontSize: 12,
                      fontWeight: 800,
                      left: 0,
                      lineHeight: 1.3,
                      maxWidth: 240,
                      overflow: 'hidden',
                      px: 0.75,
                      py: 0.25,
                      position: 'absolute',
                      textOverflow: 'ellipsis',
                      top: labelOutsideTop ? -30 : 'auto',
                      whiteSpace: 'nowrap',
                      width: 'max-content',
                    }}
                  >
                    {match.studentDisplayName || match.studentId || 'Không rõ'}
                  </Box>
                </Box>
              )
            })}
          </Box>
        </Box>
        {sortedMatches.length && !overlays.length ? (
          <Alert severity="warning" variant="outlined">
            Kết quả nhận diện có học sinh, nhưng chưa đọc được tọa độ khuôn mặt để vẽ khung.
          </Alert>
        ) : null}
      </Stack>
    )
  }

  return <MediaPreview item={item} />
}

function MediaReviewPage() {
  const navigate = useNavigate()
  const [items, setItems] = useState([])
  const [tourId, setTourId] = useState('')
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(10)
  const [total, setTotal] = useState(0)
  const [loading, setLoading] = useState(false)
  const [actingId, setActingId] = useState('')
  const [rejectTarget, setRejectTarget] = useState(null)
  const [rejectReason, setRejectReason] = useState('')
  const [selectedMedia, setSelectedMedia] = useState(null)

  const pendingCountLabel = useMemo(() => `${total} mục chờ duyệt`, [total])

  const load = async ({ nextPage = page, nextSize = size } = {}) => {
    try {
      setLoading(true)
      const data = await getMediaReviewQueue({
        tourId: tourId.trim() || undefined,
        page: nextPage,
        size: nextSize,
        sort: 'createdAt,desc',
      })
      setItems(data.content || [])
      setTotal(data.totalElements || 0)
      setPage(data.number ?? nextPage)
      setSize(data.size ?? nextSize)
    } catch (error) {
      toast.error(error.message || 'Không thể tải danh sách media chờ duyệt')
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
     
    load({ nextPage: 0 })
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [])

  const handleFilter = () => {
    setPage(0)
    load({ nextPage: 0 })
  }

  const handlePageChange = (_event, nextPage) => {
    setPage(nextPage)
    load({ nextPage })
  }

  const handleSizeChange = (event) => {
    const nextSize = Number(event.target.value)
    setSize(nextSize)
    setPage(0)
    load({ nextPage: 0, nextSize })
  }

  const approve = async (item) => {
    try {
      setActingId(item.id)
      await moderateMedia(item.id, { decision: 'APPROVE' })
      toast.success('Đã duyệt media')
      load()
    } catch (error) {
      toast.error(error.message || 'Không thể duyệt media')
    } finally {
      setActingId('')
    }
  }

  const retryFaceProcessing = async (item) => {
    try {
      setActingId(item.id)
      await retryMediaFaceProcessing(item.id)
      toast.success('Đã gọi lại InsightFace')
      load()
    } catch (error) {
      toast.error(error.message || 'Không thể gọi lại InsightFace')
    } finally {
      setActingId('')
    }
  }

  const confirmReject = async () => {
    if (!rejectTarget) return
    if (!rejectReason.trim()) {
      toast.error('Nhập lý do từ chối')
      return
    }
    try {
      setActingId(rejectTarget.id)
      await moderateMedia(rejectTarget.id, { decision: 'REJECT', reason: rejectReason.trim() })
      toast.success('Đã từ chối media')
      setRejectTarget(null)
      setRejectReason('')
      load()
    } catch (error) {
      toast.error(error.message || 'Không thể từ chối media')
    } finally {
      setActingId('')
    }
  }

  return (
    <Box sx={{ display: 'flex', flexDirection: 'column', gap: 3 }}>
      <Box>
        <Stack direction={{ xs: 'column', sm: 'row' }} spacing={2} sx={{ justifyContent: 'space-between' }}>
          <Box sx={{ minWidth: 0 }}>
            <Typography sx={{ fontWeight: 800, overflowWrap: 'anywhere' }} variant="h4">Duyệt media chuyến đi</Typography>
            <Typography color="text.secondary" sx={{ overflowWrap: 'anywhere' }}>Trang này chỉ hiển thị ảnh/video tour đang chờ duyệt trước khi lên timeline.</Typography>
          </Box>
          <Chip color="warning" label={pendingCountLabel} sx={{ alignSelf: { xs: 'flex-start', sm: 'center' } }} />
        </Stack>
      </Box>

      <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 2, p: 2 }}>
        <Stack spacing={1.5}>
          <Alert severity="info">
            Trang này chỉ hiện media chuyến đi đang chờ duyệt. Nếu cần xem tất cả media S3, media bài viết, hoặc blog post, dùng các lối tắt bên dưới.
          </Alert>
          <Stack direction={{ xs: 'column', md: 'row' }} spacing={1.5}>
            <Button
              fullWidth
              onClick={() => navigate('/management/media')}
              startIcon={<PermMediaOutlinedIcon />}
              variant="outlined"
            >
              Tất cả media S3
            </Button>
            <Button
              fullWidth
              onClick={() => navigate('/management/media?prefix=blog-media/')}
              startIcon={<CollectionsOutlinedIcon />}
              variant="outlined"
            >
              Media bài viết
            </Button>
            <Button
              fullWidth
              onClick={() => navigate('/management/blog-posts')}
              startIcon={<ArticleOutlinedIcon />}
              variant="outlined"
            >
              Tất cả bài viết
            </Button>
          </Stack>
        </Stack>
      </Paper>

      <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 2, p: 2 }}>
        <Stack direction={{ xs: 'column', md: 'row' }} spacing={1.5}>
          <TextField
            fullWidth
            label="Mã tour"
            onChange={(event) => setTourId(event.target.value)}
            placeholder="Nhập UUID tour cần lọc"
            size="small"
            value={tourId}
          />
          <TextField
            select
            label="Số dòng"
            onChange={handleSizeChange}
            size="small"
            sx={{ minWidth: 130 }}
            value={size}
          >
            {PAGE_SIZE_OPTIONS.map((option) => (
              <MenuItem key={option} value={option}>{option}</MenuItem>
            ))}
          </TextField>
          <Button onClick={handleFilter} variant="contained">Lọc</Button>
          <Tooltip title="Tải lại">
            <IconButton onClick={() => load()}>
              <RefreshOutlinedIcon />
            </IconButton>
          </Tooltip>
        </Stack>
      </Paper>

      <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 2, overflow: 'hidden' }}>
        {loading && <LinearProgress />}
        <TableContainer sx={{ maxWidth: '100%', overflowX: 'auto' }}>
        <Table sx={{ minWidth: 1180 }}>
          <TableHead>
            <TableRow>
              <TableCell>Media</TableCell>
              <TableCell>Thông tin</TableCell>
              <TableCell>Khuôn mặt</TableCell>
              <TableCell>Thời gian</TableCell>
              <TableCell align="right">Xử lý</TableCell>
            </TableRow>
          </TableHead>
          <TableBody>
            {!loading && !items.length ? (
              <TableRow>
                <TableCell colSpan={5}>
                  <Alert severity="info">Không có media chuyến đi nào đang chờ duyệt. Media bài viết và blog post không nằm trong hàng chờ này.</Alert>
                </TableCell>
              </TableRow>
            ) : items.map((item) => (
              <TableRow key={item.id} hover>
                <TableCell sx={{ width: 210 }}>
                  <MediaPreview item={item} />
                </TableCell>
                <TableCell sx={{ minWidth: 280 }}>
                  <Stack spacing={0.75}>
                    <Stack direction="row" spacing={1} sx={{ flexWrap: 'wrap' }}>
                      <Chip label={mediaTypeLabel(item.mediaType)} size="small" />
                      <Chip color="warning" label={mediaStatusLabel(item.status)} size="small" variant="outlined" />
                      <Chip label={roleLabel(item.uploaderRole)} size="small" variant="outlined" />
                    </Stack>
                    <Typography sx={{ fontWeight: 700, wordBreak: 'break-word' }}>
                      {item.caption || 'Không có chú thích'}
                    </Typography>
                    <Typography color="text.secondary" variant="caption" sx={{ wordBreak: 'break-all' }}>
                      Mã media: {item.id}
                    </Typography>
                    <Typography color="text.secondary" variant="caption" sx={{ wordBreak: 'break-all' }}>
                      Mã tour: {item.tourId}
                    </Typography>
                  </Stack>
                </TableCell>
                <TableCell sx={{ minWidth: 220 }}>
                  <Stack spacing={0.75}>
                    <Chip
                      color={faceStatusColor(item.faceProcessingStatus)}
                      label={faceStatusLabel(item.faceProcessingStatus)}
                      size="small"
                      variant="outlined"
                    />
                    {item.faceProcessingError ? (
                      <Typography color="error" variant="caption">{faceErrorLabel(item.faceProcessingError)}</Typography>
                    ) : null}
                    {faceMatchSummary(item.faceMatches) ? (
                      <Typography color="text.secondary" variant="caption">
                        {faceMatchSummary(item.faceMatches)}
                      </Typography>
                    ) : null}
                    {item.faceMatches?.length ? (
                      <Stack direction="row" spacing={0.5} sx={{ flexWrap: 'wrap' }}>
                        {sortedFaceMatches(item.faceMatches).slice(0, 3).map((match) => (
                          <Chip key={match.id} label={matchLabel(match)} size="small" />
                        ))}
                        {item.faceMatches.length > 3 ? <Chip label={`+${item.faceMatches.length - 3}`} size="small" /> : null}
                      </Stack>
                    ) : item.faceProcessingStatus === 'COMPLETED' ? (
                      <Typography color="text.secondary" variant="caption">Không phát hiện khuôn mặt trong ảnh</Typography>
                    ) : (
                      <Typography color="text.secondary" variant="caption">Chưa có kết quả nhận diện</Typography>
                    )}
                  </Stack>
                </TableCell>
                <TableCell sx={{ minWidth: 160 }}>
                  <Typography variant="body2">{formatDate(item.createdAt)}</Typography>
                  <Typography color="text.secondary" variant="caption">Chụp lúc: {formatDate(item.capturedAt)}</Typography>
                </TableCell>
                <TableCell align="right" sx={{ minWidth: 330 }}>
                  <Stack direction="row" spacing={1} sx={{ flexWrap: 'nowrap', justifyContent: 'flex-end', whiteSpace: 'nowrap' }}>
                    <Tooltip title="Xem chi tiết">
                      <IconButton onClick={() => setSelectedMedia(item)}>
                        <VisibilityOutlinedIcon />
                      </IconButton>
                    </Tooltip>
                    <Button
                      disabled={actingId === item.id || item.mediaType !== 'IMAGE'}
                      onClick={() => retryFaceProcessing(item)}
                      size="small"
                      startIcon={<RefreshOutlinedIcon />}
                      variant="outlined"
                    >
                      Gọi lại
                    </Button>
                    <Button
                      disabled={actingId === item.id}
                      onClick={() => approve(item)}
                      size="small"
                      startIcon={<CheckCircleOutlineOutlinedIcon />}
                      variant="contained"
                    >
                      Duyệt
                    </Button>
                    <Button
                      color="error"
                      disabled={actingId === item.id}
                      onClick={() => {
                        setRejectTarget(item)
                        setRejectReason('')
                      }}
                      size="small"
                      startIcon={<CloseOutlinedIcon />}
                      variant="outlined"
                    >
                      Từ chối
                    </Button>
                  </Stack>
                </TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
        </TableContainer>
        <TablePagination
          component="div"
          count={total}
          labelDisplayedRows={({ from, to, count }) => `${from}-${to} trong ${count === -1 ? `hơn ${to}` : count}`}
          labelRowsPerPage="Số dòng mỗi trang"
          onPageChange={handlePageChange}
          onRowsPerPageChange={handleSizeChange}
          page={page}
          rowsPerPage={size}
          rowsPerPageOptions={PAGE_SIZE_OPTIONS}
        />
      </Paper>

      <Dialog fullWidth maxWidth="sm" open={Boolean(rejectTarget)} onClose={() => setRejectTarget(null)}>
        <DialogTitle>Từ chối media</DialogTitle>
        <DialogContent>
          <Stack spacing={2} sx={{ pt: 1 }}>
            <Typography color="text.secondary" variant="body2" sx={{ wordBreak: 'break-all' }}>
              {rejectTarget?.id}
            </Typography>
            <TextField
              autoFocus
              fullWidth
              label="Lý do từ chối"
              multiline
              minRows={3}
              onChange={(event) => setRejectReason(event.target.value)}
              value={rejectReason}
            />
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setRejectTarget(null)}>Hủy</Button>
          <Button color="error" disabled={actingId === rejectTarget?.id} onClick={confirmReject} variant="contained">
            Từ chối
          </Button>
        </DialogActions>
      </Dialog>

      <Dialog fullWidth maxWidth="lg" open={Boolean(selectedMedia)} onClose={() => setSelectedMedia(null)}>
        <DialogTitle>Chi tiết media</DialogTitle>
        <DialogContent>
          {selectedMedia ? (
            <Stack spacing={2} sx={{ pt: 1 }}>
              <MediaDetailPreview item={selectedMedia} />
              <Typography sx={{ wordBreak: 'break-word' }}>{selectedMedia.caption || 'Không có chú thích'}</Typography>
              <Stack direction="row" spacing={1} sx={{ flexWrap: 'wrap' }}>
                <Chip label={mediaTypeLabel(selectedMedia.mediaType)} size="small" />
                <Chip label={mediaStatusLabel(selectedMedia.status)} size="small" variant="outlined" />
                <Chip
                  color={faceStatusColor(selectedMedia.faceProcessingStatus)}
                  label={faceStatusLabel(selectedMedia.faceProcessingStatus)}
                  size="small"
                  variant="outlined"
                />
              </Stack>
              {selectedMedia.faceMatches?.length ? (
                <Stack spacing={1}>
                  <Typography sx={{ fontWeight: 800 }} variant="subtitle2">Học sinh nhận diện</Typography>
                  <Stack direction="row" spacing={0.75} sx={{ flexWrap: 'wrap' }}>
                    {sortedFaceMatches(selectedMedia.faceMatches).map((match) => (
                      <Chip
                        key={match.id || `${match.studentId}-${match.confidence}-${match.boundingBox}`}
                        label={`${matchLabel(match)}${match.matchStatus ? ` - ${match.matchStatus}` : ''}`}
                        size="small"
                      />
                    ))}
                  </Stack>
                </Stack>
              ) : selectedMedia.faceProcessingStatus === 'COMPLETED' ? (
                <Alert severity="info" variant="outlined">Không phát hiện khuôn mặt trong ảnh này.</Alert>
              ) : (
                <Alert severity="info" variant="outlined">Chưa có kết quả nhận diện khuôn mặt cho media này.</Alert>
              )}
              <Typography color="text.secondary" variant="body2" sx={{ wordBreak: 'break-all' }}>
                Mã tài liệu: {selectedMedia.documentMetadataId}
              </Typography>
              <Typography color="text.secondary" variant="body2" sx={{ wordBreak: 'break-all' }}>
                Người tải lên: {selectedMedia.uploaderAccountId} ({roleLabel(selectedMedia.uploaderRole)})
              </Typography>
            </Stack>
          ) : null}
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setSelectedMedia(null)}>Đóng</Button>
        </DialogActions>
      </Dialog>
    </Box>
  )
}

export default MediaReviewPage
