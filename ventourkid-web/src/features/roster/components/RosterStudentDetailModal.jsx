import {
  Box,
  Button,
  Chip,
  CircularProgress,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  Divider,
  Stack,
  Typography,
} from '@mui/material'
import { useEffect, useState } from 'react'
import { toast } from 'sonner'

import { rosterApi } from '../api/rosterApi'
import { displayPersonName, rosterStatusLabel } from '../constants'

function DetailRow({ label, value }) {
  return (
    <Stack spacing={0.25}>
      <Typography variant="caption" color="text.secondary" fontWeight={600}>
        {label}
      </Typography>
      <Typography variant="body2" fontWeight={500} color="text.primary" sx={{ wordBreak: 'break-word' }}>
        {value || '—'}
      </Typography>
    </Stack>
  )
}

/**
 * Loads decrypted student PII on open (list API returns masked fields only).
 */
export function RosterStudentDetailModal({ open, onClose, bookingId, studentId }) {
  const [loading, setLoading] = useState(false)
  const [student, setStudent] = useState(null)

  useEffect(() => {
    let cancelled = false

    async function load() {
      if (!open || !bookingId || !studentId) {
        setStudent(null)
        return
      }
      setLoading(true)
      try {
        const data = await rosterApi.getStudentDetail(bookingId, studentId)
        if (!cancelled) setStudent(data)
      } catch (error) {
        if (!cancelled) {
          toast.error(error?.message || 'Không thể tải chi tiết học sinh.')
          onClose?.()
        }
      } finally {
        if (!cancelled) setLoading(false)
      }
    }

    void load()
    return () => {
      cancelled = true
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps -- only reload when identity/open changes
  }, [open, bookingId, studentId])

  const displayName = displayPersonName(student?.fullName, student?.fullNameMasked, 'N/A')

  return (
    <Dialog open={open} onClose={onClose} fullWidth maxWidth="sm">
      <DialogTitle sx={{ fontWeight: 800, pb: 1 }}>Chi tiết học sinh</DialogTitle>
      <DialogContent dividers>
        {loading ? (
          <Stack direction="row" spacing={1.5} alignItems="center" justifyContent="center" sx={{ py: 4 }}>
            <CircularProgress size={22} />
            <Typography variant="body2" color="text.secondary">
              Đang giải mã thông tin...
            </Typography>
          </Stack>
        ) : student ? (
          <Stack spacing={2}>
            <Stack direction="row" spacing={1} alignItems="center" flexWrap="wrap">
              <Typography variant="h6" fontWeight={800}>
                {displayName}
              </Typography>
              {student.rosterStatus && (
                <Chip label={rosterStatusLabel(student.rosterStatus)} size="small" color="success" sx={{ fontWeight: 700 }} />
              )}
              {student.rowNumber != null && (
                <Chip label={`Dòng #${student.rowNumber}`} size="small" variant="outlined" />
              )}
            </Stack>

            <Divider />

            <Box
              sx={{
                display: 'grid',
                gap: 2,
                gridTemplateColumns: { xs: '1fr', sm: '1fr 1fr' },
              }}
            >
              <DetailRow label="Họ và tên" value={displayPersonName(student.fullName, student.fullNameMasked, 'N/A')} />
              <DetailRow label="Lớp" value={student.className ? `Lớp ${student.className}` : null} />
              <DetailRow label="Giới tính" value={student.gender} />
              <DetailRow label="Ngày sinh" value={student.dateOfBirth} />
              <DetailRow label="Phụ huynh" value={student.parentName} />
              <DetailRow label="SĐT phụ huynh" value={student.parentPhone || student.parentPhoneMasked} />
              <DetailRow label="Email liên hệ" value={student.parentEmail} />
            </Box>

            <DetailRow label="Ghi chú" value={student.notes} />
          </Stack>
        ) : (
          <Typography variant="body2" color="text.secondary">
            Không có dữ liệu.
          </Typography>
        )}
      </DialogContent>
      <DialogActions sx={{ px: 3, py: 2 }}>
        <Button onClick={onClose} variant="contained" sx={{ fontWeight: 700, textTransform: 'none' }}>
          Đóng
        </Button>
      </DialogActions>
    </Dialog>
  )
}

export default RosterStudentDetailModal
