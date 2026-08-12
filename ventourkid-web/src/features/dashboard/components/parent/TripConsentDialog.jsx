import { useState } from 'react'
import { Alert, Button, Checkbox, Dialog, DialogActions, DialogContent, DialogTitle, FormControlLabel, Stack, TextField, Typography } from '@mui/material'
import { sendTripConsentOtp, submitTripConsents } from '../../api/parentDashboardApi'

const DEFAULT_MANDATORY_TERMS =
  'Tham gia chuyến đi bao gồm xử lý bắt buộc: GPS xe, ảnh/video nội bộ (không quảng cáo), và livestream nội bộ có kiểm soát người xem.'

export default function TripConsentDialog({ open, child, tour, onClose, onSaved }) {
  const [faceAuthorized, setFaceAuthorized] = useState(false)
  const [acceptedTerms, setAcceptedTerms] = useState(false)
  const [otpCode, setOtpCode] = useState('')
  const [saving, setSaving] = useState(false)
  const [sendingOtp, setSendingOtp] = useState(false)
  const [otpSentTo, setOtpSentTo] = useState('')
  const [error, setError] = useState('')

  const submit = async () => {
    if (!acceptedTerms) {
      setError('Bạn cần chấp nhận điều khoản vận hành bắt buộc của chuyến đi.')
      return
    }
    setSaving(true); setError('')
    try {
      await submitTripConsents(child.rosterStudentId, {
        operationPlanId: tour.tour_id,
        noticeVersion: 'trip-consent-v1',
        otpCode,
        scopes: { FACE_ATTENDANCE: faceAuthorized },
        acceptedMandatoryTerms: true,
      })
      onSaved?.(); onClose()
    } catch (e) { setError(e?.message || 'Không thể lưu đồng thuận.') } finally { setSaving(false) }
  }

  const sendOtp = async () => {
    if (!child?.rosterStudentId || !tour?.tour_id) return
    setSendingOtp(true); setError('')
    try {
      const result = await sendTripConsentOtp(child.rosterStudentId, tour.tour_id)
      setOtpSentTo(result?.maskedPhone || result?.parentPhoneMasked || 'số điện thoại đã đăng ký')
    } catch (e) { setError(e?.message || 'Không thể gửi mã OTP.') } finally { setSendingOtp(false) }
  }

  return <Dialog open={open} onClose={onClose} fullWidth maxWidth="sm">
    <DialogTitle>Đồng thuận dữ liệu cho chuyến đi</DialogTitle>
    <DialogContent><Stack spacing={1.5} sx={{ pt: 1 }}>
      <Typography variant="body2" color="text.secondary">
        Xác nhận điều khoản chuyến và lựa chọn điểm danh khuôn mặt cho {child?.fullName || 'học sinh'}.
      </Typography>
      <Alert severity="warning" sx={{ alignItems: 'flex-start' }}>
        <Typography variant="subtitle2" sx={{ fontWeight: 700, mb: 0.5 }}>Điều khoản vận hành bắt buộc</Typography>
        <Typography variant="body2">{DEFAULT_MANDATORY_TERMS}</Typography>
      </Alert>
      <FormControlLabel
        control={<Checkbox checked={acceptedTerms} onChange={(e) => setAcceptedTerms(e.target.checked)} />}
        label="Tôi chấp nhận điều khoản GPS / media nội bộ / livestream của chuyến đi."
      />
      <FormControlLabel
        control={<Checkbox checked={faceAuthorized} onChange={(e) => setFaceAuthorized(e.target.checked)} />}
        label={<span><b>Điểm danh khuôn mặt (tùy chọn)</b><br /><small>Từ chối: giáo viên điểm danh thủ công.</small></span>}
      />
      <Stack direction="row" spacing={1} alignItems="flex-start">
        <TextField
          fullWidth
          label="Mã OTP xác nhận"
          value={otpCode}
          onChange={(e) => setOtpCode(e.target.value.replace(/\D/g, '').slice(0, 6))}
          inputProps={{ inputMode: 'numeric', maxLength: 6 }}
          helperText={otpSentTo ? `Mã đã gửi tới ${otpSentTo}.` : 'Gửi mã OTP tới số điện thoại đã đăng ký trước khi xác nhận.'}
        />
        <Button sx={{ minWidth: 112, mt: .5 }} onClick={sendOtp} disabled={sendingOtp}>
          {sendingOtp ? 'Đang gửi…' : otpSentTo ? 'Gửi lại' : 'Gửi OTP'}
        </Button>
      </Stack>
      {error && <Alert severity="error">{error}</Alert>}
    </Stack></DialogContent>
    <DialogActions>
      <Button onClick={onClose}>Để sau</Button>
      <Button variant="contained" disabled={saving || otpCode.length !== 6 || !acceptedTerms} onClick={submit}>
        {saving ? 'Đang xác nhận…' : 'Xác nhận'}
      </Button>
    </DialogActions>
  </Dialog>
}
