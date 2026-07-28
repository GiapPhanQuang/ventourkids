import { useState, useEffect } from 'react'
import {
  Box,
  Typography,
  Paper,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TableRow,
  TablePagination,
  Chip,
  IconButton,
  Button,
  TextField,
  MenuItem,
  Grid,
  Tooltip
} from '@mui/material'
import { Eye, CheckCircle, XCircle, RefreshCw } from 'lucide-react'
import { toast } from 'sonner'
import dayjs from 'dayjs'

import {
  getRegistrations,
  approveRegistration,
  requestRevision,
  rejectRegistration
} from '../api/schoolRegistrationApprovalApi'

import RegistrationDetailsModal from '../components/RegistrationDetailsModal'
import ActionDialog from '../components/ActionDialog'

export default function AdminSchoolRegistrationPage() {
  const [registrations, setRegistrations] = useState([])
  const [totalElements, setTotalElements] = useState(0)
  const [loading, setLoading] = useState(false)

  // Pagination & Filters
  const [page, setPage] = useState(0)
  const [rowsPerPage, setRowsPerPage] = useState(10)
  const [filters, setFilters] = useState({
    status: 'PENDING_ADMIN_APPROVAL',
    schoolName: '',
    fullName: ''
  })

  // Modals state
  const [selectedReg, setSelectedReg] = useState(null)
  const [detailsOpen, setDetailsOpen] = useState(false)
  const [actionConfig, setActionConfig] = useState({ open: false, type: null, regId: null })
  const [isSubmitting, setIsSubmitting] = useState(false)

  const fetchRegistrations = async () => {
    try {
      setLoading(true)
      const data = await getRegistrations({
        page,
        size: rowsPerPage,
        status: filters.status || undefined,
        schoolName: filters.schoolName || undefined,
        fullName: filters.fullName || undefined
      })
      setRegistrations(data.content)
      setTotalElements(data.totalElements)
    } catch (error) {
      toast.error('Lỗi khi tải danh sách hồ sơ')
      console.error(error)
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
    // eslint-disable-next-line react-hooks/set-state-in-effect
    fetchRegistrations()
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [page, rowsPerPage, filters.status])

  const handleFilterChange = (e) => {
    setFilters({ ...filters, [e.target.name]: e.target.value })
  }

  const applyFilters = () => {
    setPage(0)
    fetchRegistrations()
  }

  const getStatusChip = (status) => {
    const config = {
      PENDING_ADMIN_APPROVAL: { label: 'Chờ duyệt', color: 'warning' },
      REVISION_REQUIRED: { label: 'Cần sửa đổi', color: 'info' },
      FINAL_REJECTED: { label: 'Đã từ chối', color: 'error' },
      APPROVED: { label: 'Đã duyệt', color: 'success' }
    }
    const st = config[status] || { label: status, color: 'default' }
    return <Chip label={st.label} color={st.color} size="small" />
  }

  // Actions
  const openActionDialog = (type, regId) => {
    setActionConfig({ open: true, type, regId })
  }

  const handleConfirmAction = async (inputNotes) => {
    setIsSubmitting(true)
    try {
      if (actionConfig.type === 'approve') {
        await approveRegistration(actionConfig.regId)
        toast.success('Đã duyệt hồ sơ thành công')
      } else if (actionConfig.type === 'revision') {
        await requestRevision(actionConfig.regId, inputNotes)
        toast.success('Đã gửi yêu cầu sửa đổi')
      } else if (actionConfig.type === 'reject') {
        await rejectRegistration(actionConfig.regId, inputNotes)
        toast.success('Đã từ chối hồ sơ vĩnh viễn')
      }
      setActionConfig({ open: false, type: null, regId: null })
      fetchRegistrations()
    } catch (error) {
      toast.error(error.response?.data?.message || 'Có lỗi xảy ra khi thực hiện thao tác')
    } finally {
      setIsSubmitting(false)
    }
  }

  const getDialogProps = () => {
    switch (actionConfig.type) {
      case 'approve':
        return {
          title: 'Duyệt hồ sơ',
          description: 'Bạn có chắc chắn muốn duyệt tài khoản này? Email thông báo sẽ được gửi tới đại diện trường.',
          confirmText: 'Duyệt',
          confirmColor: 'success',
          requireInput: false
        }
      case 'revision':
        return {
          title: 'Yêu cầu sửa đổi hồ sơ',
          description: 'Vui lòng nhập chi tiết những điểm cần sửa đổi. Email sẽ được gửi tới đại diện trường.',
          confirmText: 'Gửi yêu cầu',
          confirmColor: 'info',
          requireInput: true,
          inputLabel: 'Lý do yêu cầu sửa'
        }
      case 'reject':
        return {
          title: 'Từ chối hồ sơ',
          description: 'Tài khoản này sẽ bị từ chối vĩnh viễn. Vui lòng nhập lý do từ chối.',
          confirmText: 'Từ chối',
          confirmColor: 'error',
          requireInput: true,
          inputLabel: 'Lý do từ chối'
        }
      default:
        return {}
    }
  }

  return (
    <Box sx={{ p: 3 }}>
      <Typography variant="h4" sx={{ fontWeight: 'bold', mb: 4 }}>
        Hàng đợi phê duyệt
      </Typography>

      <Paper sx={{ p: 2, mb: 3, borderRadius: 2 }}>
        <Grid container spacing={2} sx={{ alignItems: 'center' }}>
          <Grid item xs={12} sm={3}>
            <TextField
              select
              fullWidth
              label="Trạng thái"
              name="status"
              value={filters.status}
              onChange={handleFilterChange}
              size="small"
            >
              <MenuItem value="">Tất cả</MenuItem>
              <MenuItem value="PENDING_ADMIN_APPROVAL">Chờ duyệt</MenuItem>
              <MenuItem value="REVISION_REQUIRED">Cần sửa đổi</MenuItem>
              <MenuItem value="APPROVED">Đã duyệt</MenuItem>
              <MenuItem value="FINAL_REJECTED">Đã từ chối</MenuItem>
            </TextField>
          </Grid>
          <Grid item xs={12} sm={3}>
            <TextField
              fullWidth
              label="Tên trường"
              name="schoolName"
              value={filters.schoolName}
              onChange={handleFilterChange}
              size="small"
            />
          </Grid>
          <Grid item xs={12} sm={3}>
            <TextField
              fullWidth
              label="Tên đại diện"
              name="fullName"
              value={filters.fullName}
              onChange={handleFilterChange}
              size="small"
            />
          </Grid>
          <Grid item xs={12} sm={3}>
            <Button variant="contained" onClick={applyFilters} fullWidth>
              Tìm kiếm
            </Button>
          </Grid>
        </Grid>
      </Paper>

      <TableContainer component={Paper} sx={{ borderRadius: 2 }}>
        <Table sx={{ minWidth: 650 }}>
          <TableHead sx={{ bgcolor: 'grey.50' }}>
            <TableRow>
              <TableCell><strong>Trường học</strong></TableCell>
              <TableCell><strong>Người đại diện</strong></TableCell>
              <TableCell><strong>Ngày tạo</strong></TableCell>
              <TableCell><strong>Trạng thái</strong></TableCell>
              <TableCell align="center"><strong>Thao tác</strong></TableCell>
            </TableRow>
          </TableHead>
          <TableBody>
            {loading ? (
              <TableRow>
                <TableCell colSpan={5} align="center" sx={{ py: 3 }}>
                  Đang tải dữ liệu...
                </TableCell>
              </TableRow>
            ) : registrations.length === 0 ? (
              <TableRow>
                <TableCell colSpan={5} align="center" sx={{ py: 3 }}>
                  Không có hồ sơ nào
                </TableCell>
              </TableRow>
            ) : (
              registrations.map((row) => (
                <TableRow key={row.id} hover>
                  <TableCell>
                    <Typography variant="body2" sx={{ fontWeight: '500' }}>{row.schoolName}</Typography>
                    <Typography variant="caption" color="text.secondary">{row.schoolPhone}</Typography>
                    <Box sx={{ mt: 0.5 }}>
                      <Chip
                        label={row.existingSchoolSelected ? 'Existing school' : 'New school'}
                        size="small"
                        variant="outlined"
                        color={row.existingSchoolSelected ? 'success' : 'warning'}
                      />
                    </Box>
                  </TableCell>
                  <TableCell>
                    <Typography variant="body2">{row.fullName}</Typography>
                    <Typography variant="caption" color="text.secondary">{row.email}</Typography>
                  </TableCell>
                  <TableCell>
                    {row.createdAt ? dayjs(row.createdAt).format('DD/MM/YYYY') : ''}
                  </TableCell>
                  <TableCell>
                    {getStatusChip(row.status)}
                  </TableCell>
                  <TableCell align="center">
                    <Tooltip title="Xem chi tiết">
                      <IconButton color="primary" onClick={() => { setSelectedReg(row); setDetailsOpen(true) }}>
                        <Eye size={20} />
                      </IconButton>
                    </Tooltip>
                    {row.status === 'PENDING_ADMIN_APPROVAL' && (
                      <>
                        <Tooltip title="Yêu cầu sửa">
                          <IconButton color="info" onClick={() => openActionDialog('revision', row.id)}>
                            <RefreshCw size={20} />
                          </IconButton>
                        </Tooltip>
                        <Tooltip title="Duyệt">
                          <IconButton color="success" onClick={() => openActionDialog('approve', row.id)}>
                            <CheckCircle size={20} />
                          </IconButton>
                        </Tooltip>
                        <Tooltip title="Từ chối">
                          <IconButton color="error" onClick={() => openActionDialog('reject', row.id)}>
                            <XCircle size={20} />
                          </IconButton>
                        </Tooltip>
                      </>
                    )}
                  </TableCell>
                </TableRow>
              ))
            )}
          </TableBody>
        </Table>
        <TablePagination
          rowsPerPageOptions={[5, 10, 25]}
          component="div"
          count={totalElements}
          rowsPerPage={rowsPerPage}
          page={page}
          onPageChange={(e, newPage) => setPage(newPage)}
          onRowsPerPageChange={(e) => {
            setRowsPerPage(parseInt(e.target.value, 10))
            setPage(0)
          }}
          labelRowsPerPage="Số dòng:"
        />
      </TableContainer>

      <RegistrationDetailsModal 
        open={detailsOpen} 
        registration={selectedReg} 
        onClose={() => setDetailsOpen(false)} 
      />

      <ActionDialog
        open={actionConfig.open}
        {...getDialogProps()}
        isSubmitting={isSubmitting}
        onClose={() => setActionConfig({ open: false, type: null, regId: null })}
        onConfirm={handleConfirmAction}
      />
    </Box>
  )
}
