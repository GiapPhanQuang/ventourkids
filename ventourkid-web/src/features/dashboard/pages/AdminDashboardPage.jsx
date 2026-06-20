import {
  Box,
  Button,
  Chip,
  Grid,
  LinearProgress,
  Paper,
  Stack,
  Typography,
} from '@mui/material'
import ArrowForwardIcon from '@mui/icons-material/ArrowForward'
import BusinessOutlinedIcon from '@mui/icons-material/BusinessOutlined'
import DirectionsBusOutlinedIcon from '@mui/icons-material/DirectionsBusOutlined'
import ErrorOutlineOutlinedIcon from '@mui/icons-material/ErrorOutlineOutlined'
import FactCheckOutlinedIcon from '@mui/icons-material/FactCheckOutlined'
import HistoryOutlinedIcon from '@mui/icons-material/HistoryOutlined'
import PeopleOutlineOutlinedIcon from '@mui/icons-material/PeopleOutlineOutlined'
import SecurityOutlinedIcon from '@mui/icons-material/SecurityOutlined'
import { useNavigate } from 'react-router-dom'

const metrics = [
  { label: 'Trường đang hoạt động', value: 48, helper: '+3 trong tháng này', icon: BusinessOutlinedIcon, color: '#2B6CB0', tint: '#EBF8FF' },
  { label: 'Tour đang vận hành', value: 12, helper: '684 học sinh tham gia', icon: DirectionsBusOutlinedIcon, color: '#2C7A7B', tint: '#E6FFFA' },
  { label: 'Phê duyệt đang chờ', value: 18, helper: '5 yêu cầu ưu tiên cao', icon: FactCheckOutlinedIcon, color: '#C05621', tint: '#FFFAF0' },
  { label: 'Cảnh báo cần chú ý', value: 3, helper: 'Không có sự cố nghiêm trọng', icon: ErrorOutlineOutlinedIcon, color: '#C53030', tint: '#FFF5F5' },
]

const approvals = [
  { id: 'APR-2048', title: 'Phê duyệt tài khoản School Representative', requester: 'Trường THCS Nguyễn Trãi', age: '12 phút trước', priority: 'Cao' },
  { id: 'APR-2047', title: 'Đề nghị điều chỉnh quyền Tour Manager', requester: 'Phòng Điều hành VentourKids', age: '36 phút trước', priority: 'Thường' },
  { id: 'APR-2044', title: 'Yêu cầu xóa dữ liệu theo chính sách', requester: 'Trường Tiểu học Kim Đồng', age: '2 giờ trước', priority: 'Cao' },
]

const auditActivities = [
  { time: '10:25', actor: 'schoolRep.nguyendu', action: 'Nhập roster 45 học sinh', status: 'Thành công' },
  { time: '10:12', actor: 'admin.minh', action: 'Cập nhật quyền School Representative', status: 'Đã ghi log' },
  { time: '09:48', actor: 'tourManager.02', action: 'Phê duyệt operation plan TK-892', status: 'Thành công' },
  { time: '09:20', actor: 'system', action: 'Đồng bộ trạng thái 126 GPS tracker', status: 'Hoàn tất' },
]

const services = [
  { name: 'API & Database', status: 'Ổn định', value: 99 },
  { name: 'Tracking & Notification', status: 'Ổn định', value: 97 },
  { name: 'Face Attendance Worker', status: 'Theo dõi', value: 88 },
]

function MetricCard({ metric }) {
  const Icon = metric.icon
  return (
    <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', p: 2.25 }}>
      <Stack direction="row" justifyContent="space-between" spacing={2}>
        <Box>
          <Typography color="text.secondary" fontWeight={600} variant="body2">{metric.label}</Typography>
          <Typography variant="h4" sx={{ mt: 0.75 }}>{metric.value}</Typography>
        </Box>
        <Box sx={{ bgcolor: metric.tint, color: metric.color, borderRadius: 2, display: 'grid', height: 48, p: 1.25, placeItems: 'center' }}>
          <Icon />
        </Box>
      </Stack>
      <Typography color="text.secondary" variant="caption">{metric.helper}</Typography>
    </Paper>
  )
}

