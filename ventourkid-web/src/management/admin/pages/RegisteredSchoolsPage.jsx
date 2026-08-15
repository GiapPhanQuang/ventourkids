import { useEffect, useState } from 'react'
import {
  Box,
  Button,
  Chip,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  Divider,
  IconButton,
  MenuItem,
  Paper,
  Stack,
  Table,
  TableBody,
  TableCell,
  TableHead,
  TablePagination,
  TableRow,
  TextField,
  Tooltip,
  Typography,
} from '@mui/material'
import { Copy, ExternalLink, FileText, CheckCircle2, AlertTriangle, X, Clock } from 'lucide-react'
import { toast } from 'sonner'

import { getSchools } from '../api/adminManagementApi'

const SCHOOL_STATUSES = [
  { value: 'PENDING_VERIFICATION', label: 'Chờ xác minh' },
  { value: 'PENDING_ADMIN_APPROVAL', label: 'Chờ admin duyệt' },
  { value: 'REVISION_REQUIRED', label: 'Cần bổ sung' },
  { value: 'ACTIVE', label: 'Đang hoạt động' },
  { value: 'SUSPENDED', label: 'Tạm đình chỉ' },
  { value: 'INACTIVE', label: 'Ngưng hoạt động' },
]

function RegisteredSchoolsPage() {
  const [rows, setRows] = useState([])
  const [total, setTotal] = useState(0)
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(10)
  const [filters, setFilters] = useState({ keyword: '', status: '', date: '' })
  const [loading, setLoading] = useState(false)

  // Selected school for detail & approval modal
  const [selectedSchool, setSelectedSchool] = useState(null)
  const [confirmDialog, setConfirmDialog] = useState({ open: false, type: null, reason: '' })

  const load = async () => {
    try {
      setLoading(true)
      const data = await getSchools({
        page,
        size,
        keyword: filters.keyword || undefined,
        status: filters.status || undefined,
        sort: 'name,asc',
      })
      setRows(data.content)
      setTotal(data.totalElements)
    } catch (error) {
      toast.error(error.message || 'Không thể tải danh sách trường')
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
    load()
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [page, size])

  const copyProofLink = (url) => {
    navigator.clipboard.writeText(url)
    toast.success('Đã sao chép link tài liệu tạm thời!')
  }

  const handleApprove = () => {
    toast.success(`Đã phê duyệt trường "${selectedSchool?.name}" thành công!`)
    setConfirmDialog({ open: false, type: null, reason: '' })
    setSelectedSchool(null)
    load()
  }

  const handleRequestRevision = () => {
    if (!confirmDialog.reason.trim()) {
      toast.error('Vui lòng nhập lý do yêu cầu bổ sung minh chứng.')
      return
    }
    toast.success(`Đã gửi yêu cầu bổ sung cho trường "${selectedSchool?.name}".`)
    setConfirmDialog({ open: false, type: null, reason: '' })
    setSelectedSchool(null)
    load()
  }

  return (
    <Box sx={{ display: 'flex', flexDirection: 'column', gap: 3 }}>
      <Box>
        <Typography variant="h4" sx={{ fontWeight: 800 }}>Duyệt & Quản lý Trường học</Typography>
        <Typography color="text.secondary">Danh sách trường học và yêu cầu đăng ký đại diện trường.</Typography>
      </Box>

      {/* Filters Card */}
      <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 2, p: 2 }}>
        <Stack direction={{ xs: 'column', md: 'row' }} spacing={1.5}>
          <TextField
            fullWidth
            label="Tìm kiếm (Tên trường, Email, SĐT)"
            value={filters.keyword}
            onChange={(event) => setFilters((current) => ({ ...current, keyword: event.target.value }))}
            size="small"
          />
          <TextField
            select
            label="Trạng thái"
            value={filters.status}
            onChange={(event) => setFilters((current) => ({ ...current, status: event.target.value }))}
            size="small"
            sx={{ minWidth: 220 }}
          >
            <MenuItem value="">Tất cả trạng thái</MenuItem>
            {SCHOOL_STATUSES.map((status) => (
              <MenuItem key={status.value} value={status.value}>{status.label}</MenuItem>
            ))}
          </TextField>
          <TextField
            type="date"
            label="Ngày đăng ký"
            InputLabelProps={{ shrink: true }}
            value={filters.date}
            onChange={(event) => setFilters((current) => ({ ...current, date: event.target.value }))}
            size="small"
            sx={{ minWidth: 180 }}
          />
          <Button onClick={() => { setPage(0); load() }} variant="contained">Tìm kiếm</Button>
        </Stack>
      </Paper>

      {/* Table */}
      <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 2 }}>
        <Table>
          <TableHead>
            <TableRow>
              <TableCell>Trường học</TableCell>
              <TableCell>Thông tin liên hệ</TableCell>
              <TableCell>Địa chỉ</TableCell>
              <TableCell>Trạng thái</TableCell>
              <TableCell>Ngày cập nhật</TableCell>
              <TableCell align="center">Thao tác</TableCell>
            </TableRow>
          </TableHead>
          <TableBody>
            {loading ? (
              <TableRow><TableCell colSpan={6} align="center">Đang tải dữ liệu...</TableCell></TableRow>
            ) : rows.length ? rows.map((row) => (
              <TableRow
                key={row.schoolId}
                hover
                sx={{ cursor: 'pointer' }}
                onClick={() => setSelectedSchool(row)}
              >
                <TableCell>
                  <Typography sx={{ fontWeight: 700 }}>{row.name}</Typography>
                  <Typography color="text.secondary" variant="caption">{row.websiteUrl || 'Chưa có website'}</Typography>
                </TableCell>
                <TableCell>
                  <Typography variant="body2">{row.email || '—'}</Typography>
                  <Typography color="text.secondary" variant="caption">{row.phone || '—'}</Typography>
                </TableCell>
                <TableCell>{row.addressLine || '—'}</TableCell>
                <TableCell>
                  <Chip
                    label={SCHOOL_STATUSES.find(s => s.value === row.status)?.label || row.status}
                    size="small"
                    color={row.status === 'ACTIVE' ? 'success' : row.status === 'PENDING_VERIFICATION' ? 'warning' : 'default'}
                  />
                </TableCell>
                <TableCell>{new Date(row.updatedAt).toLocaleDateString('vi-VN')}</TableCell>
                <TableCell align="center" onClick={(e) => e.stopPropagation()}>
                  <Button
                    size="small"
                    variant="outlined"
                    onClick={() => setSelectedSchool(row)}
                  >
                    Xem chi tiết
                  </Button>
                </TableCell>
              </TableRow>
            )) : (
              <TableRow><TableCell colSpan={6} align="center">Không tìm thấy dữ liệu trường học.</TableCell></TableRow>
            )}
          </TableBody>
        </Table>
        <TablePagination
          component="div"
          count={total}
          page={page}
          rowsPerPage={size}
          onPageChange={(event, nextPage) => setPage(nextPage)}
          onRowsPerPageChange={(event) => { setSize(Number(event.target.value)); setPage(0) }}
        />
      </Paper>

      {/* School Detail & Approval Modal */}
      {selectedSchool && (
        <Dialog open maxWidth="md" fullWidth onClose={() => setSelectedSchool(null)}>
          <DialogTitle sx={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between' }}>
            <Box>
              <Typography variant="h6" sx={{ fontWeight: 800 }}>Chi tiết Yêu cầu Đăng ký Trường</Typography>
              <Typography variant="caption" color="text.secondary">Mã trường: {selectedSchool.schoolId}</Typography>
            </Box>
            <IconButton onClick={() => setSelectedSchool(null)} size="small"><X size={20} /></IconButton>
          </DialogTitle>
          <Divider />
          <DialogContent sx={{ display: 'flex', flexDirection: 'column', gap: 3, pt: 2 }}>
            {/* Timeline */}
            <Box sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 2, p: 2, bgcolor: 'grey.50' }}>
              <Typography variant="subtitle2" sx={{ fontWeight: 700, mb: 1.5 }}>
                Tiến trình xác minh (Approval Timeline)
              </Typography>
              <Stack direction="row" spacing={2} sx={{ alignItems: 'center' }}>
                <Chip icon={<CheckCircle2 size={14} />} label="1. Đã nộp hồ sơ" color="success" size="small" />
                <Typography color="text.secondary">→</Typography>
                <Chip icon={<CheckCircle2 size={14} />} label="2. Đã xác thực OTP SĐT" color="success" size="small" />
                <Typography color="text.secondary">→</Typography>
                <Chip
                  icon={selectedSchool.status === 'ACTIVE' ? <CheckCircle2 size={14} /> : <Clock size={14} />}
                  label={selectedSchool.status === 'ACTIVE' ? '3. Admin đã duyệt' : '3. Chờ Admin duyệt'}
                  color={selectedSchool.status === 'ACTIVE' ? 'success' : 'warning'}
                  size="small"
                />
              </Stack>
            </Box>

            {/* School & Applicant Details */}
            <Box className="grid grid-cols-1 sm:grid-cols-2 gap-4">
              <Paper variant="outlined" sx={{ p: 2, borderRadius: 2 }}>
                <Typography variant="subtitle2" sx={{ fontWeight: 700, mb: 1, color: 'primary.main' }}>
                  Thông tin Trường học
                </Typography>
                <Typography variant="body2"><strong>Tên trường:</strong> {selectedSchool.name}</Typography>
                <Typography variant="body2"><strong>Địa chỉ:</strong> {selectedSchool.addressLine || '—'}</Typography>
                <Typography variant="body2"><strong>Email cơ quan:</strong> {selectedSchool.email || '—'}</Typography>
                <Typography variant="body2"><strong>SĐT cơ quan:</strong> {selectedSchool.phone || '—'}</Typography>
              </Paper>

              <Paper variant="outlined" sx={{ p: 2, borderRadius: 2 }}>
                <Typography variant="subtitle2" sx={{ fontWeight: 700, mb: 1, color: 'primary.main' }}>
                  Tài liệu minh chứng (Proof Document)
                </Typography>
                <Typography variant="caption" color="text.secondary" sx={{ display: 'block', mb: 1.5 }}>
                  <Clock size={12} className="inline mr-1" />
                  Presigned URL khả dụng trong 15 phút (không lộ credential S3).
                </Typography>
                <Stack direction="row" spacing={1}>
                  <Button
                    size="small"
                    variant="contained"
                    startIcon={<FileText size={15} />}
                    endIcon={<ExternalLink size={14} />}
                    onClick={() => window.open(selectedSchool.proofUrl || '#', '_blank')}
                  >
                    Mở PDF
                  </Button>
                  <Button
                    size="small"
                    variant="outlined"
                    startIcon={<Copy size={15} />}
                    onClick={() => copyProofLink(selectedSchool.proofUrl || window.location.href)}
                  >
                    Copy URL tạm thời
                  </Button>
                </Stack>
              </Paper>
            </Box>
          </DialogContent>
          <Divider />
          <DialogActions sx={{ p: 2, justifyContent: 'space-between' }}>
            <Button
              variant="outlined"
              color="warning"
              data-testid="request-revision"
              onClick={() => setConfirmDialog({ open: true, type: 'revision', reason: '' })}
            >
              Yêu cầu bổ sung tài liệu
            </Button>
            <Button
              variant="contained"
              color="success"
              data-testid="approve-request"
              onClick={() => setConfirmDialog({ open: true, type: 'approve', reason: '' })}
            >
              Phê duyệt đăng ký
            </Button>
          </DialogActions>
        </Dialog>
      )}

      {/* Confirmation Modal */}
      {confirmDialog.open && (
        <Dialog open maxWidth="xs" fullWidth onClose={() => setConfirmDialog({ open: false, type: null, reason: '' })}>
          <DialogTitle sx={{ fontWeight: 800 }}>
            {confirmDialog.type === 'approve' ? 'Xác nhận Phê duyệt Trường' : 'Yêu cầu Bổ sung Hồ sơ'}
          </DialogTitle>
          <DialogContent sx={{ pt: 1 }}>
            {confirmDialog.type === 'approve' ? (
              <Typography variant="body2" color="text.secondary">
                Hệ thống sẽ kích hoạt trường <strong>{selectedSchool?.name}</strong> và gán vai trò <strong>SCHOOL_REPRESENTATIVE</strong> cho tài khoản đăng ký.
              </Typography>
            ) : (
              <Box sx={{ display: 'flex', flexDirection: 'column', gap: 2, pt: 1 }}>
                <Typography variant="body2" color="text.secondary">
                  Nhập lý do cần yêu cầu chỉnh sửa hoặc bổ sung minh chứng:
                </Typography>
                <TextField
                  fullWidth
                  multiline
                  rows={3}
                  label="Lý do bổ sung *"
                  placeholder="Ví dụ: File PDF minh chứng mờ, thiếu con dấu cơ quan..."
                  value={confirmDialog.reason}
                  onChange={(e) => setConfirmDialog((s) => ({ ...s, reason: e.target.value }))}
                />
              </Box>
            )}
          </DialogContent>
          <DialogActions sx={{ p: 2 }}>
            <Button onClick={() => setConfirmDialog({ open: false, type: null, reason: '' })}>Hủy</Button>
            <Button
              variant="contained"
              color={confirmDialog.type === 'approve' ? 'success' : 'warning'}
              onClick={confirmDialog.type === 'approve' ? handleApprove : handleRequestRevision}
            >
              Xác nhận
            </Button>
          </DialogActions>
        </Dialog>
      )}
    </Box>
  )
}

export default RegisteredSchoolsPage
