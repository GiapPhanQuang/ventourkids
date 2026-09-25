import { useEffect, useState } from 'react'
import {
  Box,
  Button,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  FormControl,
  InputLabel,
  MenuItem,
  Select,
  Stack,
  TextField,
  Typography,
} from '@mui/material'
import { toast } from 'sonner'

import { rosterApi } from '../api/rosterApi'
import { displayPersonName } from '../constants'

const EMPTY_FORM = {
  fullName: '',
  dateOfBirth: '',
  className: '',
  parentPhone: '',
  identityNumber: '',
  studentCode: '',
  gender: '',
  parentName: '',
  parentEmail: '',
  notes: '',
}

const PARENT_EMAIL_REGEX = /^[^\s@]+@[^\s@]+\.[^\s@]+$/

function toInputDate(value) {
  if (!value) return ''
  // Accept ISO or already yyyy-MM-dd
  if (/^\d{4}-\d{2}-\d{2}/.test(value)) return value.slice(0, 10)
  const match = value.match(/^(\d{1,2})[/.-](\d{1,2})[/.-](\d{4})$/)
  if (match) {
    const [, d, m, y] = match
    return `${y}-${m.padStart(2, '0')}-${d.padStart(2, '0')}`
  }
  return value
}

/**
 * Add / edit one roster student without re-importing Excel.
 */
