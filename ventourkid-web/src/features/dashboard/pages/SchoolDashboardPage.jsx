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
import AddIcon from '@mui/icons-material/Add'
import ArrowForwardIcon from '@mui/icons-material/ArrowForward'
import AssignmentLateOutlinedIcon from '@mui/icons-material/AssignmentLateOutlined'
import DirectionsBusOutlinedIcon from '@mui/icons-material/DirectionsBusOutlined'
import EventOutlinedIcon from '@mui/icons-material/EventOutlined'
import FactCheckOutlinedIcon from '@mui/icons-material/FactCheckOutlined'
import PersonOffOutlinedIcon from '@mui/icons-material/PersonOffOutlined'
import { useNavigate } from 'react-router-dom'

import { useAuthStore } from '../../auth/store/authStore'

const metrics = [
  {
    label: 'Tour đang diễn ra',
    value: 2,
    helper: '1 tour đang theo dõi trực tiếp',
    color: '#2B6CB0',
    tint: '#EBF8FF',
    icon: DirectionsBusOutlinedIcon,
  },
  {
    label: 'Cần xử lý',
    value: 5,
    helper: '2 việc hết hạn trong 48 giờ',
    color: '#C05621',
    tint: '#FFFAF0',
    icon: AssignmentLateOutlinedIcon,
  },
  {
    label: 'HS chưa hoàn tất hồ sơ',
    value: 12,
    helper: 'Trên tổng số 142 học sinh',
    color: '#C53030',
    tint: '#FFF5F5',
    icon: PersonOffOutlinedIcon,
  },
  {
    label: 'Hạn chót sắp tới',
    value: 3,
    helper: 'Gần nhất vào ngày 18/06',
    color: '#2C7A7B',
    tint: '#E6FFFA',
    icon: EventOutlinedIcon,
  },
]

const actionItems = [
  {
    title: 'Duyệt đề xuất: Bảo tàng Dân tộc học',
    meta: 'Đề xuất PRO-045 • Tour khối 5',
    due: 'Hạn 18/06',
    status: 'Khẩn',
    color: 'warning',
    action: 'Xem đề xuất',
  },
  {
    title: 'Xác nhận danh sách cuối: Tour Trang trại',
    meta: '45 học sinh • Đã cập nhật 2 thay đổi',
    due: 'Hạn 20/06',
    status: 'Chờ xác nhận',
    color: 'info',
    action: 'Xác nhận',
  },
  {
    title: 'Hồ sơ phụ huynh cần duyệt',
    meta: '8 hồ sơ mới • Tour TK-892',
    due: 'Cập nhật 25 phút trước',
    status: '8 hồ sơ',
    color: 'warning',
    action: 'Kiểm tra',
  },
  {
    title: 'Thiếu chấp thuận Face / Media',
    meta: '4 học sinh chưa đủ điều kiện tham gia',
    due: 'Nhắc phụ huynh trước 21/06',
    status: 'Cần bổ sung',
    color: 'error',
    action: 'Xem chi tiết',
  },
]

function SectionHeader({ title, action }) {
  return (
    <Stack direction="row" spacing={2} sx={{ alignItems: 'center', justifyContent: 'space-between' }}>
      <Typography variant="h6">{title}</Typography>
      {action}
    </Stack>
  )
}

function MetricCard({ metric }) {
  const Icon = metric.icon

  return (
    <Paper
      component="button"
      type="button"
      elevation={0}
      sx={{
        width: '100%',
        border: '1px solid',
        borderColor: 'divider',
        bgcolor: 'background.paper',
        p: 2.25,
        textAlign: 'left',
        cursor: 'pointer',
        transition: 'transform 180ms ease, box-shadow 180ms ease',
        '&:hover': { boxShadow: '0 6px 18px rgba(13,27,42,.09)', transform: 'translateY(-2px)' },
        '&:focus-visible': { outline: '3px solid #90CDF4', outlineOffset: 2 },
      }}
    >
      <Stack direction="row" spacing={2} sx={{ justifyContent: 'space-between' }}>
        <Box>
          <Typography color="text.secondary" variant="body2" sx={{ fontWeight: 600 }}>
            {metric.label}
          </Typography>
          <Typography variant="h4" sx={{ mt: 0.75 }}>{metric.value}</Typography>
        </Box>
        <Box sx={{ bgcolor: metric.tint, color: metric.color, borderRadius: 2, p: 1.25, height: 48 }}>
          <Icon />
        </Box>
      </Stack>
      <Typography color="text.secondary" variant="caption">{metric.helper}</Typography>
    </Paper>
  )
}

