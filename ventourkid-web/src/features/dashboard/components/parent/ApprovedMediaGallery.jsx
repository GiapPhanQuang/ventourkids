import { useMemo, useState } from 'react'
import {
  Box,
  Button,
  Card,
  CardContent,
  Chip,
  Dialog,
  DialogContent,
  Grid,
  IconButton,
  MenuItem,
  Paper,
  Stack,
  TextField,
  Typography,
} from '@mui/material'
import CloseIcon from '@mui/icons-material/Close'
import PhotoCameraOutlinedIcon from '@mui/icons-material/PhotoCameraOutlined'
import ImageOutlinedIcon from '@mui/icons-material/ImageOutlined'
import AccessTimeOutlinedIcon from '@mui/icons-material/AccessTimeOutlined'
import OpenInFullOutlinedIcon from '@mui/icons-material/OpenInFullOutlined'
import AutoAwesomeOutlinedIcon from '@mui/icons-material/AutoAwesomeOutlined'
import SearchOutlinedIcon from '@mui/icons-material/SearchOutlined'

import { viewableMediaUrl } from '../../../../shared/utils/mediaUrl'

function formatDate(value) {
  if (!value) return '-'
  return new Intl.DateTimeFormat('vi-VN', {
    dateStyle: 'medium',
    timeStyle: 'short',
  }).format(new Date(value))
}

