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

      <Dialog fullWidth maxWidth="md" open={Boolean(selectedMedia)} onClose={() => setSelectedMedia(null)}>
        <DialogTitle>Chi tiết media</DialogTitle>
        <DialogContent>
          {selectedMedia ? (
            <Stack spacing={2} sx={{ pt: 1 }}>
              <MediaPreview item={selectedMedia} />
              <Typography sx={{ wordBreak: 'break-word' }}>{selectedMedia.caption || 'Không có chú thích'}</Typography>
              <Stack direction="row" spacing={1} sx={{ flexWrap: 'wrap' }}>
                <Chip label={mediaTypeLabel(selectedMedia.mediaType)} size="small" />
                <Chip label={mediaStatusLabel(selectedMedia.status)} size="small" variant="outlined" />
                <Chip label={faceStatusLabel(selectedMedia.faceProcessingStatus)} size="small" variant="outlined" />
              </Stack>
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
