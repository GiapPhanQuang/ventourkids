import { useEffect, useState } from 'react'
import {
  Alert,
  Box,
  Button,
  MenuItem,
  Paper,
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableRow,
  TextField,
  Typography,
} from '@mui/material'
import { toast } from 'sonner'

import { getRetentionPolicies, updateRetentionPolicy } from '../api/adminManagementApi'
import AppLoading from '../../../shared/components/AppLoading'

const ACTIONS = [
  { value: 'ARCHIVE', label: 'Lưu trữ' },
  { value: 'ANONYMIZE', label: 'Ẩn danh' },
  { value: 'HARD_DELETE', label: 'Xóa vĩnh viễn' },
]

const HIDDEN_POLICY_CODES = new Set(['LIVESTREAM_RECORDINGS'])

const POLICY_COPY = {
  FACE_ENROLLMENT: {
    label: 'Dữ liệu sinh trắc đăng ký khuôn mặt',
    hint: 'Mặc định 24 giờ (1 ngày), xóa vĩnh viễn sau khi tour hoàn thành',
  },
  MEDIA: {
    label: 'Ảnh và video tour có nhận diện khuôn mặt',
    hint: 'Mặc định 30 ngày xóa vĩnh viễn — phụ huynh nhận nhắc trước 7 ngày, 3 ngày và 1 ngày',
  },
  LOCATION_TELEMETRY: {
    label: 'Dữ liệu vị trí (GPS)',
    hint: 'Mặc định 30 ngày xóa vĩnh viễn dữ liệu vị trí',
  },
  TOUR_HISTORY: {
    label: 'Lịch sử vận hành tour',
    hint: 'Mặc định 1825 ngày (5 năm) lưu trữ lịch sử tour',
  },
  INCIDENT_RECORDS: {
    label: 'Hồ sơ sự cố và bằng chứng',
    hint: 'Mặc định 1095 ngày (3 năm) lưu trữ — không xóa theo chính sách ảnh và video',
  },
  RETENTION_AUDIT_LOGS: {
    label: 'Nhật ký kiểm toán',
    hint: 'Giữ nguyên, không xóa theo chính sách lưu trữ',
  },
  'RETENTION:FACE_ENROLLMENT': {
    label: 'Dữ liệu đăng ký khuôn mặt',
    hint: 'Mặc định 24 giờ (1 ngày), xóa vĩnh viễn sau khi tour hoàn thành',
  },
}

const POLICY_NAME_COPY = {
  'Face enrollment biometrics': POLICY_COPY.FACE_ENROLLMENT,
  'Tour media with face recognition': POLICY_COPY.MEDIA,
  'Location telemetry events': POLICY_COPY.LOCATION_TELEMETRY,
  'Tour operation history': POLICY_COPY.TOUR_HISTORY,
  'Incident records and evidence': POLICY_COPY.INCIDENT_RECORDS,
  'Audit logs': POLICY_COPY.RETENTION_AUDIT_LOGS,
  'Face enrollment data': POLICY_COPY['RETENTION:FACE_ENROLLMENT'],
  'Incident records': {
    label: 'Hồ sơ sự cố',
    hint: 'Mặc định 1095 ngày (3 năm) lưu trữ — không xóa theo chính sách ảnh và video',
  },
  'Location telemetry': {
    label: 'Dữ liệu vị trí',
  },
  'Tour media': {
    label: 'Ảnh và video tour',
  },
  'Tour history': {
    label: 'Lịch sử tour',
  },
}

function policyCopy(policy) {
  if (POLICY_COPY[policy.code]) return POLICY_COPY[policy.code]
  const name = String(policy.name || '').trim().toLowerCase()
  const match = Object.entries(POLICY_NAME_COPY).find(([key]) => key.toLowerCase() === name)
  return match ? match[1] : null
}

function isHiddenPolicy(policy) {
  if (HIDDEN_POLICY_CODES.has(policy.code)) return true
  return /livestream/i.test(policy.name || '') || /livestream/i.test(policy.code || '')
}

