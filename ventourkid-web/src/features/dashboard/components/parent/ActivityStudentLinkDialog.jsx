import {
  Alert,
  Button,
  CircularProgress,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  Stack,
  TextField,
  Typography,
} from '@mui/material'

function ActivityStudentLinkDialog({
  open,
  activity,
  form,
  onFormChange,
  onClose,
  onSubmit,
  submitting = false,
  error = '',
}) {
  const hasIdentityNumber = Boolean(form.identityNumber?.trim())
  const hasFallback = Boolean(form.fullName?.trim()) && Boolean(form.dateOfBirth)
  const canSubmit = hasIdentityNumber || hasFallback

  const updateField = (field) => (event) => {
    onFormChange({ ...form, [field]: event.target.value })
  }

  return (
    <Dialog open={open} onClose={submitting ? undefined : onClose} maxWidth="sm" fullWidth>
      <DialogTitle fontWeight={800}>Liên kết học sinh</DialogTitle>
      <DialogContent>
        <Stack spacing={2.25} sx={{ pt: 0.5 }}>
          <Typography variant="body2" color="text.secondary">
            Tìm học sinh trong hoạt động {activity?.tourName || 'đang chờ liên kết'} bằng mã định danh. Nếu không có mã định danh, nhập họ tên và ngày sinh đúng như roster để xác minh bằng fallback key.
          </Typography>

          {error && <Alert severity="warning">{error}</Alert>}

          <TextField
            autoFocus
            fullWidth
            label="Mã định danh học sinh"
            placeholder="Nhập mã định danh nếu nhà trường có cung cấp"
            value={form.identityNumber}
            onChange={updateField('identityNumber')}
            disabled={submitting}
          />

          <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 700 }}>
            Không có mã định danh? Dùng thông tin fallback
          </Typography>

          <TextField
            fullWidth
            label="Họ và tên học sinh"
            value={form.fullName}
            onChange={updateField('fullName')}
            disabled={submitting || hasIdentityNumber}
          />

          <TextField
            fullWidth
            type="date"
            label="Ngày sinh"
            value={form.dateOfBirth}
            onChange={updateField('dateOfBirth')}
            disabled={submitting || hasIdentityNumber}
            InputLabelProps={{ shrink: true }}
          />
        </Stack>
      </DialogContent>
      <DialogActions sx={{ px: 3, pb: 2 }}>
        <Button onClick={onClose} disabled={submitting} sx={{ textTransform: 'none', fontWeight: 700 }}>
          Hủy
        </Button>
        <Button
          variant="contained"
          onClick={onSubmit}
          disabled={submitting || !canSubmit}
          sx={{ textTransform: 'none', fontWeight: 700 }}
        >
          {submitting ? <CircularProgress size={20} color="inherit" /> : 'Gửi OTP'}
        </Button>
      </DialogActions>
    </Dialog>
  )
}

export default ActivityStudentLinkDialog
