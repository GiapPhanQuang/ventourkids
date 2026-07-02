import {
  Box,
  Button,
  Card,
  CardContent,
  Chip,
  Grid,
  List,
  ListItem,
  ListItemIcon,
  ListItemText,
  Paper,
  Stack,
  Typography,
} from '@mui/material'
import MapOutlinedIcon from '@mui/icons-material/MapOutlined'
import VideocamOutlinedIcon from '@mui/icons-material/VideocamOutlined'
import AutoAwesomeOutlinedIcon from '@mui/icons-material/AutoAwesomeOutlined'
import DirectionsBusOutlinedIcon from '@mui/icons-material/DirectionsBusOutlined'
import CheckCircleOutlinedIcon from '@mui/icons-material/CheckCircleOutlined'
import WarningAmberOutlinedIcon from '@mui/icons-material/WarningAmberOutlined'
import LocationOnOutlinedIcon from '@mui/icons-material/LocationOnOutlined'
import { useNavigate } from 'react-router-dom'
import { useAuthStore } from '../../auth/store/authStore'

const _previewData = {
  updatedLabel: 'Đã cập nhật 2 phút trước',
  currentJourney: {
    name: 'Xe đưa đón học sinh #402',
    statusLabel: 'Đang di chuyển',
    remainingDistance: '6,8 km',
    estimatedArrival: '15:45',
    punctualityLabel: 'Hiện đang đúng giờ',
  },
  quickActions: [
    {
      id: 'tracking',
      label: 'Bản đồ theo dõi',
      icon: MapOutlinedIcon,
      color: '#2B6CB0',
      tint: '#EBF8FF',
      path: '/tracking',
    },
    {
      id: 'livestream',
      label: 'Xem trực tiếp',
      icon: VideocamOutlinedIcon,
      color: '#E53E3E',
      tint: '#FFF5F5',
      path: '/operations/live',
    },
    {
      id: 'assistant',
      label: 'Trợ lý Ventour',
      icon: AutoAwesomeOutlinedIcon,
      color: '#D69E2E',
      tint: '#FFFFF0',
      path: null,
    },
  ],
  recentAlerts: [
    {
      kind: 'confirmed',
      title: 'Đã xác nhận đón trẻ',
      timeLabel: '08:02',
      icon: CheckCircleOutlinedIcon,
      color: 'success.main',
    },
    {
      kind: 'warning',
      title: 'Lệch khỏi lộ trình',
      timeLabel: '08:15',
      icon: WarningAmberOutlinedIcon,
      color: 'warning.main',
    },
    {
      kind: 'location',
      title: 'Đã qua điểm kiểm tra',
      timeLabel: '09:30',
      icon: LocationOnOutlinedIcon,
      color: 'info.main',
    },
  ],
}

function SectionHeader({ title, action }) {
  return (
    <Stack direction="row" alignItems="center" justifyContent="space-between" spacing={2} sx={{ mb: 2 }}>
      <Typography variant="h6">{title}</Typography>
      {action}
    </Stack>
  )
}

function ParentDashboardPage() {
  const user = useAuthStore((state) => state.user)
  const navigate = useNavigate()
  const data = _previewData

  return (
    <Box sx={{ p: 3, maxWidth: 1200, mx: 'auto' }}>
      {/* Header */}
      <Stack direction="row" justifyContent="space-between" alignItems="flex-end" mb={4}>
        <Box>
          <Typography variant="h4" fontWeight="bold" gutterBottom>
            Xin chào, {user?.fullName || 'Phụ huynh'}
          </Typography>
          <Typography color="text.secondary">
            Theo dõi hành trình và các thông báo mới nhất của con bạn.
          </Typography>
        </Box>
        <Typography variant="body2" color="text.secondary">
          {data.updatedLabel}
        </Typography>
      </Stack>

      <Grid container spacing={4}>
        {/* Left Column: Current Journey & Quick Actions */}
        <Grid item xs={12} md={8}>
          <SectionHeader title="Hành trình hiện tại" />
          <Card
            elevation={0}
            sx={{
              border: '1px solid',
              borderColor: 'divider',
              borderRadius: 3,
              mb: 4,
              overflow: 'hidden',
              background: 'linear-gradient(to right bottom, #F7FAFC, #EDF2F7)',
            }}
          >
            <CardContent sx={{ p: 3 }}>
              <Stack direction="row" spacing={2} alignItems="center" mb={2}>
                <Box sx={{ p: 1.5, borderRadius: 2, bgcolor: '#2B6CB0', color: 'white' }}>
                  <DirectionsBusOutlinedIcon />
                </Box>
                <Box flex={1}>
                  <Typography variant="h6" fontWeight="bold" color="#2C5282">
                    {data.currentJourney.name}
                  </Typography>
                  <Typography variant="body2" color="text.secondary" fontWeight="medium">
                    {data.currentJourney.statusLabel}
                  </Typography>
                </Box>
                <Chip label={data.currentJourney.punctualityLabel} color="success" size="small" sx={{ fontWeight: 'bold' }} />
              </Stack>
              <Grid container spacing={2} sx={{ mt: 1 }}>
                <Grid item xs={6}>
                  <Paper elevation={0} sx={{ p: 2, bgcolor: 'white', borderRadius: 2 }}>
                    <Typography variant="caption" color="text.secondary" display="block">
                      Quãng đường còn lại
                    </Typography>
                    <Typography variant="h6" fontWeight="bold" color="#2D3748">
                      {data.currentJourney.remainingDistance}
                    </Typography>
                  </Paper>
                </Grid>
                <Grid item xs={6}>
                  <Paper elevation={0} sx={{ p: 2, bgcolor: 'white', borderRadius: 2 }}>
                    <Typography variant="caption" color="text.secondary" display="block">
                      Dự kiến đến
                    </Typography>
                    <Typography variant="h6" fontWeight="bold" color="#2D3748">
                      {data.currentJourney.estimatedArrival}
                    </Typography>
                  </Paper>
                </Grid>
              </Grid>
            </CardContent>
          </Card>


        </Grid>

        {/* Right Column: Recent Alerts */}
        <Grid item xs={12} md={4}>
          <SectionHeader title="Thông báo mới nhất" />
          <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 3 }}>
            <List disablePadding>
              {data.recentAlerts.map((alert, index) => {
                const IconComponent = alert.icon
                return (
                  <ListItem
                    key={index}
                    divider={index < data.recentAlerts.length - 1}
                    sx={{ py: 2, px: 2.5 }}
                  >
                    <ListItemIcon sx={{ minWidth: 40, color: alert.color }}>
                      <IconComponent />
                    </ListItemIcon>
                    <ListItemText
                      primary={alert.title}
                      primaryTypographyProps={{ variant: 'body2', fontWeight: 600, color: '#2D3748' }}
                      secondary={alert.timeLabel}
                      secondaryTypographyProps={{ variant: 'caption', color: 'text.secondary' }}
                    />
                  </ListItem>
                )
              })}
            </List>
            <Box p={2}>
              <Button fullWidth variant="outlined" color="inherit" sx={{ color: 'text.secondary', borderColor: 'divider' }}>
                Xem tất cả thông báo
              </Button>
            </Box>
          </Paper>
        </Grid>
      </Grid>
    </Box>
  )
}

export default ParentDashboardPage
