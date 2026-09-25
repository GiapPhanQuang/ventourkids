import {
  Avatar,
  Box,
  Button,
  Chip,
  Paper,
  Stack,
  Typography,
} from '@mui/material'
import AddIcon from '@mui/icons-material/Add'
import FaceOutlinedIcon from '@mui/icons-material/FaceOutlined'
import FaceRetouchingNaturalOutlinedIcon from '@mui/icons-material/FaceRetouchingNaturalOutlined'
import SchoolOutlinedIcon from '@mui/icons-material/SchoolOutlined'
import CheckCircleOutlinedIcon from '@mui/icons-material/CheckCircleOutlined'

import { viewableMediaUrl } from '../../../../shared/utils/mediaUrl'
import { tripLinkStatusLabel } from '../../utils/parentLinking'
import { displayPersonName } from '../../../roster/constants'

function ChildCard({ child, isSelected, onSelect }) {
  const faceStatus = child.faceEnrollment?.status || 'NOT_ENROLLED'
  const isEnrolled = ['ENROLLED', 'ACTIVE'].includes(faceStatus)
  const isPending = faceStatus === 'ENROLLING'
  const needsRecapture = ['NEEDS_RECAPTURE', 'FAILED'].includes(faceStatus)
  const faceStatusLabel = isEnrolled
    ? 'Face ID sẵn sàng'
    : isPending
      ? 'Đang xử lý Face ID'
      : 'Chưa đăng ký Face ID'
  const childName = displayPersonName(child.fullName, child.displayName, 'Học sinh')

  const displayedFaceStatusLabel = needsRecapture ? 'Cần chụp lại Face ID' : faceStatusLabel
  const profileImageUrl = viewableMediaUrl(child.profileImageUrl)

  return (
    <Paper
      component="button"
      onClick={() => onSelect(child.childLinkKey)}
      elevation={isSelected ? 6 : 0}
      sx={{
        textAlign: 'left',
        minWidth: { xs: 260, sm: 300 },
        maxWidth: 340,
        flex: '0 0 auto',
        p: 2.25,
        borderRadius: 3,
        border: '2px solid',
        borderColor: isSelected ? 'primary.main' : 'divider',
        bgcolor: isSelected ? 'rgba(59, 130, 246, 0.04)' : 'background.paper',
        cursor: 'pointer',
      }}
    >
      <Stack direction="row" spacing={1.75} sx={{ alignItems: 'center' }}>
        <Avatar
          alt={childName}
          src={profileImageUrl || undefined}
          sx={{
            width: 56,
            height: 56,
            border: '2px solid',
            borderColor: isSelected ? 'primary.main' : 'grey.200',
            bgcolor: isSelected ? 'primary.main' : 'grey.300',
            fontWeight: 800,
            fontSize: '1.25rem',
          }}
        >
          {childName.charAt(0) || '?'}
        </Avatar>

        <Box sx={{ minWidth: 0, flex: 1 }}>
          <Typography variant="subtitle1" noWrap sx={{ fontWeight: 800, color: 'text.primary' }}>
            {childName}
          </Typography>

          <Stack direction="row" spacing={0.5} sx={{ alignItems: 'center', color: 'text.secondary', my: 0.3 }}>
            <SchoolOutlinedIcon sx={{ fontSize: 14 }} />
            <Typography variant="caption" noWrap>
              {child.className || child.grade || 'Học sinh'} - {child.schoolName || 'Trường'}
            </Typography>
          </Stack>

          <Typography variant="caption" sx={{ display: 'block', fontWeight: 600, color: 'primary.main' }}>
            {child.tourName || 'Chuyến tham quan'}
          </Typography>
        </Box>
      </Stack>

      <Stack direction="row" spacing={1} sx={{ alignItems: 'center', mt: 2, pt: 1.5, borderTop: '1px dashed', borderColor: 'divider' }}>
        <Chip
          icon={isEnrolled ? <CheckCircleOutlinedIcon style={{ fontSize: 13 }} /> : <FaceOutlinedIcon style={{ fontSize: 13 }} />}
          label={displayedFaceStatusLabel}
          size="small"
          color={isEnrolled ? 'success' : needsRecapture ? 'error' : 'warning'}
          variant={isEnrolled ? 'filled' : 'outlined'}
          sx={{ fontWeight: 700, fontSize: '0.7rem', height: 22 }}
        />
        <Chip
          label={tripLinkStatusLabel(child.tripLinkStatus)}
          size="small"
          color="primary"
          variant="outlined"
          sx={{ fontWeight: 700, fontSize: '0.68rem', height: 22 }}
        />
      </Stack>
    </Paper>
  )
}