const tours = [
  {
    id: 'TK-892',
    name: 'Khám phá Bảo tàng Dân tộc học',
    date: '15/06/2026',
    destination: 'Hà Nội',
    students: '42/45',
    status: 'Đang diễn ra',
    statusColor: 'success',
    readiness: 95,
    live: true,
  },
  {
    id: 'TK-910',
    name: 'Một ngày làm nông dân',
    date: '24/06/2026',
    destination: 'Ba Vì',
    students: '45/45',
    status: 'Đang chuẩn bị',
    statusColor: 'info',
    readiness: 82,
  },
  {
    id: 'TK-926',
    name: 'Trải nghiệm khoa học VNSC',
    date: '02/07/2026',
    destination: 'Hòa Lạc',
    students: '38/40',
    status: 'Chờ hồ sơ',
    statusColor: 'warning',
    readiness: 64,
  },
]

const activities = [
  { time: '10:30', title: 'Đã nhập danh sách Tour Trang trại', meta: '45 học sinh • bởi cô Minh Thư' },
  { time: '10:15', title: 'Phụ huynh Nguyễn Văn An đã nộp hồ sơ', meta: 'Học sinh Nguyễn Gia Bảo • Lớp 5A' },
  { time: '09:45', title: 'Đề xuất vận chuyển đã được cập nhật', meta: 'Tour TK-910 • bởi VentourKids' },
  { time: 'Hôm qua', title: 'Nhận đề xuất thương mại PRO-045', meta: 'Đang chờ nhà trường xem xét' },
]

const readinessItems = [
  { label: 'Hồ sơ bắt buộc', value: 92, detail: '131/142 hoàn tất', color: 'success' },
  { label: 'Điểm danh khuôn mặt', value: 86, detail: '122 granted • 8 paper', color: 'info' },
  { label: 'Media / Live Stream', value: 79, detail: '112 granted • 18 pending', color: 'warning' },
  { label: 'Selected Tracker', value: 100, detail: '12 granted • 130 N/A', color: 'secondary' },
]

function ActionList() {
  return (
    <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', overflow: 'hidden' }}>
      {actionItems.map((item, index) => (
        <Box
          key={item.title}
          sx={{
            display: 'grid',
            gridTemplateColumns: { xs: '1fr', md: 'minmax(0, 1fr) auto auto' },
            gap: { xs: 1.25, md: 2 },
            alignItems: 'center',
            p: 2,
            borderBottom: index === actionItems.length - 1 ? 0 : '1px solid',
            borderColor: 'divider',
            '&:hover': { bgcolor: '#F7FAFC' },
          }}
        >
          <Box>
            <Stack direction="row" spacing={1} useFlexGap sx={{ alignItems: 'center', flexWrap: 'wrap' }}>
              <Typography sx={{ fontWeight: 700 }}>{item.title}</Typography>
              <Chip color={item.color} label={item.status} size="small" variant="outlined" />
            </Stack>
            <Typography color="text.secondary" variant="body2" sx={{ mt: 0.5 }}>{item.meta}</Typography>
          </Box>
          <Typography color="text.secondary" variant="caption" sx={{ whiteSpace: 'nowrap' }}>
            {item.due}
          </Typography>
          <Button endIcon={<ArrowForwardIcon />} size="small" sx={{ justifySelf: { xs: 'start', md: 'end' } }}>
            {item.action}
          </Button>
        </Box>
      ))}
    </Paper>
  )
}

function TourList() {
  return (
    <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', overflow: 'hidden' }}>
      {tours.map((tour, index) => (
        <Box
          key={tour.id}
          sx={{
            display: 'grid',
            gridTemplateColumns: { xs: '1fr', lg: 'minmax(230px,1.4fr) 120px 105px minmax(150px,1fr) auto' },
            alignItems: 'center',
            gap: { xs: 1.5, lg: 2 },
            p: 2,
            borderBottom: index === tours.length - 1 ? 0 : '1px solid',
            borderColor: 'divider',
          }}
        >
          <Box>
            <Typography sx={{ fontWeight: 700 }}>{tour.name}</Typography>
            <Typography color="text.secondary" variant="caption">{tour.id} • {tour.destination}</Typography>
          </Box>
          <Box>
            <Typography color="text.secondary" variant="caption">Ngày khởi hành</Typography>
            <Typography variant="body2">{tour.date}</Typography>
          </Box>
          <Box>
            <Typography color="text.secondary" variant="caption">Học sinh</Typography>
            <Typography variant="body2">{tour.students}</Typography>
          </Box>
          <Box>
            <Stack direction="row" spacing={1} sx={{ justifyContent: 'space-between', mb: 0.75 }}>
              <Chip color={tour.statusColor} label={tour.status} size="small" />
              <Typography color="text.secondary" variant="caption">{tour.readiness}%</Typography>
            </Stack>
            <LinearProgress color={tour.readiness < 70 ? 'warning' : 'success'} value={tour.readiness} variant="determinate" />
          </Box>
          <Button color={tour.live ? 'error' : 'primary'} size="small" variant={tour.live ? 'contained' : 'outlined'}>
            {tour.live ? 'Theo dõi Live' : 'Xem chi tiết'}
          </Button>
        </Box>
      ))}
    </Paper>
  )
}

