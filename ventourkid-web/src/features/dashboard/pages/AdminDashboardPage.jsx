import { useEffect, useState } from 'react'
import {
  Box,
  Button,
  Chip,
  Grid,
  Paper,
  Stack,
  Typography,
} from '@mui/material'
import AdminPanelSettingsOutlinedIcon from '@mui/icons-material/AdminPanelSettingsOutlined'
import AssignmentLateOutlinedIcon from '@mui/icons-material/AssignmentLateOutlined'
import HistoryOutlinedIcon from '@mui/icons-material/HistoryOutlined'
import LockOutlinedIcon from '@mui/icons-material/LockOutlined'
import LoginOutlinedIcon from '@mui/icons-material/LoginOutlined'
import MonitorHeartOutlinedIcon from '@mui/icons-material/MonitorHeartOutlined'
import PeopleAltOutlinedIcon from '@mui/icons-material/PeopleAltOutlined'
import SchoolOutlinedIcon from '@mui/icons-material/SchoolOutlined'
import SupervisorAccountOutlinedIcon from '@mui/icons-material/SupervisorAccountOutlined'
import { useNavigate } from 'react-router-dom'
import {
  Bar,
  BarChart,
  CartesianGrid,
  Cell,
  Legend,
  Pie,
  PieChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts'
import { toast } from 'sonner'

import { getAdminDashboard } from '../../../management/admin/api/adminManagementApi'
import AppLoading from '../../../shared/components/AppLoading'

// ─── Metric card ────────────────────────────────────────────────────────────

const metricConfig = [
  {
    key: 'totalAccounts',
    label: 'Tổng tài khoản',
    icon: SupervisorAccountOutlinedIcon,
    color: '#1960a3',
    tint: '#EBF8FF',
  },
  {
    key: 'activeAccounts',
    label: 'Tài khoản hoạt động',
    icon: AdminPanelSettingsOutlinedIcon,
    color: '#2f855a',
    tint: '#F0FFF4',
  },
  {
    key: 'activeSchools',
    label: 'Trường đang hoạt động',
    icon: SchoolOutlinedIcon,
    color: '#319795',
    tint: '#E6FFFA',
  },
  {
    key: 'activeSessions',
    label: 'Phiên đăng nhập',
    icon: LoginOutlinedIcon,
    color: '#805ad5',
    tint: '#FAF5FF',
  },
  {
    key: 'lockedAccounts',
    label: 'Tài khoản bị khóa',
    icon: LockOutlinedIcon,
    color: '#c05621',
    tint: '#FFFAF0',
  },
  {
    key: 'totalSchools',
    label: 'Tổng số trường',
    icon: PeopleAltOutlinedIcon,
    color: '#3182ce',
    tint: '#EBF8FF',
  },
  {
    key: 'pendingErasureRequests',
    label: 'Yêu cầu xóa dữ liệu',
    icon: AssignmentLateOutlinedIcon,
    color: '#e53e3e',
    tint: '#FFF5F5',
  },
]

function MetricCard({ item, value }) {
  const Icon = item.icon
  return (
    <Paper
      elevation={0}
      sx={{
        border: '1px solid',
        borderColor: 'divider',
        borderRadius: 2,
        p: 2.5,
        transition: 'box-shadow 180ms ease, transform 180ms ease',
        '&:hover': { boxShadow: '0 6px 18px rgba(0,0,0,.08)', transform: 'translateY(-2px)' },
      }}
    >
      <Stack direction="row" sx={{ justifyContent: 'space-between', alignItems: 'flex-start' }}>
        <Typography color="text.secondary" variant="body2" sx={{ fontWeight: 500 }}>
          {item.label}
        </Typography>
        <Box sx={{ bgcolor: item.tint, color: item.color, borderRadius: 1.5, p: 0.75 }}>
          <Icon fontSize="small" />
        </Box>
      </Stack>
      <Typography sx={{ fontWeight: 800, color: item.color, mt: 1.5 }} variant="h4">
        {value ?? 0}
      </Typography>
    </Paper>
  )
}

// ─── Account status donut chart ──────────────────────────────────────────────

const DONUT_COLORS = ['#2f855a', '#e53e3e', '#a0aec0']

function DonutCenterLabel({ total, label = 'Tổng TK' }) {
  return (
    <g>
      <text x="50%" y="46%" textAnchor="middle" dominantBaseline="middle" fill="#2d3748" fontSize={28} fontWeight={800}>
        {total}
      </text>
      <text x="50%" y="60%" textAnchor="middle" dominantBaseline="middle" fill="#718096" fontSize={12}>
        {label}
      </text>
    </g>
  )
}

function AccountStatusChart({ dashboard }) {
  const active = dashboard?.activeAccounts ?? 0
  const locked = dashboard?.lockedAccounts ?? 0
  const total = dashboard?.totalAccounts ?? 0
  const other = Math.max(0, total - active - locked)

  const data = [
    { name: 'Hoạt động', value: active },
    { name: 'Bị khóa', value: locked },
    { name: 'Khác', value: other },
  ].filter((d) => d.value > 0)

  return (
    <Paper
      elevation={0}
      sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 2, p: 2.5, height: '100%' }}
    >
      <Stack direction="row" spacing={1} sx={{ alignItems: 'center', mb: 2 }}>
        <SupervisorAccountOutlinedIcon color="primary" fontSize="small" />
        <Typography variant="h6" sx={{ fontWeight: 700 }}>
          Trạng thái tài khoản
        </Typography>
      </Stack>
      <ResponsiveContainer width="100%" height={240}>
        <PieChart>
          <Pie
            data={data}
            cx="50%"
            cy="50%"
            innerRadius={68}
            outerRadius={100}
            paddingAngle={3}
            dataKey="value"
            labelLine={false}
          >
            {data.map((entry, index) => (
              <Cell key={entry.name} fill={DONUT_COLORS[index % DONUT_COLORS.length]} />
            ))}
          </Pie>
          <DonutCenterLabel total={total} />
          <Tooltip
            formatter={(value, name) => [value, name]}
            contentStyle={{ borderRadius: 8, fontSize: 13 }}
          />
          <Legend
            iconType="circle"
            iconSize={10}
            formatter={(value) => (
              <span style={{ fontSize: 13, color: '#4a5568' }}>{value}</span>
            )}
          />
        </PieChart>
      </ResponsiveContainer>
      <Stack direction="row" spacing={3} sx={{ justifyContent: 'center', mt: 1 }}>
        {data.map((d, i) => (
          <Stack key={d.name} spacing={0.25} sx={{ alignItems: 'center' }}>
            <Typography variant="h6" sx={{ fontWeight: 700, color: DONUT_COLORS[i] }}>
              {total > 0 ? Math.round((d.value / total) * 100) : 0}%
            </Typography>
            <Typography variant="caption" color="text.secondary">
              {d.name}
            </Typography>
          </Stack>
        ))}
      </Stack>
    </Paper>
  )
}

