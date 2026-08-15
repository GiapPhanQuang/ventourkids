import { useState, useEffect } from 'react'
import {
  Box,
  Typography,
  Paper,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TableRow,
  TablePagination,
  Chip,
  IconButton,
  Button,
  TextField,
  MenuItem,
  Grid,
  Tooltip
} from '@mui/material'
import { Lock, Unlock, ShieldAlert, UserPlus } from 'lucide-react'
import { toast } from 'sonner'

import {
  getAccounts,
  createStaffAccount,
  lockAccount,
  unlockAccount,
  changeRole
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
  { value: 'TOUR_OPERATOR_STAFF', label: 'Điều hành tour' },
  { value: 'TEACHER', label: 'Giáo viên' },
  { value: 'TOUR_GUIDE', label: 'Hướng dẫn viên' }
]

export default function UserManagementPage() {
  const [accounts, setAccounts] = useState([])
  const [totalElements, setTotalElements] = useState(0)
  const [loading, setLoading] = useState(false)

  // Pagination & Filters
  const [page, setPage] = useState(0)
  const [rowsPerPage, setRowsPerPage] = useState(10)
  const [filters, setFilters] = useState({
    status: '',
    role: '',
    keyword: ''
  })

  // Modals state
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
        status: filters.status || undefined,
        role: filters.role || undefined,
        keyword: filters.keyword || undefined
      })
      setAccounts(data.content)
      setTotalElements(data.totalElements)
    } catch (error) {
      toast.error('Lỗi khi tải danh sách người dùng')
      console.error(error)
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
     
    fetchAccounts()
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [page, rowsPerPage, filters.status, filters.role])

  const handleFilterChange = (e) => {
    setFilters({ ...filters, [e.target.name]: e.target.value })
  }

  const applyFilters = () => {
    setPage(0)
    fetchAccounts()
  }

  const getStatusChip = (status) => {
    const config = {
      ACTIVE: { label: 'Hoạt động', color: 'success' },
      LOCKED: { label: 'Đã khóa', color: 'error' },
      SUSPENDED: { label: 'Tạm đình chỉ', color: 'warning' },
      DEACTIVATED: { label: 'Vô hiệu hóa', color: 'default' },
      ANONYMIZED: { label: 'Đã ẩn danh', color: 'default' },
      PENDING_SCHOOL_REVIEW: { label: 'Chờ trường duyệt', color: 'info' },
      PHONE_VERIFICATION_PENDING: { label: 'Chờ xác thực SĐT', color: 'info' },
      ADMIN_APPROVAL_PENDING: { label: 'Chờ duyệt', color: 'warning' },
      REVISION_REQUIRED: { label: 'Cần sửa đổi', color: 'info' },
      FINAL_REJECTED: { label: 'Bị từ chối', color: 'error' }
    }
    const st = config[status] || { label: status, color: 'default' }
    return <Chip label={st.label} color={st.color} size="small" />
  }

  const getRoleLabel = (roleCode) => {
    const roleObj = ACCOUNT_ROLES.find(r => r.value === roleCode)
    return roleObj ? roleObj.label : roleCode
  }

  // Actions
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
      await changeRole(roleDialogConfig.account.accountId, newRole)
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
          inputLabel: 'Lý do khóa'
        }
      case 'unlock':
        return {
          title: 'Mở khóa tài khoản',
          description: 'Tài khoản này sẽ được mở khóa và có thể đăng nhập bình thường. Vui lòng nhập lý do.',
          confirmText: 'Mở khóa',
          confirmColor: 'success',
          requireInput: true,
          inputLabel: 'Lý do mở khóa'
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
        <Button
          variant="contained"
          startIcon={<UserPlus size={18} />}
          onClick={() => setCreateStaffOpen(true)}
        >
          Tạo nhân sự
        </Button>
      </Box>

      <Paper sx={{ p: 2, mb: 3, borderRadius: 2 }}>
        <Grid container spacing={2} sx={{ alignItems: 'center' }}>
          <Grid item xs={12} sm={3}>
            <TextField
              fullWidth
              label="Tìm kiếm (Tên, Email, SĐT)"
              name="keyword"
              value={filters.keyword}
              onChange={handleFilterChange}
              size="small"
              onKeyDown={(e) => {
                if (e.key === 'Enter') applyFilters()
              }}
            />
          </Grid>
          <Grid item xs={12} sm={3}>
            <TextField
              select
              fullWidth
              label="Trạng thái"
              name="status"
              value={filters.status}
              onChange={handleFilterChange}
              size="small"
            >
              <MenuItem value="">Tất cả</MenuItem>
              <MenuItem value="ACTIVE">Hoạt động</MenuItem>
              <MenuItem value="LOCKED">Đã khóa</MenuItem>
              <MenuItem value="SUSPENDED">Tạm đình chỉ</MenuItem>
            </TextField>
          </Grid>
          <Grid item xs={12} sm={3}>
            <TextField
              select
              fullWidth
              label="Vai trò"
              name="role"
              value={filters.role}
              onChange={handleFilterChange}
              size="small"
            >
              <MenuItem value="">Tất cả</MenuItem>
              {ACCOUNT_ROLES.map((r) => (
                <MenuItem key={r.value} value={r.value}>{r.label}</MenuItem>
              ))}
            </TextField>
          </Grid>
          <Grid item xs={12} sm={3}>
            <Button variant="contained" onClick={applyFilters} fullWidth>
              Tìm kiếm
            </Button>
          </Grid>
        </Grid>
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
              accounts.map((row) => (
                <TableRow key={row.accountId} hover>
                  <TableCell>
                    <Typography variant="body2" sx={{ fontWeight: '500' }}>{row.fullName}</Typography>
                  </TableCell>
                  <TableCell>
                    <Typography variant="body2">{row.email}</Typography>
                    <Typography variant="caption" color="text.secondary">{row.phoneNumber}</Typography>
                  </TableCell>
                  <TableCell>
                    {row.roles && row.roles.map(r => (
                      <Chip key={r} label={getRoleLabel(r)} size="small" sx={{ mr: 0.5, mb: 0.5 }} />
                    ))}
                  </TableCell>
                  <TableCell>
                    {getStatusChip(row.status)}
                  </TableCell>
                  <TableCell align="center">
                    {row.status === 'ANONYMIZED' ? (
                      <Tooltip title="Cannot modify anonymized account (Không thể thao tác trên tài khoản đã ẩn danh)">
                        <span>
                          <IconButton disabled size="small">
                            <Lock size={18} />
                          </IconButton>
                        </span>
                      </Tooltip>
                    ) : (
                      <>
                        <Tooltip title="Đổi phân quyền">
                          <span>
                            <IconButton 
                              color="primary" 
                              onClick={() => openRoleDialog(row)}
                            >
                              <ShieldAlert size={20} />
                            </IconButton>
                          </span>
                        </Tooltip>

                        {row.status === 'ACTIVE' && (
                          <Tooltip title="Khóa tài khoản">
                            <IconButton color="error" onClick={() => openActionDialog('lock', row.accountId)}>
                              <Lock size={20} />
                            </IconButton>
                          </Tooltip>
                        )}
                        {row.status === 'LOCKED' && (
                          <Tooltip title="Mở khóa tài khoản">
                            <IconButton color="success" onClick={() => openActionDialog('unlock', row.accountId)}>
                              <Unlock size={20} />
                            </IconButton>
                          </Tooltip>
                        )}
                      </>
                    )}
                  </TableCell>
                </TableRow>
              ))
            )}
          </TableBody>
        </Table>
        <TablePagination
          rowsPerPageOptions={[5, 10, 25]}
          component="div"
          count={totalElements}
          rowsPerPage={rowsPerPage}
          page={page}
          onPageChange={(e, newPage) => setPage(newPage)}
          onRowsPerPageChange={(e) => {
            setRowsPerPage(parseInt(e.target.value, 10))
            setPage(0)
          }}
          labelRowsPerPage="Số dòng:"
        />
      </TableContainer>

      <AccountActionDialog
        open={actionConfig.open}
        {...getDialogProps()}
        actionType={actionConfig.type}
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
