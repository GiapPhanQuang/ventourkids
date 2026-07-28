import { useState } from 'react'
import {
  Alert,
  Box,
  Button,
  Chip,
  CircularProgress,
  Collapse,
  Paper,
  Stack,
  Typography,
} from '@mui/material'
import AddLinkOutlinedIcon from '@mui/icons-material/AddLinkOutlined'
import EventOutlinedIcon from '@mui/icons-material/EventOutlined'
import PhoneIphoneOutlinedIcon from '@mui/icons-material/PhoneIphoneOutlined'
import SchoolOutlinedIcon from '@mui/icons-material/SchoolOutlined'
import MapOutlinedIcon from '@mui/icons-material/MapOutlined'

import { getPendingTourPackage } from '../../api/parentDashboardApi'
import TourRouteMapDialog from './TourRouteMapDialog'

function formatDate(value) {
  if (!value) return '-'
  return new Intl.DateTimeFormat('vi-VN').format(new Date(value))
}

function PendingTripLinkSection({
  activities = [],
  linkedChildrenCount = 0,
  loading = false,
  error = '',
  selectedActivityKey = '',
  linkingId = '',
  onSelectActivity,
  onOpenStudentLink,
}) {
  const [routeDialog, setRouteDialog] = useState({ open: false, tour: null, loading: false, error: '' })

  const openRoute = async (activity) => {
    setRouteDialog({ open: true, tour: null, loading: true, error: '' })
    try {
      const tour = await getPendingTourPackage(activity.operationPlanId)
      setRouteDialog({ open: true, tour, loading: false, error: '' })
    } catch (requestError) {
      setRouteDialog({
        open: true,
        tour: null,
        loading: false,
        error: requestError.message || 'Không thể tải điểm đến và lộ trình tour.',
      })
    }
  }

  if (loading) {
    return (
      <Paper elevation={0} sx={{ p: 3, mb: 3, borderRadius: 3, border: '1px solid', borderColor: 'divider' }}>
        <Stack direction="row" spacing={1.5} sx={{ alignItems: 'center' }}>
          <CircularProgress size={20} />
          <Typography color="text.secondary" sx={{ fontWeight: 700 }}>
            Đang kiểm tra hoạt động trải nghiệm chờ liên kết...
          </Typography>
        </Stack>
      </Paper>
    )
  }

  if (error) {
    return (
      <Alert severity="warning" sx={{ mb: 3, borderRadius: 3 }}>
        {error}
      </Alert>
    )
  }

  if (activities.length === 0 && linkedChildrenCount > 0) {
    return null
  }

  return (
    <Box sx={{ mb: 4 }}>
      <Stack direction={{ xs: 'column', sm: 'row' }} spacing={1} sx={{ justifyContent: 'space-between', mb: 1.75 }}>
        <Box>
          <Typography variant="h6" sx={{ fontWeight: 800 }}>
            Hoạt động trải nghiệm đang chờ phụ huynh liên kết với học sinh
          </Typography>
          <Typography variant="body2" color="text.secondary">
            Các hoạt động dưới đây có roster chứa số điện thoại của tài khoản hiện tại. Chọn một hoạt động để liên kết đúng học sinh bằng mã định danh hoặc thông tin fallback.
          </Typography>
        </Box>
        {activities.length > 0 && (
          <Chip
            color="warning"
            variant="outlined"
            label={`${activities.length} hoạt động chờ`}
            sx={{ fontWeight: 700, alignSelf: { xs: 'flex-start', sm: 'center' } }}
          />
        )}
      </Stack>

      {activities.length === 0 ? (
        <Alert severity="info" sx={{ borderRadius: 3 }}>
          Chưa có hoạt động trải nghiệm nào chờ liên kết theo số điện thoại trong hồ sơ phụ huynh.
        </Alert>
      ) : (
        <Stack spacing={2}>
          {activities.map((activity) => {
            const key = activity.activityLinkKey
            const selected = selectedActivityKey === key
            const isLinking = linkingId === key

            return (
              <Paper
                key={key}
                elevation={0}
                onClick={() => onSelectActivity(activity)}
                sx={{
                  p: 2.5,
                  borderRadius: 2,
                  border: '1px solid',
                  borderColor: selected ? 'primary.main' : 'divider',
                  cursor: 'pointer',
                  bgcolor: selected ? 'action.hover' : 'background.paper',
                }}
              >
                <Stack direction={{ xs: 'column', md: 'row' }} spacing={2} sx={{ justifyContent: 'space-between' }}>
                  <Box sx={{ minWidth: 0 }}>
                    <Stack direction="row" spacing={1} sx={{ alignItems: 'center', mb: 0.75, flexWrap: 'wrap' }}>
                      <Typography variant="subtitle1" sx={{ fontWeight: 800 }}>
                        {activity.tourName || 'Hoạt động trải nghiệm'}
                      </Typography>
                      <Chip size="small" label="Chờ liên kết" color="warning" variant="outlined" />
                    </Stack>

                    <Stack direction={{ xs: 'column', sm: 'row' }} spacing={1.5} sx={{ color: 'text.secondary' }}>
                      <Stack direction="row" spacing={0.5} sx={{ alignItems: 'center' }}>
                        <SchoolOutlinedIcon sx={{ fontSize: 16 }} />
                        <Typography variant="body2">{activity.schoolName || 'Trường'}</Typography>
                      </Stack>
                      <Stack direction="row" spacing={0.5} sx={{ alignItems: 'center' }}>
                        <EventOutlinedIcon sx={{ fontSize: 16 }} />
                        <Typography variant="body2">{formatDate(activity.tourDate)}</Typography>
                      </Stack>
                      <Stack direction="row" spacing={0.5} sx={{ alignItems: 'center' }}>
                        <PhoneIphoneOutlinedIcon sx={{ fontSize: 16 }} />
                        <Typography variant="body2">{activity.parentPhoneMasked || 'SĐT trong roster'}</Typography>
                      </Stack>
                    </Stack>
                  </Box>
                </Stack>

                <Collapse in={selected} unmountOnExit>
                  <Box
                    sx={{
                      mt: 2,
                      pt: 2,
                      borderTop: '1px solid',
                      borderColor: 'divider',
                    }}
                  >
                    <Stack direction={{ xs: 'column', sm: 'row' }} spacing={1.5} sx={{ alignItems: { xs: 'stretch', sm: 'center' }, justifyContent: 'space-between' }}>
                      <Typography variant="body2" color="text.secondary">
                        Liên kết học sinh trong hoạt động này bằng mã định danh hoặc fallback. OTP chỉ được gửi sau khi thông tin học sinh khớp roster.
                      </Typography>
                      <Stack direction={{ xs: 'column', sm: 'row' }} spacing={1} sx={{ flexShrink: 0 }}>
                        <Button
                          variant="outlined"
                          startIcon={<MapOutlinedIcon />}
                          onClick={(event) => {
                            event.stopPropagation()
                            openRoute(activity)
                          }}
                          sx={{ borderRadius: 2, textTransform: 'none', fontWeight: 700 }}
                        >
                          Xem điểm đến
                        </Button>
                        <Button
                          variant="contained"
                          startIcon={isLinking ? <CircularProgress size={16} color="inherit" /> : <AddLinkOutlinedIcon />}
                          disabled={isLinking}
                          onClick={(event) => {
                            event.stopPropagation()
                            onOpenStudentLink(activity)
                          }}
                          sx={{ borderRadius: 2, textTransform: 'none', fontWeight: 700 }}
                        >
                          {isLinking ? 'Đang gửi OTP...' : 'Liên kết học sinh'}
                        </Button>
                      </Stack>
                    </Stack>
                  </Box>
                </Collapse>
              </Paper>
            )
          })}
        </Stack>
      )}
      <TourRouteMapDialog
        open={routeDialog.open}
        tour={routeDialog.tour}
        loading={routeDialog.loading}
        error={routeDialog.error}
        onClose={() => setRouteDialog({ open: false, tour: null, loading: false, error: '' })}
      />
    </Box>
  )
}

export default PendingTripLinkSection
