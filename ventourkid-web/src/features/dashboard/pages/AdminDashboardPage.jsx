import {
  Avatar,
  Box,
  Button,
  Chip,
  Grid,
  IconButton,
  MenuItem,
  Paper,
  Select,
  Stack,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TableRow,
  TextField,
  Typography,
  InputAdornment,
} from '@mui/material'
import SchoolOutlinedIcon from '@mui/icons-material/SchoolOutlined'
import TourOutlinedIcon from '@mui/icons-material/TourOutlined'
import PendingActionsOutlinedIcon from '@mui/icons-material/PendingActionsOutlined'
import WarningIcon from '@mui/icons-material/Warning'
import AdminPanelSettingsOutlinedIcon from '@mui/icons-material/AdminPanelSettingsOutlined'
import SearchIcon from '@mui/icons-material/Search'
import MoreVertIcon from '@mui/icons-material/MoreVert'
import RuleFolderOutlinedIcon from '@mui/icons-material/RuleFolderOutlined'
import HistoryOutlinedIcon from '@mui/icons-material/HistoryOutlined'
import ManageAccountsOutlinedIcon from '@mui/icons-material/ManageAccountsOutlined'
import CheckCircleOutlineOutlinedIcon from '@mui/icons-material/CheckCircleOutlineOutlined'
import LoginOutlinedIcon from '@mui/icons-material/LoginOutlined'
import SecurityOutlinedIcon from '@mui/icons-material/SecurityOutlined'
import MonitorHeartOutlinedIcon from '@mui/icons-material/MonitorHeartOutlined'
import OpenInNewOutlinedIcon from '@mui/icons-material/OpenInNewOutlined'

const metrics = [
  { label: 'Trường đang hoạt động', value: '48', icon: SchoolOutlinedIcon, color: '#1960a3', bgTint: 'rgba(25, 96, 163, 0.05)' },
  { label: 'Tour đang vận hành', value: '12', icon: TourOutlinedIcon, color: '#319795', bgTint: 'rgba(49, 151, 149, 0.05)' },
  { label: 'Phê duyệt đang chờ', value: '18', icon: PendingActionsOutlinedIcon, color: '#ED8936', bgTint: 'rgba(237, 137, 54, 0.05)' },
  { label: 'Cảnh báo cần chú ý', value: '3', icon: WarningIcon, color: '#ba1a1a', bgTint: 'rgba(186, 26, 26, 0.05)', isAlert: true },
]

const roles = [
  {
    name: 'Quản trị viên hệ thống',
    users: '2 người dùng',
    scope: 'Toàn hệ thống',
    permissions: ['ALL_ACCESS'],
    status: 'Đang hoạt động',
    statusType: 'success',
  },
  {
    name: 'Quản lý tour',
    users: '15 người dùng',
    scope: 'Công ty tổ chức',
    permissions: ['USER_MANAGE', 'TOUR_VIEW'],
    extraPerms: 4,
    status: 'Chờ duyệt',
    statusType: 'warning',
  },
  {
    name: 'Nhân viên điều hành tour',
    users: '42 người dùng',
    scope: 'Theo phân công',
    permissions: ['TRACKING_VIEW'],
    extraPerms: 2,
    status: 'Có xung đột',
    statusType: 'error',
  },
  {
    name: 'Đại diện nhà trường',
    users: '128 người dùng',
    scope: 'Trường học liên kết',
    permissions: ['TOUR_VIEW'],
    status: 'Đang hoạt động',
    statusType: 'success',
  },
]

const approvals = [
  {
    title: 'Đề nghị điều chỉnh quyền Tour Manager',
    time: '10 phút trước',
    desc: 'Yêu cầu bổ sung quyền USER_MANAGE cho vai trò Quản lý tour để hỗ trợ tạo tài khoản phụ huynh.',
    by: 'Trần Thị B',
  },
  {
    title: 'Tạo vai trò mới: Giám sát viên',
    time: '1 giờ trước',
    desc: 'Tạo role mới có quyền TRACKING_VIEW toàn cục nhưng không có quyền sửa.',
  },
  {
    title: 'Gỡ bỏ quyền: Đại diện trường',
    time: 'Hôm qua',
    desc: 'Gỡ quyền xem báo cáo tài chính khỏi nhóm role nhà trường.',
  },
]