// ─── Schools chart ────────────────────────────────────────────────────────────

const SCHOOL_COLORS = ['#319795', '#a0aec0']

function SchoolsChart({ dashboard }) {
  const active = dashboard?.activeSchools ?? 0
  const total = dashboard?.totalSchools ?? 0
  const inactive = Math.max(0, total - active)

  const data = [
    { name: 'Hoạt động', value: active },
    { name: 'Không hoạt động', value: inactive },
  ].filter((d) => d.value > 0)

  return (
    <Paper
      elevation={0}
      sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 2, p: 2.5, height: '100%' }}
    >
      <Stack direction="row" spacing={1} sx={{ alignItems: 'center', mb: 2 }}>
        <SchoolOutlinedIcon color="primary" fontSize="small" />
        <Typography variant="h6" sx={{ fontWeight: 700 }}>
          Trạng thái trường học
        </Typography>
      </Stack>
      <ResponsiveContainer width="100%" height={240}>
        <PieChart>
          <Pie
            data={data}
            cx="50%"
            cy="50%"
            innerRadius={68}
            outerRadius={100}
            paddingAngle={3}
            dataKey="value"
            labelLine={false}
          >
            {data.map((entry, index) => (
              <Cell key={entry.name} fill={SCHOOL_COLORS[index % SCHOOL_COLORS.length]} />
            ))}
          </Pie>
          <DonutCenterLabel total={total} label="Tổng trường" />
          <Tooltip
            formatter={(value, name) => [value, name]}
            contentStyle={{ borderRadius: 8, fontSize: 13 }}
          />
          <Legend
            iconType="circle"
            iconSize={10}
            formatter={(value) => (
              <span style={{ fontSize: 13, color: '#4a5568' }}>{value}</span>
            )}
          />
        </PieChart>
      </ResponsiveContainer>
      <Stack direction="row" spacing={3} sx={{ justifyContent: 'center', mt: 1 }}>
        {data.map((d, i) => (
          <Stack key={d.name} spacing={0.25} sx={{ alignItems: 'center' }}>
            <Typography variant="h6" sx={{ fontWeight: 700, color: SCHOOL_COLORS[i] }}>
              {total > 0 ? Math.round((d.value / total) * 100) : 0}%
            </Typography>
            <Typography variant="caption" color="text.secondary">
              {d.name}
            </Typography>
          </Stack>
        ))}
      </Stack>
    </Paper>
  )
}

