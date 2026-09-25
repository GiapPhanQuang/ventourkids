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
import WarningAmberIcon from '@mui/icons-material/WarningAmber'
import PhoneOutlinedIcon from '@mui/icons-material/PhoneOutlined'
import PersonOffIcon from '@mui/icons-material/PersonOff'
import { parentInvitationApi } from '../api/parentInvitationApi'
import { displayPersonName } from '../constants'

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
  LINKED_EXISTING_ACTIVE: {
    label: 'Đã liên kết',
    color: 'default',
    description: 'Phụ huynh đã có tài khoản kích hoạt',
  },
  SKIPPED_NO_PHONE: {
    label: 'Bỏ qua — Thiếu SĐT',
    color: 'warning',
    description: 'Không tìm thấy SĐT phụ huynh trong hồ sơ',
  },
  SKIPPED_NO_CONTACT: {
    label: 'Bỏ qua — Thiếu email/SĐT',
    color: 'warning',
    description: 'Cần ít nhất email hoặc SĐT phụ huynh để gửi lời mời',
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

/**
 * Confirmation and result dialog for inviting parents of selected roster students.
 *
 * Props:
 *   open              {boolean}   — whether dialog is visible
 *   onClose           {function}  — called to close dialog
 *   operationPlanId   {string}    — UUID of the operation plan
 *   selectedStudents  {object[]}  — selected student rows (must have .id, .fullName, .parentPhoneMasked)
 *   isResend          {boolean}   — if true, calls /resend instead of /invite
 *   onSuccess         {function}  — called after successful batch (receives response)
 */
export function InviteParentDialog({
  open,
  onClose,
  operationPlanId,
  selectedStudents = [],
  isResend = false,
  onSuccess,
}) {
  const [loading, setLoading] = useState(false)
  const [result, setResult] = useState(null) // ParentInvitationBatchResponse | null
  const [error, setError] = useState(null)

  const title = isResend ? 'Gửi lại lời mời phụ huynh' : 'Mời phụ huynh (email / SMS)'

  async function handleConfirm() {
    if (!operationPlanId) return
    setLoading(true)
    setError(null)
    try {
      const ids = selectedStudents.map((s) => s.id)
      const response = isResend
        ? await parentInvitationApi.resendInvitations(operationPlanId, ids)
        : await parentInvitationApi.inviteParents(operationPlanId, ids)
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

  // Summary badges
  const s = result?.summary
  const summaryItems = result
    ? [
        { label: `${s.invited} mời mới`, color: 'success' },
        { label: `${s.resent} gửi lại`, color: 'info' },
        { label: `${s.linkedExistingActive} đã liên kết`, color: 'default' },
        s.skippedNoPhone > 0 && { label: `${s.skippedNoPhone} bỏ qua`, color: 'warning' },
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
        {/* Phase 1: Confirmation */}
        {!result && (
          <>
            <DialogContentText sx={{ mb: 2 }}>
              Hệ thống sẽ gửi lời mời (ưu tiên email, thiếu/lỗi email thì SMS) cho phụ huynh của{' '}
              <b>{selectedStudents.length}</b> học sinh đã chọn.
              {!isResend && (
                <> Link kích hoạt tài khoản có hiệu lực <b>72 giờ</b>.</>
              )}
              {isResend && (
                <> Chỉ những phụ huynh chưa kích hoạt tài khoản mới nhận lời mời mới.</>
              )}
            </DialogContentText>

            <Alert severity="info" icon={<PhoneOutlinedIcon />} sx={{ mb: 2 }}>
              Cần ít nhất email hoặc SĐT phụ huynh. Phụ huynh đã kích hoạt sẽ được liên kết, không gửi lại lời mời.
            </Alert>

            <Alert severity="warning" icon={<WarningAmberIcon />}>
              Không gửi mật khẩu qua email/SMS. Phụ huynh tự đặt mật khẩu khi kích hoạt tài khoản.
            </Alert>

            {/* Selected student preview */}
            <Box sx={{ mt: 2 }}>
              <Typography variant="subtitle2" sx={{ fontWeight: 700, mb: 1 }}>
                Danh sách học sinh đã chọn ({selectedStudents.length})
              </Typography>
              <TableContainer sx={{ maxHeight: 200, border: '1px solid', borderColor: 'divider', borderRadius: 1.5 }}>
                <Table size="small" stickyHeader>
                  <TableHead>
                    <TableRow>
                      <TableCell sx={{ fontWeight: 700, bgcolor: 'grey.50', pl: 2 }}>Học sinh</TableCell>
                      <TableCell sx={{ fontWeight: 700, bgcolor: 'grey.50' }}>SĐT Phụ huynh</TableCell>
                    </TableRow>
                  </TableHead>
                  <TableBody>
                    {selectedStudents.map((s) => (
                      <TableRow key={s.id}>
                        <TableCell sx={{ pl: 2 }}>
                          <Typography variant="body2" sx={{ fontWeight: 600 }}>
                            {displayPersonName(s.fullName, s.fullNameMasked, 'N/A')}
                          </Typography>
                          {s.className && (
                            <Typography variant="caption" color="text.secondary">
                              Lớp {s.className}
                            </Typography>
                          )}
                        </TableCell>
                        <TableCell>
                          {s.parentPhoneMasked ? (
                            <Stack direction="row" spacing={0.5} sx={{ alignItems: 'center' }}>
                              <PhoneOutlinedIcon sx={{ fontSize: 14, color: 'text.secondary' }} />
                              <Typography variant="body2">{s.parentPhoneMasked}</Typography>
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

        {/* Phase 2: Results */}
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
                    <TableCell sx={{ fontWeight: 700, bgcolor: 'grey.50', pl: 2 }}>Học sinh</TableCell>
                    <TableCell sx={{ fontWeight: 700, bgcolor: 'grey.50' }}>SĐT Phụ huynh</TableCell>
                    <TableCell sx={{ fontWeight: 700, bgcolor: 'grey.50' }}>Kết quả</TableCell>
                    <TableCell sx={{ fontWeight: 700, bgcolor: 'grey.50' }}>Chi tiết</TableCell>
                  </TableRow>
                </TableHead>
                <TableBody>
                  {result.results.map((r) => (
                    <TableRow key={r.rosterStudentId}>
                      <TableCell sx={{ pl: 2 }}>
                        <Typography variant="body2" sx={{ fontWeight: 600 }}>
                          {displayPersonName(r.studentDisplayName, null, r.rosterStudentId || '—')}
                        </Typography>
                      </TableCell>
                      <TableCell>
                        <Typography variant="body2">{r.parentPhoneMasked ?? '—'}</Typography>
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
                  ))}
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
              id="invite-parent-dialog-cancel-btn"
              onClick={handleClose}
              disabled={loading}
              variant="outlined"
              color="inherit"
            >
              Hủy
            </Button>
            <Button
              id="invite-parent-dialog-confirm-btn"
              onClick={handleConfirm}
              disabled={loading || selectedStudents.length === 0}
              variant="contained"
              startIcon={loading ? <CircularProgress size={16} /> : <SendIcon />}
              color="primary"
            >
              {loading
                ? 'Đang gửi...'
                : isResend
                ? 'Gửi lại lời mời'
                : `Gửi lời mời (${selectedStudents.length})`}
            </Button>
          </>
        ) : (
          <Button
            id="invite-parent-dialog-done-btn"
            onClick={handleClose}
            variant="contained"
            color="primary"
          >
            Đóng
          </Button>
        )}
      </DialogActions>
    </Dialog>
  )
}

export default InviteParentDialog
