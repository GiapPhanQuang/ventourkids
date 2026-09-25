import { useEffect, useState } from 'react'
import {
  Box,
  Button,
  Chip,
  IconButton,
  MenuItem,
  Paper,
  Stack,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TablePagination,
  TableRow,
  TextField,
  Tooltip,
  Typography,
} from '@mui/material'
import { Lock, ShieldAlert, Unlock, UserPlus } from 'lucide-react'
import { toast } from 'sonner'

import {
  changeRole,
  createStaffAccount,
  getAccounts,
  lockAccount,
  unlockAccount,
} from '../api/accountAdminApi'
import AccountActionDialog from '../components/AccountActionDialog'
import ChangeRoleDialog from '../components/ChangeRoleDialog'
import CreateStaffAccountDialog from '../components/CreateStaffAccountDialog'

const ACCOUNT_ROLES = [
  { value: 'PARENT', label: 'Phụ huynh' },
  { value: 'ADMIN', label: 'Quản trị viên' },
  { value: 'SCHOOL_REPRESENTATIVE', label: 'Đại diện trường' },
  { value: 'SALES_STAFF', label: 'Nhân viên kinh doanh' },
  { value: 'TOUR_MANAGER', label: 'Quản lý tour' },
  { value: 'TOUR_OPERATOR_STAFF', label: 'Vận hành tour' },
  { value: 'TEACHER', label: 'Giáo viên' },
  { value: 'TOUR_GUIDE', label: 'Hướng dẫn viên' },
]

const ACCOUNT_STATUSES = [
  { value: 'ACTIVE', label: 'Hoạt động' },
  { value: 'LOCKED', label: 'Đã khóa' },
  { value: 'SUSPENDED', label: 'Tạm đình chỉ' },
  { value: 'DEACTIVATED', label: 'Vô hiệu hóa' },
  { value: 'ANONYMIZED', label: 'Ẩn danh' },
  { value: 'PENDING_SCHOOL_REVIEW', label: 'Chờ trường duyệt' },
  { value: 'PHONE_VERIFICATION_PENDING', label: 'Chờ xác thực SĐT' },
  { value: 'ADMIN_APPROVAL_PENDING', label: 'Chờ duyệt' },
  { value: 'REVISION_REQUIRED', label: 'Cần sửa đổi' },
  { value: 'FINAL_REJECTED', label: 'Bị từ chối' },
]

function accountDisplayName(name) {
  const text = String(name ?? '').trim()
  if (text.toLowerCase() === 'anonymized' || text.toLowerCase() === 'anonymized account') return 'Ẩn danh'
  return text || '—'
}

