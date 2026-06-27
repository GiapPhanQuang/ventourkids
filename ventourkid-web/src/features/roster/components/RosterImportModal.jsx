import { useState, useRef } from 'react'
import {
  Box,
  Button,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  LinearProgress,
  Stack,
  Typography,
  Alert,
  IconButton,
  List,
  ListItem,
  ListItemText,
} from '@mui/material'
import CloseIcon from '@mui/icons-material/Close'
import UploadFileIcon from '@mui/icons-material/UploadFile'
import CheckCircleOutlinedIcon from '@mui/icons-material/CheckCircleOutlined'
import ErrorOutlinedIcon from '@mui/icons-material/ErrorOutlined'
import { rosterApi } from '../api/rosterApi'

const STATUS = {
  IDLE: 'IDLE',
  UPLOADING: 'UPLOADING',
  SUCCESS: 'SUCCESS',
  PARTIAL_SUCCESS: 'PARTIAL_SUCCESS',
  FAILED: 'FAILED',
}

function RosterImportModal({ open, onClose, bookingId = 'b1270b55-a31c-4df0-930b-b9158cb341ba' }) {
  const [status, setStatus] = useState(STATUS.IDLE)
  const [file, setFile] = useState(null)
  const [result, setResult] = useState(null)
  const [errorMsg, setErrorMsg] = useState('')
  const fileInputRef = useRef(null)

  const handleClose = () => {
    setStatus(STATUS.IDLE)
    setFile(null)
    setResult(null)
    setErrorMsg('')
    onClose()
  }

  const handleFileChange = (e) => {
    if (e.target.files && e.target.files.length > 0) {
      setFile(e.target.files[0])
      setErrorMsg('')
    }
  }

  const handleUpload = async () => {
    if (!file) {
      setErrorMsg('Vui lòng chọn một tệp Excel hoặc CSV.')
      return
    }

    setStatus(STATUS.UPLOADING)
    setErrorMsg('')

    try {
      const response = await rosterApi.uploadRoster(bookingId, file)
      setResult(response)
      if (response.status === 'SUCCESS') {
        setStatus(STATUS.SUCCESS)
      } else if (response.status === 'PARTIAL_SUCCESS') {
        setStatus(STATUS.PARTIAL_SUCCESS)
      } else {
        setStatus(STATUS.FAILED)
      }
    } catch (error) {
      setStatus(STATUS.FAILED)
      setErrorMsg(error?.message || 'Có lỗi xảy ra khi tải lên tệp. Vui lòng thử lại.')
      if (error?.details) {
        setResult(error.details)
      }
    }
  }

  const renderIdleState = () => (
    <Box sx={{ mt: 2 }}>
      <Alert severity="info" sx={{ mb: 3 }}>
        <Typography variant="subtitle2" sx={{ fontWeight: 600 }}>Cấu trúc tệp dữ liệu yêu cầu:</Typography>
        <Box component="ul" sx={{ mt: 1, mb: 0, pl: 2, typography: 'body2' }}>
          <li><b>Bắt buộc:</b> Họ và tên, Ngày sinh, Lớp, Số điện thoại phụ huynh.</li>
          <li><b>Tùy chọn:</b> Mã học sinh, CCCD/Định danh, Giới tính, Tên phụ huynh, Ghi chú.</li>
        </Box>
        <Typography variant="caption" sx={{ mt: 1, display: 'block' }}>
          Hệ thống sẽ tự động nhận diện tên cột (vd: "Ngày sinh", "DOB", "Lớp", "Class"). Dữ liệu cá nhân (PII) sẽ được mã hóa an toàn sau khi tải lên.
        </Typography>
      </Alert>
      
      <Box 
        sx={{ 
          border: '2px dashed', 
          borderColor: 'divider', 
          borderRadius: 2, 
          p: 4, 
          textAlign: 'center',
          bgcolor: '#FAFAFA',
          cursor: 'pointer',
          '&:hover': { bgcolor: '#F0F0F0' }
        }}
        onClick={() => fileInputRef.current?.click()}
      >
        <UploadFileIcon sx={{ fontSize: 48, color: 'text.secondary', mb: 1 }} />
        <Typography variant="body1" fontWeight={600}>
          {file ? file.name : 'Nhấn để chọn hoặc kéo thả tệp vào đây'}
        </Typography>
        <Typography variant="caption" color="text.secondary">
          Hỗ trợ .xlsx, .csv (Tối đa 50MB)
        </Typography>
        <input 
          type="file" 
          accept=".xlsx,.csv,application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" 
          ref={fileInputRef} 
          style={{ display: 'none' }} 
          onChange={handleFileChange}
        />
      </Box>

      {errorMsg && (
        <Alert severity="error" sx={{ mt: 2 }}>
          {errorMsg}
        </Alert>
      )}
    </Box>
  )

  const renderUploadingState = () => (
    <Box sx={{ mt: 4, mb: 4, textAlign: 'center' }}>
      <Typography variant="body1" sx={{ mb: 2 }}>Đang xử lý tệp của bạn...</Typography>
      <LinearProgress />
    </Box>
  )

  const renderResultState = () => {
    const isSuccess = status === STATUS.SUCCESS
    const isPartial = status === STATUS.PARTIAL_SUCCESS
    
    return (
      <Box sx={{ mt: 2 }}>
        <Stack direction="row" spacing={2} alignItems="center" sx={{ mb: 3 }}>
          {isSuccess ? (
            <CheckCircleOutlinedIcon color="success" sx={{ fontSize: 48 }} />
          ) : isPartial ? (
            <ErrorOutlinedIcon color="warning" sx={{ fontSize: 48 }} />
          ) : (
            <ErrorOutlinedIcon color="error" sx={{ fontSize: 48 }} />
          )}
          <Box>
            <Typography variant="h6">
              {isSuccess ? 'Nhập dữ liệu thành công' : isPartial ? 'Nhập dữ liệu hoàn tất một phần' : 'Nhập dữ liệu thất bại'}
            </Typography>
            {result && (
               <Typography variant="body2" color="text.secondary">
                 Thành công: {result.successCount || 0} dòng • Thất bại: {result.failedCount || 0} dòng
               </Typography>
            )}
          </Box>
        </Stack>

        {errorMsg && !result?.errors && (
          <Alert severity="error" sx={{ mb: 2 }}>{errorMsg}</Alert>
        )}

        {result?.errors && result.errors.length > 0 && (
          <Box sx={{ maxHeight: 200, overflow: 'auto', bgcolor: '#FFF5F5', borderRadius: 1, p: 1, border: '1px solid #FEB2B2' }}>
            <Typography variant="subtitle2" color="error" sx={{ px: 1, pt: 1 }}>Chi tiết lỗi:</Typography>
            <List dense>
              {result.errors.map((err, idx) => (
                <ListItem key={idx}>
                  <ListItemText 
                    primary={`Dòng ${err.rowNumber || 'N/A'}: ${err.message || 'Lỗi dữ liệu'}`} 
                    secondary={err.field ? `Trường: ${err.field}` : null}
                    primaryTypographyProps={{ variant: 'body2', color: 'error.main' }}
                    secondaryTypographyProps={{ variant: 'caption' }}
                  />
                </ListItem>
              ))}
            </List>
          </Box>
        )}
      </Box>
    )
  }

  return (
    <Dialog open={open} onClose={status === STATUS.UPLOADING ? undefined : handleClose} maxWidth="sm" fullWidth>
      <DialogTitle sx={{ m: 0, p: 2, display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
        <Typography variant="h6">Import Danh Sách Học Sinh</Typography>
        {status !== STATUS.UPLOADING && (
          <IconButton
            aria-label="close"
            onClick={handleClose}
            sx={{
              color: (theme) => theme.palette.grey[500],
            }}
          >
            <CloseIcon />
          </IconButton>
        )}
      </DialogTitle>
      
      <DialogContent dividers>
        {status === STATUS.IDLE && renderIdleState()}
        {status === STATUS.UPLOADING && renderUploadingState()}
        {(status === STATUS.SUCCESS || status === STATUS.PARTIAL_SUCCESS || status === STATUS.FAILED) && renderResultState()}
      </DialogContent>
      
      <DialogActions sx={{ p: 2 }}>
        {status === STATUS.IDLE && (
          <>
            <Button onClick={handleClose} color="inherit">Hủy</Button>
            <Button onClick={handleUpload} variant="contained" disabled={!file}>Tải lên</Button>
          </>
        )}
        {(status === STATUS.SUCCESS || status === STATUS.PARTIAL_SUCCESS || status === STATUS.FAILED) && (
          <Button onClick={handleClose} variant="contained">Đóng</Button>
        )}
      </DialogActions>
    </Dialog>
  )
}

export default RosterImportModal