export default function RosterStudentFormDialog({
  open,
  mode = 'create',
  bookingId,
  studentId = null,
  onClose,
  onSaved,
}) {
  const isEdit = mode === 'edit'
  const [form, setForm] = useState(EMPTY_FORM)
  const [loadingDetail, setLoadingDetail] = useState(false)
  const [saving, setSaving] = useState(false)

  useEffect(() => {
    let cancelled = false
    async function load() {
      if (!open) return
      if (!isEdit || !bookingId || !studentId) {
        setForm(EMPTY_FORM)
        return
      }
      setLoadingDetail(true)
      try {
        const detail = await rosterApi.getStudentDetail(bookingId, studentId)
        if (cancelled) return
        setForm({
          fullName: displayPersonName(detail.fullName, detail.fullNameMasked, ''),
          dateOfBirth: toInputDate(detail.dateOfBirth),
          className: detail.className || '',
          parentPhone: detail.parentPhone || '',
          identityNumber: '',
          studentCode: '',
          gender: detail.gender || '',
          parentName: displayPersonName(detail.parentName, null, ''),
          parentEmail: detail.parentEmail || '',
          notes: detail.notes || '',
        })
      } catch (error) {
        if (!cancelled) {
          toast.error(error?.message || 'Không tải được thông tin học sinh.')
          onClose?.()
        }
      } finally {
        if (!cancelled) setLoadingDetail(false)
      }
    }
    void load()
    return () => {
      cancelled = true
    }
  }, [open, isEdit, bookingId, studentId, onClose])

  const setField = (key, value) => setForm((current) => ({ ...current, [key]: value }))
  const normalizedParentEmail = form.parentEmail.trim().toLowerCase()
  const parentEmailError = !normalizedParentEmail
    ? 'Email phụ huynh là bắt buộc.'
    : !PARENT_EMAIL_REGEX.test(normalizedParentEmail)
      ? 'Email phụ huynh không hợp lệ.'
      : ''

  const handleSave = async () => {
    if (!bookingId) return
    if (!form.fullName.trim() || !form.className.trim() || !form.parentPhone.trim() || !form.dateOfBirth) {
      toast.error('Vui lòng điền họ tên, lớp, SĐT phụ huynh và ngày sinh.')
      return
    }
    if (!isEdit && !form.identityNumber.trim() && !form.studentCode.trim()) {
      toast.error('Thêm mới cần Mã định danh hoặc Mã học sinh.')
      return
    }
    if (!normalizedParentEmail) {
      toast.error('Email phụ huynh là bắt buộc.')
      return
    }
    if (!PARENT_EMAIL_REGEX.test(normalizedParentEmail)) {
      toast.error('Email phụ huynh không hợp lệ.')
      return
    }

    setSaving(true)
    try {
      const payload = {
        fullName: form.fullName.trim(),
        className: form.className.trim(),
        parentPhone: form.parentPhone.trim(),
        dateOfBirth: form.dateOfBirth,
        gender: form.gender.trim() || null,
        parentName: form.parentName.trim() || null,
        parentEmail: normalizedParentEmail,
        studentCode: form.studentCode.trim() || null,
        identityNumber: form.identityNumber.trim() || null,
        notes: form.notes.trim() || null,
      }
      if (isEdit) {
        const updated = await rosterApi.updateStudent(bookingId, studentId, payload)
        toast.success('Đã cập nhật học sinh.')
        onSaved?.(updated)
      } else {
        const created = await rosterApi.createStudent(bookingId, payload)
        toast.success('Đã thêm học sinh.')
        onSaved?.(created)
      }
      onClose?.()
    } catch (error) {
      toast.error(error?.message || 'Không lưu được học sinh.')
    } finally {
      setSaving(false)
    }
  }

  return (
    <Dialog open={open} onClose={saving ? undefined : onClose} fullWidth maxWidth="sm">
      <DialogTitle sx={{ fontWeight: 800 }}>
        {isEdit ? 'Sửa học sinh' : 'Thêm học sinh'}
      </DialogTitle>
      <DialogContent dividers>
        {loadingDetail ? (
          <Typography variant="body2" color="text.secondary">
            Đang tải…
          </Typography>
        ) : (
          <Stack spacing={2} sx={{ pt: 1 }}>
            <TextField
              label="Họ tên *"
              value={form.fullName}
              onChange={(e) => setField('fullName', e.target.value)}
              fullWidth
              size="small"
              disabled={saving}
            />
            <Stack direction={{ xs: 'column', sm: 'row' }} spacing={2}>
              <TextField
                label="Ngày sinh *"
                type={form.dateOfBirth ? 'date' : 'text'}
                onFocus={(e) => { e.target.type = 'date' }}
                onBlur={(e) => { if (!form.dateOfBirth) e.target.type = 'text' }}
                value={form.dateOfBirth}
                onChange={(e) => setField('dateOfBirth', e.target.value)}
                fullWidth
                size="small"
                disabled={saving}
              />
              <TextField
                label="Lớp *"
                value={form.className}
                onChange={(e) => setField('className', e.target.value)}
                fullWidth
                size="small"
                disabled={saving}
              />
            </Stack>
            <Stack direction={{ xs: 'column', sm: 'row' }} spacing={2}>
              <TextField
                label="SĐT phụ huynh *"
                value={form.parentPhone}
                onChange={(e) => setField('parentPhone', e.target.value)}
                fullWidth
                size="small"
                disabled={saving}
              />
              <FormControl fullWidth size="small">
                <InputLabel>Giới tính</InputLabel>
                <Select
                  label="Giới tính"
                  value={form.gender}
                  onChange={(e) => setField('gender', e.target.value)}
                  disabled={saving}
                >
                  <MenuItem value="">—</MenuItem>
                  <MenuItem value="Nam">Nam</MenuItem>
                  <MenuItem value="Nữ">Nữ</MenuItem>
                  <MenuItem value="Khác">Khác</MenuItem>
                </Select>
              </FormControl>
            </Stack>
            <Stack direction={{ xs: 'column', sm: 'row' }} spacing={2}>
              <TextField
                label={isEdit ? 'Mã định danh (để trống = giữ)' : 'Mã định danh *'}
                value={form.identityNumber}
                onChange={(e) => setField('identityNumber', e.target.value)}
                fullWidth
                size="small"
                disabled={saving}
                helperText={isEdit ? 'Chỉ nhập nếu cần đổi CCCD/định danh' : 'Bắt buộc nếu không có mã HS'}
              />
              <TextField
                label={isEdit ? 'Mã HS (để trống = giữ)' : 'Mã HS'}
                value={form.studentCode}
                onChange={(e) => setField('studentCode', e.target.value)}
                fullWidth
                size="small"
                disabled={saving}
              />
            </Stack>
            <Stack direction={{ xs: 'column', sm: 'row' }} spacing={2}>
              <TextField
                label="Tên phụ huynh"
                value={form.parentName}
                onChange={(e) => setField('parentName', e.target.value)}
                fullWidth
                size="small"
                disabled={saving}
              />
              <TextField
                label="Email phụ huynh *"
                type="email"
                value={form.parentEmail}
                onChange={(e) => setField('parentEmail', e.target.value)}
                fullWidth
                size="small"
                disabled={saving}
                autoComplete="email"
                error={Boolean(parentEmailError)}
                helperText={parentEmailError}
              />
            </Stack>
            <TextField
              label="Ghi chú / lưu ý đặc biệt"
              value={form.notes}
              onChange={(e) => setField('notes', e.target.value)}
              fullWidth
              size="small"
              multiline
              minRows={2}
              disabled={saving}
            />
            <Box sx={{ bgcolor: 'action.hover', borderRadius: 2, p: 1.5 }}>
              <Typography variant="caption" color="text.secondary">
                Không cần import lại Excel. Thay đổi bị khóa sau khi Ops chốt danh sách.
              </Typography>
            </Box>
          </Stack>
        )}
      </DialogContent>
      <DialogActions sx={{ px: 3, py: 2 }}>
        <Button onClick={onClose} disabled={saving}>
          Huỷ
        </Button>
        <Button variant="contained" onClick={handleSave} disabled={saving || loadingDetail || Boolean(parentEmailError)}>
          {saving ? 'Đang lưu…' : 'Lưu'}
        </Button>
      </DialogActions>
    </Dialog>
  )
}
