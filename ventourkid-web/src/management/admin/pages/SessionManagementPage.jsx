import { useEffect, useState } from 'react'
import {
  Box,
  Button,
  Chip,
  MenuItem,
  Paper,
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

import { getSessions, revokeSession } from '../api/adminManagementApi'

function SessionManagementPage() {
  const [rows, setRows] = useState([])
  const [total, setTotal] = useState(0)
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(10)
  const [active, setActive] = useState('true')
  const [loading, setLoading] = useState(false)

  const load = async () => {
    try {
      setLoading(true)
      const data = await getSessions({
        page,
        size,
        active: active === '' ? undefined : active,
        sort: 'createdAt,desc',
      })
      setRows(data.content)
      setTotal(data.totalElements)
    } catch (error) {
      toast.error(error.message || 'Không thể tải phiên đăng nhập')
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
     
    load()
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [page, size, active])

  const revoke = async (sessionId) => {
    try {
      await revokeSession(sessionId)
      toast.success('Đã vô hiệu hóa phiên đăng nhập')
      load()
    } catch (error) {
      toast.error(error.message || 'Không thể vô hiệu hóa phiên đăng nhập')
    }
  }

  return (
    <Box sx={{ display: 'flex', flexDirection: 'column', gap: 3 }}>
      <Box>
        <Typography variant="h4" sx={{ fontWeight: 800 }}>Quản lý phiên đăng nhập</Typography>
        <Typography color="text.secondary">Xem và vô hiệu hóa các phiên làm mới token đang hoạt động.</Typography>
      </Box>

      <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 2, p: 2 }}>
        <TextField
          select
          label="Trạng thái"
          value={active}
          onChange={(event) => { setActive(event.target.value); setPage(0) }}
          size="small"
          sx={{ minWidth: 220 }}
        >
          <MenuItem value="">Tất cả</MenuItem>
          <MenuItem value="true">Đang hoạt động</MenuItem>
          <MenuItem value="false">Không hoạt động</MenuItem>
        </TextField>
      </Paper>

      <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 2 }}>
        <Table>
          <TableHead>
            <TableRow>
              <TableCell>Tài khoản</TableCell>
              <TableCell>Thiết bị</TableCell>
              <TableCell>Địa chỉ IP</TableCell>
              <TableCell>Hết hạn</TableCell>
              <TableCell>Trạng thái</TableCell>
              <TableCell align="right">Thao tác</TableCell>
            </TableRow>
          </TableHead>
          <TableBody>
            {loading ? (
              <TableRow><TableCell colSpan={6}>Đang tải...</TableCell></TableRow>
            ) : rows.length ? rows.map((row) => (
              <TableRow key={row.sessionId} hover>
                <TableCell>
                  <Typography sx={{ fontWeight: 700 }}>{row.accountName}</Typography>
                  <Typography color="text.secondary" variant="caption">{row.email || row.accountId}</Typography>
                </TableCell>
                <TableCell>{row.deviceId || 'Không rõ'}</TableCell>
                <TableCell>{row.ipAddress || '-'}</TableCell>
                <TableCell>{new Date(row.expiresAt).toLocaleString('vi-VN')}</TableCell>
                <TableCell>
                  <Chip
                    label={row.active ? 'Đang hoạt động' : 'Không hoạt động'}
                    color={row.active ? 'success' : 'default'}
                    size="small"
                  />
                </TableCell>
                <TableCell align="right">
                  <Button disabled={!row.active} onClick={() => revoke(row.sessionId)} size="small" variant="outlined">
                    Vô hiệu hóa
                  </Button>
                </TableCell>
              </TableRow>
            )) : (
              <TableRow><TableCell colSpan={6}>Không có phiên đăng nhập.</TableCell></TableRow>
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

export default SessionManagementPage