function ApprovalQueue({ onViewAll }) {
  return (
    <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', overflow: 'hidden' }}>
      <Stack direction="row" alignItems="center" justifyContent="space-between" sx={{ p: 2 }}>
        <Stack direction="row" spacing={1} alignItems="center">
          <FactCheckOutlinedIcon color="primary" />
          <Typography variant="h6">Hàng đợi phê duyệt</Typography>
        </Stack>
        <Button endIcon={<ArrowForwardIcon />} onClick={onViewAll} size="small">Xem tất cả</Button>
      </Stack>
      {approvals.map((item, index) => (
        <Box
          key={item.id}
          sx={{
            display: 'grid',
            gridTemplateColumns: { xs: '1fr', md: '1fr auto auto' },
            gap: 1.5,
            alignItems: 'center',
            borderTop: '1px solid',
            borderColor: 'divider',
            p: 2,
            bgcolor: index === 0 ? '#FFFAF0' : 'transparent',
          }}
        >
          <Box>
            <Typography fontWeight={700}>{item.title}</Typography>
            <Typography color="text.secondary" variant="caption">{item.id} • {item.requester} • {item.age}</Typography>
          </Box>
          <Chip color={item.priority === 'Cao' ? 'warning' : 'default'} label={item.priority} size="small" variant="outlined" />
          <Button size="small" variant="outlined">Xem xét</Button>
        </Box>
      ))}
    </Paper>
  )
}

function AuditCard({ onViewAll }) {
  return (
    <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', height: '100%', p: 2.25 }}>
      <Stack direction="row" alignItems="center" justifyContent="space-between">
        <Stack direction="row" spacing={1} alignItems="center">
          <HistoryOutlinedIcon color="primary" />
          <Typography variant="h6">Hoạt động hệ thống</Typography>
        </Stack>
        <Button onClick={onViewAll} size="small">Audit log</Button>
      </Stack>
      <Stack sx={{ mt: 1.25 }}>
        {auditActivities.map((item, index) => (
          <Box key={`${item.time}-${item.actor}`} sx={{ borderBottom: index === auditActivities.length - 1 ? 0 : '1px solid', borderColor: 'divider', py: 1.5 }}>
            <Stack direction="row" justifyContent="space-between" spacing={2}>
              <Typography fontWeight={600} variant="body2">{item.action}</Typography>
              <Chip color="success" label={item.status} size="small" variant="outlined" />
            </Stack>
            <Typography color="text.secondary" variant="caption">{item.time} • {item.actor}</Typography>
          </Box>
        ))}
      </Stack>
    </Paper>
  )
}

function SystemHealthCard() {
  return (
    <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', height: '100%', p: 2.25 }}>
      <Stack direction="row" spacing={1} alignItems="center">
        <SecurityOutlinedIcon color="success" />
        <Typography variant="h6">Tình trạng hệ thống</Typography>
      </Stack>
      <Stack spacing={2.25} sx={{ mt: 2 }}>
        {services.map((service) => (
          <Box key={service.name}>
            <Stack direction="row" justifyContent="space-between" spacing={1} sx={{ mb: 0.75 }}>
              <Typography fontWeight={600} variant="body2">{service.name}</Typography>
              <Typography color={service.value < 90 ? 'warning.main' : 'success.main'} fontWeight={700} variant="caption">{service.status}</Typography>
            </Stack>
            <LinearProgress color={service.value < 90 ? 'warning' : 'success'} value={service.value} variant="determinate" sx={{ borderRadius: 4, height: 7 }} />
          </Box>
        ))}
      </Stack>
    </Paper>
  )
}

function AdminDashboardPage() {
  const navigate = useNavigate()

  return (
    <Stack spacing={3}>
      <Stack alignItems={{ xs: 'flex-start', sm: 'center' }} direction={{ xs: 'column', sm: 'row' }} justifyContent="space-between" spacing={2}>
        <Box>
          <Typography variant="h4">Admin Dashboard</Typography>
          <Typography color="text.secondary" sx={{ mt: 0.5 }}>Tổng quan vận hành, kiểm soát truy cập và trạng thái nền tảng VentourKids.</Typography>
        </Box>
        <Stack direction="row" spacing={1} sx={{ width: { xs: '100%', sm: 'auto' } }}>
          <Button onClick={() => navigate('/management/users')} startIcon={<PeopleOutlineOutlinedIcon />} variant="outlined">Người dùng</Button>
          <Button onClick={() => navigate('/management/approvals')} startIcon={<FactCheckOutlinedIcon />} variant="contained">Phê duyệt</Button>
        </Stack>
      </Stack>

      <Grid container spacing={2}>
        {metrics.map((metric) => (
          <Grid key={metric.label} size={{ xs: 12, sm: 6, lg: 3 }}><MetricCard metric={metric} /></Grid>
        ))}
      </Grid>

      <ApprovalQueue onViewAll={() => navigate('/management/approvals')} />

      <Grid container spacing={2}>
        <Grid size={{ xs: 12, lg: 7 }}><AuditCard onViewAll={() => navigate('/management/audit-logs')} /></Grid>
        <Grid size={{ xs: 12, lg: 5 }}><SystemHealthCard /></Grid>
      </Grid>
    </Stack>
  )
}

export default AdminDashboardPage
