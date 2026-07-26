import { useEffect, useMemo, useState } from 'react'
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
  FormControlLabel,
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
import DriveFileRenameOutlineOutlinedIcon from '@mui/icons-material/DriveFileRenameOutlineOutlined'
import FolderOutlinedIcon from '@mui/icons-material/FolderOutlined'
import RefreshOutlinedIcon from '@mui/icons-material/RefreshOutlined'
import { useSearchParams } from 'react-router-dom'
import { toast } from 'sonner'

import ConfirmDialog from '../../../shared/components/ConfirmDialog'
import {
  deleteS3Object,
  getS3DownloadUrl,
  getS3Objects,
  updateS3Object,
  uploadS3Object,
} from '../api/adminManagementApi'

const PREFIX_OPTIONS = ['', 'blog-media/', 'tour-media/', 'recordings/', 'contracts/', 'school-registration/']
const PAGE_SIZES = [25, 50, 100, 200]
const IMAGE_KEY_PATTERN = /\.(avif|bmp|gif|jpe?g|png|svg|webp)$/i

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

function isImageObject(item) {
  const name = item?.fileName || item?.key || ''
  return IMAGE_KEY_PATTERN.test(name)
}

function MediaManagementPage() {
  const [searchParams, setSearchParams] = useSearchParams()
  const initialPrefix = searchParams.get('prefix') || ''
  const [objects, setObjects] = useState([])
  const [bucketName, setBucketName] = useState('')
  const [prefix, setPrefix] = useState(initialPrefix)
  const [maxKeys, setMaxKeys] = useState(50)
  const [tokenStack, setTokenStack] = useState([])
  const [nextToken, setNextToken] = useState(null)
  const [loading, setLoading] = useState(false)
  const [uploading, setUploading] = useState(false)
  const [uploadPrefix, setUploadPrefix] = useState('admin-uploads/')
  const [uploadFile, setUploadFile] = useState(null)
  const [uploadPreviewUrl, setUploadPreviewUrl] = useState('')
  const [renameTarget, setRenameTarget] = useState(null)
  const [renameKey, setRenameKey] = useState('')
  const [renameReason, setRenameReason] = useState('')
  const [renameOverwrite, setRenameOverwrite] = useState(false)
  const [renaming, setRenaming] = useState(false)
  const [deleteTarget, setDeleteTarget] = useState(null)
  const [previewUrls, setPreviewUrls] = useState({})
  const [previewLoadingKeys, setPreviewLoadingKeys] = useState({})
  const [previewTarget, setPreviewTarget] = useState(null)

  const currentToken = tokenStack[tokenStack.length - 1]
  const totalBytes = useMemo(
    () => objects.reduce((sum, item) => sum + Number(item.sizeBytes || 0), 0),
    [objects],
  )

  const load = async ({ reset = false, prefixOverride } = {}) => {
    try {
      setLoading(true)
      const effectivePrefix = prefixOverride ?? prefix
      const data = await getS3Objects({
        prefix: effectivePrefix || undefined,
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
    const nextPrefix = searchParams.get('prefix') || ''
    if (nextPrefix === prefix) return

    let cancelled = false
    void (async () => {
      await Promise.resolve()
      if (cancelled) return
      setPrefix(nextPrefix)
      setTokenStack([])
      load({ reset: true, prefixOverride: nextPrefix })
    })()

    return () => {
      cancelled = true
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [searchParams])

  useEffect(() => {
    if (tokenStack.length) {
      // eslint-disable-next-line react-hooks/set-state-in-effect
      load()
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [tokenStack])

  useEffect(() => {
    let cancelled = false

    if (!uploadFile || !uploadFile.type?.startsWith('image/')) {
      const clearId = window.setTimeout(() => {
        if (!cancelled) setUploadPreviewUrl('')
      }, 0)
      return () => {
        cancelled = true
        window.clearTimeout(clearId)
      }
    }

    const objectUrl = URL.createObjectURL(uploadFile)
    const setId = window.setTimeout(() => {
      if (!cancelled) setUploadPreviewUrl(objectUrl)
    }, 0)

    return () => {
      cancelled = true
      window.clearTimeout(setId)
      URL.revokeObjectURL(objectUrl)
    }
  }, [uploadFile])

  useEffect(() => {
    const imageRows = objects.filter((item) => (
      isImageObject(item) && !Object.prototype.hasOwnProperty.call(previewUrls, item.key)
    ))
    if (!imageRows.length) return undefined

    let cancelled = false
    const startId = window.setTimeout(() => {
      if (cancelled) return
      setPreviewLoadingKeys((current) => {
        const next = { ...current }
        imageRows.forEach((item) => {
          next[item.key] = true
        })
        return next
      })

      Promise.all(imageRows.map(async (item) => {
        try {
          const data = await getS3DownloadUrl(item.key)
          return { key: item.key, url: data.url }
        } catch {
          return { key: item.key, url: null }
        }
      })).then((results) => {
        if (cancelled) return
        setPreviewUrls((current) => {
          const next = { ...current }
          results.forEach((item) => {
            next[item.key] = item.url || ''
          })
          return next
        })
        setPreviewLoadingKeys((current) => {
          const next = { ...current }
          results.forEach((item) => {
            delete next[item.key]
          })
          return next
        })
      })
    }, 0)

    return () => {
      cancelled = true
      window.clearTimeout(startId)
    }
  }, [objects, previewUrls])

  const handleSearch = () => {
    const nextPrefix = prefix.trim()
    setTokenStack([])
    if ((searchParams.get('prefix') || '') !== nextPrefix) {
      setSearchParams(nextPrefix ? { prefix: nextPrefix } : {})
      return
    }
    load({ reset: true, prefixOverride: nextPrefix })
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

  const openRenameDialog = (item) => {
    setRenameTarget(item)
    setRenameKey(item.key)
    setRenameReason('')
    setRenameOverwrite(false)
  }

  const closeRenameDialog = ({ force = false } = {}) => {
    if (renaming && !force) return
    setRenameTarget(null)
    setRenameKey('')
    setRenameReason('')
    setRenameOverwrite(false)
  }

  const confirmRename = async () => {
    if (!renameTarget) return
    const nextKey = renameKey.trim()
    if (!nextKey) {
      toast.error('Nhap object key moi')
      return
    }
    if (nextKey === renameTarget.key) {
      toast.error('Object key moi phai khac key hien tai')
      return
    }

    try {
      setRenaming(true)
      const updated = await updateS3Object(renameTarget.key, {
        newKey: nextKey,
        overwrite: renameOverwrite,
        reason: renameReason.trim() || undefined,
      })
      toast.success(`Da doi key thanh ${updated.key}`)
      closeRenameDialog({ force: true })
      load({ reset: true })
    } catch (error) {
      toast.error(error.message || 'Khong the doi object key')
    } finally {
      setRenaming(false)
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
        <Typography variant="h4" sx={{ fontWeight: 800 }}>Media S3</Typography>
        <Typography color="text.secondary">Quan ly toan bo object trong bucket S3 cua he thong, gom ca blog-media cua tat ca bai viet.</Typography>
      </Box>

      <Stack direction={{ xs: 'column', md: 'row' }} spacing={2}>
        <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 2, flex: 1, p: 2 }}>
          <Stack direction="row" spacing={1} sx={{ alignItems: 'center' }}>
            <FolderOutlinedIcon color="primary" />
            <Box>
              <Typography color="text.secondary" variant="caption">Bucket</Typography>
              <Typography sx={{ fontWeight: 800 }}>{bucketName || 'Dang tai...'}</Typography>
            </Box>
          </Stack>
        </Paper>
        <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 2, flex: 1, p: 2 }}>
          <Typography color="text.secondary" variant="caption">Objects hien thi</Typography>
          <Typography sx={{ fontWeight: 800 }}>{objects.length}</Typography>
        </Paper>
        <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 2, flex: 1, p: 2 }}>
          <Typography color="text.secondary" variant="caption">Dung luong trang nay</Typography>
          <Typography sx={{ fontWeight: 800 }}>{formatBytes(totalBytes)}</Typography>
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
        <Stack direction={{ xs: 'column', md: 'row' }} spacing={1.5} sx={{ alignItems: { md: 'center' } }}>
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
          {uploadPreviewUrl ? (
            <Box
              sx={{
                bgcolor: 'grey.100',
                border: '1px solid',
                borderColor: 'divider',
                borderRadius: 1,
                height: 72,
                overflow: 'hidden',
                width: 96,
              }}
            >
              <Box
                alt={uploadFile?.name || 'Upload preview'}
                component="img"
                src={uploadPreviewUrl}
                sx={{ height: '100%', objectFit: 'cover', width: '100%' }}
              />
            </Box>
          ) : null}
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
              <TableCell>Preview</TableCell>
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
                <TableCell colSpan={6}>
                  <Alert severity="info">Khong co object nao voi prefix hien tai.</Alert>
                </TableCell>
              </TableRow>
            ) : objects.map((row) => (
              <TableRow key={row.key} hover>
                <TableCell sx={{ width: 132 }}>
                  {isImageObject(row) ? (
                    previewUrls[row.key] ? (
                      <Box
                        onClick={() => setPreviewTarget({ key: row.key, url: previewUrls[row.key] })}
                        sx={{
                          alignItems: 'center',
                          bgcolor: 'grey.100',
                          border: '1px solid',
                          borderColor: 'divider',
                          borderRadius: 1,
                          cursor: 'pointer',
                          display: 'flex',
                          height: 72,
                          justifyContent: 'center',
                          overflow: 'hidden',
                          width: 96,
                        }}
                      >
                        <Box
                          alt={row.fileName || row.key}
                          component="img"
                          loading="lazy"
                          onError={() => setPreviewUrls((current) => ({ ...current, [row.key]: '' }))}
                          src={previewUrls[row.key]}
                          sx={{ height: '100%', objectFit: 'cover', width: '100%' }}
                        />
                      </Box>
                    ) : (
                      <Box
                        sx={{
                          alignItems: 'center',
                          bgcolor: 'grey.100',
                          border: '1px solid',
                          borderColor: 'divider',
                          borderRadius: 1,
                          display: 'flex',
                          height: 72,
                          justifyContent: 'center',
                          width: 96,
                        }}
                      >
                        <Typography color="text.secondary" variant="caption">
                          {previewLoadingKeys[row.key] ? 'Dang tai' : 'Khong xem duoc'}
                        </Typography>
                      </Box>
                    )
                  ) : (
                    <Typography color="text.secondary" variant="caption">Khong phai anh</Typography>
                  )}
                </TableCell>
                <TableCell sx={{ maxWidth: 620 }}>
                  <Typography sx={{ fontWeight: 700, wordBreak: 'break-all' }}>{row.fileName || row.key}</Typography>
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
                  <Tooltip title="Doi key">
                    <IconButton onClick={() => openRenameDialog(row)}>
                      <DriveFileRenameOutlineOutlinedIcon />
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
        <Stack direction="row" sx={{ justifyContent: 'space-between', alignItems: 'center', borderTop: '1px solid', borderColor: 'divider', p: 2 }}>
          <Typography color="text.secondary" variant="body2">
            Trang S3 token {tokenStack.length + 1}
          </Typography>
          <Stack direction="row" spacing={1}>
            <Button disabled={!tokenStack.length || loading} onClick={handlePrevious}>Truoc</Button>
            <Button disabled={!nextToken || loading} onClick={handleNext} variant="outlined">Tiep</Button>
          </Stack>
        </Stack>
      </Paper>

      <Dialog fullWidth maxWidth="sm" open={Boolean(renameTarget)} onClose={closeRenameDialog}>
        <DialogTitle>Doi object key</DialogTitle>
        <DialogContent>
          <Stack spacing={2} sx={{ pt: 1 }}>
            <TextField
              label="Key hien tai"
              value={renameTarget?.key || ''}
              size="small"
              InputProps={{ readOnly: true }}
            />
            <TextField
              autoFocus
              label="Key moi"
              value={renameKey}
              onChange={(event) => setRenameKey(event.target.value)}
              size="small"
              placeholder="admin-uploads/file-moi.jpg"
            />
            <TextField
              label="Ly do"
              value={renameReason}
              onChange={(event) => setRenameReason(event.target.value)}
              size="small"
              placeholder="Doi ten/di chuyen object"
            />
            <FormControlLabel
              control={(
                <Checkbox
                  checked={renameOverwrite}
                  onChange={(event) => setRenameOverwrite(event.target.checked)}
                />
              )}
              label="Ghi de neu key moi da ton tai"
            />
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button onClick={closeRenameDialog}>Huy</Button>
          <Button disabled={renaming} onClick={confirmRename} variant="contained">Luu</Button>
        </DialogActions>
      </Dialog>

      <ConfirmDialog
        open={Boolean(deleteTarget)}
        title="Xoa object S3"
        description={deleteTarget ? `Xoa vinh vien object: ${deleteTarget.key}` : ''}
        confirmText="Xoa"
        cancelText="Huy"
        onClose={() => setDeleteTarget(null)}
        onConfirm={confirmDelete}
      />

      <Dialog fullWidth maxWidth="md" open={Boolean(previewTarget)} onClose={() => setPreviewTarget(null)}>
        <DialogTitle>Preview anh</DialogTitle>
        <DialogContent>
          {previewTarget ? (
            <Stack spacing={2} sx={{ pt: 1 }}>
              <Box
                alt={previewTarget.key}
                component="img"
                src={previewTarget.url}
                sx={{
                  bgcolor: 'grey.100',
                  border: '1px solid',
                  borderColor: 'divider',
                  borderRadius: 1,
                  maxHeight: '70vh',
                  objectFit: 'contain',
                  width: '100%',
                }}
              />
              <Typography color="text.secondary" variant="caption" sx={{ wordBreak: 'break-all' }}>
                {previewTarget.key}
              </Typography>
            </Stack>
          ) : null}
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setPreviewTarget(null)}>Dong</Button>
        </DialogActions>
      </Dialog>
    </Box>
  )
}

export default MediaManagementPage
