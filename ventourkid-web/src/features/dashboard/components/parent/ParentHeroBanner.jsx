import {
  Box,
  Button,
  Chip,
  Grid,
  Stack,
  Typography,
} from '@mui/material'
import AddLinkOutlinedIcon from '@mui/icons-material/AddLinkOutlined'
import VerifiedUserOutlinedIcon from '@mui/icons-material/VerifiedUserOutlined'
import ChildCareOutlinedIcon from '@mui/icons-material/ChildCareOutlined'
import DirectionsBusOutlinedIcon from '@mui/icons-material/DirectionsBusOutlined'
import PhotoLibraryOutlinedIcon from '@mui/icons-material/PhotoLibraryOutlined'

function StatPill({ icon: Icon, label, value, color }) {
  return (
    <Box
      sx={{
        px: 2.5,
        py: 1.5,
        borderRadius: 3,
        bgcolor: 'rgba(255, 255, 255, 0.16)',
        backdropFilter: 'blur(10px)',
        border: '1px solid rgba(255, 255, 255, 0.25)',
        display: 'flex',
        alignItems: 'center',
        gap: 1.5,
      }}
    >
      <Box
        sx={{
          width: 38,
          height: 38,
          borderRadius: 2,
          display: 'flex',
          alignItems: 'center',
          justifyContent: 'center',
          bgcolor: 'rgba(255, 255, 255, 0.22)',
          color: color || '#fff',
        }}
      >
        <Icon fontSize="small" />
      </Box>
      <Box>
        <Typography variant="caption" sx={{ color: 'rgba(255,255,255,0.85)', display: 'block', fontWeight: 600 }}>
          {label}
        </Typography>
        <Typography variant="h6" sx={{ color: '#fff', fontWeight: 800, lineHeight: 1.1 }}>
          {value}
        </Typography>
      </Box>
    </Box>
  )
}

function ParentHeroBanner({
  userName = 'Phụ huynh',
  childrenCount = 0,
  activeToursCount = 0,
  totalMediaCount = 0,
  onOpenLinkModal,
  checkingProfile = false,
}) {
  return (
    <Box
      sx={{
        position: 'relative',
        overflow: 'hidden',
        borderRadius: 4,
        p: { xs: 3, md: 4 },
        mb: 4,
        background: 'linear-gradient(135deg, #1E293B 0%, #0F172A 50%, #1E3A8A 100%)',
        color: '#fff',
        boxShadow: '0 20px 40px -15px rgba(15, 23, 42, 0.35)',
        border: '1px solid rgba(255, 255, 255, 0.12)',
      }}
    >
      <Stack
        direction={{ xs: 'column', md: 'row' }}
        justifyContent="space-between"
        alignItems={{ xs: 'flex-start', md: 'center' }}
        spacing={3}
        sx={{ position: 'relative', zIndex: 1 }}
      >
        <Box sx={{ maxWidth: 640 }}>
          <Stack direction="row" spacing={1} alignItems="center" sx={{ mb: 1.5 }}>
            <Chip
              icon={<VerifiedUserOutlinedIcon sx={{ color: '#34D399 !important', fontSize: 16 }} />}
              label="Hệ thống AI giám sát an toàn VentourKids"
              size="small"
              sx={{
                bgcolor: 'rgba(16, 185, 129, 0.18)',
                color: '#6EE7B7',
                fontWeight: 700,
                border: '1px solid rgba(16, 185, 129, 0.35)',
              }}
            />
          </Stack>

          <Typography
            variant="h3"
            sx={{
              fontWeight: 900,
              fontSize: { xs: '1.75rem', sm: '2.25rem' },
              mb: 1,
            }}
          >
            Xin chào, {userName}
          </Typography>

          <Typography
            variant="body1"
            sx={{
              color: 'rgba(255, 255, 255, 0.8)',
              lineHeight: 1.6,
              fontSize: '0.95rem',
            }}
          >
            Đồng hành cùng hành trình của con. Cập nhật trạng thái chuyến đi, điểm danh Face ID an toàn và xem hình ảnh đã được duyệt.
          </Typography>
        </Box>

        <Box sx={{ alignSelf: { xs: 'stretch', md: 'center' } }}>
          <Button
            variant="contained"
            size="large"
            startIcon={<AddLinkOutlinedIcon />}
            onClick={onOpenLinkModal}
            disabled={checkingProfile}
            sx={{
              bgcolor: '#3B82F6',
              color: '#fff',
              fontWeight: 700,
              px: 3,
              py: 1.4,
              borderRadius: 2.5,
              textTransform: 'none',
              boxShadow: '0 10px 25px -5px rgba(59, 130, 246, 0.5)',
              whiteSpace: 'nowrap',
              width: { xs: '100%', md: 'auto' },
              '&:hover': {
                bgcolor: '#2563EB',
                boxShadow: '0 12px 28px -4px rgba(59, 130, 246, 0.65)',
              },
            }}
          >
            {checkingProfile ? 'Đang kiểm tra hồ sơ...' : 'Liên kết học sinh'}
          </Button>
        </Box>
      </Stack>

      <Grid container spacing={2} sx={{ mt: 3, position: 'relative', zIndex: 1 }}>
        <Grid item xs={12} sm={4}>
          <StatPill
            icon={ChildCareOutlinedIcon}
            label="Học sinh đã liên kết"
            value={`${childrenCount} hồ sơ`}
            color="#60A5FA"
          />
        </Grid>
        <Grid item xs={12} sm={4}>
          <StatPill
            icon={DirectionsBusOutlinedIcon}
            label="Chuyến đi đang theo dõi"
            value={`${activeToursCount} chuyến`}
            color="#34D399"
          />
        </Grid>
        <Grid item xs={12} sm={4}>
          <StatPill
            icon={PhotoLibraryOutlinedIcon}
            label="Khoảnh khắc được duyệt"
            value={`${totalMediaCount} hình ảnh`}
            color="#F472B6"
          />
        </Grid>
      </Grid>
    </Box>
  )
}

export default ParentHeroBanner
