import { useEffect, useState } from 'react'
import {
  Box,
  Button,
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

const ACTIONS = ['ARCHIVE', 'ANONYMIZE', 'HARD_DELETE']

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
      .catch(() => toast.error('Khong the tai retention policies'))
      .finally(() => setLoading(false))
  }, [])

  const updateDraft = (code, patch) => {
    setDrafts((current) => ({ ...current, [code]: { ...current[code], ...patch } }))
  }

  const save = async (policy) => {
    const draft = drafts[policy.code]
    try {
      const updated = await updateRetentionPolicy(policy.code, Number(draft.retentionDays), draft.expirationAction, 'Updated from admin console')
      setPolicies((current) => current.map((item) => (item.code === updated.code ? updated : item)))
      toast.success('Da cap nhat retention policy')
    } catch (error) {
      toast.error(error.message || 'Khong the cap nhat retention policy')
    }
  }

  if (loading) return <AppLoading />

  return (
    <Box sx={{ display: 'flex', flexDirection: 'column', gap: 3 }}>
      <Box>
        <Typography variant="h4" sx={{ fontWeight: 800 }}>Data Retention Policies</Typography>
        <Typography color="text.secondary">Quan ly thoi gian luu tru va hanh dong khi het han theo tung loai du lieu.</Typography>
      </Box>

      <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 2 }}>
        <Table>
          <TableHead>
            <TableRow>
              <TableCell>Data category</TableCell>
              <TableCell>Retention days</TableCell>
              <TableCell>Expiration action</TableCell>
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
                <TableCell>
                  <TextField
                    type="number"
                    value={drafts[policy.code]?.retentionDays ?? 1}
                    onChange={(event) => updateDraft(policy.code, { retentionDays: event.target.value })}
                    size="small"
                    inputProps={{ min: 1 }}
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
                    {ACTIONS.map((action) => <MenuItem key={action} value={action}>{action}</MenuItem>)}
                  </TextField>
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

export default DataRetentionPoliciesPage
