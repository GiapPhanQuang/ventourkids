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
  Grid,
  IconButton,
  LinearProgress,
  List,
  ListItem,
  ListItemText,
  Paper,
  Stack,
  Typography,
} from '@mui/material'
import CheckCircleOutlinedIcon from '@mui/icons-material/CheckCircleOutlined'
import CloseIcon from '@mui/icons-material/Close'
import ErrorOutlinedIcon from '@mui/icons-material/ErrorOutlined'
import UploadFileIcon from '@mui/icons-material/UploadFile'
import InsertDriveFileOutlinedIcon from '@mui/icons-material/InsertDriveFileOutlined'
import DeleteOutlinedIcon from '@mui/icons-material/DeleteOutlined'
import InfoOutlinedIcon from '@mui/icons-material/InfoOutlined'
import DownloadOutlinedIcon from '@mui/icons-material/DownloadOutlined'
import CheckCircleIcon from '@mui/icons-material/CheckCircle'
import RadioButtonUncheckedIcon from '@mui/icons-material/RadioButtonUnchecked'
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
  if (importStatus === 'STARTED') return STATUS.UPLOADING
  if (importStatus === 'SUCCESS') return STATUS.SUCCESS
  if (importStatus === 'PARTIAL_SUCCESS') return STATUS.PARTIAL_SUCCESS
  return STATUS.FAILED
}

function isTerminalStatus(importStatus) {
  return ['SUCCESS', 'PARTIAL_SUCCESS', 'FAILED', 'REJECTED'].includes(importStatus)
}

function notifyResult(finalStatus, scopeLabel) {
  if (finalStatus === STATUS.FAILED) {
    toast.error(`Import ${scopeLabel} thất bại — xem chi tiết lỗi từng dòng bên dưới.`)
  } else if (finalStatus === STATUS.PARTIAL_SUCCESS) {
    toast.warning(`Import ${scopeLabel} chỉ thành công một phần — xem chi tiết lỗi từng dòng bên dưới.`)
  } else {
    toast.success(`Import ${scopeLabel} hoàn tất.`)
  }
}

function delay(ms) {
  return new Promise((resolve) => {
    setTimeout(resolve, ms)
  })
}

function formatFileSize(bytes) {
  if (!bytes) return '0 Bytes'
  const k = 1024
  const sizes = ['Bytes', 'KB', 'MB']
  const i = Math.floor(Math.log(bytes) / Math.log(k))
  return `${parseFloat((bytes / k ** i).toFixed(2))} ${sizes[i]}`
}

// Một luồng import duy nhất: danh sách HS (+ Số xe / Loại Xe) → tạo xe & gán.
const REIMPORT_MODES = [
  {
    value: 'SKIP_EXISTING',
    title: 'Bỏ qua bản ghi đã có (Khuyến nghị)',
    desc: 'Chỉ thêm mới học sinh chưa tồn tại trong roster của Booking.',
  },
  {
    value: 'UPDATE_EXISTING',
    title: 'Cập nhật thông tin đã có',
    desc: 'Thêm mới và cập nhật học sinh nếu đã tồn tại (theo mã định danh).',
  },
  {
    value: 'REPLACE',
    title: 'Ghi đè toàn bộ danh sách',
    desc: 'Xóa toàn bộ học sinh hiện tại rồi thay bằng đúng những gì có trong file mới.',
  },
]

