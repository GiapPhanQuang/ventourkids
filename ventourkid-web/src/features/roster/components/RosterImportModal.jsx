import { useRef, useState } from 'react'
import {
  Alert,
  Box,
  Button,
  Chip,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  Divider,
  IconButton,
  LinearProgress,
  List,
  ListItem,
  ListItemText,
  Stack,
  Typography,
} from '@mui/material'
import CheckCircleOutlinedIcon from '@mui/icons-material/CheckCircleOutlined'
import CloseIcon from '@mui/icons-material/Close'
import ErrorOutlinedIcon from '@mui/icons-material/ErrorOutlined'
import UploadFileIcon from '@mui/icons-material/UploadFile'
import { toast } from 'sonner'

import { rosterApi } from '../api/rosterApi'

const STATUS = {
  IDLE: 'IDLE',
  UPLOADING: 'UPLOADING',
  SUCCESS: 'SUCCESS',
  PARTIAL_SUCCESS: 'PARTIAL_SUCCESS',
  FAILED: 'FAILED',
}

function resultStatus(importStatus) {
  if (importStatus === 'SUCCESS') return STATUS.SUCCESS
  if (importStatus === 'PARTIAL_SUCCESS') return STATUS.PARTIAL_SUCCESS
  return STATUS.FAILED
}

