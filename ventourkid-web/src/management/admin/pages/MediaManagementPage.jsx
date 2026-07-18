import { useEffect, useMemo, useState } from 'react'
import {
  Alert,
  Box,
  Button,
  Chip,
  IconButton,
  LinearProgress,
  MenuItem,
  Paper,
  Stack,
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableRow,
  TextField,
  Tooltip,
  Typography,
} from '@mui/material'
import CloudUploadOutlinedIcon from '@mui/icons-material/CloudUploadOutlined'
import DeleteOutlineOutlinedIcon from '@mui/icons-material/DeleteOutlineOutlined'
import DownloadOutlinedIcon from '@mui/icons-material/DownloadOutlined'
import FolderOutlinedIcon from '@mui/icons-material/FolderOutlined'
import RefreshOutlinedIcon from '@mui/icons-material/RefreshOutlined'
import { toast } from 'sonner'

import ConfirmDialog from '../../../shared/components/ConfirmDialog'
import {
  deleteS3Object,
  getS3DownloadUrl,
  getS3Objects,
  uploadS3Object,
} from '../api/adminManagementApi'

const PREFIX_OPTIONS = ['', 'tour-media/', 'recordings/', 'contracts/', 'school-registration/']
const PAGE_SIZES = [25, 50, 100, 200]

function formatBytes(value) {
  if (!value) return '0 B'
  const units = ['B', 'KB', 'MB', 'GB', 'TB']
  let size = Number(value)
  let index = 0
  while (size >= 1024 && index < units.length - 1) {
    size /= 1024
    index += 1
  }
  return `${size.toFixed(size >= 10 || index === 0 ? 0 : 1)} ${units[index]}`
}