const auditActivities = [
  { time: '15 phút trước', actor: 'Nguyễn Văn A', action: 'đã thay đổi cấu hình role Nhân viên điều hành tour', icon: ManageAccountsOutlinedIcon, color: '#1960a3' },
  { time: '1 giờ trước', actor: 'Trần Thị B', action: 'đã phê duyệt yêu cầu Tạo tài khoản THPT Chu Văn An', icon: CheckCircleOutlineOutlinedIcon, color: '#38A169' },
  { time: '2 giờ trước', actor: 'Cảnh báo', action: '5 lần đăng nhập sai liên tiếp từ IP 192.168.1.105', icon: LoginOutlinedIcon, color: '#ED8936' },
]

const services = [
  { name: 'API & Database', status: 'Bình thường', value: 100, type: 'success' },
  { name: 'Tracking & Notification', status: 'Bình thường', value: 100, type: 'success' },
  { name: 'Face Attendance Worker', status: 'Tải cao (85%)', value: 85, type: 'warning' },
]

function MetricCard({ metric }) {
  const Icon = metric.icon
  return (
    <Paper
      elevation={0}
      sx={{
        position: 'relative',
        overflow: 'hidden',
        p: 2.5,
        border: '1px solid',
        borderColor: metric.isAlert ? 'rgba(186, 26, 26, 0.5)' : 'divider',
        boxShadow: metric.isAlert ? '0 0 0 1px rgba(186, 26, 26, 0.2)' : 'none',
        borderRadius: 3,
        height: '100%',
        display: 'flex',
        flexDirection: 'column',
        justifyContent: 'space-between'
      }}
    >
      <Box sx={{ position: 'absolute', right: 0, top: 0, width: 64, height: 64, bgcolor: metric.bgTint, borderBottomLeftRadius: 64 }} />
      <Stack direction="row" justifyContent="space-between" alignItems="center" sx={{ mb: 2, position: 'relative', zIndex: 1 }}>
        <Typography variant="body2" color={metric.isAlert ? metric.color : 'text.secondary'} fontWeight={metric.isAlert ? 600 : 400}>
          {metric.label}
        </Typography>
        <Icon sx={{ color: metric.color }} fontSize="small" />
      </Stack>
      <Typography variant="h4" fontWeight={700} color={metric.isAlert ? metric.color : 'text.primary'} sx={{ position: 'relative', zIndex: 1 }}>
        {metric.value}
      </Typography>
    </Paper>
  )
}

