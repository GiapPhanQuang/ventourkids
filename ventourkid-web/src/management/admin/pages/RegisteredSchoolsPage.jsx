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

const SCHOOL_STATUSES = ['PENDING_VERIFICATION', 'ACTIVE', 'SUSPENDED', 'INACTIVE', 'MERGED_DUPLICATE']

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
      toast.error(error.message || 'Khong the tai schools')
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
        <Typography variant="h4" sx={{ fontWeight: 800 }}>Registered Schools</Typography>
        <Typography color="text.secondary">Danh sach truong hoc da dang ky tren he thong.</Typography>
      </Box>

      <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 2, p: 2 }}>
        <Stack direction={{ xs: 'column', md: 'row' }} spacing={1.5}>
          <TextField
            fullWidth
            label="Keyword"
            value={filters.keyword}
            onChange={(event) => setFilters((current) => ({ ...current, keyword: event.target.value }))}
            size="small"
          />
          <TextField
            select
            label="Status"
            value={filters.status}
            onChange={(event) => setFilters((current) => ({ ...current, status: event.target.value }))}
            size="small"
            sx={{ minWidth: 220 }}
          >
            <MenuItem value="">Tat ca</MenuItem>
            {SCHOOL_STATUSES.map((status) => <MenuItem key={status} value={status}>{status}</MenuItem>)}
          </TextField>
          <Button onClick={() => { setPage(0); load() }} variant="contained">Tim</Button>
        </Stack>
      </Paper>

      <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 2 }}>
        <Table>
          <TableHead>
            <TableRow>
              <TableCell>School</TableCell>
              <TableCell>Contact</TableCell>
              <TableCell>Address</TableCell>
              <TableCell>Status</TableCell>
              <TableCell>Updated</TableCell>
            </TableRow>
          </TableHead>
          <TableBody>
            {loading ? (
              <TableRow><TableCell colSpan={5}>Dang tai...</TableCell></TableRow>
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
                <TableCell><Chip label={row.status} size="small" color={row.status === 'ACTIVE' ? 'success' : 'default'} /></TableCell>
                <TableCell>{new Date(row.updatedAt).toLocaleDateString()}</TableCell>
              </TableRow>
            )) : (
              <TableRow><TableCell colSpan={5}>Khong co truong hoc.</TableCell></TableRow>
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

export default RegisteredSchoolsPage