export default function UserManagementPage() {
  const [accounts, setAccounts] = useState([])
  const [totalElements, setTotalElements] = useState(0)
  const [loading, setLoading] = useState(false)

  const [page, setPage] = useState(0)
  const [rowsPerPage, setRowsPerPage] = useState(10)
  const [draftFilters, setDraftFilters] = useState({
    status: '',
    role: '',
    keyword: '',
  })
  const [appliedFilters, setAppliedFilters] = useState({
    status: '',
    role: '',
    keyword: '',
  })

  const [actionConfig, setActionConfig] = useState({ open: false, type: null, accountId: null })
  const [roleDialogConfig, setRoleDialogConfig] = useState({ open: false, account: null })
  const [createStaffOpen, setCreateStaffOpen] = useState(false)
  const [isSubmitting, setIsSubmitting] = useState(false)

  const fetchAccounts = async () => {
    try {
      setLoading(true)
      const data = await getAccounts({
        page,
        size: rowsPerPage,
        status: appliedFilters.status || undefined,
        role: appliedFilters.role || undefined,
        keyword: appliedFilters.keyword.trim() || undefined,
      })
      setAccounts(data.content ?? [])
      setTotalElements(data.totalElements ?? 0)
    } catch (error) {
      toast.error(error.message || 'Lỗi khi tải danh sách người dùng')
      console.error(error)
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
    fetchAccounts()
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [page, rowsPerPage, appliedFilters.status, appliedFilters.role, appliedFilters.keyword])

  const updateDraftFilter = (name, value) => {
    setDraftFilters((current) => ({ ...current, [name]: value }))
  }

  const applyFilters = (nextFilters = draftFilters) => {
    setAppliedFilters({
      status: nextFilters.status,
      role: nextFilters.role,
      keyword: nextFilters.keyword.trim(),
    })
    setPage(0)
  }

  const handleStatusOrRoleChange = (name, value) => {
    const nextFilters = { ...draftFilters, [name]: value }
    setDraftFilters(nextFilters)
    applyFilters(nextFilters)
  }

  const getStatusChip = (status) => {
    const config = {
      ACTIVE: { label: 'Hoạt động', color: 'success' },
      LOCKED: { label: 'Đã khóa', color: 'error' },
      SUSPENDED: { label: 'Tạm đình chỉ', color: 'warning' },
      DEACTIVATED: { label: 'Vô hiệu hóa', color: 'default' },
      ANONYMIZED: { label: 'Ẩn danh', color: 'default' },
      PENDING_SCHOOL_REVIEW: { label: 'Chờ trường duyệt', color: 'info' },
      PHONE_VERIFICATION_PENDING: { label: 'Chờ xác thực SĐT', color: 'info' },
      ADMIN_APPROVAL_PENDING: { label: 'Chờ duyệt', color: 'warning' },
      REVISION_REQUIRED: { label: 'Cần sửa đổi', color: 'info' },
      FINAL_REJECTED: { label: 'Bị từ chối', color: 'error' },
    }
    const st = config[status] || { label: status, color: 'default' }
    return <Chip label={st.label} color={st.color} size="small" />
  }

  const getRoleLabel = (roleCode) => {
    const roleObj = ACCOUNT_ROLES.find((r) => r.value === roleCode)
    return roleObj ? roleObj.label : roleCode
  }

  const openActionDialog = (type, accountId) => {
    setActionConfig({ open: true, type, accountId })
  }

  const openRoleDialog = (account) => {
    setRoleDialogConfig({ open: true, account })
  }

  const handleConfirmAction = async (inputNotes) => {
    setIsSubmitting(true)
    try {
      if (actionConfig.type === 'lock') {
        await lockAccount(actionConfig.accountId, inputNotes)
        toast.success('Đã khóa tài khoản thành công')
      } else if (actionConfig.type === 'unlock') {
        await unlockAccount(actionConfig.accountId, inputNotes)
        toast.success('Đã mở khóa tài khoản thành công')
      }
      setActionConfig({ open: false, type: null, accountId: null })
      fetchAccounts()
    } catch (error) {
      toast.error(error.message || 'Có lỗi xảy ra khi thực hiện thao tác')
    } finally {
      setIsSubmitting(false)
    }
  }

  const handleConfirmRoleChange = async (newRole) => {
    setIsSubmitting(true)
    try {
      await changeRole(roleDialogConfig.account.id ?? roleDialogConfig.account.accountId, newRole)
      toast.success('Cập nhật phân quyền thành công')
      setRoleDialogConfig({ open: false, account: null })
      fetchAccounts()
    } catch (error) {
      toast.error(error.message || 'Có lỗi xảy ra khi cập nhật phân quyền')
    } finally {
      setIsSubmitting(false)
    }
  }

  const handleCreateStaffAccount = async (payload) => {
    setIsSubmitting(true)
    try {
      await createStaffAccount(payload)
      toast.success('Đã tạo tài khoản nhân sự thành công')
      setCreateStaffOpen(false)
      setPage(0)
      fetchAccounts()
    } catch (error) {
      toast.error(error.message || 'Có lỗi xảy ra khi tạo tài khoản nhân sự')
    } finally {
      setIsSubmitting(false)
    }
  }

  const getDialogProps = () => {
    switch (actionConfig.type) {
      case 'lock':
        return {
          title: 'Khóa tài khoản',
          description: 'Tài khoản này sẽ bị khóa và các phiên đăng nhập hiện tại sẽ bị thu hồi. Vui lòng nhập lý do khóa.',
          confirmText: 'Khóa',
          confirmColor: 'error',
          requireInput: true,
          inputLabel: 'Lý do khóa',
        }
      case 'unlock':
        return {
          title: 'Mở khóa tài khoản',
          description: 'Tài khoản này sẽ được mở khóa và có thể đăng nhập bình thường. Vui lòng nhập lý do.',
          confirmText: 'Mở khóa',
          confirmColor: 'success',
          requireInput: true,
          inputLabel: 'Lý do mở khóa',
        }
      default:
        return {}
    }
  }

  return (
    <Box sx={{ p: 3 }}>
      <Box sx={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: 2, mb: 4 }}>
        <Typography variant="h4" sx={{ fontWeight: 'bold' }}>
          Quản lý người dùng
        </Typography>
        <Button variant="contained" startIcon={<UserPlus size={18} />} onClick={() => setCreateStaffOpen(true)}>
          Tạo nhân sự
        </Button>
      </Box>

      <Paper sx={{ p: 2, mb: 3, borderRadius: 2 }}>
        <Stack
          direction={{ xs: 'column', md: 'row' }}
          spacing={2}
          sx={{ alignItems: { xs: 'stretch', md: 'center' } }}
        >
          <TextField
            fullWidth
            label="Tìm kiếm (Tên, Email, SĐT)"
            name="keyword"
            value={draftFilters.keyword}
            onChange={(event) => updateDraftFilter('keyword', event.target.value)}
            size="small"
            onKeyDown={(event) => {
              if (event.key === 'Enter') applyFilters()
            }}
          />
          <TextField
            select
            label="Trạng thái"
            name="status"
            value={draftFilters.status}
            onChange={(event) => handleStatusOrRoleChange('status', event.target.value)}
            size="small"
            slotProps={{
              select: { displayEmpty: true },
              inputLabel: { shrink: true },
            }}
            sx={{ minWidth: { xs: '100%', md: 200 }, flexShrink: 0 }}
          >
            <MenuItem value="">Tất cả</MenuItem>
            {ACCOUNT_STATUSES.map((status) => (
              <MenuItem key={status.value} value={status.value}>
                {status.label}
              </MenuItem>
            ))}
          </TextField>
          <TextField
            select
            label="Vai trò"
            name="role"
            value={draftFilters.role}
            onChange={(event) => handleStatusOrRoleChange('role', event.target.value)}
            size="small"
            slotProps={{
              select: { displayEmpty: true },
              inputLabel: { shrink: true },
            }}
            sx={{ minWidth: { xs: '100%', md: 220 }, flexShrink: 0 }}
          >
            <MenuItem value="">Tất cả</MenuItem>
            {ACCOUNT_ROLES.map((role) => (
              <MenuItem key={role.value} value={role.value}>
                {role.label}
              </MenuItem>
            ))}
          </TextField>
          <Button variant="contained" onClick={() => applyFilters()} sx={{ flexShrink: 0, minWidth: 120 }}>
            Tìm kiếm
          </Button>
        </Stack>
      </Paper>

      <TableContainer component={Paper} sx={{ borderRadius: 2 }}>
        <Table sx={{ minWidth: 650 }}>
          <TableHead sx={{ bgcolor: 'grey.50' }}>
            <TableRow>
              <TableCell><strong>Họ và tên</strong></TableCell>
              <TableCell><strong>Thông tin liên hệ</strong></TableCell>
              <TableCell><strong>Vai trò</strong></TableCell>
              <TableCell><strong>Trạng thái</strong></TableCell>
              <TableCell align="center"><strong>Thao tác</strong></TableCell>
            </TableRow>
          </TableHead>
          <TableBody>
            {loading ? (
              <TableRow>
                <TableCell colSpan={5} align="center" sx={{ py: 3 }}>
                  Đang tải dữ liệu...
                </TableCell>
              </TableRow>
            ) : accounts.length === 0 ? (
              <TableRow>
                <TableCell colSpan={5} align="center" sx={{ py: 3 }}>
                  Không tìm thấy người dùng
                </TableCell>
              </TableRow>
            ) : (
              accounts.map((row) => {
                const accountId = row.id ?? row.accountId
                return (
                <TableRow key={accountId} hover>
                  <TableCell>
                    <Typography variant="body2" sx={{ fontWeight: '500' }}>{accountDisplayName(row.fullName)}</Typography>
                  </TableCell>
                  <TableCell>
                    <Typography variant="body2">{row.email}</Typography>
                    <Typography variant="caption" color="text.secondary">{row.phoneNumber}</Typography>
                  </TableCell>
                  <TableCell>
                    {row.roles?.map((role) => (
                      <Chip key={role} label={getRoleLabel(role)} size="small" sx={{ mr: 0.5, mb: 0.5 }} />
                    ))}
                  </TableCell>
                  <TableCell>
                    {getStatusChip(row.status)}
                  </TableCell>
                  <TableCell align="center">
                    <Tooltip title="Đổi phân quyền">
                      <span>
                        <IconButton
                          color="primary"
                          onClick={() => openRoleDialog(row)}
                          disabled={row.status === 'ANONYMIZED'}
                        >
                          <ShieldAlert size={20} />
                        </IconButton>
                      </span>
                    </Tooltip>

                    {row.status === 'ACTIVE' && (
                      <Tooltip title="Khóa tài khoản">
                        <IconButton color="error" onClick={() => openActionDialog('lock', accountId)}>
                          <Lock size={20} />
                        </IconButton>
                      </Tooltip>
                    )}
                    {row.status === 'LOCKED' && (
                      <Tooltip title="Mở khóa tài khoản">
                        <IconButton color="success" onClick={() => openActionDialog('unlock', accountId)}>
                          <Unlock size={20} />
                        </IconButton>
                      </Tooltip>
                    )}
                  </TableCell>
                </TableRow>
                )
              })
            )}
          </TableBody>
        </Table>
        <TablePagination
          rowsPerPageOptions={[5, 10, 25]}
          component="div"
          count={totalElements}
          rowsPerPage={rowsPerPage}
          page={page}
          onPageChange={(event, newPage) => setPage(newPage)}
          onRowsPerPageChange={(event) => {
            setRowsPerPage(parseInt(event.target.value, 10))
            setPage(0)
          }}
          labelRowsPerPage="Số dòng:"
        />
      </TableContainer>

      <AccountActionDialog
        open={actionConfig.open}
        {...getDialogProps()}
        isSubmitting={isSubmitting}
        onClose={() => setActionConfig({ open: false, type: null, accountId: null })}
        onConfirm={handleConfirmAction}
      />

      <ChangeRoleDialog
        open={roleDialogConfig.open}
        account={roleDialogConfig.account}
        isSubmitting={isSubmitting}
        onClose={() => setRoleDialogConfig({ open: false, account: null })}
        onConfirm={handleConfirmRoleChange}
      />

      {createStaffOpen && (
        <CreateStaffAccountDialog
          open={createStaffOpen}
          isSubmitting={isSubmitting}
          onClose={() => setCreateStaffOpen(false)}
          onConfirm={handleCreateStaffAccount}
        />
      )}
    </Box>
  )
}