function RoleManagement() {
  return (
    <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 3, height: '100%', display: 'flex', flexDirection: 'column' }}>
      <Box sx={{ p: 2.5, borderBottom: '1px solid', borderColor: 'divider', display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 2 }}>
        <Stack direction="row" spacing={2} alignItems="flex-start">
          <Box sx={{ width: 40, height: 40, borderRadius: 2, bgcolor: 'rgba(25, 96, 163, 0.1)', display: 'flex', alignItems: 'center', justifyContent: 'center', flexShrink: 0 }}>
            <AdminPanelSettingsOutlinedIcon sx={{ color: '#1960a3' }} />
          </Box>
          <Box>
            <Typography variant="h6" fontWeight={600}>Phân quyền động</Typography>
            <Typography variant="body2" color="text.secondary">Cấp quyền theo vai trò, phạm vi và chính sách; mọi thay đổi đều được ghi audit.</Typography>
          </Box>
        </Stack>
        <Stack direction="row" spacing={1}>
          <Button variant="outlined" color="primary" sx={{ textTransform: 'none', borderRadius: 2 }}>Xem toàn bộ ma trận</Button>
          <Button variant="contained" color="primary" sx={{ textTransform: 'none', borderRadius: 2, bgcolor: '#1960a3', boxShadow: 'none' }}>+ Tạo vai trò</Button>
        </Stack>
      </Box>

      <Box sx={{ p: 2, bgcolor: 'rgba(240, 237, 238, 0.5)', borderBottom: '1px solid', borderColor: 'divider', display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 2 }}>
        <Stack direction="row" spacing={1} flex={1}>
          <TextField
            size="small"
            placeholder="Tìm vai trò hoặc quyền..."
            sx={{ width: { xs: '100%', sm: 250 }, bgcolor: '#fff', '& fieldset': { borderColor: 'divider' } }}
            slotProps={{
              input: {
                startAdornment: <InputAdornment position="start"><SearchIcon fontSize="small" /></InputAdornment>,
              }
            }}
          />
          <Select size="small" defaultValue="all" sx={{ bgcolor: '#fff', minWidth: 160, '& fieldset': { borderColor: 'divider' } }}>
            <MenuItem value="all">Nhóm quyền (Tất cả)</MenuItem>
          </Select>
          <Select size="small" defaultValue="all" sx={{ bgcolor: '#fff', minWidth: 160, '& fieldset': { borderColor: 'divider' } }}>
            <MenuItem value="all">Trạng thái (Tất cả)</MenuItem>
          </Select>
        </Stack>
        <Box sx={{ bgcolor: '#fff', px: 2, py: 1, borderRadius: 2, border: '1px solid', borderColor: 'divider', display: 'flex', alignItems: 'center', gap: 1 }}>
          <Typography variant="body2"><Box component="span" fontWeight={600}>8</Box> vai trò</Typography>
          <Typography variant="body2" color="text.secondary">•</Typography>
          <Typography variant="body2"><Box component="span" fontWeight={600}>32</Box> quyền</Typography>
          <Typography variant="body2" color="text.secondary">•</Typography>
          <Typography variant="body2" sx={{ color: '#ED8936', fontWeight: 600 }}>3 thay đổi chờ duyệt</Typography>
        </Box>
      </Box>

      <TableContainer sx={{ flex: 1 }}>
        <Table sx={{ minWidth: 800 }}>
          <TableHead sx={{ bgcolor: '#f5f3f4' }}>
            <TableRow>
              <TableCell sx={{ fontWeight: 600, color: 'text.secondary' }}>Vai trò</TableCell>
              <TableCell sx={{ fontWeight: 600, color: 'text.secondary' }}>Phạm vi</TableCell>
              <TableCell sx={{ fontWeight: 600, color: 'text.secondary', width: 250 }}>Quyền nổi bật (Mã)</TableCell>
              <TableCell sx={{ fontWeight: 600, color: 'text.secondary' }}>Trạng thái</TableCell>
              <TableCell align="right" sx={{ fontWeight: 600, color: 'text.secondary' }}>Hành động</TableCell>
            </TableRow>
          </TableHead>
          <TableBody>
            {roles.map((role, idx) => (
              <TableRow key={idx} hover sx={{ '&:last-child td, &:last-child th': { border: 0 } }}>
                <TableCell>
                  <Typography variant="body2" fontWeight={600}>{role.name}</Typography>
                  <Typography variant="caption" color="text.secondary">{role.users}</Typography>
                </TableCell>
                <TableCell>
                  <Chip label={role.scope} size="small" sx={{ bgcolor: '#e4e2e3', color: 'text.secondary', fontSize: 11, height: 20 }} />
                </TableCell>
                <TableCell>
                  <Stack direction="row" spacing={0.5} flexWrap="wrap" useFlexGap>
                    {role.permissions.map(p => (
                      <Box key={p} sx={{ px: 1, py: 0.25, bgcolor: role.statusType === 'success' && role.permissions.includes('ALL_ACCESS') ? 'rgba(25, 96, 163, 0.1)' : '#f0edee', border: '1px solid', borderColor: role.statusType === 'success' && role.permissions.includes('ALL_ACCESS') ? 'rgba(25, 96, 163, 0.2)' : 'divider', borderRadius: 1, color: role.statusType === 'success' && role.permissions.includes('ALL_ACCESS') ? '#1960a3' : 'text.secondary', fontFamily: 'monospace', fontSize: 12 }}>
                        {p}
                      </Box>
                    ))}
                    {role.extraPerms && (
                      <Typography variant="caption" color="text.secondary" sx={{ alignSelf: 'center', ml: 0.5 }}>+{role.extraPerms} quyền</Typography>
                    )}
                  </Stack>
                </TableCell>
                <TableCell>
                  <Chip
                    label={role.status}
                    size="small"
                    icon={
                      role.statusType === 'success' ? <Box sx={{ width: 6, height: 6, borderRadius: '50%', bgcolor: '#38A169', ml: 1 }} /> :
                        role.statusType === 'warning' ? <PendingActionsOutlinedIcon sx={{ fontSize: 14, ml: 1 }} /> :
                          <WarningIcon sx={{ fontSize: 14, ml: 1 }} />
                    }
                    sx={{
                      bgcolor: role.statusType === 'success' ? 'rgba(56, 161, 105, 0.1)' : role.statusType === 'warning' ? 'rgba(237, 137, 54, 0.1)' : 'rgba(229, 62, 62, 0.1)',
                      color: role.statusType === 'success' ? '#38A169' : role.statusType === 'warning' ? '#ED8936' : '#E53E3E',
                      fontWeight: 600,
                      fontSize: 11,
                      height: 24,
                      '& .MuiChip-icon': {
                        color: 'inherit'
                      }
                    }}
                  />
                </TableCell>
                <TableCell align="right">
                  <Stack direction="row" spacing={1} justifyContent="flex-end" alignItems="center">
                    <Button size="small" sx={{ textTransform: 'none', color: '#1960a3', minWidth: 0 }}>Chỉnh quyền</Button>
                    <IconButton size="small"><MoreVertIcon fontSize="small" /></IconButton>
                  </Stack>
                </TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
      </TableContainer>
    </Paper>
  )
}

function ApprovalQueue() {
  return (
    <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 3, height: '100%', display: 'flex', flexDirection: 'column' }}>
      <Box sx={{ p: 2, borderBottom: '1px solid', borderColor: 'divider', display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
        <Stack direction="row" spacing={1} alignItems="center">
          <RuleFolderOutlinedIcon sx={{ color: '#ED8936' }} />
          <Typography variant="h6" fontWeight={600}>Hàng đợi phê duyệt</Typography>
        </Stack>
        <Chip label="3" size="small" sx={{ bgcolor: '#ED8936', color: '#fff', fontWeight: 600, height: 20 }} />
      </Box>
      <Box sx={{ p: 2, flex: 1, overflowY: 'auto', display: 'flex', flexDirection: 'column', gap: 2 }}>
        {approvals.map((req, idx) => (
          <Box key={idx} sx={{ p: 1.5, border: '1px solid', borderColor: 'divider', borderRadius: 2, bgcolor: '#fff', transition: 'border-color 0.2s', '&:hover': { borderColor: '#1960a3' } }}>
            <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', mb: 0.5 }}>
              <Typography variant="body2" fontWeight={600}>{req.title}</Typography>
              <Typography variant="caption" color="text.secondary" sx={{ whiteSpace: 'nowrap', ml: 1 }}>{req.time}</Typography>
            </Box>
            <Typography variant="body2" color="text.secondary" sx={{ mb: 1, display: '-webkit-box', WebkitLineClamp: 2, WebkitBoxOrient: 'vertical', overflow: 'hidden' }}>
              {req.desc}
            </Typography>
            {req.by && (
              <Stack direction="row" spacing={1} alignItems="center" sx={{ mb: 1.5 }}>
                <Avatar sx={{ width: 20, height: 20, bgcolor: '#e4e2e3' }}>T</Avatar>
                <Typography variant="caption" color="text.secondary">Bởi: {req.by}</Typography>
              </Stack>
            )}
            <Stack direction="row" spacing={1} sx={{ mt: 'auto', pt: 1.5, borderTop: '1px solid', borderColor: 'divider' }}>
              <Button size="small" variant="contained" sx={{ flex: 1, bgcolor: '#1960a3', textTransform: 'none', py: 0.5, boxShadow: 'none' }}>Phê duyệt</Button>
              <Button size="small" variant="outlined" color="inherit" sx={{ flex: 1, textTransform: 'none', py: 0.5, borderColor: 'divider', color: 'text.secondary' }}>Từ chối</Button>
            </Stack>
          </Box>
        ))}
      </Box>
      <Box sx={{ p: 1.5, borderTop: '1px solid', borderColor: 'divider', textAlign: 'center' }}>
        <Button size="small" sx={{ textTransform: 'none', color: '#1960a3' }}>Xem tất cả yêu cầu</Button>
      </Box>
    </Paper>
  )
}

function SystemHealthAndAudit() {
  return (
    <Grid container spacing={3}>
      <Grid size={{ xs: 12, lg: 8 }}>
        <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 3, p: 2.5, height: '100%' }}>
          <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', mb: 2, pb: 1.5, borderBottom: '1px solid', borderColor: 'divider' }}>
            <Stack direction="row" spacing={1} alignItems="center">
              <HistoryOutlinedIcon sx={{ color: 'text.secondary' }} />
              <Typography variant="h6" fontWeight={600}>Hoạt động hệ thống</Typography>
            </Stack>
            <Button size="small" sx={{ textTransform: 'none', color: '#1960a3' }}>Xem Audit Log</Button>
          </Box>
          <Stack spacing={2}>
            {auditActivities.map((log, idx) => {
              const Icon = log.icon
              return (
                <Stack key={idx} direction="row" spacing={2} alignItems="flex-start">
                  <Icon sx={{ color: log.color, fontSize: 20, mt: 0.5 }} />
                  <Box flex={1}>
                    <Typography variant="body2">
                      <Box component="span" fontWeight={600}>{log.actor}</Box> {log.action}
                    </Typography>
                    <Stack direction="row" spacing={1} alignItems="center" sx={{ mt: 0.5 }}>
                      <Typography variant="caption" color="text.secondary">{log.time}</Typography>
                      <Box sx={{ width: 4, height: 4, borderRadius: '50%', bgcolor: 'divider' }} />
                      <Chip
                        label="ĐÃ GHI AUDIT"
                        size="small"
                        icon={<SecurityOutlinedIcon sx={{ fontSize: 12 }} />}
                        sx={{ height: 18, fontSize: 9, bgcolor: '#f5f3f4', border: '1px solid', borderColor: 'divider', '& .MuiChip-icon': { color: 'inherit' } }}
                      />
                    </Stack>
                  </Box>
                </Stack>
              )
            })}
          </Stack>
        </Paper>
      </Grid>
      <Grid size={{ xs: 12, lg: 4 }}>
        <Stack spacing={3} height="100%">
          <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 3, p: 2.5, flex: 1 }}>
            <Typography variant="h6" fontWeight={600} sx={{ mb: 2, pb: 1.5, borderBottom: '1px solid', borderColor: 'divider' }}>Tình trạng hệ thống</Typography>
            <Stack spacing={1.5}>
              {services.map(s => (
                <Stack key={s.name} direction="row" justifyContent="space-between" alignItems="center">
                  <Typography variant="body2" color="text.secondary">{s.name}</Typography>
                  <Stack direction="row" spacing={0.5} alignItems="center">
                    <Box sx={{ width: 8, height: 8, borderRadius: '50%', bgcolor: s.type === 'success' ? '#38A169' : '#ED8936' }} />
                    <Typography variant="caption" fontWeight={600} sx={{ color: s.type === 'success' ? '#38A169' : '#ED8936' }}>{s.status}</Typography>
                  </Stack>
                </Stack>
              ))}
            </Stack>
          </Paper>

          <Paper elevation={0} sx={{ bgcolor: '#0f1c2c', color: '#fff', border: '1px solid', borderColor: 'rgba(255,255,255,0.1)', borderRadius: 3, p: 2.5, position: 'relative', overflow: 'hidden' }}>
            <Box sx={{ position: 'absolute', inset: 0, opacity: 0.2, mixBlendMode: 'screen', pointerEvents: 'none', background: 'radial-gradient(circle at top right, rgba(162, 201, 255, 0.4), transparent 60%)' }} />
            <Box sx={{ position: 'relative', zIndex: 1 }}>
              <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', mb: 0.5 }}>
                <Stack direction="row" spacing={0.5} alignItems="center">
                  <MonitorHeartOutlinedIcon sx={{ fontSize: 16, color: '#bac8dc' }} />
                  <Typography variant="caption" fontWeight={700} sx={{ color: '#bac8dc', letterSpacing: 1 }}>GIÁM SÁT NÂNG CAO</Typography>
                </Stack>
                <Box sx={{ px: 0.5, py: 0.25, bgcolor: 'rgba(162, 201, 255, 0.1)', border: '1px solid', borderColor: 'rgba(162, 201, 255, 0.3)', borderRadius: 1 }}>
                  <Typography variant="caption" sx={{ fontSize: 9, color: '#a2c9ff', fontFamily: 'monospace' }}>SYSTEM_MONITORING_VIEW</Typography>
                </Box>
              </Box>
              <Typography variant="body2" fontWeight={600} sx={{ mt: 1 }}>Prometheus: Đang thu thập</Typography>
              <Typography variant="body2" sx={{ color: '#bac8dc' }}>Grafana: Sẵn sàng</Typography>
              <Button fullWidth variant="outlined" endIcon={<OpenInNewOutlinedIcon />} sx={{ mt: 2, color: '#a2c9ff', borderColor: 'rgba(162, 201, 255, 0.5)', textTransform: 'none', bgcolor: 'rgba(162, 201, 255, 0.05)', '&:hover': { bgcolor: 'rgba(162, 201, 255, 0.1)', borderColor: 'rgba(162, 201, 255, 0.7)' } }}>
                Mở Grafana
              </Button>
            </Box>
          </Paper>
        </Stack>
      </Grid>
    </Grid>
  )
}

