import { useState } from 'react'
import {
  Button,
  Dialog,
  DialogActions,
  DialogContent,
  DialogContentText,
  DialogTitle,
  TextField,
  CircularProgress
} from '@mui/material'

export default function ActionDialog({
  open,
  title,
  description,
  confirmText = 'Xác nhận',
  cancelText = 'Hủy',
  confirmColor = 'primary',
  requireInput = false,
  inputLabel = 'Lý do',
  onClose,
  onConfirm,
  isSubmitting = false
}) {
  const [inputValue, setInputValue] = useState('')
  const [error, setError] = useState(false)

  const handleConfirm = () => {
    if (requireInput && !inputValue.trim()) {
      setError(true)
      return
    }
    setError(false)
    onConfirm(inputValue.trim())
    setInputValue('')
  }

  const handleClose = () => {
    setInputValue('')
    setError(false)
    onClose()
  }

  return (
    <Dialog open={open} onClose={handleClose} maxWidth="sm" fullWidth>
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
            fullWidth
            multiline
            rows={3}
            variant="outlined"
            value={inputValue}
            onChange={(e) => {
              setInputValue(e.target.value)
              if (error) setError(false)
            }}
            error={error}
            helperText={error ? 'Trường này không được để trống' : ''}
          />
        )}
      </DialogContent>
      <DialogActions>
        <Button onClick={handleClose} disabled={isSubmitting}>
          {cancelText}
        </Button>
        <Button 
          variant="contained" 
          color={confirmColor} 
          onClick={handleConfirm}
          disabled={isSubmitting}
          startIcon={isSubmitting ? <CircularProgress size={20} /> : null}
        >
          {confirmText}
        </Button>
      </DialogActions>
    </Dialog>
  )
}