function childName(child) {
  return child?.fullName || child?.displayName || child?.studentDisplayName || 'Học sinh'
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

function mediaSearchText(item) {
  return [
    item.caption,
    item.taken_at,
    item.capturedAt,
    item.createdAt,
    item.media_id,
    item.id,
  ].filter(Boolean).join(' ').toLowerCase()
}

function MediaCard({ item, onOpen }) {
  const photoUrl = mediaImageUrl(item)

  return (
    <Paper
      elevation={0}
      component="button"
      onClick={() => onOpen(item)}
      sx={{
        width: '100%',
        textAlign: 'left',
        border: '1px solid',
        borderColor: 'divider',
        borderRadius: 3.5,
        overflow: 'hidden',
        cursor: 'pointer',
        bgcolor: 'background.paper',
        display: 'flex',
        flexDirection: 'column',
        transition: 'all 0.25s cubic-bezier(0.4, 0, 0.2, 1)',
        '&:hover': {
          borderColor: 'primary.main',
          transform: 'translateY(-4px)',
          boxShadow: '0 12px 28px -8px rgba(0, 0, 0, 0.12)',
          '& .preview-icon': { opacity: 1 },
          '& .photo-img': { transform: 'scale(1.05)' },
        },
      }}
    >
      <Box
        sx={{
          position: 'relative',
          height: { xs: 190, sm: 160 },
          width: '100%',
          bgcolor: 'grey.100',
          overflow: 'hidden',
        }}
      >
        {photoUrl ? (
          <Box
            component="img"
            src={photoUrl}
            alt={item.caption || 'Khoảnh khắc của con'}
            className="photo-img"
            loading="lazy"
            decoding="async"
            sx={{
              width: '100%',
              height: '100%',
              objectFit: 'cover',
              transition: 'transform 0.4s ease',
            }}
          />
        ) : (
          <Box
            sx={{
              width: '100%',
              height: '100%',
              background: 'linear-gradient(135deg, #EFF6FF 0%, #E0E7FF 100%)',
              display: 'flex',
              flexDirection: 'column',
              alignItems: 'center',
              justifyContent: 'center',
              color: 'primary.main',
              p: 2,
            }}
          >
            <ImageOutlinedIcon sx={{ fontSize: 36, mb: 0.5, opacity: 0.8 }} />
            <Typography variant="caption" align="center" sx={{ fontWeight: 700 }}>
              Ảnh đã được duyệt
            </Typography>
          </Box>
        )}

        <Box
          className="preview-icon"
          sx={{
            position: 'absolute',
            top: 8,
            right: 8,
            width: 30,
            height: 30,
            borderRadius: '50%',
            bgcolor: 'rgba(0, 0, 0, 0.6)',
            color: '#fff',
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'center',
            opacity: { xs: 1, sm: 0 },
            transition: 'opacity 0.2s ease',
          }}
        >
          <OpenInFullOutlinedIcon sx={{ fontSize: 15 }} />
        </Box>
      </Box>

      <Box sx={{ p: 2 }}>
        <Typography variant="subtitle2" noWrap sx={{ fontWeight: 800, mb: 0.5 }}>
          {item.caption || 'Khoảnh khắc chuyến tham quan'}
        </Typography>
        <Stack direction="row" spacing={0.5} sx={{ alignItems: 'center', color: 'text.secondary' }}>
          <AccessTimeOutlinedIcon sx={{ fontSize: 13 }} />
          <Typography variant="caption" noWrap>{formatDate(item.taken_at || item.capturedAt)}</Typography>
        </Stack>
      </Box>
    </Paper>
  )
}

function LightboxDialog({ item, onClose }) {
  if (!item) return null
  const photoUrl = mediaImageUrl(item)

  return (
    <Dialog
      open={Boolean(item)}
      onClose={onClose}
      maxWidth="md"
      fullWidth
      PaperProps={{
        sx: {
          borderRadius: 4,
          overflow: 'hidden',
          bgcolor: '#0F172A',
          color: '#fff',
          m: { xs: 1, sm: 4 },
          width: { xs: 'calc(100% - 16px)', sm: 'auto' },
        },
      }}
    >
      <Box sx={{ position: 'relative' }}>
        <IconButton
          onClick={onClose}
          sx={{
            position: 'absolute',
            top: 12,
            right: 12,
            bgcolor: 'rgba(255, 255, 255, 0.15)',
            color: '#fff',
            zIndex: 10,
            '&:hover': { bgcolor: 'rgba(255, 255, 255, 0.3)' },
          }}
        >
          <CloseIcon />
        </IconButton>

        {photoUrl ? (
          <Box
            component="img"
            src={photoUrl}
            alt={item.caption || 'Khoảnh khắc'}
            sx={{
              width: '100%',
              maxHeight: { xs: '60vh', sm: '70vh' },
              objectFit: 'contain',
              bgcolor: '#000',
              display: 'block',
            }}
          />
        ) : (
          <Box
            sx={{
              height: 320,
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'center',
              bgcolor: '#1E293B',
              color: '#94A3B8',
              p: 4,
            }}
          >
            <Stack spacing={1} sx={{ alignItems: 'center' }}>
              <ImageOutlinedIcon sx={{ fontSize: 48 }} />
              <Typography variant="subtitle1">Ảnh đã lưu trữ</Typography>
            </Stack>
          </Box>
        )}
      </Box>

      <DialogContent sx={{ p: 3, bgcolor: '#1E293B' }}>
        <Stack
          direction={{ xs: 'column', sm: 'row' }}
          spacing={2}
          sx={{ justifyContent: 'space-between', alignItems: { xs: 'flex-start', sm: 'center' } }}
        >
          <Box>
            <Typography variant="h6" sx={{ fontWeight: 800 }}>
              {item.caption || 'Khoảnh khắc chuyến tham quan'}
            </Typography>
            <Typography variant="body2" sx={{ color: '#94A3B8', mt: 0.5 }}>
              Ghi lại lúc: {formatDate(item.taken_at || item.capturedAt)}
            </Typography>
          </Box>

          <Chip
            icon={<AutoAwesomeOutlinedIcon sx={{ color: '#F472B6 !important', fontSize: 15 }} />}
            label="Đã duyệt & bảo mật AI"
            size="small"
            sx={{
              bgcolor: 'rgba(244, 114, 182, 0.15)',
              color: '#F9A8D4',
              fontWeight: 700,
            }}
          />
        </Stack>
      </DialogContent>
    </Dialog>
  )
}

function ApprovedMediaGallery({
  mediaList = [],
  totalCount = 0,
  children = [],
  selectedChildKey = '',
  onSelectChild,
  currentTour,
  selectedTourId = '',
  onTourChange,
  searchTerm = '',
  onSearchTermChange,
  loading = false,
  onLoadMore,
  hasMore = false,
  loadingMore = false,
}) {
  const [activeItem, setActiveItem] = useState(null)
  const selectedChild = children.find((child) => child.childLinkKey === selectedChildKey)
  const normalizedSearch = searchTerm.trim().toLowerCase()
  const filteredMedia = useMemo(() => {
    if (!normalizedSearch) return mediaList
    return mediaList.filter((item) => mediaSearchText(item).includes(normalizedSearch))
  }, [mediaList, normalizedSearch])

  return (
    <Card elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 4, mb: 3 }}>
      <CardContent sx={{ p: { xs: 2, sm: 3 } }}>
        <Stack
          direction={{ xs: 'column', sm: 'row' }}
          spacing={2}
          sx={{ alignItems: { xs: 'flex-start', sm: 'center' }, justifyContent: 'space-between', mb: 2.5 }}
        >
          <Stack direction="row" spacing={1} sx={{ alignItems: 'center' }}>
            <PhotoCameraOutlinedIcon color="primary" />
            <Typography variant="h6" sx={{ fontWeight: 800 }}>
              Khoảnh khắc của con ({totalCount || mediaList.length})
            </Typography>
          </Stack>
          {selectedChild ? (
            <Chip label={childName(selectedChild)} size="small" color="primary" variant="outlined" sx={{ fontWeight: 700 }} />
          ) : null}
        </Stack>

        <Grid container spacing={1.5} sx={{ mb: 2.5 }}>
          <Grid item xs={12} sm={6}>
            <TextField
              select
              fullWidth
              size="small"
              label="Học sinh"
              value={selectedChildKey}
              onChange={(event) => onSelectChild?.(event.target.value)}
            >
              {children.map((child) => (
                <MenuItem key={child.childLinkKey} value={child.childLinkKey}>{childName(child)}</MenuItem>
              ))}
            </TextField>
          </Grid>
          <Grid item xs={12} sm={6}>
            <TextField
              select
              fullWidth
              size="small"
              label="Chuyến đi"
              value={selectedTourId}
              onChange={(event) => onTourChange?.(event.target.value)}
            >
              <MenuItem value="">Tất cả chuyến đang liên kết</MenuItem>
              {currentTour?.tour_id ? (
                <MenuItem value={currentTour.tour_id}>{currentTour.tour_name || 'Chuyến hiện tại'}</MenuItem>
              ) : null}
            </TextField>
          </Grid>
          <Grid item xs={12}>
            <TextField
              fullWidth
              size="small"
              label="Tìm ảnh"
              placeholder="Nhập chú thích, ngày chụp hoặc mã media"
              value={searchTerm}
              onChange={(event) => onSearchTermChange?.(event.target.value)}
              InputProps={{
                startAdornment: <SearchOutlinedIcon sx={{ color: 'text.secondary', fontSize: 19, mr: 1 }} />,
              }}
            />
          </Grid>
        </Grid>

        {loading ? (
          <Box sx={{ py: 5, textAlign: 'center', color: 'text.secondary' }}>
            <Typography variant="body2" sx={{ fontWeight: 700 }}>Đang tải ảnh của học sinh...</Typography>
          </Box>
        ) : mediaList.length === 0 ? (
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
            <PhotoCameraOutlinedIcon sx={{ fontSize: 44, color: 'grey.400', mb: 1 }} />
            <Typography variant="subtitle2" gutterBottom sx={{ fontWeight: 800 }}>
              Chưa có hình ảnh được duyệt cho chuyến này
            </Typography>
            <Typography variant="body2" color="text.secondary" sx={{ maxWidth: 420, mx: 'auto' }}>
              Ảnh của học sinh chỉ hiển thị sau khi AI nhận diện đúng và trưởng đoàn duyệt.
            </Typography>
          </Box>
        ) : filteredMedia.length === 0 ? (
          <Box sx={{ py: 5, textAlign: 'center', bgcolor: 'grey.50', borderRadius: 3 }}>
            <SearchOutlinedIcon sx={{ fontSize: 40, color: 'grey.400', mb: 1 }} />
            <Typography variant="subtitle2" sx={{ fontWeight: 800 }}>Không tìm thấy ảnh phù hợp</Typography>
            <Typography variant="body2" color="text.secondary">Thử đổi từ khóa hoặc chọn lại học sinh/chuyến đi.</Typography>
          </Box>
        ) : (
          <Grid container spacing={2}>
            {filteredMedia.map((item, idx) => (
              <Grid item xs={12} sm={6} key={item.media_id || item.id || `media-${idx}`}>
                <MediaCard item={item} onOpen={setActiveItem} />
              </Grid>
            ))}
          </Grid>
        )}

        {!loading && hasMore && !normalizedSearch ? (
          <Stack sx={{ alignItems: 'center', mt: 2.5 }}>
            <Button onClick={onLoadMore} disabled={loadingMore} variant="outlined">
              {loadingMore ? 'Đang tải thêm...' : 'Tải thêm ảnh'}
            </Button>
          </Stack>
        ) : null}
      </CardContent>

      <LightboxDialog item={activeItem} onClose={() => setActiveItem(null)} />
    </Card>
  )
}

export default ApprovedMediaGallery