function ChildSelectorBar({
  children = [],
  selectedChildKey,
  onSelect,
  onOpenLinkModal,
  onOpenFaceEnrollment,
  checkingProfile = false,
}) {
  const selectedChild = children.find((child) => child.childLinkKey === selectedChildKey)
  const selectedFaceStatus = selectedChild?.faceEnrollment?.status || 'NOT_ENROLLED'
  const selectedChildHasFaceImage = ['ENROLLED', 'ACTIVE', 'ENROLLING', 'NEEDS_RECAPTURE', 'FAILED'].includes(selectedFaceStatus)
  const faceActionLabel = selectedChildHasFaceImage ? 'Cập nhật khuôn mặt' : 'Đăng ký khuôn mặt'
  const selectedChildName = displayPersonName(selectedChild?.fullName, selectedChild?.displayName, 'học sinh')

  return (
    <Box sx={{ mb: 4 }}>
      <Stack direction={{ xs: 'column', md: 'row' }} spacing={1.5} sx={{ alignItems: { xs: 'stretch', md: 'center' }, justifyContent: 'space-between', mb: 1.75 }}>
        <Typography variant="h6" sx={{ fontWeight: 800, color: 'text.primary' }}>
          Học sinh đã liên kết ({children.length})
        </Typography>
        <Stack direction={{ xs: 'column', sm: 'row' }} spacing={1} sx={{ alignItems: { xs: 'stretch', sm: 'center' } }}>
          <Button
            variant="contained"
            startIcon={<FaceRetouchingNaturalOutlinedIcon />}
            onClick={onOpenFaceEnrollment}
            disabled={!selectedChildKey}
            sx={{
              fontWeight: 800,
              textTransform: 'none',
              borderRadius: 2,
              whiteSpace: 'normal',
            }}
          >
            {faceActionLabel} cho {selectedChildName}
          </Button>
          <Button
            variant="outlined"
            size="small"
            startIcon={<AddIcon />}
            onClick={onOpenLinkModal}
            disabled={checkingProfile}
            sx={{
              fontWeight: 700,
              textTransform: 'none',
              borderRadius: 2,
              flexShrink: 0,
            }}
          >
            {checkingProfile ? 'Đang kiểm tra...' : 'Thêm học sinh'}
          </Button>
        </Stack>
      </Stack>

      <Box
        sx={{
          display: 'flex',
          gap: 2,
          overflowX: 'auto',
          pb: 1.5,
          pt: 0.5,
          px: 0.5,
          scrollBehavior: 'smooth',
        }}
      >
        {children.map((child) => (
          <ChildCard
            key={child.childLinkKey}
            child={child}
            isSelected={selectedChildKey === child.childLinkKey}
            onSelect={onSelect}
          />
        ))}

        <Paper
          component="button"
          onClick={onOpenLinkModal}
          disabled={checkingProfile}
          elevation={0}
          sx={{
            minWidth: 200,
            flex: '0 0 auto',
            border: '2px dashed',
            borderColor: 'divider',
            borderRadius: 3,
            p: 2.5,
            display: 'flex',
            flexDirection: 'column',
            alignItems: 'center',
            justifyContent: 'center',
            cursor: checkingProfile ? 'wait' : 'pointer',
            bgcolor: 'background.default',
          }}
        >
          <Avatar sx={{ bgcolor: 'primary.50', color: 'primary.main', mb: 1, width: 44, height: 44 }}>
            <AddIcon />
          </Avatar>
          <Typography variant="subtitle2" color="primary.main" sx={{ fontWeight: 700 }}>
            Liên kết học sinh
          </Typography>
          <Typography variant="caption" color="text.secondary" align="center">
            Theo dõi các chuyến đủ điều kiện
          </Typography>
        </Paper>
      </Box>
    </Box>
  )
}

export default ChildSelectorBar