function AdminDashboardPage() {
  return (
    <Box sx={{ maxWidth: 1400, mx: 'auto', display: 'flex', flexDirection: 'column', gap: 3 }}>
      <Box>
        <Typography variant="h4" fontWeight={700}>Admin Dashboard</Typography>
        <Typography color="text.secondary" sx={{ mt: 0.5 }}>Tổng quan vận hành, phân quyền động và trạng thái nền tảng VentourKids</Typography>
      </Box>

      <Grid container spacing={2}>
        {metrics.map((metric) => (
          <Grid key={metric.label} size={{ xs: 12, sm: 6, lg: 3 }}><MetricCard metric={metric} /></Grid>
        ))}
      </Grid>

      <Grid container spacing={3}>
        <Grid size={{ xs: 12, xl: 8 }}>
          <RoleManagement />
        </Grid>
        <Grid size={{ xs: 12, xl: 4 }}>
          <ApprovalQueue />
        </Grid>
      </Grid>

      <SystemHealthAndAudit />

      <Box sx={{ textAlign: 'center', py: 4, opacity: 0.7 }}>
        <Typography variant="caption" color="text.secondary" sx={{ display: 'flex', alignItems: 'center', justifyContent: 'center', gap: 0.5, fontStyle: 'italic' }}>
          Giao diện và hành động được hiển thị theo permission trả về từ API, không hardcode theo role.
        </Typography>
      </Box>
    </Box>
  )
}

export default AdminDashboardPage

