import {
  Avatar,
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
import ChildCareOutlinedIcon from '@mui/icons-material/ChildCareOutlined'
import FaceOutlinedIcon from '@mui/icons-material/FaceOutlined'
import CheckCircleOutlinedIcon from '@mui/icons-material/CheckCircleOutlined'
import SchoolOutlinedIcon from '@mui/icons-material/SchoolOutlined'
import DirectionsBusOutlinedIcon from '@mui/icons-material/DirectionsBusOutlined'
import ArrowForwardOutlinedIcon from '@mui/icons-material/ArrowForwardOutlined'
import { useNavigate } from 'react-router-dom'

import { tripLinkStatusLabel } from '../../../dashboard/utils/parentLinking'
import { displayPersonName } from '../../../roster/constants'

function ChildMiniCard({ child }) {
  const isEnrolled = child.faceEnrollment?.status === 'ENROLLED'
  const childName = displayPersonName(child.fullName, child.displayName, 'Học sinh')
  const schoolName = child.schoolName || 'Trường đối tác VentourKids'
  const className = child.className || child.grade || 'Lớp chưa xếp'

  return (
    <Paper
      elevation={0}
      sx={{
        p: 2.5,
        borderRadius: 3,
        border: '1px solid',
        borderColor: 'divider',
        bgcolor: 'background.paper',
        transition: 'all 0.25s ease',
        '&:hover': {
          borderColor: 'primary.main',
          boxShadow: '0 12px 28px -10px rgba(59, 130, 246, 0.15)',
        },
      }}
    >
      <Stack direction="row" spacing={2} sx={{ alignItems: 'center', mb: 2 }}>
        <Avatar
          src={child.profileImageUrl}
          sx={{
            width: 54,
            height: 54,
            bgcolor: 'primary.light',
            color: 'primary.main',
            fontWeight: 800,
          }}
        >
          {childName.charAt(0)?.toUpperCase() || 'H'}
        </Avatar>

        <Box sx={{ flex: 1, minWidth: 0 }}>
          <Typography variant="subtitle1" noWrap sx={{ fontWeight: 800 }}>
            {childName}
          </Typography>
          <Stack direction="row" spacing={0.5} sx={{ alignItems: 'center', color: 'text.secondary', mt: 0.25 }}>
            <SchoolOutlinedIcon sx={{ fontSize: 14 }} />
            <Typography variant="caption" noWrap>
              {schoolName} - {className}
            </Typography>
          </Stack>
          <Stack direction="row" spacing={0.5} sx={{ alignItems: 'center', color: 'primary.main', mt: 0.5 }}>
            <DirectionsBusOutlinedIcon sx={{ fontSize: 14 }} />
            <Typography variant="caption" noWrap sx={{ fontWeight: 700 }}>
              {child.tourName || 'Chuyến tham quan'}
            </Typography>
          </Stack>
        </Box>
      </Stack>

      <Stack direction="row" sx={{ flexWrap: 'wrap', gap: 1 }}>
        <Chip
          icon={
            isEnrolled ? (
              <CheckCircleOutlinedIcon style={{ fontSize: 14 }} />
            ) : (
              <FaceOutlinedIcon style={{ fontSize: 14 }} />
            )
          }
          label={isEnrolled ? 'Face ID sẵn sàng' : 'Chưa đăng ký Face ID'}
          size="small"
          color={isEnrolled ? 'success' : 'warning'}
          sx={{ fontWeight: 700, fontSize: '0.72rem' }}
        />

        <Chip
          label={tripLinkStatusLabel(child.tripLinkStatus)}
          size="small"
          variant="outlined"
          sx={{ fontWeight: 700, fontSize: '0.72rem', color: 'primary.main', borderColor: 'primary.main' }}
        />
      </Stack>
    </Paper>
  )
}

function ParentConnectedChildrenCard({ childrenList = [], loading = false }) {
  const navigate = useNavigate()

  return (
    <Card elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 4 }}>
      <CardContent sx={{ p: { xs: 3, md: 4 } }}>
        <Stack
          direction={{ xs: 'column', sm: 'row' }}
          spacing={2}
          sx={{ alignItems: { xs: 'flex-start', sm: 'center' }, justifyContent: 'space-between', mb: 3 }}
        >
          <Stack direction="row" spacing={1.5} sx={{ alignItems: 'center' }}>
            <Box
              sx={{
                width: 44,
                height: 44,
                borderRadius: 2,
                bgcolor: 'rgba(16, 185, 129, 0.1)',
                color: 'success.main',
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'center',
              }}
            >
              <ChildCareOutlinedIcon />
            </Box>
            <Box>
              <Typography variant="h6" sx={{ fontWeight: 800 }}>
                Học sinh đã liên kết ({childrenList.length})
              </Typography>
              <Typography variant="body2" color="text.secondary">
                Các chuyến đã xác thực OTP qua email phụ huynh đã đăng ký.
              </Typography>
            </Box>
          </Stack>

          <Button
            variant="outlined"
            onClick={() => navigate('/dashboard')}
            endIcon={<ArrowForwardOutlinedIcon />}
            sx={{
              borderRadius: 2,
              fontWeight: 700,
              textTransform: 'none',
              px: 2.5,
            }}
          >
            Vào bảng điều khiển chuyến đi
          </Button>
        </Stack>

        {loading ? (
          <Box sx={{ py: 6, textAlign: 'center' }}>
            <CircularProgress size={36} />
          </Box>
        ) : childrenList.length === 0 ? (
          <Box
            sx={{
              py: 6,
              px: 3,
              textAlign: 'center',
              bgcolor: 'grey.50',
              borderRadius: 3,
              border: '1px dashed',
              borderColor: 'divider',
            }}
          >
            <ChildCareOutlinedIcon sx={{ fontSize: 52, color: 'grey.400', mb: 1.5 }} />
            <Typography variant="subtitle1" gutterBottom sx={{ fontWeight: 800 }}>
              Chưa có chuyến học sinh nào được liên kết
            </Typography>
            <Typography variant="body2" color="text.secondary" sx={{ maxWidth: 460, mx: 'auto', mb: 3 }}>
              Cập nhật số điện thoại trong hồ sơ, sau đó vào bảng điều khiển để hệ thống tìm danh sách phù hợp và gửi mã xác thực.
            </Typography>
            <Button
              variant="contained"
              onClick={() => navigate('/dashboard')}
              sx={{ borderRadius: 2, fontWeight: 800, px: 3.5 }}
            >
              Đến trang liên kết học sinh
            </Button>
          </Box>
        ) : (
          <Grid container spacing={2.5}>
            {childrenList.map((child, index) => (
              <Grid item xs={12} sm={6} md={6} key={child.childLinkKey || `child-${index}`}>
                <ChildMiniCard child={child} />
              </Grid>
            ))}
          </Grid>
        )}
      </CardContent>
    </Card>
  )
}

export default ParentConnectedChildrenCard
