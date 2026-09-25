import { useState } from 'react'
import {
  Alert,
  Box,
  Button,
  Chip,
  CircularProgress,
  Dialog,
  DialogActions,
  DialogContent,
  DialogContentText,
  DialogTitle,
  Divider,
  Stack,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TableRow,
  Typography,
} from '@mui/material'
import SendIcon from '@mui/icons-material/Send'
import CheckCircleOutlineIcon from '@mui/icons-material/CheckCircleOutlined'
import PhoneOutlinedIcon from '@mui/icons-material/PhoneOutlined'
import PersonOffIcon from '@mui/icons-material/PersonOff'
import { fieldInvitationApi } from '../api/parentInvitationApi'
import { accompanyingRoleLabel, displayPersonName } from '../constants'

const OUTCOME_CONFIG = {
  INVITED: {
    label: 'Đã gửi lời mời',
    color: 'success',
    description: 'Đã gửi qua email (ưu tiên) hoặc SMS',
  },
  RESENT: {
    label: 'Gửi lại',
    color: 'info',
    description: 'Đã gửi lại lời mời qua email/SMS',
  },
  LINKED_EXISTING: {
    label: 'Đã liên kết',
    color: 'default',
    description: 'Đã gắn với tài khoản sẵn có (không gửi lời mời mới)',
  },
  SKIPPED_NO_PHONE: {
    label: 'Bỏ qua — Thiếu SĐT',
    color: 'warning',
    description: 'Không tìm thấy SĐT trong hồ sơ',
  },
  SKIPPED_NO_CONTACT: {
    label: 'Bỏ qua — Thiếu email/SĐT',
    color: 'warning',
    description: 'Cần ít nhất email hoặc SĐT để gửi lời mời',
  },
  SKIPPED_ROLE: {
    label: 'Bỏ qua — Sai vai trò',
    color: 'warning',
    description: 'Chỉ hỗ trợ Giáo viên / Phụ huynh đi kèm',
  },
  FAILED: {
    label: 'Thất bại',
    color: 'error',
    description: 'Xảy ra lỗi khi gửi lời mời',
  },
}

function OutcomeChip({ outcome }) {
  const config = OUTCOME_CONFIG[outcome] ?? { label: outcome, color: 'default' }
  return (
    <Chip
      label={config.label}
      color={config.color}
      size="small"
      sx={{ fontWeight: 700, fontSize: '0.7rem' }}
    />
  )
}