// ─── Roles bar chart ──────────────────────────────────────────────────────────

const ROLE_BAR_COLORS = [
  '#1960a3', '#2f855a', '#319795', '#805ad5',
  '#c05621', '#e53e3e', '#3182ce', '#d69e2e',
]

const CustomRoleTooltip = ({ active, payload }) => {
  if (!active || !payload?.length) return null
  const { name, accountCount } = payload[0].payload
  return (
    <Box
      sx={{
        bgcolor: 'background.paper',
        border: '1px solid',
        borderColor: 'divider',
        borderRadius: 2,
        p: 1.5,
        boxShadow: '0 4px 12px rgba(0,0,0,.1)',
      }}
    >
      <Typography variant="body2" sx={{ fontWeight: 700 }}>{name}</Typography>
      <Typography color="text.secondary" variant="caption">{accountCount} tài khoản</Typography>
    </Box>
  )
}

function RoleAccountsChart({ roles = [] }) {
  const navigate = useNavigate()
  const chartData = roles.map((r) => ({
    name: r.name ?? r.code,
    accountCount: r.accountCount ?? 0,
    permissions: r.permissions?.length ?? 0,
  }))

  return (
    <Paper
      elevation={0}
      sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 2, p: 2.5 }}
    >
      <Stack direction="row" sx={{ justifyContent: 'space-between', alignItems: 'center', mb: 2 }}>
        <Stack direction="row" spacing={1} sx={{ alignItems: 'center' }}>
          <AdminPanelSettingsOutlinedIcon color="primary" fontSize="small" />
          <Typography variant="h6" sx={{ fontWeight: 700 }}>
            Tài khoản theo vai trò
          </Typography>
        </Stack>
        <Button onClick={() => navigate('/management/roles')} size="small">
          Quản lý
        </Button>
      </Stack>
      {chartData.length === 0 ? (
        <Typography color="text.secondary" variant="body2">
          Chưa có dữ liệu.
        </Typography>
      ) : (
        <ResponsiveContainer width="100%" height={260}>
          <BarChart data={chartData} margin={{ top: 4, right: 8, left: -16, bottom: 0 }}>
            <CartesianGrid strokeDasharray="3 3" stroke="#E2E8F0" vertical={false} />
            <XAxis
              dataKey="name"
              tick={{ fontSize: 12, fill: '#718096' }}
              axisLine={false}
              tickLine={false}
            />
            <YAxis
              allowDecimals={false}
              tick={{ fontSize: 12, fill: '#718096' }}
              axisLine={false}
              tickLine={false}
            />
            <Tooltip content={<CustomRoleTooltip />} cursor={{ fill: 'rgba(0,0,0,.04)' }} />
            <Bar dataKey="accountCount" radius={[6, 6, 0, 0]} maxBarSize={56}>
              {chartData.map((entry, index) => (
                <Cell key={entry.name} fill={ROLE_BAR_COLORS[index % ROLE_BAR_COLORS.length]} />
              ))}
            </Bar>
          </BarChart>
        </ResponsiveContainer>
      )}
      {/* Legend table */}
      <Stack spacing={1} sx={{ mt: 2 }}>
        {roles.slice(0, 5).map((role, index) => (
          <Stack key={role.roleId} direction="row" sx={{ justifyContent: 'space-between', alignItems: 'center' }}>
            <Stack direction="row" spacing={1} sx={{ alignItems: 'center' }}>
              <Box
                sx={{
                  width: 10,
                  height: 10,
                  borderRadius: '50%',
                  bgcolor: ROLE_BAR_COLORS[index % ROLE_BAR_COLORS.length],
                  flexShrink: 0,
                }}
              />
              <Typography variant="body2" noWrap sx={{ fontWeight: 600 }}>
                {role.name}
              </Typography>
            </Stack>
            <Stack direction="row" spacing={1} sx={{ alignItems: 'center' }}>
              <Typography variant="caption" color="text.secondary">
                {role.accountCount ?? 0} tài khoản
              </Typography>
              <Chip
                label={`${role.permissions?.length ?? 0} quyền`}
                size="small"
                variant="outlined"
              />
            </Stack>
          </Stack>
        ))}
      </Stack>
    </Paper>
  )
}

