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
      toast.error(error.message || 'Khong the tai sessions')
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
    // eslint-disable-next-line react-hooks/set-state-in-effect
    load()
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [page, size, active])

  const revoke = async (sessionId) => {
    try {
      await revokeSession(sessionId)
      toast.success('Da invalidate session')
      load()
    } catch (error) {
      toast.error(error.message || 'Khong the invalidate session')
    }
  }

  return (
    <Box sx={{ display: 'flex', flexDirection: 'column', gap: 3 }}>
      <Box>
        <Typography variant="h4" sx={{ fontWeight: 800 }}>Session Management</Typography>
        <Typography color="text.secondary">Xem va invalidate refresh sessions dang hoat dong.</Typography>
      </Box>

      <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 2, p: 2 }}>
        <TextField
          select
          label="Status"
          value={active}
          onChange={(event) => { setActive(event.target.value); setPage(0) }}
          size="small"
          sx={{ minWidth: 220 }}
        >
          <MenuItem value="">Tat ca</MenuItem>
          <MenuItem value="true">Active</MenuItem>
          <MenuItem value="false">Inactive</MenuItem>
        </TextField>
      </Paper>

      <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 2 }}>
        <Table>
          <TableHead>
            <TableRow>
              <TableCell>Account</TableCell>
              <TableCell>Device</TableCell>
              <TableCell>IP</TableCell>
              <TableCell>Expires</TableCell>
              <TableCell>Status</TableCell>
              <TableCell align="right">Action</TableCell>
            </TableRow>
          </TableHead>
          <TableBody>
            {loading ? (
              <TableRow><TableCell colSpan={6}>Dang tai...</TableCell></TableRow>
            ) : rows.length ? rows.map((row) => (
              <TableRow key={row.sessionId} hover>
                <TableCell>
                  <Typography sx={{ fontWeight: 700 }}>{row.accountName}</Typography>
                  <Typography color="text.secondary" variant="caption">{row.email || row.accountId}</Typography>
                </TableCell>
                <TableCell>{row.deviceId || 'Unknown'}</TableCell>
                <TableCell>{row.ipAddress || '-'}</TableCell>
                <TableCell>{new Date(row.expiresAt).toLocaleString()}</TableCell>
                <TableCell><Chip label={row.active ? 'ACTIVE' : 'INACTIVE'} color={row.active ? 'success' : 'default'} size="small" /></TableCell>
                <TableCell align="right">
                  <Button disabled={!row.active} onClick={() => revoke(row.sessionId)} size="small" variant="outlined">
                    Invalidate
                  </Button>
                </TableCell>
              </TableRow>
            )) : (
              <TableRow><TableCell colSpan={6}>Khong co session.</TableCell></TableRow>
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

export default SessionManagementPage
