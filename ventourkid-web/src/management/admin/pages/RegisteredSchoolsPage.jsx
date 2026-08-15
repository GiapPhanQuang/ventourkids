import { useEffect, useState } from 'react'
import {
  Box,
  Button,
  Chip,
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
  Typography,
} from '@mui/material'
import { toast } from 'sonner'

import { getSchools } from '../api/adminManagementApi'

const SCHOOL_STATUSES = [
  { value: 'PENDING_VERIFICATION', label: 'Chờ xác minh' },
  { value: 'ACTIVE', label: 'Đang hoạt động' },
  { value: 'SUSPENDED', label: 'Tạm khóa' },
  { value: 'INACTIVE', label: 'Ngừng hoạt động' },
  { value: 'MERGED_DUPLICATE', label: 'Đã gộp trùng' },
]

const statusLabel = (status) =>
  SCHOOL_STATUSES.find((item) => item.value === status)?.label || status

function RegisteredSchoolsPage() {
  const [rows, setRows] = useState([])
  const [total, setTotal] = useState(0)
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(10)
  const [filters, setFilters] = useState({ keyword: '', status: '' })
  const [loading, setLoading] = useState(false)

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

  return (
    <Box sx={{ display: 'flex', flexDirection: 'column', gap: 3 }}>
      <Box>
        <Typography variant="h4" sx={{ fontWeight: 800 }}>Trường học đã đăng ký</Typography>
        <Typography color="text.secondary">Danh sách trường học đã đăng ký trên hệ thống.</Typography>
      </Box>

      <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 2, p: 2 }}>
        <Stack direction={{ xs: 'column', md: 'row' }} spacing={1.5}>
          <TextField
            fullWidth
            label="Từ khóa"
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
            <MenuItem value="">Tất cả</MenuItem>
            {SCHOOL_STATUSES.map((status) => (
              <MenuItem key={status.value} value={status.value}>{status.label}</MenuItem>
            ))}
          </TextField>
          <Button onClick={() => { setPage(0); load() }} variant="contained">Tìm</Button>
        </Stack>
      </Paper>

      <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 2 }}>
        <Table>
          <TableHead>
            <TableRow>
              <TableCell>Trường</TableCell>
              <TableCell>Liên hệ</TableCell>
              <TableCell>Địa chỉ</TableCell>
              <TableCell>Trạng thái</TableCell>
              <TableCell>Cập nhật</TableCell>
            </TableRow>
          </TableHead>
          <TableBody>
            {loading ? (
              <TableRow><TableCell colSpan={5}>Đang tải...</TableCell></TableRow>
            ) : rows.length ? rows.map((row) => (
              <TableRow key={row.schoolId} hover>
                <TableCell>
                  <Typography sx={{ fontWeight: 700 }}>{row.name}</Typography>
                  <Typography color="text.secondary" variant="caption">{row.websiteUrl}</Typography>
                </TableCell>
                <TableCell>
                  <Typography variant="body2">{row.email}</Typography>
                  <Typography color="text.secondary" variant="caption">{row.phone}</Typography>
                </TableCell>
                <TableCell>{row.addressLine}</TableCell>
                <TableCell>
                  <Chip
                    label={statusLabel(row.status)}
                    size="small"
                    color={row.status === 'ACTIVE' ? 'success' : 'default'}
                  />
                </TableCell>
                <TableCell>{new Date(row.updatedAt).toLocaleDateString('vi-VN')}</TableCell>
              </TableRow>
            )) : (
              <TableRow><TableCell colSpan={5}>Không có trường học.</TableCell></TableRow>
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
          labelRowsPerPage="Số dòng mỗi trang"
        />
      </Paper>
    </Box>
  )
}

export default RegisteredSchoolsPage