// ─── System health ────────────────────────────────────────────────────────────

function SystemHealthPanel({ services = [] }) {
  return (
    <Paper
      elevation={0}
      sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 2, p: 2.5 }}
    >
      <Stack direction="row" spacing={1} sx={{ alignItems: 'center', mb: 2 }}>
        <MonitorHeartOutlinedIcon color="primary" fontSize="small" />
        <Typography variant="h6" sx={{ fontWeight: 700 }}>
          System health
        </Typography>
      </Stack>
      <Grid container spacing={2}>
        {services.map((service) => (
          <Grid key={service.name} size={{ xs: 12, sm: 4 }}>
            <Stack
              spacing={1}
              sx={{
                border: '1px solid',
                borderColor: service.status === 'UP' ? 'success.light' : 'warning.light',
                bgcolor: service.status === 'UP' ? '#F0FFF4' : '#FFFAF0',
                borderRadius: 2,
                p: 2,
              }}
            >
              <Stack direction="row" sx={{ justifyContent: 'space-between', alignItems: 'center' }}>
                <Typography sx={{ fontWeight: 700 }}>{service.name}</Typography>
                <Chip
                  label={service.status === 'UP' ? 'Hoạt động' : 'Gián đoạn'}
                  color={service.status === 'UP' ? 'success' : 'warning'}
                  size="small"
                />
              </Stack>
              <Typography color="text.secondary" variant="caption">
                {service.detail}
              </Typography>
            </Stack>
          </Grid>
        ))}
      </Grid>
    </Paper>
  )
}

// ─── Recent audit ─────────────────────────────────────────────────────────────

