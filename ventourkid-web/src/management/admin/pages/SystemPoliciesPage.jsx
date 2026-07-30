import { useEffect, useState } from 'react'
import {
  Box,
  Button,
  Chip,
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

import { getSystemPolicies, updateSystemPolicy } from '../api/adminManagementApi'
import AppLoading from '../../../shared/components/AppLoading'

function SystemPoliciesPage() {
  const [policies, setPolicies] = useState([])
  const [drafts, setDrafts] = useState({})
  const [loading, setLoading] = useState(true)

  useEffect(() => {
    getSystemPolicies()
      .then((data) => {
        setPolicies(data)
        setDrafts(Object.fromEntries(data.map((item) => [item.code, item.value])))
      })
      .catch(() => toast.error('Khong the tai system policies'))
      .finally(() => setLoading(false))
  }, [])

  const save = async (policy) => {
    try {
      const updated = await updateSystemPolicy(policy.code, drafts[policy.code], 'Updated from admin console')
      setPolicies((current) => current.map((item) => (item.code === updated.code ? updated : item)))
      toast.success('Da cap nhat policy')
    } catch (error) {
      toast.error(error.message || 'Khong the cap nhat policy')
    }
  }

  if (loading) return <AppLoading />

  return (
    <Box sx={{ display: 'flex', flexDirection: 'column', gap: 3 }}>
      <Box>
        <Typography variant="h4" sx={{ fontWeight: 800 }}>System Configuration</Typography>
        <Typography color="text.secondary">Cau hinh policy toan he thong cho security, tracking, AI, media va notification.</Typography>
      </Box>

      <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 2 }}>
        <Table>
          <TableHead>
            <TableRow>
              <TableCell>Policy</TableCell>
              <TableCell>Category</TableCell>
              <TableCell>Value</TableCell>
              <TableCell align="right">Action</TableCell>
            </TableRow>
          </TableHead>
          <TableBody>
            {policies.map((policy) => (
              <TableRow key={policy.policyId}>
                <TableCell>
                  <Typography sx={{ fontWeight: 700 }}>{policy.name}</Typography>
                  <Typography color="text.secondary" variant="caption">{policy.code}</Typography>
                </TableCell>
                <TableCell><Chip label={policy.category} size="small" /></TableCell>
                <TableCell>
                  <TextField
                    fullWidth
                    value={drafts[policy.code] ?? ''}
                    onChange={(event) => setDrafts((current) => ({ ...current, [policy.code]: event.target.value }))}
                    size="small"
                  />
                </TableCell>
                <TableCell align="right">
                  <Button onClick={() => save(policy)} variant="contained" size="small">Luu</Button>
                </TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
      </Paper>
    </Box>
  )
}

export default SystemPoliciesPage
