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

function TripLinkOtpDialog({
  open,
  candidate,
  otpCode,
  onOtpCodeChange,
  onClose,
  onVerify,
  verifying = false,
  error = '',
}) {
  const handleKeyDown = (event) => {
    if (event.key === 'Enter' && otpCode?.length === 6 && !verifying) {
      event.preventDefault()
      onVerify()
    }
  }

  return (
    <Dialog open={open} onClose={verifying ? undefined : onClose} maxWidth="xs" fullWidth>
      <DialogTitle fontWeight={800}>Xác thực OTP</DialogTitle>
      <DialogContent>
        <Stack spacing={2} sx={{ pt: 0.5 }}>
          <Typography variant="body2" color="text.secondary">
            Nhập mã OTP đã gửi tới {candidate?.parentPhoneMasked || 'số điện thoại phụ huynh trong roster'} để liên kết chuyến đi của học sinh {candidate?.studentDisplayName || ''}.
          </Typography>
          {error && <Alert severity="warning">{error}</Alert>}
          <TextField
            autoFocus
            fullWidth
            value={otpCode}
            onChange={(event) => onOtpCodeChange(event.target.value.replace(/\D/g, '').slice(0, 6))}
            onKeyDown={handleKeyDown}
            label="Mã OTP"
            inputProps={{ inputMode: 'numeric', pattern: '[0-9]*', maxLength: 6 }}
          />
        </Stack>
      </DialogContent>
      <DialogActions sx={{ px: 3, pb: 2 }}>
        <Button onClick={onClose} disabled={verifying} sx={{ textTransform: 'none', fontWeight: 700 }}>
          Hủy
        </Button>
        <Button
          variant="contained"
          onClick={onVerify}
          disabled={verifying || otpCode.length !== 6}
          sx={{ textTransform: 'none', fontWeight: 700 }}
        >
          {verifying ? <CircularProgress size={20} color="inherit" /> : 'Xác thực'}
        </Button>
      </DialogActions>
    </Dialog>
  )
}

export default TripLinkOtpDialog