function ActivityCard() {
  return (
    <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', p: 2.25, height: '100%' }}>
      <SectionHeader
        title="Hoạt động gần đây"
        action={<Button size="small">Xem tất cả</Button>}
      />
      <Stack spacing={0} sx={{ mt: 1.25 }}>
        {activities.map((activity, index) => (
          <Stack
            key={`${activity.time}-${activity.title}`}
            direction="row"
            spacing={1.5}
            sx={{ py: 1.5, borderBottom: index === activities.length - 1 ? 0 : '1px solid', borderColor: 'divider' }}
          >
            <Box
              sx={{
                bgcolor: '#EBF8FF',
                color: 'primary.main',
                borderRadius: '50%',
                display: 'grid',
                flex: '0 0 auto',
                height: 36,
                placeItems: 'center',
                width: 36,
              }}
            >
              <FactCheckOutlinedIcon fontSize="small" />
            </Box>
            <Box sx={{ minWidth: 0 }}>
              <Typography variant="body2" sx={{ fontWeight: 600 }}>{activity.title}</Typography>
              <Typography color="text.secondary" variant="caption">{activity.meta}</Typography>
              <Typography color="primary.main" variant="caption" sx={{ display: 'block' }}>{activity.time}</Typography>
            </Box>
          </Stack>
        ))}
      </Stack>
    </Paper>
  )
}

function ReadinessCard() {
  return (
    <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', p: 2.25, height: '100%' }}>
      <SectionHeader
        title="Tiến độ sẵn sàng của học sinh"
        action={<Button size="small">Xem roster</Button>}
      />
      <Stack spacing={2.25} sx={{ mt: 2 }}>
        {readinessItems.map((item) => (
          <Box key={item.label}>
            <Stack direction="row" spacing={1} sx={{ justifyContent: 'space-between' }}>
              <Box>
                <Typography variant="body2" sx={{ fontWeight: 600 }}>{item.label}</Typography>
                <Typography color="text.secondary" variant="caption">{item.detail}</Typography>
              </Box>
              <Typography color={`${item.color}.main`} sx={{ fontWeight: 700 }}>{item.value}%</Typography>
            </Stack>
            <LinearProgress
              color={item.color}
              value={item.value}
              variant="determinate"
              sx={{ borderRadius: 4, height: 7, mt: 0.75 }}
            />
          </Box>
        ))}
      </Stack>
      <Box sx={{ bgcolor: '#F7FAFC', borderRadius: 2, mt: 2.5, p: 1.5 }}>
        <Typography color="text.secondary" variant="caption">
          Trạng thái chấp thuận được theo dõi riêng theo từng phạm vi: Granted, Paper, Pending, Denied và N/A.
        </Typography>
      </Box>
    </Paper>
  )
}

function SchoolDashboardPage() {
  const navigate = useNavigate()
  const user = useAuthStore((state) => state.user)
  const schoolName = user?.schoolName || 'Trường Tiểu học Nguyễn Du'
  const displayName = user?.name || 'Minh Thư'
  const today = new Intl.DateTimeFormat('vi-VN', {
    weekday: 'long',
    day: '2-digit',
    month: 'long',
    year: 'numeric',
  }).format(new Date())

  return (
    <Stack spacing={3}>
      <Stack
        direction={{ xs: 'column', sm: 'row' }}
        spacing={2}
        sx={{ alignItems: { xs: 'flex-start', sm: 'center' }, justifyContent: 'space-between' }}
      >
        <Box>
          <Typography variant="h4">School Dashboard</Typography>
          <Typography color="text.secondary" sx={{ mt: 0.5 }}>
            {schoolName} • Chào buổi sáng, {displayName}
          </Typography>
          <Typography color="text.secondary" variant="caption" sx={{ textTransform: 'capitalize' }}>{today}</Typography>
        </Box>
        <Button
          onClick={() => navigate('/tour-requests/new')}
          startIcon={<AddIcon />}
          variant="contained"
          sx={{ minHeight: 48, width: { xs: '100%', sm: 'auto' } }}
        >
          Tạo yêu cầu tham quan
        </Button>
      </Stack>

      <Grid container spacing={2}>
        {metrics.map((metric) => (
          <Grid key={metric.label} size={{ xs: 12, sm: 6, lg: 3 }}>
            <MetricCard metric={metric} />
          </Grid>
        ))}
      </Grid>

      <Stack spacing={1.5}>
        <SectionHeader
          title="Cần xử lý ngay"
          action={<Button endIcon={<ArrowForwardIcon />} size="small">Xem tất cả công việc</Button>}
        />
        <ActionList />
      </Stack>

      <Stack spacing={1.5}>
        <SectionHeader
          title="Tour đang hoạt động & sắp tới"
          action={<Button endIcon={<ArrowForwardIcon />} onClick={() => navigate('/tours')} size="small">Tất cả tour</Button>}
        />
        <TourList />
      </Stack>

      <Grid container spacing={2}>
        <Grid size={{ xs: 12, lg: 7 }}><ActivityCard /></Grid>
        <Grid size={{ xs: 12, lg: 5 }}><ReadinessCard /></Grid>
      </Grid>
    </Stack>
  )
}

export default SchoolDashboardPage