function RosterImportModal({ open, onClose, bookingId, bookingLabel, onImported }) {
  const [status, setStatus] = useState(STATUS.IDLE)
  const [file, setFile] = useState(null)
  const [result, setResult] = useState(null)
  const [errorMsg, setErrorMsg] = useState('')
  const fileInputRef = useRef(null)

  const resetState = () => {
    setStatus(STATUS.IDLE)
    setFile(null)
    setResult(null)
    setErrorMsg('')
    if (fileInputRef.current) fileInputRef.current.value = ''
  }

  const handleClose = () => {
    resetState()
    onClose()
  }

  const handleFileChange = (event) => {
    const selectedFile = event.target.files?.[0]
    if (!selectedFile) return
    setFile(selectedFile)
    setErrorMsg('')
  }

  const handleDrop = (event) => {
    event.preventDefault()
    const droppedFile = event.dataTransfer.files?.[0]
    if (!droppedFile) return
    setFile(droppedFile)
    setErrorMsg('')
  }

  const handleUpload = async () => {
    if (!bookingId) {
      setErrorMsg('Please select a booking before importing.')
      return
    }
    if (!file) {
      setErrorMsg('Please choose an Excel or CSV file.')
      return
    }

    setStatus(STATUS.UPLOADING)
    setErrorMsg('')

    try {
      const response = await rosterApi.uploadRoster(bookingId, file)
      setResult(response)
      setStatus(resultStatus(response.status))
      onImported?.(response)
      toast.success('Roster import completed.')
    } catch (error) {
      const details = error?.details
      const responseDetails = details?.data ?? details
      setStatus(STATUS.FAILED)
      setResult(responseDetails || null)
      setErrorMsg(error?.message || 'Could not upload roster file. Please try again.')
      toast.error(error?.message || 'Roster import failed.')
    }
  }

  const renderIdleState = () => (
    <Stack spacing={2}>
      <Alert severity="info">
        <Typography variant="subtitle2" fontWeight={700}>
          Required columns
        </Typography>
        <Box component="ul" sx={{ mt: 1, mb: 0, pl: 2, typography: 'body2' }}>
          <li>Full name, date of birth, class, parent phone.</li>
          <li>Optional: student code, identity code, gender, parent name, notes.</li>
        </Box>
      </Alert>

      <Box
        onClick={() => fileInputRef.current?.click()}
        onDragOver={(event) => event.preventDefault()}
        onDrop={handleDrop}
        sx={{
          border: '2px dashed',
          borderColor: file ? 'primary.main' : 'divider',
          borderRadius: 2,
          bgcolor: file ? 'primary.50' : 'grey.50',
          cursor: 'pointer',
          p: 4,
          textAlign: 'center',
          transition: 'background-color 0.15s ease, border-color 0.15s ease',
          '&:hover': { bgcolor: 'grey.100' },
        }}
      >
        <UploadFileIcon sx={{ color: 'text.secondary', fontSize: 48, mb: 1 }} />
        <Typography variant="body1" fontWeight={700}>
          {file ? file.name : 'Choose or drop a roster file here'}
        </Typography>
        <Typography variant="caption" color="text.secondary">
          Supports .xlsx and .csv files
        </Typography>
        <input
          ref={fileInputRef}
          type="file"
          accept=".xlsx,.csv,application/vnd.openxmlformats-officedocument.spreadsheetml.sheet,text/csv"
          style={{ display: 'none' }}
          onChange={handleFileChange}
        />
      </Box>

      {errorMsg && <Alert severity="error">{errorMsg}</Alert>}
    </Stack>
  )

  const renderUploadingState = () => (
    <Box sx={{ py: 4 }}>
      <Typography variant="body1" sx={{ mb: 2 }} textAlign="center">
        Processing roster file...
      </Typography>
      <LinearProgress />
    </Box>
  )

  const renderResultState = () => {
    const isSuccess = status === STATUS.SUCCESS
    const isPartial = status === STATUS.PARTIAL_SUCCESS
    const severity = isSuccess ? 'success' : isPartial ? 'warning' : 'error'

    return (
      <Stack spacing={2}>
        <Stack direction="row" spacing={2} alignItems="center">
          {isSuccess ? (
            <CheckCircleOutlinedIcon color="success" sx={{ fontSize: 44 }} />
          ) : (
            <ErrorOutlinedIcon color={isPartial ? 'warning' : 'error'} sx={{ fontSize: 44 }} />
          )}
          <Box>
            <Typography variant="h6">
              {isSuccess ? 'Import succeeded' : isPartial ? 'Import partially succeeded' : 'Import failed'}
            </Typography>
            <Typography variant="body2" color="text.secondary">
              Imported {result?.successCount ?? 0} of {result?.totalRows ?? 0} row(s). Failed {result?.failedCount ?? 0}.
            </Typography>
          </Box>
        </Stack>

        {errorMsg && <Alert severity="error">{errorMsg}</Alert>}

        <Alert severity={severity}>
          Batch: {result?.importBatchId || 'N/A'} - Status: {result?.status || status}
        </Alert>

        {result?.classSummary?.length > 0 && (
          <Box>
            <Typography variant="subtitle2" sx={{ mb: 1 }}>
              Class summary
            </Typography>
            <Stack direction="row" gap={1} flexWrap="wrap">
              {result.classSummary.map((item) => (
                <Chip
                  key={`${item.normalizedClassName}-${item.className}`}
                  label={`${item.className}: ${item.studentCount}`}
                  variant="outlined"
                  size="small"
                />
              ))}
            </Stack>
          </Box>
        )}

        {result?.errors?.length > 0 && (
          <>
            <Divider />
            <Box sx={{ border: '1px solid', borderColor: 'warning.light', borderRadius: 1, maxHeight: 220, overflow: 'auto' }}>
              <Typography variant="subtitle2" sx={{ px: 2, pt: 1 }}>
                Row errors
              </Typography>
              <List dense>
                {result.errors.map((error, index) => (
                  <ListItem key={`${error.rowNumber || 'row'}-${index}`} alignItems="flex-start">
                    <ListItemText
                      primary={`Row ${error.rowNumber || 'N/A'}: ${error.message || 'Invalid data'}`}
                      secondary={error.field ? `Field: ${error.field}` : error.code}
                      primaryTypographyProps={{ color: 'warning.dark', variant: 'body2' }}
                      secondaryTypographyProps={{ variant: 'caption' }}
                    />
                  </ListItem>
                ))}
              </List>
            </Box>
          </>
        )}
      </Stack>
    )
  }

  return (
    <Dialog open={open} onClose={status === STATUS.UPLOADING ? undefined : handleClose} maxWidth="sm" fullWidth>
      <DialogTitle sx={{ alignItems: 'center', display: 'flex', justifyContent: 'space-between', pr: 1 }}>
        <Box>
          <Typography variant="h6">Import student roster</Typography>
          <Typography variant="body2" color="text.secondary">
            {bookingLabel || 'No booking selected'}
          </Typography>
        </Box>
        {status !== STATUS.UPLOADING && (
          <IconButton aria-label="Close" onClick={handleClose}>
            <CloseIcon />
          </IconButton>
        )}
      </DialogTitle>

      <DialogContent dividers>
        {status === STATUS.IDLE && renderIdleState()}
        {status === STATUS.UPLOADING && renderUploadingState()}
        {[STATUS.SUCCESS, STATUS.PARTIAL_SUCCESS, STATUS.FAILED].includes(status) && renderResultState()}
      </DialogContent>

      <DialogActions sx={{ p: 2 }}>
        {status === STATUS.IDLE ? (
          <>
            <Button onClick={handleClose} color="inherit">
              Cancel
            </Button>
            <Button onClick={handleUpload} variant="contained" disabled={!file || !bookingId}>
              Upload
            </Button>
          </>
        ) : (
          <Button onClick={handleClose} variant="contained" disabled={status === STATUS.UPLOADING}>
            Close
          </Button>
        )}
      </DialogActions>
    </Dialog>
  )
}

export default RosterImportModal
