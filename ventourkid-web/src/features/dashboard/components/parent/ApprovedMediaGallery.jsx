import { useState } from 'react'
import {
  Box,
  Card,
  CardContent,
  Chip,
  Dialog,
  DialogContent,
  Grid,
  IconButton,
  Paper,
  Stack,
  Typography,
} from '@mui/material'
import CloseIcon from '@mui/icons-material/Close'
import PhotoCameraOutlinedIcon from '@mui/icons-material/PhotoCameraOutlined'
import ImageOutlinedIcon from '@mui/icons-material/ImageOutlined'
import AccessTimeOutlinedIcon from '@mui/icons-material/AccessTimeOutlined'
import OpenInFullOutlinedIcon from '@mui/icons-material/OpenInFullOutlined'
import AutoAwesomeOutlinedIcon from '@mui/icons-material/AutoAwesomeOutlined'

import { viewableMediaUrl } from '../../../../shared/utils/mediaUrl'

function formatDate(value) {
  if (!value) return '-'
  return new Intl.DateTimeFormat('vi-VN', {
    dateStyle: 'medium',
    timeStyle: 'short',
  }).format(new Date(value))
}

function MediaCard({ item, onOpen }) {
  const photoUrl = viewableMediaUrl(item.url, item.media_url, item.thumbnail_url, item.file_url)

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
          '& .preview-icon': {
            opacity: 1,
          },
          '& .photo-img': {
            transform: 'scale(1.05)',
          },
        },
      }}
    >
      <Box
        sx={{
          position: 'relative',
          height: 160,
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
              Khoảnh khắc AI được duyệt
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
            opacity: 0,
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
          <Typography variant="caption" noWrap>
            {formatDate(item.taken_at)}
          </Typography>
        </Stack>
      </Box>
    </Paper>
  )
}

function LightboxDialog({ item, onClose }) {
  if (!item) return null
  const photoUrl = viewableMediaUrl(item.url, item.media_url, item.thumbnail_url, item.file_url)

  return (
    <Dialog
      open={Boolean(item)}
      onClose={onClose}
      maxWidth="md"
      PaperProps={{
        sx: {
          borderRadius: 4,
          overflow: 'hidden',
          bgcolor: '#0F172A',
          color: '#fff',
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
            '&:hover': {
              bgcolor: 'rgba(255, 255, 255, 0.3)',
            },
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
              maxHeight: '70vh',
              objectFit: 'contain',
              bgcolor: '#000',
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
              <Typography variant="subtitle1">Khoảnh khắc đã lưu trữ</Typography>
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
              Ghi lại lúc: {formatDate(item.taken_at)}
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

function ApprovedMediaGallery({ mediaList = [], totalCount = 0 }) {
  const [activeItem, setActiveItem] = useState(null)

  return (
    <Card elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 4, mb: 3 }}>
      <CardContent sx={{ p: 3 }}>
        <Stack direction="row" sx={{ alignItems: 'center', justifyContent: 'space-between', mb: 2.5 }}>
          <Stack direction="row" spacing={1} sx={{ alignItems: 'center' }}>
            <PhotoCameraOutlinedIcon color="primary" />
            <Typography variant="h6" sx={{ fontWeight: 800 }}>
              Khoảnh khắc của con ({totalCount || mediaList.length})
            </Typography>
          </Stack>
        </Stack>

        {mediaList.length === 0 ? (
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
              Hệ thống AI VentourKids sẽ tự động nhận diện và gửi hình ảnh an toàn của con sau khi được trưởng đoàn kiểm duyệt.
            </Typography>
          </Box>
        ) : (
          <Grid container spacing={2}>
            {mediaList.map((item, idx) => (
              <Grid item xs={12} sm={6} key={item.media_id || `media-${idx}`}>
                <MediaCard item={item} onOpen={setActiveItem} />
              </Grid>
            ))}
          </Grid>
        )}
      </CardContent>

      <LightboxDialog item={activeItem} onClose={() => setActiveItem(null)} />
    </Card>
  )
}

export default ApprovedMediaGallery