function RosterImportModal({
  open,
  onClose,
  bookingId,
  bookingLabel,
  onImported,
  importScope = 'STUDENTS',
}) {
  const [status, setStatus] = useState(STATUS.IDLE)
  const [file, setFile] = useState(null)
  const [reImportMode, setReImportMode] = useState('SKIP_EXISTING')
  const [result, setResult] = useState(null)
  const [errorMsg, setErrorMsg] = useState('')
  const [isDragOver, setIsDragOver] = useState(false)
  const [downloadingTemplate, setDownloadingTemplate] = useState(false)
  const fileInputRef = useRef(null)

  const scopeLabel = 'danh sách phân xe'
  const title = 'Import danh sách học sinh & phân xe'
  const modes = REIMPORT_MODES

  const resetState = () => {
    setStatus(STATUS.IDLE)
    setFile(null)
    setReImportMode('SKIP_EXISTING')
    setResult(null)
    setErrorMsg('')
    setIsDragOver(false)
    if (fileInputRef.current) fileInputRef.current.value = ''
  }

  const handleClose = () => {
    if (status === STATUS.UPLOADING) return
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
    setIsDragOver(false)
    const droppedFile = event.dataTransfer.files?.[0]
    if (!droppedFile) return
    setFile(droppedFile)
    setErrorMsg('')
  }

  const handleUpload = async () => {
    if (!bookingId) {
      setErrorMsg('Vui lòng chọn một booking trước khi import.')
      return
    }
    if (!file) {
      setErrorMsg('Vui lòng chọn file Excel (.xlsx) hoặc CSV (.csv).')
      return
    }

    setStatus(STATUS.UPLOADING)
    setErrorMsg('')

    try {
      const response = await rosterApi.uploadRoster(bookingId, file, reImportMode, importScope)
      setResult(response)
      if (response.status === 'STARTED') {
        toast.success(`Đã bắt đầu xử lý import ${scopeLabel}.`)
        await pollImportStatus(response.importBatchId)
        return
      }
      const finalStatus = resultStatus(response.status)
      setStatus(finalStatus)
      onImported?.(response)
      notifyResult(finalStatus, scopeLabel)
    } catch (error) {
      const details = error?.details
      const responseDetails = details?.data ?? details
      setStatus(STATUS.FAILED)
      setResult(responseDetails || null)
      setErrorMsg(error?.message || 'Không thể upload file. Vui lòng kiểm tra lại file.')
      toast.error(error?.message || `Import ${scopeLabel} thất bại.`)
    }
  }

  const pollImportStatus = async (batchId) => {
    if (!batchId) {
      throw new Error('Mã lô import không được hệ thống trả về.')
    }
    for (let attempt = 0; attempt < 120; attempt += 1) {
      await delay(5000)
      const response = await rosterApi.getImportStatus(bookingId, batchId)
      setResult(response)
      if (isTerminalStatus(response?.status)) {
        const finalStatus = resultStatus(response.status)
        setStatus(finalStatus)
        onImported?.(response)
        notifyResult(finalStatus, scopeLabel)
        return
      }
    }
    throw new Error('Hệ thống vẫn đang xử lý danh sách. Vui lòng làm mới bảng sau ít phút.')
  }

  const renderIdleState = () => (
    <Stack spacing={3}>
      <Alert
        severity="info"
        icon={<InfoOutlinedIcon />}
        sx={{
          borderRadius: 2.5,
          border: '1px solid',
          borderColor: 'info.light',
          bgcolor: 'info.50',
          '& .MuiAlert-message': { width: '100%' },
        }}
      >
        <Typography variant="subtitle2" fontWeight={700} color="info.dark">
          Cấu trúc file — một lần import tạo học sinh và phân xe
        </Typography>
        <Typography variant="body2" color="info.dark" sx={{ mt: 0.5 }}>
          Cột: TT, Họ và tên HS, Ngày sinh, Lớp, <b>Mã định danh</b>, Tên phụ huynh, SĐT phụ huynh, Lưu ý đặc biệt,{' '}
          <b>Số xe</b>, <b>Loại Xe</b>. Hệ thống tạo slot xe theo Số xe / Loại Xe và gán từng học sinh.
        </Typography>
        <Typography variant="body2" color="info.dark" sx={{ mt: 0.5 }}>
          &quot;Lưu ý đặc biệt&quot; lưu vào ghi chú học sinh. Chi tiết y tế cấu trúc (dị ứng / mức độ) quản lý ở tab
          Lưu ý đặc biệt — không bắt buộc thêm cột y tế trên file trường.
        </Typography>
        <Typography variant="caption" color="text.secondary" display="block" sx={{ mt: 0.5 }}>
          Hỗ trợ Excel (.xlsx) và CSV.
        </Typography>
        <Button
          size="small"
          variant="outlined"
          color="info"
          startIcon={<DownloadOutlinedIcon />}
          disabled={!bookingId || downloadingTemplate}
          sx={{ mt: 1.25, fontWeight: 700, textTransform: 'none' }}
          onClick={async () => {
            if (!bookingId) return
            setDownloadingTemplate(true)
            try {
              await rosterApi.downloadTemplate(bookingId)
              toast.success('Đã tải template Excel.')
            } catch (error) {
              toast.error(error?.message || 'Không tải được template.')
            } finally {
              setDownloadingTemplate(false)
            }
          }}
        >
          {downloadingTemplate ? 'Đang tải…' : 'Tải template Excel mẫu'}
        </Button>
      </Alert>

      <Box>
        <Typography variant="subtitle2" fontWeight={700} sx={{ mb: 1.25 }}>
          1. Chọn chế độ xử lý trùng lặp dữ liệu
        </Typography>
        <Grid container spacing={1.5}>
          {modes.map((mode) => {
            const isSelected = reImportMode === mode.value
            return (
              <Grid item xs={12} key={mode.value}>
                <Paper
                  variant="outlined"
                  onClick={() => setReImportMode(mode.value)}
                  sx={{
                    p: 1.5,
                    borderRadius: 2,
                    cursor: 'pointer',
                    border: '1.5px solid',
                    borderColor: isSelected ? 'primary.main' : 'divider',
                    bgcolor: isSelected ? 'primary.50' : 'background.paper',
                    transition: 'all 0.15s ease',
                    '&:hover': {
                      borderColor: 'primary.main',
                      bgcolor: isSelected ? 'primary.50' : 'grey.50',
                    },
                  }}
                >
                  <Stack direction="row" spacing={1.5} alignItems="flex-start">
                    {isSelected ? (
                      <CheckCircleIcon color="primary" sx={{ mt: 0.25, fontSize: 20 }} />
                    ) : (
                      <RadioButtonUncheckedIcon sx={{ mt: 0.25, fontSize: 20, color: 'text.secondary' }} />
                    )}
                    <Box>
                      <Typography variant="body2" fontWeight={700} color={isSelected ? 'primary.main' : 'text.primary'}>
                        {mode.title}
                      </Typography>
                      <Typography variant="caption" color="text.secondary">
                        {mode.desc}
                      </Typography>
                    </Box>
                  </Stack>
                </Paper>
              </Grid>
            )
          })}
        </Grid>
      </Box>

      <Box>
        <Typography variant="subtitle2" fontWeight={700} sx={{ mb: 1.25 }}>
          2. Chọn file {scopeLabel}
        </Typography>
        {!file ? (
          <Box
            onClick={() => fileInputRef.current?.click()}
            onDragOver={(e) => {
              e.preventDefault()
              setIsDragOver(true)
            }}
            onDragLeave={() => setIsDragOver(false)}
            onDrop={handleDrop}
            sx={{
              border: '2px dashed',
              borderColor: isDragOver ? 'primary.main' : 'divider',
              borderRadius: 3,
              bgcolor: isDragOver ? 'primary.50' : 'grey.50',
              cursor: 'pointer',
              p: 4.5,
              textAlign: 'center',
              transition: 'all 0.2s ease',
              '&:hover': {
                borderColor: 'primary.main',
                bgcolor: 'primary.50',
              },
            }}
          >
            <UploadFileIcon sx={{ color: 'primary.main', fontSize: 44, mb: 1 }} />
            <Typography variant="body1" fontWeight={700} color="text.primary">
              Kéo thả hoặc nhấp để chọn file từ máy tính
            </Typography>
            <Typography variant="caption" color="text.secondary" display="block" sx={{ mt: 0.5 }}>
              Hỗ trợ định dạng Excel (.xlsx) và file định dạng bảng (.csv)
            </Typography>
            <input
              ref={fileInputRef}
              type="file"
              accept=".xlsx,.csv,application/vnd.openxmlformats-officedocument.spreadsheetml.sheet,text/csv"
              style={{ display: 'none' }}
              onChange={handleFileChange}
            />
          </Box>
        ) : (
          <Paper
            variant="outlined"
            sx={{
              p: 2,
              borderRadius: 2.5,
              border: '1.5px solid',
              borderColor: 'primary.main',
              bgcolor: 'primary.50',
            }}
          >
            <Stack direction="row" justifyContent="space-between" alignItems="center">
              <Stack direction="row" spacing={1.5} alignItems="center">
                <Box
                  sx={{
                    width: 42,
                    height: 42,
                    borderRadius: 2,
                    bgcolor: 'primary.main',
                    color: '#fff',
                    display: 'flex',
                    alignItems: 'center',
                    justifyContent: 'center',
                  }}
                >
                  <InsertDriveFileOutlinedIcon />
                </Box>
                <Box>
                  <Typography variant="body2" fontWeight={700} color="primary.dark">
                    {file.name}
                  </Typography>
                  <Typography variant="caption" color="text.secondary">
                    Kích thước: {formatFileSize(file.size)}
                  </Typography>
                </Box>
              </Stack>
              <IconButton
                size="small"
                color="error"
                onClick={(e) => {
                  e.stopPropagation()
                  setFile(null)
                  if (fileInputRef.current) fileInputRef.current.value = ''
                }}
                title="Xóa chọn file"
              >
                <DeleteOutlinedIcon />
              </IconButton>
            </Stack>
          </Paper>
        )}
      </Box>

      {errorMsg && (
        <Alert severity="error" sx={{ borderRadius: 2 }}>
          {errorMsg}
        </Alert>
      )}
    </Stack>
  )

  const renderUploadingState = () => (
    <Box sx={{ py: 6, px: 2, textAlign: 'center' }}>
      <Typography variant="h6" fontWeight={700} sx={{ mb: 1 }}>
        Đang xử lý và kiểm tra dữ liệu {scopeLabel}...
      </Typography>
      <Typography variant="body2" color="text.secondary" sx={{ mb: 3 }}>
        Vui lòng không đóng trang trong quá trình hệ thống đang phân tích các dòng dữ liệu.
      </Typography>
      {result?.importBatchId && (
        <Chip
          label={`Mã Lô: #${result.importBatchId.slice(0, 8)}...`}
          size="small"
          color="primary"
          variant="outlined"
          sx={{ mb: 3, fontWeight: 600 }}
        />
      )}
      <LinearProgress sx={{ height: 8, borderRadius: 4 }} />
    </Box>
  )

  const renderResultState = () => {
    const isSuccess = status === STATUS.SUCCESS
    const isPartial = status === STATUS.PARTIAL_SUCCESS

    return (
      <Stack spacing={2.5}>
        <Paper
          variant="outlined"
          sx={{
            p: 2.5,
            borderRadius: 3,
            border: '1.5px solid',
            borderColor: isSuccess ? 'success.main' : isPartial ? 'warning.main' : 'error.main',
            bgcolor: isSuccess
              ? 'rgba(16, 185, 129, 0.05)'
              : isPartial
                ? 'rgba(245, 158, 11, 0.05)'
                : 'rgba(239, 68, 68, 0.05)',
          }}
        >
          <Stack direction="row" spacing={2} alignItems="center">
            {isSuccess ? (
              <CheckCircleOutlinedIcon color="success" sx={{ fontSize: 44 }} />
            ) : (
              <ErrorOutlinedIcon color={isPartial ? 'warning' : 'error'} sx={{ fontSize: 44 }} />
            )}
            <Box>
              <Typography variant="h6" fontWeight={800}>
                {isSuccess
                  ? `Import ${scopeLabel} thành công 100%`
                  : isPartial
                    ? 'Import thành công một phần dữ liệu'
                    : `Import ${scopeLabel} thất bại`}
              </Typography>
              <Typography variant="body2" color="text.secondary">
                Tổng số <b>{result?.totalRows ?? 0}</b> dòng • Thành công: <b>{result?.successCount ?? 0}</b> • Lỗi:{' '}
                <b>{result?.failedCount ?? 0}</b>
              </Typography>
              <Typography variant="caption" color="text.secondary" display="block">
                Học sinh: thêm mới {result?.insertedCount ?? 0} • cập nhật {result?.updatedCount ?? 0} • bỏ qua{' '}
                {result?.skippedCount ?? 0}
              </Typography>
              <Typography variant="caption" color="text.secondary" display="block">
                GV / PH: {result?.accompanyingSuccessCount ?? 0}/{result?.accompanyingTotalRows ?? 0} thành công
                (thêm {result?.accompanyingInsertedCount ?? 0} • cập nhật {result?.accompanyingUpdatedCount ?? 0} •
                bỏ qua {result?.accompanyingSkippedCount ?? 0})
              </Typography>
              {(result?.vehiclesCreated > 0 || result?.vehicleAssignmentsApplied > 0) && (
                <Typography variant="caption" color="text.secondary" display="block">
                  Xe từ file trường: tạo mới {result?.vehiclesCreated ?? 0} • gán {result?.vehicleAssignmentsApplied ?? 0}{' '}
                  chỗ (HS / GV-PH)
                </Typography>
              )}
            </Box>
          </Stack>
        </Paper>

        {errorMsg && <Alert severity="error">{errorMsg}</Alert>}

        {result?.vehicleLabelWarnings?.length > 0 && (
          <Alert severity="warning" sx={{ borderRadius: 2 }}>
            <Typography variant="subtitle2" fontWeight={700} sx={{ mb: 1 }}>
              Cảnh báo nhãn xe
            </Typography>
            {result.vehicleLabelWarnings.slice(0, 8).map((w) => (
              <Typography key={w} variant="body2">
                {w}
              </Typography>
            ))}
          </Alert>
        )}

        {result?.softFieldWarnings?.length > 0 && (
          <Alert severity="info" sx={{ borderRadius: 2 }}>
            <Typography variant="subtitle2" fontWeight={700} sx={{ mb: 1 }}>
              Thiếu cột tùy chọn (vẫn import được)
            </Typography>
            {result.softFieldWarnings.slice(0, 8).map((w) => (
              <Typography key={w} variant="body2">
                {w}
              </Typography>
            ))}
            {result.softFieldWarnings.length > 8 ? (
              <Typography variant="caption">… và {result.softFieldWarnings.length - 8} dòng khác</Typography>
            ) : null}
          </Alert>
        )}

        {result?.missingHeaders?.length > 0 && (
          <Alert severity="error" sx={{ borderRadius: 2 }}>
            <Typography variant="subtitle2" fontWeight={700} sx={{ mb: 1 }}>
              File thiếu các cột bắt buộc sau:
            </Typography>
            <Stack direction="row" gap={1} flexWrap="wrap">
              {result.missingHeaders.map((header) => (
                <Chip key={header} label={header} color="error" variant="outlined" size="small" sx={{ fontWeight: 700 }} />
              ))}
            </Stack>
          </Alert>
        )}

        {result?.classSummary?.length > 0 && (
          <Box>
            <Typography variant="subtitle2" fontWeight={700} sx={{ mb: 1 }}>
              Phân bố số lượng học sinh theo lớp
            </Typography>
            <Stack direction="row" gap={1} flexWrap="wrap">
              {result.classSummary.map((item) => (
                <Chip
                  key={`${item.normalizedClassName}-${item.className}`}
                  label={`Lớp ${item.className}: ${item.studentCount} HS`}
                  variant="outlined"
                  size="small"
                  sx={{ fontWeight: 600 }}
                />
              ))}
            </Stack>
          </Box>
        )}

        {result?.roleSummary?.length > 0 && (
          <Box>
            <Typography variant="subtitle2" fontWeight={700} sx={{ mb: 1 }}>
              Phân bố theo vai trò (GV / PH)
            </Typography>
            <Stack direction="row" gap={1} flexWrap="wrap">
              {result.roleSummary.map((item) => (
                <Chip
                  key={item.participantRole}
                  label={`${item.participantRole}: ${item.adultCount}`}
                  variant="outlined"
                  size="small"
                  color="secondary"
                  sx={{ fontWeight: 600 }}
                />
              ))}
            </Stack>
          </Box>
        )}

        {result?.errors?.length > 0 && (
          <>
            <Divider />
            <Box
              sx={{
                border: '1px solid',
                borderColor: 'warning.light',
                bgcolor: 'warning.50',
                borderRadius: 2,
                maxHeight: 240,
                overflow: 'auto',
              }}
            >
              <Typography variant="subtitle2" fontWeight={700} color="warning.dark" sx={{ px: 2, pt: 1.5 }}>
                Chi tiết {result.errors.length} dòng dữ liệu lỗi cần rà soát:
              </Typography>
              <List dense>
                {result.errors.map((error, index) => (
                  <ListItem key={`${error.rowNumber || 'row'}-${index}`} divider={index < result.errors.length - 1}>
                    <ListItemText
                      primary={`Dòng ${error.rowNumber || 'N/A'}: ${error.message || 'Dữ liệu không hợp lệ'}`}
                      secondary={error.field ? `Cột: ${error.field}` : error.code}
                      primaryTypographyProps={{ color: 'error.main', variant: 'body2', fontWeight: 600 }}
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
    <Dialog
      open={open}
      onClose={status === STATUS.UPLOADING ? undefined : handleClose}
      maxWidth="md"
      fullWidth
      PaperProps={{
        sx: {
          borderRadius: 3,
          boxShadow: '0 12px 40px rgba(0,0,0,0.12)',
        },
      }}
    >
      <DialogTitle
        sx={{
          alignItems: 'center',
          display: 'flex',
          justifyContent: 'space-between',
          pr: 2,
          pb: 1.5,
          borderBottom: '1px solid',
          borderColor: 'divider',
        }}
      >
        <Box>
          <Typography variant="h6" fontWeight={800}>
            {title}
          </Typography>
          <Typography variant="body2" color="text.secondary">
            {bookingLabel || 'Chưa chọn booking'}
          </Typography>
        </Box>
        {status !== STATUS.UPLOADING && (
          <IconButton aria-label="Đóng" onClick={handleClose} size="small">
            <CloseIcon />
          </IconButton>
        )}
      </DialogTitle>

      <DialogContent sx={{ pt: 3, pb: 3 }}>
        {status === STATUS.IDLE && renderIdleState()}
        {status === STATUS.UPLOADING && renderUploadingState()}
        {[STATUS.SUCCESS, STATUS.PARTIAL_SUCCESS, STATUS.FAILED].includes(status) && renderResultState()}
      </DialogContent>

      <DialogActions sx={{ p: 2.5, borderTop: '1px solid', borderColor: 'divider', bgcolor: 'grey.50' }}>
        {status === STATUS.IDLE ? (
          <>
            <Button onClick={handleClose} color="inherit" sx={{ fontWeight: 600 }}>
              Hủy bỏ
            </Button>
            <Button
              onClick={handleUpload}
              variant="contained"
              disabled={!file || !bookingId}
              startIcon={<UploadFileIcon />}
              sx={{ fontWeight: 700, px: 3 }}
            >
              Bắt đầu Import
            </Button>
          </>
        ) : (
          <Button
            onClick={handleClose}
            variant="contained"
            disabled={status === STATUS.UPLOADING}
            sx={{ fontWeight: 700, px: 3 }}
          >
            Hoàn tất
          </Button>
        )}
      </DialogActions>
    </Dialog>
  )
}

export default RosterImportModal
