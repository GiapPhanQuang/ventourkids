import { useRef, useState } from 'react'
import {
  Alert,
  Box,
  Button,
  Checkbox,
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
import DownloadOutlinedIcon from '@mui/icons-material/DownloadOutlined'
import { toast } from 'sonner'

import { rosterApi } from '../api/rosterApi'
import { accompanyingRoleLabel } from '../constants'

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

function looksLikeUuid(value) {
  return /^[0-9a-f]{8}-[0-9a-f]{4}-[1-5][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i.test(
    String(value || ''),
  )
}

const FILE_COLUMNS = [
  'TT',
  'Họ và tên HS',
  'Ngày sinh',
  'Lớp',
  'Mã định danh',
  'Tên phụ huynh',
  'SĐT phụ huynh',
  'Email liên hệ',
  'Lưu ý đặc biệt',
  'Số xe',
  'Loại Xe',
]

function importErrorMessage(error) {
  if (error?.code === 'ROSTER_PARENT_EMAIL_REQUIRED') return 'Email phụ huynh là bắt buộc cho dòng này.'
  if (error?.code === 'ROSTER_INVALID_PARENT_EMAIL') return 'Email phụ huynh không hợp lệ.'
  return error?.message || 'Dữ liệu không hợp lệ'
}

function RosterImportModal({
  open,
  onClose,
  bookingId,
  bookingLabel,
  contractedStudentCount,
  onImported,
  importScope = 'STUDENTS',
}) {
  const [status, setStatus] = useState(STATUS.IDLE)
  const [file, setFile] = useState(null)
  const [replaceAll, setReplaceAll] = useState(false)
  const [result, setResult] = useState(null)
  const [errorMsg, setErrorMsg] = useState('')
  const [isDragOver, setIsDragOver] = useState(false)
  const [downloadingTemplate, setDownloadingTemplate] = useState(false)
  const fileInputRef = useRef(null)

  const scopeLabel = 'danh sách phân xe'
  const title = 'Import danh sách học sinh & phân xe'
  const contextLabel = looksLikeUuid(bookingLabel) ? '' : (bookingLabel || '').trim()

  const resetState = () => {
    setStatus(STATUS.IDLE)
    setFile(null)
    setReplaceAll(false)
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
      const response = await rosterApi.uploadRoster(bookingId, file, replaceAll, importScope)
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
    <Stack spacing={2.5}>
      <Paper
        variant="outlined"
        sx={{
          p: 2,
          borderRadius: 2.5,
          borderColor: 'primary.light',
          bgcolor: 'rgba(14, 165, 233, 0.06)',
          overflow: 'hidden',
        }}
      >
        <Stack direction={{ xs: 'column', sm: 'row' }} spacing={2} alignItems={{ sm: 'flex-start' }} justifyContent="space-between">
          <Box sx={{ minWidth: 0 }}>
            <Typography variant="subtitle2" fontWeight={700} color="primary.dark">
              File Excel một lần: học sinh + phân xe
            </Typography>
            {contractedStudentCount != null ? (
              <Typography variant="body2" color="text.secondary" sx={{ mt: 0.5 }}>
                Đối chiếu sau import: đã import / theo hợp đồng (ví dụ 40/{contractedStudentCount}).
              </Typography>
            ) : (
              <Typography variant="body2" color="text.secondary" sx={{ mt: 0.5 }}>
                Dòng PH / GVCN / GV: ô Ngày sinh = PH, GVCN hoặc GV; điền SĐT và email liên hệ.
              </Typography>
            )}
          </Box>
          <Button
            size="small"
            variant="contained"
            disableElevation
            startIcon={<DownloadOutlinedIcon />}
            disabled={!bookingId || downloadingTemplate}
            sx={{ fontWeight: 700, textTransform: 'none', whiteSpace: 'nowrap', flexShrink: 0 }}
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
            {downloadingTemplate ? 'Đang tải…' : 'Tải file mẫu'}
          </Button>
        </Stack>
        <Box
          sx={{
            mt: 1.5,
            display: 'flex',
            flexWrap: 'wrap',
            gap: 0.75,
            width: '100%',
            maxWidth: '100%',
          }}
        >
          {FILE_COLUMNS.map((col) => (
            <Chip key={col} label={col} size="small" variant="outlined" sx={{ fontWeight: 600 }} />
          ))}
        </Box>
        <Typography variant="caption" color="text.secondary" display="block" sx={{ mt: 1.25, lineHeight: 1.5 }}>
          Email phụ huynh bắt buộc với từng học sinh. Cột Số xe / Loại Xe dùng để tạo xe và gán chỗ.
          Lưu ý đặc biệt trên file lưu vào ghi chú học sinh.
        </Typography>
      </Paper>

      <Paper variant="outlined" sx={{ p: 1.5, borderRadius: 2, borderColor: replaceAll ? 'warning.main' : 'divider' }}>
        <Stack direction="row" spacing={1} alignItems="flex-start">
          <Checkbox
            checked={replaceAll}
            onChange={(event) => setReplaceAll(event.target.checked)}
            color="warning"
            sx={{ mt: -0.75, ml: -0.75 }}
          />
          <Box>
            <Typography variant="subtitle2" fontWeight={700}>
              Xóa toàn bộ danh sách hiện tại trước khi import
            </Typography>
            <Typography variant="caption" color="text.secondary">
              Mặc định, mọi dòng hợp lệ trong file được thêm mới nguyên trạng, kể cả khi trùng dữ liệu đã có. Chỉ tích ô này khi muốn thay toàn bộ danh sách bằng file mới.
            </Typography>
          </Box>
        </Stack>
      </Paper>

      <Box>
        <Typography variant="subtitle2" fontWeight={700} sx={{ mb: 1.25 }}>
          Chọn file Excel hoặc CSV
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
        Đang xử lý dữ liệu {scopeLabel}...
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
                Học sinh đã thêm mới: {result?.insertedCount ?? 0}
              </Typography>
              <Typography variant="caption" color="text.secondary" display="block">
                GV / PH: {result?.accompanyingSuccessCount ?? 0}/{result?.accompanyingTotalRows ?? 0} thành công
                (đã thêm {result?.accompanyingInsertedCount ?? 0})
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
              Cảnh báo / Lưu ý khác (vẫn import được)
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
                  label={`${accompanyingRoleLabel(item.participantRole)}: ${item.adultCount}`}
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
                      primary={`Dòng ${error.rowNumber || 'N/A'}: ${importErrorMessage(error)}`}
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
          <Typography variant="h6" fontWeight={800} sx={{ lineHeight: 1.3 }}>
            {title}
          </Typography>
          {contextLabel ? (
            <Typography variant="body2" color="text.secondary" sx={{ mt: 0.35 }}>
              {contextLabel}
            </Typography>
          ) : null}
        </Box>
        {status !== STATUS.UPLOADING && (
          <IconButton aria-label="Đóng" onClick={handleClose} size="small">
            <CloseIcon />
          </IconButton>
        )}
      </DialogTitle>

      <DialogContent sx={{ pt: 3, pb: 3, overflowX: 'hidden' }}>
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
