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
      toast.error(error.message || 'Khong the tai audit log')
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
    // eslint-disable-next-line react-hooks/set-state-in-effect
    load()
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [page, size])

  return (
    <Box sx={{ display: 'flex', flexDirection: 'column', gap: 3 }}>
      <Box>
        <Typography variant="h4" sx={{ fontWeight: 800 }}>Audit Logs</Typography>
        <Typography color="text.secondary">Theo doi cac thao tac nhay cam va thay doi he thong.</Typography>
      </Box>

      <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 2, p: 2 }}>
        <Stack direction={{ xs: 'column', sm: 'row' }} spacing={1.5}>
          <TextField
            fullWidth
            label="Action"
            value={action}
            onChange={(event) => setAction(event.target.value)}
            size="small"
          />
          <Button onClick={() => { setPage(0); load() }} variant="contained">Loc</Button>
        </Stack>
      </Paper>

      <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 2 }}>
        <Table>
          <TableHead>
            <TableRow>
              <TableCell>Time</TableCell>
              <TableCell>Action</TableCell>
              <TableCell>Actor</TableCell>
              <TableCell>Target</TableCell>
              <TableCell>Reason</TableCell>
            </TableRow>
          </TableHead>
          <TableBody>
            {loading ? (
              <TableRow><TableCell colSpan={5}>Dang tai...</TableCell></TableRow>
            ) : rows.length ? rows.map((row) => (
              <TableRow key={row.id} hover>
                <TableCell>{new Date(row.createdAt).toLocaleString()}</TableCell>
                <TableCell><Chip label={row.action} size="small" /></TableCell>
                <TableCell>{row.actorName || row.actorAccountId}</TableCell>
                <TableCell>{row.targetName || row.targetAccountId}</TableCell>
                <TableCell>{row.reason}</TableCell>
              </TableRow>
            )) : (
              <TableRow><TableCell colSpan={5}>Khong co audit log.</TableCell></TableRow>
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
    </Box>
  )
}

export default AuditLogListPage
