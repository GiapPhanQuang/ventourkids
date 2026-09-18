import { useEffect, useState } from 'react'
import {
  Box,
  Button,
  Chip,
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

import { getAuditLogs } from '../api/adminManagementApi'

function AuditLogListPage() {
  const [rows, setRows] = useState([])
  const [total, setTotal] = useState(0)
  const [page, setPage] = useState(0)
  const [size, setSize] = useState(10)
  const [action, setAction] = useState('')
  const [loading, setLoading] = useState(false)

  const load = async () => {
    try {
      setLoading(true)
      const data = await getAuditLogs({ page, size, action: action || undefined, sort: 'createdAt,desc' })
      setRows(data.content)
      setTotal(data.totalElements)
    } catch (error) {
      toast.error(error.message || 'Không thể tải nhật ký kiểm toán')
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
        <Typography variant="h4" sx={{ fontWeight: 800 }}>Nhật ký kiểm toán</Typography>
        <Typography color="text.secondary">Theo dõi các thao tác nhạy cảm và thay đổi hệ thống.</Typography>
      </Box>

      <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 2, p: 2 }}>
        <Stack direction={{ xs: 'column', sm: 'row' }} spacing={1.5}>
          <TextField
            fullWidth
            label="Hành động"
            value={action}
            onChange={(event) => setAction(event.target.value)}
            size="small"
            placeholder="Ví dụ: ACCOUNT_LOCKED"
          />
          <Button onClick={() => { setPage(0); load() }} variant="contained">Lọc</Button>
        </Stack>
      </Paper>

      <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 2 }}>
        <Table>
          <TableHead>
            <TableRow>
              <TableCell>Thời gian</TableCell>
              <TableCell>Hành động</TableCell>
              <TableCell>Người thực hiện</TableCell>
              <TableCell>Đối tượng</TableCell>
              <TableCell>Lý do</TableCell>
            </TableRow>
          </TableHead>
          <TableBody>
            {loading ? (
              <TableRow><TableCell colSpan={5}>Đang tải...</TableCell></TableRow>
            ) : rows.length ? rows.map((row) => (
              <TableRow key={row.id} hover>
                <TableCell>{new Date(row.createdAt).toLocaleString('vi-VN')}</TableCell>
                <TableCell><Chip label={row.action} size="small" /></TableCell>
                <TableCell>{row.actorName || row.actorAccountId}</TableCell>
                <TableCell>{row.targetName || row.targetAccountId}</TableCell>
                <TableCell>{row.reason}</TableCell>
              </TableRow>
            )) : (
              <TableRow><TableCell colSpan={5}>Không có nhật ký kiểm toán.</TableCell></TableRow>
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

export default AuditLogListPage
