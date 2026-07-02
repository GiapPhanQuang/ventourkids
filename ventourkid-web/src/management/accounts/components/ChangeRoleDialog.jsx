import { useState, useEffect } from 'react'
import {
  Dialog,
  DialogTitle,
  DialogContent,
  DialogContentText,
  DialogActions,
  Button,
  TextField,
  MenuItem,
  CircularProgress
} from '@mui/material'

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

export default function ChangeRoleDialog({
  open,
  account,
  isSubmitting,
  onClose,
  onConfirm
}) {
  const [selectedRole, setSelectedRole] = useState('')

  useEffect(() => {
    if (open && account) {
      // Set to current role or first role in list if multiple
      const currentRole = account.roles && account.roles.length > 0 ? account.roles[0] : ''
      // eslint-disable-next-line react-hooks/set-state-in-effect
      setSelectedRole(currentRole)
    }
  }, [open, account])

  const handleConfirm = () => {
    if (!selectedRole) return
    onConfirm(selectedRole)
  }

  return (
    <Dialog open={open} onClose={isSubmitting ? null : onClose} maxWidth="sm" fullWidth>
      <DialogTitle>Thay đổi phân quyền</DialogTitle>
      <DialogContent>
        <DialogContentText sx={{ mb: 3 }}>
          Bạn đang thay đổi phân quyền cho tài khoản <strong>{account?.email}</strong>. 
          Vui lòng chọn vai trò mới từ danh sách bên dưới.
        </DialogContentText>
        <TextField
          select
          fullWidth
          label="Vai trò"
          value={selectedRole}
          onChange={(e) => setSelectedRole(e.target.value)}
          disabled={isSubmitting}
        >
          {ACCOUNT_ROLES.map((role) => (
            <MenuItem key={role.value} value={role.value}>
              {role.label}
            </MenuItem>
          ))}
        </TextField>
      </DialogContent>
      <DialogActions sx={{ px: 3, pb: 2 }}>
        <Button onClick={onClose} disabled={isSubmitting} color="inherit">
          Hủy
        </Button>
        <Button
          onClick={handleConfirm}
          color="primary"
          variant="contained"
          disabled={isSubmitting || !selectedRole || (account?.roles && account.roles[0] === selectedRole)}
          startIcon={isSubmitting ? <CircularProgress size={20} color="inherit" /> : null}
        >
          Cập nhật
        </Button>
      </DialogActions>
    </Dialog>
  )
}
