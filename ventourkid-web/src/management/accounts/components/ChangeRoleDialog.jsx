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
  CircularProgress,
  Box,
  Typography,
  Paper
} from '@mui/material'
import { ArrowRight, AlertCircle } from 'lucide-react'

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
      const currentRole = account.roles && account.roles.length > 0 ? account.roles[0] : ''
      setSelectedRole(currentRole)
    }
  }, [open, account])

  const currentRoleCode = account?.roles && account.roles.length > 0 ? account.roles[0] : ''
  const currentRoleLabel = ACCOUNT_ROLES.find((r) => r.value === currentRoleCode)?.label || currentRoleCode || 'Chưa gán'
  const newRoleLabel = ACCOUNT_ROLES.find((r) => r.value === selectedRole)?.label || selectedRole

  const handleConfirm = () => {
    if (!selectedRole) return
    onConfirm(selectedRole)
  }

  return (
    <Dialog open={open} onClose={isSubmitting ? null : onClose} maxWidth="sm" fullWidth>
      <DialogTitle sx={{ fontWeight: 800 }}>Thay đổi phân quyền tài khoản</DialogTitle>
      <DialogContent>
        <DialogContentText sx={{ mb: 2 }}>
          Bạn đang thay đổi phân quyền cho tài khoản <strong>{account?.email}</strong>.
        </DialogContentText>

        {/* Role Change Preview */}
        <Paper variant="outlined" sx={{ p: 2, mb: 3, borderRadius: 2, bgcolor: 'grey.50' }}>
          <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 700, display: 'block', mb: 1 }}>
            Xem trước thay đổi vai trò (Role Change Preview):
          </Typography>
          <Box sx={{ display: 'flex', alignItems: 'center', gap: 1.5 }}>
            <Box sx={{ p: 1, px: 2, bgcolor: 'white', borderRadius: 1.5, border: '1px solid', borderColor: 'divider' }}>
              <Typography variant="body2" sx={{ fontWeight: 700 }}>{currentRoleLabel}</Typography>
            </Box>
            <ArrowRight size={18} className="text-neutral-400 shrink-0" />
            <Box sx={{ p: 1, px: 2, bgcolor: 'primary.50', borderRadius: 1.5, border: '1px solid', borderColor: 'primary.200' }}>
              <Typography variant="body2" sx={{ fontWeight: 700, color: 'primary.main' }}>
                {newRoleLabel || '—'}
              </Typography>
            </Box>
          </Box>
        </Paper>

        <TextField
          select
          fullWidth
          label="Chọn vai trò mới"
          value={selectedRole}
          onChange={(e) => setSelectedRole(e.target.value)}
          disabled={isSubmitting}
          sx={{ mb: 2 }}
        >
          {ACCOUNT_ROLES.map((role) => (
            <MenuItem key={role.value} value={role.value}>
              {role.label}
            </MenuItem>
          ))}
        </TextField>

        {/* Re-login notice */}
        <Box sx={{ display: 'flex', alignItems: 'flex-start', gap: 1, p: 1.5, bgcolor: 'amber.50', borderRadius: 2, border: '1px solid', borderColor: 'amber.200' }}>
          <AlertCircle size={16} className="text-amber-700 mt-0.5 shrink-0" />
          <Typography variant="caption" sx={{ color: 'amber.900', fontWeight: 500 }}>
            <strong>Lưu ý:</strong> Sau khi thay đổi vai trò thành công, người dùng cần đăng xuất và đăng nhập lại để nhận JWT chứa bộ quyền mới.
          </Typography>
        </Box>
      </DialogContent>
      <DialogActions sx={{ px: 3, pb: 2 }}>
        <Button onClick={onClose} disabled={isSubmitting} color="inherit">
          Hủy
        </Button>
        <Button
          onClick={handleConfirm}
          color="primary"
          variant="contained"
          data-testid="change-role"
          disabled={isSubmitting || !selectedRole || currentRoleCode === selectedRole}
          startIcon={isSubmitting ? <CircularProgress size={20} color="inherit" /> : null}
        >
          Cập nhật phân quyền
        </Button>
      </DialogActions>
    </Dialog>
  )
}
