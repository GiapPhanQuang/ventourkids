import { useState, useEffect } from 'react'
import {
  Dialog,
  DialogTitle,
  DialogContent,
  DialogContentText,
  DialogActions,
  Button,
  TextField,
  CircularProgress
} from '@mui/material'

export default function AccountActionDialog({
  open,
  title,
  description,
  confirmText,
  confirmColor,
  requireInput,
  inputLabel,
  isSubmitting,
  onClose,
  onConfirm
}) {
  const [inputValue, setInputValue] = useState('')
  const [error, setError] = useState('')

  useEffect(() => {
    if (open) {
      // eslint-disable-next-line react-hooks/set-state-in-effect
      setInputValue('')
      // eslint-disable-next-line react-hooks/set-state-in-effect
      setError('')
    }
  }, [open])

  const handleConfirm = () => {
    if (requireInput && !inputValue.trim()) {
      setError('Vui lòng nhập lý do')
      return
    }
    if (requireInput && inputValue.trim().length > 500) {
      setError('Lý do không được vượt quá 500 ký tự')
      return
    }
    onConfirm(inputValue.trim())
  }

  return (
    <Dialog open={open} onClose={isSubmitting ? null : onClose} maxWidth="sm" fullWidth>
      <DialogTitle>{title}</DialogTitle>
      <DialogContent>
        <DialogContentText sx={{ mb: requireInput ? 2 : 0 }}>
          {description}
        </DialogContentText>
        {requireInput && (
          <TextField
            autoFocus
            margin="dense"
            label={inputLabel}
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
            helperText={error}
            disabled={isSubmitting}
          />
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
          disabled={isSubmitting}
          startIcon={isSubmitting ? <CircularProgress size={20} color="inherit" /> : null}
        >
          {confirmText}
        </Button>
      </DialogActions>
    </Dialog>
  )
}