function MediaManagementPage() {
  const [objects, setObjects] = useState([])
  const [bucketName, setBucketName] = useState('')
  const [prefix, setPrefix] = useState('')
  const [maxKeys, setMaxKeys] = useState(50)
  const [tokenStack, setTokenStack] = useState([])
  const [nextToken, setNextToken] = useState(null)
  const [loading, setLoading] = useState(false)
  const [uploading, setUploading] = useState(false)
  const [uploadPrefix, setUploadPrefix] = useState('admin-uploads/')
  const [uploadFile, setUploadFile] = useState(null)
  const [deleteTarget, setDeleteTarget] = useState(null)

  const currentToken = tokenStack[tokenStack.length - 1]
  const totalBytes = useMemo(
    () => objects.reduce((sum, item) => sum + Number(item.sizeBytes || 0), 0),
    [objects],
  )

  const load = async ({ reset = false } = {}) => {
    try {
      setLoading(true)
      const data = await getS3Objects({
        prefix: prefix || undefined,
        maxKeys,
        continuationToken: reset ? undefined : currentToken,
      })
      setObjects(data.objects || [])
      setBucketName(data.bucketName || '')
      setNextToken(data.nextContinuationToken || null)
      if (reset) setTokenStack([])
    } catch (error) {
      toast.error(error.message || 'Khong the tai danh sach S3')
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
    // eslint-disable-next-line react-hooks/set-state-in-effect
    load({ reset: true })
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [])

  useEffect(() => {
    if (tokenStack.length) {
      // eslint-disable-next-line react-hooks/set-state-in-effect
      load()
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [tokenStack])

  const handleSearch = () => {
    setTokenStack([])
    load({ reset: true })
  }

  const handleNext = () => {
    if (nextToken) setTokenStack((current) => [...current, nextToken])
  }

  const handlePrevious = () => {
    if (tokenStack.length <= 1) {
      setTokenStack([])
      load({ reset: true })
      return
    }
    setTokenStack((current) => current.slice(0, -1))
  }

  const handleDownload = async (key) => {
    try {
      const data = await getS3DownloadUrl(key)
      window.open(data.url, '_blank', 'noopener,noreferrer')
    } catch (error) {
      toast.error(error.message || 'Khong the tao link tai xuong')
    }
  }

  const handleUpload = async () => {
    if (!uploadFile) {
      toast.error('Chon file can upload')
      return
    }
    try {
      setUploading(true)
      const uploaded = await uploadS3Object({ file: uploadFile, prefix: uploadPrefix })
      toast.success(`Da upload ${uploaded.key}`)
      setUploadFile(null)
      load({ reset: true })
    } catch (error) {
      toast.error(error.message || 'Khong the upload len S3')
    } finally {
      setUploading(false)
    }
  }

  const confirmDelete = async () => {
    if (!deleteTarget) return
    try {
      await deleteS3Object(deleteTarget.key)
      toast.success('Da xoa object S3')
      setDeleteTarget(null)
      load({ reset: true })
    } catch (error) {
      toast.error(error.message || 'Khong the xoa object S3')
    }
  }

  return (
    <Box sx={{ display: 'flex', flexDirection: 'column', gap: 3 }}>
      <Box>
        <Typography variant="h4" fontWeight={800}>Media S3</Typography>
        <Typography color="text.secondary">Quan ly toan bo object trong bucket S3 cua he thong.</Typography>
      </Box>

      <Stack direction={{ xs: 'column', md: 'row' }} spacing={2}>
        <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 2, flex: 1, p: 2 }}>
          <Stack direction="row" alignItems="center" spacing={1}>
            <FolderOutlinedIcon color="primary" />
            <Box>
              <Typography color="text.secondary" variant="caption">Bucket</Typography>
              <Typography fontWeight={800}>{bucketName || 'Dang tai...'}</Typography>
            </Box>
          </Stack>
        </Paper>
        <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 2, flex: 1, p: 2 }}>
          <Typography color="text.secondary" variant="caption">Objects hien thi</Typography>
          <Typography fontWeight={800}>{objects.length}</Typography>
        </Paper>
        <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 2, flex: 1, p: 2 }}>
          <Typography color="text.secondary" variant="caption">Dung luong trang nay</Typography>
          <Typography fontWeight={800}>{formatBytes(totalBytes)}</Typography>
        </Paper>
      </Stack>

      <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 2, p: 2 }}>
        <Stack direction={{ xs: 'column', md: 'row' }} spacing={1.5}>
          <TextField
            fullWidth
            label="Prefix"
            value={prefix}
            onChange={(event) => setPrefix(event.target.value)}
            size="small"
            placeholder="tour-media/"
          />
          <TextField
            select
            label="Nhanh"
            value={PREFIX_OPTIONS.includes(prefix) ? prefix : ''}
            onChange={(event) => setPrefix(event.target.value)}
            size="small"
            sx={{ minWidth: 210 }}
          >
            <MenuItem value="">Tat ca</MenuItem>
            {PREFIX_OPTIONS.filter(Boolean).map((item) => <MenuItem key={item} value={item}>{item}</MenuItem>)}
          </TextField>
          <TextField
            select
            label="So dong"
            value={maxKeys}
            onChange={(event) => setMaxKeys(Number(event.target.value))}
            size="small"
            sx={{ minWidth: 120 }}
          >
            {PAGE_SIZES.map((item) => <MenuItem key={item} value={item}>{item}</MenuItem>)}
          </TextField>
          <Button onClick={handleSearch} variant="contained">Loc</Button>
          <Tooltip title="Tai lai">
            <IconButton onClick={() => load({ reset: true })}>
              <RefreshOutlinedIcon />
            </IconButton>
          </Tooltip>
        </Stack>
      </Paper>

      <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 2, p: 2 }}>
        <Stack direction={{ xs: 'column', md: 'row' }} spacing={1.5} alignItems={{ md: 'center' }}>
          <TextField
            label="Upload prefix"
            value={uploadPrefix}
            onChange={(event) => setUploadPrefix(event.target.value)}
            size="small"
            sx={{ minWidth: { md: 260 } }}
          />
          <Button component="label" startIcon={<CloudUploadOutlinedIcon />} variant="outlined">
            Chon file
            <input hidden type="file" onChange={(event) => setUploadFile(event.target.files?.[0] || null)} />
          </Button>
          <Box sx={{ flex: 1, minWidth: 0 }}>
            <Typography noWrap color="text.secondary" variant="body2">
              {uploadFile ? `${uploadFile.name} - ${formatBytes(uploadFile.size)}` : 'Chua chon file'}
            </Typography>
          </Box>
          <Button disabled={uploading || !uploadFile} onClick={handleUpload} variant="contained">
            Upload
          </Button>
        </Stack>
      </Paper>

      <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 2, overflow: 'hidden' }}>
        {loading && <LinearProgress />}
        <Table>
          <TableHead>
            <TableRow>
              <TableCell>Object key</TableCell>
              <TableCell>Size</TableCell>
              <TableCell>Storage</TableCell>
              <TableCell>Last modified</TableCell>
              <TableCell align="right">Actions</TableCell>
            </TableRow>
          </TableHead>
          <TableBody>
            {!loading && !objects.length ? (
              <TableRow>
                <TableCell colSpan={5}>
                  <Alert severity="info">Khong co object nao voi prefix hien tai.</Alert>
                </TableCell>
              </TableRow>
            ) : objects.map((row) => (
              <TableRow key={row.key} hover>
                <TableCell sx={{ maxWidth: 620 }}>
                  <Typography fontWeight={700} sx={{ wordBreak: 'break-all' }}>{row.fileName || row.key}</Typography>
                  <Typography color="text.secondary" variant="caption" sx={{ wordBreak: 'break-all' }}>{row.key}</Typography>
                </TableCell>
                <TableCell>{formatBytes(row.sizeBytes)}</TableCell>
                <TableCell><Chip label={row.storageClass || 'STANDARD'} size="small" /></TableCell>
                <TableCell>{row.lastModified ? new Date(row.lastModified).toLocaleString() : '-'}</TableCell>
                <TableCell align="right">
                  <Tooltip title="Tai xuong">
                    <IconButton onClick={() => handleDownload(row.key)}>
                      <DownloadOutlinedIcon />
                    </IconButton>
                  </Tooltip>
                  <Tooltip title="Xoa object">
                    <IconButton color="error" onClick={() => setDeleteTarget(row)}>
                      <DeleteOutlineOutlinedIcon />
                    </IconButton>
                  </Tooltip>
                </TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
        <Stack direction="row" justifyContent="space-between" alignItems="center" sx={{ borderTop: '1px solid', borderColor: 'divider', p: 2 }}>
          <Typography color="text.secondary" variant="body2">
            Trang S3 token {tokenStack.length + 1}
          </Typography>
          <Stack direction="row" spacing={1}>
            <Button disabled={!tokenStack.length || loading} onClick={handlePrevious}>Truoc</Button>
            <Button disabled={!nextToken || loading} onClick={handleNext} variant="outlined">Tiep</Button>
          </Stack>
        </Stack>
      </Paper>

      <ConfirmDialog
        open={Boolean(deleteTarget)}
        title="Xoa object S3"
        description={deleteTarget ? `Xoa vinh vien object: ${deleteTarget.key}` : ''}
        confirmText="Xoa"
        cancelText="Huy"
        onClose={() => setDeleteTarget(null)}
        onConfirm={confirmDelete}
      />
    </Box>
  )
}

export default MediaManagementPage
