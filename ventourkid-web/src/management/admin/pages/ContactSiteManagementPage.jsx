import { useEffect, useState } from 'react'
import {
  Box,
  Button,
  Paper,
  Stack,
  TextField,
  Typography,
} from '@mui/material'
import { toast } from 'sonner'

import AppLoading from '../../../shared/components/AppLoading'
import { CONTACT_SITE_DEFAULTS } from '../../../shared/landing/data/contactSiteDefaults'
import { getAdminContactSite, updateAdminContactSite } from '../api/contactSiteAdminApi'

function ContactSiteManagementPage() {
  const [loading, setLoading] = useState(true)
  const [saving, setSaving] = useState(false)
  const [form, setForm] = useState({ ...CONTACT_SITE_DEFAULTS })

  const load = async () => {
    setLoading(true)
    try {
      const data = await getAdminContactSite()
      setForm({
        email: data.email || '',
        phone: data.phone || '',
        address: data.address || '',
        workingHours: data.workingHours || '',
        supportEmail: data.supportEmail || '',
        privacyEmail: data.privacyEmail || '',
        introText: data.introText || '',
        formEnabled: data.formEnabled !== false,
      })
    } catch (error) {
      toast.error(error.message || 'Không thể tải cấu hình liên hệ')
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
    void load()
  }, [])

  const setField = (key) => (event) => {
    const value = event?.target?.type === 'checkbox' ? event.target.checked : event.target.value
    setForm((prev) => ({ ...prev, [key]: value }))
  }

  const save = async () => {
    if (!form.email.trim() || !form.address.trim()) {
      toast.error('Email và địa chỉ là bắt buộc.')
      return
    }
    setSaving(true)
    try {
      await updateAdminContactSite({
        email: form.email.trim(),
        phone: form.phone.trim(),
        address: form.address.trim(),
        workingHours: form.workingHours.trim(),
        supportEmail: form.supportEmail.trim(),
        privacyEmail: form.privacyEmail.trim(),
        introText: form.introText.trim(),
        formEnabled: form.formEnabled,
      })
      toast.success('Đã lưu cấu hình liên hệ công khai')
      await load()
    } catch (error) {
      toast.error(error.message || 'Không thể lưu cấu hình')
    } finally {
      setSaving(false)
    }
  }

  if (loading) {
    return <AppLoading label="Đang tải cấu hình liên hệ…" />
  }

  return (
    <Box>
      <Typography variant="h5" fontWeight={700} mb={1}>
        Cấu hình liên hệ công khai
      </Typography>
      <Typography color="text.secondary" mb={3}>
        Thông tin này hiển thị trên trang <code>/contact</code> và footer landing. Không chứa secret SMTP.
      </Typography>

      <Paper sx={{ p: 3, maxWidth: 720 }}>
        <Stack spacing={2.5}>
          <TextField label="Email chính *" value={form.email} onChange={setField('email')} fullWidth />
          <TextField label="Đường dây nóng" value={form.phone} onChange={setField('phone')} fullWidth />
          <TextField label="Địa chỉ *" value={form.address} onChange={setField('address')} fullWidth />
          <TextField label="Giờ làm việc" value={form.workingHours} onChange={setField('workingHours')} fullWidth />
          <TextField label="Email hỗ trợ kỹ thuật" value={form.supportEmail} onChange={setField('supportEmail')} fullWidth />
          <TextField label="Email bảo vệ dữ liệu cá nhân" value={form.privacyEmail} onChange={setField('privacyEmail')} fullWidth />
          <TextField
            label="Đoạn giới thiệu"
            value={form.introText}
            onChange={setField('introText')}
            fullWidth
            multiline
            minRows={3}
          />
          <Box>
            <Button variant="contained" disabled={saving} onClick={save}>
              {saving ? 'Đang lưu…' : 'Lưu cấu hình'}
            </Button>
          </Box>
        </Stack>
      </Paper>
    </Box>
  )
}

export default ContactSiteManagementPage
