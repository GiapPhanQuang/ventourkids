import { useEffect, useMemo, useState } from 'react'
import {
  Box,
  Button,
  Checkbox,
  Chip,
  Grid,
  Paper,
  Stack,
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableRow,
  TextField,
  Typography,
} from '@mui/material'
import { toast } from 'sonner'

import { getPermissions, getRoles, updateRolePermissions } from '../api/adminManagementApi'
import AppLoading from '../../../shared/components/AppLoading'

function RolePermissionManagementPage() {
  const [roles, setRoles] = useState([])
  const [permissions, setPermissions] = useState([])
  const [selectedRoleId, setSelectedRoleId] = useState(null)
  const [selectedPermissionIds, setSelectedPermissionIds] = useState([])
  const [reason, setReason] = useState('')
  const [loading, setLoading] = useState(true)
  const [saving, setSaving] = useState(false)

  const selectedRole = useMemo(
    () => roles.find((role) => role.roleId === selectedRoleId),
    [roles, selectedRoleId],
  )

  const loadData = async () => {
    const [roleData, permissionData] = await Promise.all([getRoles(), getPermissions()])
    setRoles(roleData)
    setPermissions(permissionData)
    const firstRole = roleData[0]
    if (firstRole) {
      setSelectedRoleId(firstRole.roleId)
      setSelectedPermissionIds(firstRole.permissions.map((item) => item.permissionId))
    }
  }

  useEffect(() => {
    // eslint-disable-next-line react-hooks/set-state-in-effect
    loadData()
      .catch(() => toast.error('Khong the tai role/permission'))
      .finally(() => setLoading(false))
  }, [])

  const selectRole = (role) => {
    setSelectedRoleId(role.roleId)
    setSelectedPermissionIds(role.permissions.map((item) => item.permissionId))
    setReason('')
  }

  const togglePermission = (permissionId) => {
    setSelectedPermissionIds((current) =>
      current.includes(permissionId)
        ? current.filter((item) => item !== permissionId)
        : [...current, permissionId],
    )
  }

  const save = async () => {
    if (!selectedRole) return
    try {
      setSaving(true)
      const updated = await updateRolePermissions(selectedRole.roleId, selectedPermissionIds, reason)
      setRoles((current) => current.map((role) => (role.roleId === updated.roleId ? updated : role)))
      setReason('')
      toast.success('Da cap nhat role permissions')
    } catch (error) {
      toast.error(error.message || 'Khong the cap nhat role permissions')
    } finally {
      setSaving(false)
    }
  }

  if (loading) return <AppLoading />

  return (
    <Box sx={{ display: 'flex', flexDirection: 'column', gap: 3 }}>
      <Box>
        <Typography variant="h4" sx={{ fontWeight: 800 }}>Role & Permissions</Typography>
        <Typography color="text.secondary">Quan ly ma tran RBAC va permission duoc gan cho tung role.</Typography>
      </Box>

      <Grid container spacing={3}>
        <Grid size={{ xs: 12, lg: 5 }}>
          <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 2 }}>
            <Table>
              <TableHead>
                <TableRow>
                  <TableCell>Role</TableCell>
                  <TableCell align="right">Accounts</TableCell>
                  <TableCell align="right">Permissions</TableCell>
                </TableRow>
              </TableHead>
              <TableBody>
                {roles.map((role) => (
                  <TableRow
                    key={role.roleId}
                    hover
                    selected={role.roleId === selectedRoleId}
                    onClick={() => selectRole(role)}
                    sx={{ cursor: 'pointer' }}
                  >
                    <TableCell>
                      <Typography sx={{ fontWeight: 700 }}>{role.name}</Typography>
                      <Typography color="text.secondary" variant="caption">{role.code}</Typography>
                    </TableCell>
                    <TableCell align="right">{role.accountCount}</TableCell>
                    <TableCell align="right">{role.permissions.length}</TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
          </Paper>
        </Grid>

        <Grid size={{ xs: 12, lg: 7 }}>
          <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 2, p: 2 }}>
            <Stack direction={{ xs: 'column', md: 'row' }} spacing={2} sx={{ justifyContent: 'space-between', mb: 2 }}>
              <Box>
                <Typography variant="h6" sx={{ fontWeight: 800 }}>{selectedRole?.name || 'Select role'}</Typography>
                <Typography color="text.secondary" variant="body2">{selectedRole?.description}</Typography>
              </Box>
              <Chip label={`${selectedPermissionIds.length} selected`} color="primary" sx={{ alignSelf: { xs: 'flex-start', md: 'center' } }} />
            </Stack>

            <Grid container spacing={1}>
              {permissions.map((permission) => (
                <Grid key={permission.permissionId} size={{ xs: 12, md: 6 }}>
                  <Stack direction="row" spacing={1} sx={{ alignItems: 'flex-start', border: '1px solid', borderColor: 'divider', borderRadius: 2, p: 1 }}>
                    <Checkbox
                      checked={selectedPermissionIds.includes(permission.permissionId)}
                      onChange={() => togglePermission(permission.permissionId)}
                      size="small"
                    />
                    <Box>
                      <Typography variant="body2" sx={{ fontWeight: 700 }}>{permission.code}</Typography>
                      <Typography color="text.secondary" variant="caption">{permission.name}</Typography>
                    </Box>
                  </Stack>
                </Grid>
              ))}
            </Grid>

            <Stack direction={{ xs: 'column', sm: 'row' }} spacing={1.5} sx={{ mt: 2 }}>
              <TextField
                fullWidth
                label="Audit reason"
                value={reason}
                onChange={(event) => setReason(event.target.value)}
                size="small"
              />
              <Button disabled={!selectedRole || saving} onClick={save} variant="contained">
                Luu thay doi
              </Button>
            </Stack>
          </Paper>
        </Grid>
      </Grid>
    </Box>
  )
}

export default RolePermissionManagementPage