function RecentAuditPanel({ events = [], navigate }) {
  return (
    <Paper
      elevation={0}
      sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 2, height: '100%' }}
    >
      <Stack
        direction="row"
        sx={{ justifyContent: 'space-between', alignItems: 'center', p: 2, borderBottom: '1px solid', borderColor: 'divider' }}
      >
        <Stack direction="row" spacing={1} sx={{ alignItems: 'center' }}>
          <HistoryOutlinedIcon color="primary" fontSize="small" />
          <Typography variant="h6" sx={{ fontWeight: 700 }}>
            Audit gần đây
          </Typography>
        </Stack>
        <Button onClick={() => navigate('/management/audit-logs')} size="small">
          Xem tất cả
        </Button>
      </Stack>
      <Stack spacing={0} sx={{ p: 1 }}>
        {events.length === 0 && (
          <Typography color="text.secondary" variant="body2" sx={{ p: 1.5 }}>
            Chưa có audit event.
          </Typography>
        )}
        {events.map((event, index) => (
          <Stack
            key={event.id}
            direction="row"
            spacing={1.5}
            sx={{
              alignItems: 'flex-start',
              px: 1.5,
              py: 1.25,
              borderRadius: 1.5,
              borderBottom: index < events.length - 1 ? '1px solid' : 'none',
              borderColor: 'divider',
              '&:hover': { bgcolor: 'action.hover' },
            }}
          >
            <Box
              sx={{
                width: 8,
                height: 8,
                borderRadius: '50%',
                bgcolor: 'primary.main',
                mt: 0.75,
                flexShrink: 0,
              }}
            />
            <Box sx={{ minWidth: 0 }}>
              <Typography variant="body2" noWrap sx={{ fontWeight: 700 }}>
                {event.action}
              </Typography>
              <Typography color="text.secondary" variant="caption">
                {event.actorName || event.actorAccountId} {'→'}{' '}
                {event.targetName || event.targetAccountId}
              </Typography>
            </Box>
          </Stack>
        ))}
      </Stack>
    </Paper>
  )
}

// ─── Page ─────────────────────────────────────────────────────────────────────

function AdminDashboardPage() {
  const navigate = useNavigate()
  const [dashboard, setDashboard] = useState(null)
  const [loading, setLoading] = useState(true)

  useEffect(() => {
    getAdminDashboard()
      .then(setDashboard)
      .catch(() => toast.error('Không thể tải admin dashboard'))
      .finally(() => setLoading(false))
  }, [])

  if (loading) return <AppLoading message="Đang tải bảng điều khiển quản trị..." />

  return (
    <Box sx={{ display: 'flex', flexDirection: 'column', gap: 3 }}>
      {/* Header */}
      <Box>
        <Typography variant="h4" sx={{ fontWeight: 800 }}>
          Bảng điều khiển quản trị
        </Typography>
        <Typography color="text.secondary">
          Tổng quan tài khoản, phân quyền, audit và tình trạng hệ thống.
        </Typography>
      </Box>

      {/* Metric cards */}
      <Grid container spacing={2}>
        {metricConfig.map((item) => (
          <Grid key={item.key} size={{ xs: 12, sm: 6, lg: 3 }}>
            <MetricCard item={item} value={dashboard?.[item.key]} />
          </Grid>
        ))}
      </Grid>

      {/* Charts row: Account status + Schools status */}
      <Grid container spacing={3}>
        <Grid size={{ xs: 12, md: 6 }}>
          <AccountStatusChart dashboard={dashboard} />
        </Grid>
        <Grid size={{ xs: 12, md: 6 }}>
          <SchoolsChart dashboard={dashboard} />
        </Grid>
      </Grid>

      {/* Roles bar chart + Audit log */}
      <Grid container spacing={3}>
        <Grid size={{ xs: 12, lg: 7 }}>
          <RoleAccountsChart roles={dashboard?.roles ?? []} />
        </Grid>
        <Grid size={{ xs: 12, lg: 5 }}>
          <RecentAuditPanel events={dashboard?.recentAuditEvents ?? []} navigate={navigate} />
        </Grid>
      </Grid>

      {/* System health */}
      <SystemHealthPanel services={dashboard?.systemHealth ?? []} />
    </Box>
  )
}

export default AdminDashboardPage
