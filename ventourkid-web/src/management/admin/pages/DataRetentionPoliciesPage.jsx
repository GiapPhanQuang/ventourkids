import { useEffect, useState } from 'react'
import {
  Alert,
  Box,
  Button,
  Chip,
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

const POLICY_HINTS = {
  FACE_ENROLLMENT: 'Mặc định 24 giờ (1 ngày), xóa vĩnh viễn sau khi tour hoàn thành',
  MEDIA: 'Mặc định 30 ngày xóa vĩnh viễn — phụ huynh nhận nhắc D-7 / D-3 / D-1',
  LOCATION_TELEMETRY: 'Mặc định 30 ngày xóa vĩnh viễn dữ liệu vị trí',
  LIVESTREAM_RECORDINGS: 'Mặc định 30 ngày xóa vĩnh viễn bản ghi livestream',
  TOUR_HISTORY: 'Mặc định 1825 ngày (5 năm) lưu trữ lịch sử tour',
  INCIDENT_RECORDS: 'Mặc định 1095 ngày (3 năm) lưu trữ — không xóa theo chính sách media',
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
        Mặc định hiện tại: khuôn mặt 24 giờ; media / GPS / livestream 30 ngày (xóa vĩnh viễn);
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
            {policies.map((policy) => (
              <TableRow key={policy.policyId}>
                <TableCell>
                  <Typography sx={{ fontWeight: 700 }}>{policy.name}</Typography>
                  <Chip label={policy.code} size="small" sx={{ mt: 0.5, fontWeight: 700 }} />
                  {POLICY_HINTS[policy.code] ? (
                    <Typography color="text.secondary" variant="caption" display="block" sx={{ mt: 0.75 }}>
                      {POLICY_HINTS[policy.code]}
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
                    helperText={policy.code === 'FACE_ENROLLMENT' ? '1 ngày ≈ 24 giờ' : undefined}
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
            ))}
          </TableBody>
        </Table>
      </Paper>
    </Box>
  )
}

export default DataRetentionPoliciesPage