export function InviteFieldAdultDialog({
  open,
  onClose,
  operationPlanId,
  selectedAdults = [],
  isResend = false,
  onSuccess,
}) {
  const [loading, setLoading] = useState(false)
  const [result, setResult] = useState(null)
  const [error, setError] = useState(null)

  const title = isResend ? 'Gửi lại lời mời cho GV/PH đi kèm' : 'Mời GV/PH cài đặt ứng dụng'

  async function handleConfirm() {
    if (!operationPlanId) return
    setLoading(true)
    setError(null)
    try {
      const ids = selectedAdults.map((a) => a.id)
      const response = isResend
        ? await fieldInvitationApi.resendFieldInvitations(operationPlanId, ids)
        : await fieldInvitationApi.inviteFieldAdults(operationPlanId, ids)
      setResult(response)
      if (onSuccess) onSuccess(response)
    } catch (err) {
      setError(err?.message ?? 'Lỗi không xác định. Vui lòng thử lại.')
    } finally {
      setLoading(false)
    }
  }

  function handleClose() {
    setResult(null)
    setError(null)
    onClose()
  }

  const s = result?.summary
  const summaryItems = result
    ? [
        { label: `${s.invited} mời mới`, color: 'success' },
        { label: `${s.resent} gửi lại`, color: 'info' },
        { label: `${s.linkedExisting} đã liên kết`, color: 'default' },
        s.skippedNoPhone > 0 && { label: `${s.skippedNoPhone} thiếu liên hệ`, color: 'warning' },
        s.skippedRole > 0 && { label: `${s.skippedRole} sai vai trò`, color: 'warning' },
        s.failed > 0 && { label: `${s.failed} thất bại`, color: 'error' },
      ].filter(Boolean)
    : []

  return (
    <Dialog
      open={open}
      onClose={!loading ? handleClose : undefined}
      maxWidth="md"
      fullWidth
      PaperProps={{ sx: { borderRadius: 3 } }}
    >
      <DialogTitle sx={{ pb: 1, fontWeight: 800, fontSize: '1.15rem' }}>
        <Stack direction="row" spacing={1.5} sx={{ alignItems: 'center' }}>
          <SendIcon color="primary" fontSize="small" />
          <span>{title}</span>
        </Stack>
      </DialogTitle>
      <Divider />
      <DialogContent sx={{ pt: 2 }}>
        {!result && (
          <>
            <DialogContentText sx={{ mb: 2 }}>
              Hệ thống sẽ gửi lời mời cài đặt ứng dụng (ưu tiên email, thiếu/lỗi email thì SMS) cho{' '}
              <b>{selectedAdults.length}</b> giáo viên/phụ huynh đã chọn.
              {!isResend && (
                <> Link kích hoạt có hiệu lực <b>72 giờ</b>.</>
              )}
            </DialogContentText>
            <Alert severity="info" icon={<PhoneOutlinedIcon />} sx={{ mb: 2 }}>
              Cần ít nhất email hoặc SĐT hợp lệ; chỉ mời vai trò Giáo viên hoặc Phụ huynh đi kèm.
            </Alert>
            <Box sx={{ mt: 2 }}>
              <Typography variant="subtitle2" sx={{ fontWeight: 700, mb: 1 }}>
                Danh sách người đi kèm đã chọn ({selectedAdults.length})
              </Typography>
              <TableContainer sx={{ maxHeight: 200, border: '1px solid', borderColor: 'divider', borderRadius: 1.5 }}>
                <Table size="small" stickyHeader>
                  <TableHead>
                    <TableRow>
                      <TableCell sx={{ fontWeight: 700, bgcolor: 'grey.50', pl: 2 }}>Họ tên</TableCell>
                      <TableCell sx={{ fontWeight: 700, bgcolor: 'grey.50' }}>Vai trò</TableCell>
                      <TableCell sx={{ fontWeight: 700, bgcolor: 'grey.50' }}>SĐT</TableCell>
                    </TableRow>
                  </TableHead>
                  <TableBody>
                    {selectedAdults.map((a) => (
                      <TableRow key={a.id}>
                        <TableCell sx={{ pl: 2 }}>
                          <Typography variant="body2" sx={{ fontWeight: 600 }}>
                            {displayPersonName(a.fullName, a.fullNameMasked, 'N/A')}
                          </Typography>
                        </TableCell>
                        <TableCell>
                          <Typography variant="caption" color="text.secondary">
                            {accompanyingRoleLabel(a.participantRole)}
                          </Typography>
                        </TableCell>
                        <TableCell>
                          {a.phone || a.phoneMasked ? (
                            <Stack direction="row" spacing={0.5} sx={{ alignItems: 'center' }}>
                              <PhoneOutlinedIcon sx={{ fontSize: 14, color: 'text.secondary' }} />
                              <Typography variant="body2">{a.phone || a.phoneMasked}</Typography>
                            </Stack>
                          ) : (
                            <Stack direction="row" spacing={0.5} sx={{ alignItems: 'center' }}>
                              <PersonOffIcon sx={{ fontSize: 14, color: 'warning.main' }} />
                              <Typography variant="caption" color="warning.main">
                                Thiếu SĐT
                              </Typography>
                            </Stack>
                          )}
                        </TableCell>
                      </TableRow>
                    ))}
                  </TableBody>
                </Table>
              </TableContainer>
            </Box>
          </>
        )}
        {result && (
          <>
            <Stack direction="row" spacing={1} sx={{ mb: 2, flexWrap: 'wrap' }}>
              <CheckCircleOutlineIcon color="success" />
              <Typography variant="subtitle2" color="success.main" sx={{ fontWeight: 700 }}>
                Xử lý hoàn tất!
              </Typography>
              {summaryItems.map((item, idx) => (
                <Chip key={idx} label={item.label} color={item.color} size="small" sx={{ fontWeight: 700 }} />
              ))}
            </Stack>
            <TableContainer sx={{ maxHeight: 320, border: '1px solid', borderColor: 'divider', borderRadius: 1.5 }}>
              <Table size="small" stickyHeader>
                <TableHead>
                  <TableRow>
                    <TableCell sx={{ fontWeight: 700, bgcolor: 'grey.50', pl: 2 }}>Họ tên</TableCell>
                    <TableCell sx={{ fontWeight: 700, bgcolor: 'grey.50' }}>SĐT</TableCell>
                    <TableCell sx={{ fontWeight: 700, bgcolor: 'grey.50' }}>Kết quả</TableCell>
                    <TableCell sx={{ fontWeight: 700, bgcolor: 'grey.50' }}>Chi tiết</TableCell>
                  </TableRow>
                </TableHead>
                <TableBody>
                  {result.results.map((r) => {
                    const selected = selectedAdults.find((a) => a.id === r.accompanyingId)
                    const displayName = displayPersonName(
                      selected?.fullName || r.fullName,
                      r.fullNameMasked,
                      '—',
                    )
                    const displayPhone =
                      selected?.phone
                      || r.phone
                      || r.phoneMasked
                      || '—'
                    return (
                    <TableRow key={r.accompanyingId}>
                      <TableCell sx={{ pl: 2 }}>
                        <Typography variant="body2" sx={{ fontWeight: 600 }}>
                          {displayName}
                        </Typography>
                      </TableCell>
                      <TableCell>
                        <Typography variant="body2">{displayPhone}</Typography>
                      </TableCell>
                      <TableCell>
                        <OutcomeChip outcome={r.outcome} />
                      </TableCell>
                      <TableCell>
                        <Typography variant="caption" color="text.secondary">
                          {r.errorMessage ?? OUTCOME_CONFIG[r.outcome]?.description ?? ''}
                        </Typography>
                      </TableCell>
                    </TableRow>
                    )
                  })}
                </TableBody>
              </Table>
            </TableContainer>
          </>
        )}
        {error && (
          <Alert severity="error" sx={{ mt: 2 }}>
            {error}
          </Alert>
        )}
      </DialogContent>
      <Divider />
      <DialogActions sx={{ px: 3, py: 2, gap: 1 }}>
        {!result ? (
          <>
            <Button
              onClick={handleClose}
              disabled={loading}
              variant="outlined"
              color="inherit"
            >
              Hủy
            </Button>
            <Button
              onClick={handleConfirm}
              disabled={loading || selectedAdults.length === 0}
              variant="contained"
              startIcon={loading ? <CircularProgress size={16} /> : <SendIcon />}
              color="primary"
            >
              {loading ? 'Đang gửi...' : isResend ? 'Gửi lại lời mời' : `Gửi lời mời (${selectedAdults.length})`}
            </Button>
          </>
        ) : (
          <Button onClick={handleClose} variant="contained" color="primary">
            Đóng
          </Button>
        )}
      </DialogActions>
    </Dialog>
  )
}

export default InviteFieldAdultDialog
