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
import HistoryOutlinedIcon from '@mui/icons-material/HistoryOutlined'
import LoginOutlinedIcon from '@mui/icons-material/LoginOutlined'
import MonitorHeartOutlinedIcon from '@mui/icons-material/MonitorHeartOutlined'
import SchoolOutlinedIcon from '@mui/icons-material/SchoolOutlined'
import SupervisorAccountOutlinedIcon from '@mui/icons-material/SupervisorAccountOutlined'
import { useNavigate } from 'react-router-dom'
import { toast } from 'sonner'

import { getAdminDashboard } from '../../../management/admin/api/adminManagementApi'
import AppLoading from '../../../shared/components/AppLoading'

const metricConfig = [
  { key: 'totalAccounts', label: 'Accounts', icon: SupervisorAccountOutlinedIcon, color: '#1960a3' },
  { key: 'activeAccounts', label: 'Active accounts', icon: AdminPanelSettingsOutlinedIcon, color: '#2f855a' },
  { key: 'activeSchools', label: 'Active schools', icon: SchoolOutlinedIcon, color: '#319795' },
  { key: 'activeSessions', label: 'Active sessions', icon: LoginOutlinedIcon, color: '#805ad5' },
]

function MetricCard({ item, value }) {
  const Icon = item.icon
  return (
    <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 2, p: 2.5 }}>
      <Stack direction="row" justifyContent="space-between" alignItems="center">
        <Typography color="text.secondary" variant="body2">{item.label}</Typography>
        <Icon sx={{ color: item.color }} />
      </Stack>
      <Typography sx={{ color: item.color, mt: 1 }} variant="h4" fontWeight={800}>{value ?? 0}</Typography>
    </Paper>
  )
}

function AdminDashboardPage() {
  const navigate = useNavigate()
  const [dashboard, setDashboard] = useState(null)
  const [loading, setLoading] = useState(true)

  useEffect(() => {
    getAdminDashboard()
      .then(setDashboard)
      .catch(() => toast.error('Khong the tai admin dashboard'))
      .finally(() => setLoading(false))
  }, [])

  if (loading) return <AppLoading message="Dang tai admin dashboard..." />

  return (
    <Box sx={{ display: 'flex', flexDirection: 'column', gap: 3 }}>
      <Box>
        <Typography variant="h4" fontWeight={800}>Admin Dashboard</Typography>
        <Typography color="text.secondary">Tong quan tai khoan, phan quyen, audit va tinh trang he thong.</Typography>
      </Box>

      <Grid container spacing={2}>
        {metricConfig.map((item) => (
          <Grid key={item.key} size={{ xs: 12, sm: 6, lg: 3 }}>
            <MetricCard item={item} value={dashboard?.[item.key]} />
          </Grid>
        ))}
      </Grid>

      <Grid container spacing={3}>
        <Grid size={{ xs: 12, lg: 7 }}>
          <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 2 }}>
            <Stack direction="row" justifyContent="space-between" alignItems="center" sx={{ p: 2, borderBottom: '1px solid', borderColor: 'divider' }}>
              <Stack direction="row" spacing={1} alignItems="center">
                <AdminPanelSettingsOutlinedIcon color="primary" />
                <Typography variant="h6" fontWeight={700}>Roles & permissions</Typography>
              </Stack>
              <Button onClick={() => navigate('/management/roles')} size="small">Quan ly</Button>
            </Stack>
            <Stack spacing={1.5} sx={{ p: 2 }}>
              {(dashboard?.roles ?? []).slice(0, 5).map((role) => (
                <Stack key={role.roleId} direction={{ xs: 'column', sm: 'row' }} justifyContent="space-between" spacing={1}>
                  <Box>
                    <Typography fontWeight={700}>{role.name}</Typography>
                    <Typography color="text.secondary" variant="caption">{role.code} - {role.accountCount} accounts</Typography>
                  </Box>
                  <Stack direction="row" spacing={0.5} flexWrap="wrap" useFlexGap>
                    {role.permissions.slice(0, 4).map((permission) => (
                      <Chip key={permission.permissionId} label={permission.code} size="small" variant="outlined" />
                    ))}
                    {role.permissions.length > 4 && <Chip label={`+${role.permissions.length - 4}`} size="small" />}
                  </Stack>
                </Stack>
              ))}
            </Stack>
          </Paper>
        </Grid>

        <Grid size={{ xs: 12, lg: 5 }}>
          <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 2 }}>
            <Stack direction="row" justifyContent="space-between" alignItems="center" sx={{ p: 2, borderBottom: '1px solid', borderColor: 'divider' }}>
              <Stack direction="row" spacing={1} alignItems="center">
                <HistoryOutlinedIcon color="primary" />
                <Typography variant="h6" fontWeight={700}>Recent audit</Typography>
              </Stack>
              <Button onClick={() => navigate('/management/audit-logs')} size="small">Xem tat ca</Button>
            </Stack>
            <Stack spacing={1.5} sx={{ p: 2 }}>
              {(dashboard?.recentAuditEvents ?? []).map((event) => (
                <Box key={event.id}>
                  <Typography fontWeight={700} variant="body2">{event.action}</Typography>
                  <Typography color="text.secondary" variant="caption">
                    {event.actorName || event.actorAccountId} {'->'} {event.targetName || event.targetAccountId}
                  </Typography>
                </Box>
              ))}
              {!dashboard?.recentAuditEvents?.length && (
                <Typography color="text.secondary" variant="body2">Chua co audit event.</Typography>
              )}
            </Stack>
          </Paper>
        </Grid>
      </Grid>

      <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 2, p: 2 }}>
        <Stack direction="row" spacing={1} alignItems="center" sx={{ mb: 2 }}>
          <MonitorHeartOutlinedIcon color="primary" />
          <Typography variant="h6" fontWeight={700}>System health</Typography>
        </Stack>
        <Grid container spacing={2}>
          {(dashboard?.systemHealth ?? []).map((service) => (
            <Grid key={service.name} size={{ xs: 12, md: 4 }}>
              <Stack spacing={0.5} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 2, p: 1.5 }}>
                <Typography fontWeight={700}>{service.name}</Typography>
                <Chip label={service.status} color={service.status === 'UP' ? 'success' : 'warning'} size="small" sx={{ alignSelf: 'flex-start' }} />
                <Typography color="text.secondary" variant="caption">{service.detail}</Typography>
              </Stack>
            </Grid>
          ))}
        </Grid>
      </Paper>
    </Box>
  )
}

export default AdminDashboardPage
