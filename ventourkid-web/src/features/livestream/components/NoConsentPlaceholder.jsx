import { Box, Button, Typography } from '@mui/material'
import LockOutlinedIcon from '@mui/icons-material/LockOutlined'
import { useNavigate } from 'react-router-dom'

/**
 * NoConsentPlaceholder — Màn hình khóa khi viewer không có consent LIVE_STREAM
 * Hiển thị khi API trả về lỗi LIV-002 (403 No consent for this viewer)
 * Spec: KTBMS-MEDIA-UI-001 §5.2 M-LS-05 (layout khi KHÔNG có consent) §7.5
 *
 * @param {string}   consentCenterPath   - Route đến Consent Center (default '/consent')
 */
export default function NoConsentPlaceholder({ consentCenterPath = '/consent' }) {
  const navigate = useNavigate()

  return (
    <Box
      sx={{
        alignItems: 'center',
        bgcolor: '#F7FAFC',
        border: '1px solid',
        borderColor: '#E2E8F0',
        borderRadius: 3,
        display: 'flex',
        flexDirection: 'column',
        gap: 2,
        minHeight: 320,
        justifyContent: 'center',
        p: 4,
        textAlign: 'center',
      }}
    >
      {/* Lock icon */}
      <Box
        sx={{
          alignItems: 'center',
          bgcolor: '#FED7D7',
          borderRadius: '50%',
          display: 'flex',
          height: 72,
          justifyContent: 'center',
          width: 72,
        }}
      >
        <LockOutlinedIcon sx={{ color: '#E53E3E', fontSize: 36 }} />
      </Box>

      <Box>
        <Typography sx={{ fontSize: 18, fontWeight: 700, mb: 0.75 }}>
          Quyền truy cập bị từ chối
        </Typography>
        <Typography color="text.secondary" sx={{ fontSize: 14, maxWidth: 360 }}>
          Bạn chưa cấp quyền cho phép xem Livestream của tour này.
          Để xem, bạn cần cấp quyền{' '}
          <strong>&quot;Media &amp; Live Stream Consent&quot;</strong>.
        </Typography>
      </Box>

      <Box sx={{ display: 'flex', flexDirection: 'column', gap: 1, width: '100%', maxWidth: 280 }}>
        <Button
          aria-label="Đến Trung tâm Đồng ý"
          fullWidth
          onClick={() => navigate(consentCenterPath)}
          sx={{
            bgcolor: '#2B6CB0',
            color: '#FFFFFF',
            fontWeight: 700,
            '&:hover': { bgcolor: '#2558a0' },
          }}
          variant="contained"
        >
          Đến Trung tâm Đồng ý
        </Button>
        <Button
          aria-label="Quay lại"
          fullWidth
          onClick={() => navigate(-1)}
          variant="outlined"
        >
          Quay lại
        </Button>
      </Box>
    </Box>
  )
}
