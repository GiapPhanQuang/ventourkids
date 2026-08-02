import { useState } from 'react'
import { Alert, Button, Checkbox, Dialog, DialogActions, DialogContent, DialogTitle, FormControlLabel, Stack, TextField, Typography } from '@mui/material'
import { sendTripConsentOtp, submitTripConsents } from '../../api/parentDashboardApi'

const SCOPES = [
  ['FACE_ATTENDANCE', 'Điểm danh khuôn mặt', 'Từ chối: giáo viên điểm danh thủ công.'],
  ['GPS_TRACKING', 'Vị trí GPS (xe và cá nhân)', 'Theo dõi vị trí xe và thiết bị GPS cá nhân trong thời gian tour.'],
  ['MEDIA_VISIBILITY', 'Ảnh và video', 'Cho phép chụp, lưu và chia sẻ trong phạm vi đã thông báo.'],
  ['LIVESTREAM_ACCESS', 'Livestream', 'Cho phép con xuất hiện trong buổi phát trực tiếp của tour.'],
]

export default function TripConsentDialog({ open, child, tour, onClose, onSaved }) {
  const [scopes, setScopes] = useState({})
  const [otpCode, setOtpCode] = useState('')
  const [saving, setSaving] = useState(false)
  const [sendingOtp, setSendingOtp] = useState(false)
  const [otpSentTo, setOtpSentTo] = useState('')
  const [error, setError] = useState('')
  const submit = async () => {
    setSaving(true); setError('')
    try {
      await submitTripConsents(child.rosterStudentId, { operationPlanId: tour.tour_id, noticeVersion: 'trip-consent-v1', otpCode, scopes })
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
      <Typography variant="body2" color="text.secondary">Chọn riêng từng mục đích cho {child?.fullName || 'học sinh'}. Bạn có thể thay đổi sau.</Typography>
      {SCOPES.map(([key, title, hint]) => <FormControlLabel key={key} control={<Checkbox checked={Boolean(scopes[key])} onChange={(e) => setScopes((s) => ({ ...s, [key]: e.target.checked }))} />} label={<span><b>{title}</b><br /><small>{hint}</small></span>} />)}
      <Stack direction="row" spacing={1} alignItems="flex-start"><TextField fullWidth label="Mã OTP xác nhận" value={otpCode} onChange={(e) => setOtpCode(e.target.value.replace(/\D/g, '').slice(0, 6))} inputProps={{ inputMode: 'numeric', maxLength: 6 }} helperText={otpSentTo ? `Mã đã gửi tới ${otpSentTo}.` : 'Gửi mã OTP tới số điện thoại đã đăng ký trước khi xác nhận.'} /><Button sx={{ minWidth: 112, mt: .5 }} onClick={sendOtp} disabled={sendingOtp}>{sendingOtp ? 'Đang gửi…' : otpSentTo ? 'Gửi lại' : 'Gửi OTP'}</Button></Stack>
      {error && <Alert severity="error">{error}</Alert>}
    </Stack></DialogContent>
    <DialogActions><Button onClick={onClose}>Để sau</Button><Button variant="contained" disabled={saving || otpCode.length !== 6} onClick={submit}>{saving ? 'Đang xác nhận…' : 'Xác nhận đồng thuận'}</Button></DialogActions>
  </Dialog>
}
