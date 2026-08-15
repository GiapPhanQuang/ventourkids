import { useState, useEffect } from 'react'
import {
  Dialog,
  DialogTitle,
  DialogContent,
  DialogContentText,
  DialogActions,
  Button,
  TextField,
  CircularProgress,
  Box,
  Typography,
  Paper
} from '@mui/material'
import { History } from 'lucide-react'

export default function AccountActionDialog({
  open,
  title,
  description,
  confirmText,
  confirmColor,
  requireInput = true,
  inputLabel,
  actionType,
  history = [],
  isSubmitting,
  onClose,
  onConfirm
}) {
  const [inputValue, setInputValue] = useState('')
  const [error, setError] = useState('')

  useEffect(() => {
    if (open) {
      setInputValue('')
      setError('')
    }
  }, [open])

  const handleConfirm = () => {
    if (requireInput && !inputValue.trim()) {
      setError('Vui lòng nhập lý do (Bắt buộc)')
      return
    }
    if (requireInput && inputValue.trim().length > 500) {
      setError('Lý do không được vượt quá 500 ký tự')
      return
    }
    onConfirm(inputValue.trim())
  }

  const dataTestId = actionType === 'lock' ? 'lock-account' : actionType === 'unlock' ? 'unlock-account' : undefined

  return (
    <Dialog open={open} onClose={isSubmitting ? null : onClose} maxWidth="sm" fullWidth>
      <DialogTitle sx={{ fontWeight: 800 }}>{title}</DialogTitle>
      <DialogContent>
        <DialogContentText sx={{ mb: requireInput ? 2 : 0 }}>
          {description}
        </DialogContentText>

        {requireInput && (
          <TextField
            autoFocus
            margin="dense"
            label={`${inputLabel} *`}
            type="text"
            fullWidth
            variant="outlined"
            multiline
            rows={3}
            value={inputValue}
            onChange={(e) => {
              setInputValue(e.target.value)
              if (error) setError('')
            }}
            error={!!error}
            helperText={error || 'Bắt buộc nhập lý do thao tác'}
            disabled={isSubmitting}
            sx={{ mb: 2 }}
          />
        )}

        {history && history.length > 0 && (
          <Paper variant="outlined" sx={{ p: 2, borderRadius: 2, bgcolor: 'grey.50' }}>
            <Box sx={{ display: 'flex', alignItems: 'center', gap: 1, mb: 1 }}>
              <History size={16} className="text-neutral-500" />
              <Typography variant="caption" sx={{ fontWeight: 700, color: 'text.secondary' }}>
                Lịch sử lý do gần nhất (Reason History):
              </Typography>
            </Box>
            <Box sx={{ display: 'flex', flexDirection: 'column', gap: 0.5 }}>
              {history.slice(0, 3).map((item, idx) => (
                <Typography key={idx} variant="caption" color="text.secondary">
                  • {item.date || '—'}: {item.reason} ({item.actor || 'Admin'})
                </Typography>
              ))}
            </Box>
          </Paper>
        )}
      </DialogContent>
      <DialogActions sx={{ px: 3, pb: 2 }}>
        <Button onClick={onClose} disabled={isSubmitting} color="inherit">
          Hủy
        </Button>
        <Button
          onClick={handleConfirm}
          color={confirmColor}
          variant="contained"
          data-testid={dataTestId}
          disabled={isSubmitting || (requireInput && !inputValue.trim())}
          startIcon={isSubmitting ? <CircularProgress size={20} color="inherit" /> : null}
        >
          {confirmText}
        </Button>
      </DialogActions>
    </Dialog>
  )
}