function DataRetentionPoliciesPage() {
  const [policies, setPolicies] = useState([])
  const [drafts, setDrafts] = useState({})
  const [loading, setLoading] = useState(true)

  useEffect(() => {
    getRetentionPolicies()
      .then((data) => {
        setPolicies(data)
        setDrafts(Object.fromEntries(data.map((item) => [item.code, {
          retentionDays: item.retentionDays,
          expirationAction: item.expirationAction,
        }])))
      })
      .catch(() => toast.error('Không thể tải chính sách lưu trữ'))
      .finally(() => setLoading(false))
  }, [])

  const updateDraft = (code, patch) => {
    setDrafts((current) => ({ ...current, [code]: { ...current[code], ...patch } }))
  }

  const save = async (policy) => {
    const draft = drafts[policy.code]
    try {
      const updated = await updateRetentionPolicy(
        policy.code,
        Number(draft.retentionDays),
        draft.expirationAction,
        'Cập nhật từ bảng điều khiển quản trị',
      )
      setPolicies((current) => current.map((item) => (item.code === updated.code ? updated : item)))
      toast.success('Đã cập nhật chính sách lưu trữ')
    } catch (error) {
      toast.error(error.message || 'Không thể cập nhật chính sách lưu trữ')
    }
  }

  if (loading) return <AppLoading />

  return (
    <Box sx={{ display: 'flex', flexDirection: 'column', gap: 3 }}>
      <Box>
        <Typography variant="h4" sx={{ fontWeight: 800 }}>Chính sách lưu trữ dữ liệu</Typography>
        <Typography color="text.secondary" sx={{ mt: 0.5 }}>
          Quản lý thời gian lưu trữ và hành động khi hết hạn theo từng loại dữ liệu (Luật BVDLCN 91/2025).
        </Typography>
      </Box>

      <Alert severity="info" sx={{ borderRadius: 2 }}>
        Mặc định hiện tại: khuôn mặt 24 giờ; ảnh, video và GPS 30 ngày (xóa vĩnh viễn);
        lịch sử tour 5 năm (lưu trữ); hồ sơ sự cố 3 năm (lưu trữ). Không xóa nhật ký kiểm toán / hóa đơn.
      </Alert>

      <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 2 }}>
        <Table>
          <TableHead>
            <TableRow>
              <TableCell>Loại dữ liệu</TableCell>
              <TableCell>Số ngày lưu</TableCell>
              <TableCell>Hành động hết hạn</TableCell>
              <TableCell align="right">Thao tác</TableCell>
            </TableRow>
          </TableHead>
          <TableBody>
            {policies.filter((policy) => !isHiddenPolicy(policy)).map((policy) => {
              const copy = policyCopy(policy)
              const showDayHint = policy.code === 'FACE_ENROLLMENT'
                || policy.code === 'RETENTION:FACE_ENROLLMENT'
                || policy.name === 'Face enrollment biometrics'
                || policy.name === 'Face enrollment data'
              return (
                <TableRow key={policy.policyId}>
                  <TableCell>
                    <Typography sx={{ fontWeight: 700 }}>{copy?.label || policy.name}</Typography>
                    {copy?.hint ? (
                      <Typography color="text.secondary" variant="caption" display="block" sx={{ mt: 0.75 }}>
                        {copy.hint}
                      </Typography>
                    ) : null}
                  </TableCell>
                  <TableCell>
                    <TextField
                      type="number"
                      value={drafts[policy.code]?.retentionDays ?? 1}
                      onChange={(event) => updateDraft(policy.code, { retentionDays: event.target.value })}
                      size="small"
                      inputProps={{ min: 1 }}
                      helperText={showDayHint ? '1 ngày ≈ 24 giờ' : undefined}
                    />
                  </TableCell>
                  <TableCell>
                    <TextField
                      select
                      value={drafts[policy.code]?.expirationAction ?? 'ARCHIVE'}
                      onChange={(event) => updateDraft(policy.code, { expirationAction: event.target.value })}
                      size="small"
                      sx={{ minWidth: 180 }}
                    >
                      {ACTIONS.map((action) => (
                        <MenuItem key={action.value} value={action.value}>{action.label}</MenuItem>
                      ))}
                    </TextField>
                  </TableCell>
                  <TableCell align="right">
                    <Button onClick={() => save(policy)} variant="contained" size="small">Lưu</Button>
                  </TableCell>
                </TableRow>
              )
            })}
          </TableBody>
        </Table>
      </Paper>
    </Box>
  )
}

export default DataRetentionPoliciesPage
