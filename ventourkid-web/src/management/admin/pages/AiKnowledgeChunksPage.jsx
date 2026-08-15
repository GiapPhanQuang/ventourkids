import { useCallback, useEffect, useMemo, useState } from 'react'
import { Link as RouterLink } from 'react-router-dom'
import {
  Box,
  Button,
  Chip,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  FormControl,
  IconButton,
  InputLabel,
  MenuItem,
  Paper,
  Select,
  Stack,
  Switch,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TableRow,
  TextField,
  Tooltip,
  Typography,
} from '@mui/material'
import AddOutlinedIcon from '@mui/icons-material/AddOutlined'
import ArrowBackOutlinedIcon from '@mui/icons-material/ArrowBackOutlined'
import DeleteOutlineOutlinedIcon from '@mui/icons-material/DeleteOutlineOutlined'
import EditOutlinedIcon from '@mui/icons-material/EditOutlined'
import RefreshOutlinedIcon from '@mui/icons-material/RefreshOutlined'
import SyncOutlinedIcon from '@mui/icons-material/SyncOutlined'
import UploadFileOutlinedIcon from '@mui/icons-material/UploadFileOutlined'
import { toast } from 'sonner'

import AppLoading from '../../../shared/components/AppLoading'
import {
  createAiKnowledgeChunk,
  deleteAiKnowledgeChunk,
  getAiKnowledgeChunks,
  importAiKnowledgeMarkdown,
  reindexAiKnowledge,
  updateAiKnowledgeChunk,
} from '../api/aiChatbotAdminApi'

const AUDIENCE_OPTIONS = ['guest', 'parent', 'school_representative']

const EMPTY_FORM = {
  chunkKey: '',
  section: '',
  audience: ['guest'],
  question: '',
  answer: '',
  enabled: true,
  placeholder: false,
  sortOrder: 0,
}

function truncate(text, max = 72) {
  if (!text || text.length <= max) return text
  return `${text.slice(0, max)}…`
}

function AiKnowledgeChunksPage() {
  const [chunks, setChunks] = useState([])
  const [loading, setLoading] = useState(true)
  const [saving, setSaving] = useState(false)
  const [reindexing, setReindexing] = useState(false)
  const [importing, setImporting] = useState(false)
  const [togglingId, setTogglingId] = useState(null)

  const [search, setSearch] = useState('')
  const [enabledFilter, setEnabledFilter] = useState('all')
  const [sectionFilter, setSectionFilter] = useState('all')

  const [dialogOpen, setDialogOpen] = useState(false)
  const [editingChunk, setEditingChunk] = useState(null)
  const [form, setForm] = useState(EMPTY_FORM)

  const loadChunks = useCallback(async () => {
    setLoading(true)
    try {
      setChunks(await getAiKnowledgeChunks())
    } catch (error) {
      toast.error(error.message || 'Không thể tải kho tri thức')
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    void (async () => {
      await Promise.resolve()
      await loadChunks()
    })()
  }, [loadChunks])

  const sections = useMemo(
    () => [...new Set(chunks.map((chunk) => chunk.section).filter(Boolean))].sort(),
    [chunks],
  )

  const filteredChunks = useMemo(() => {
    const query = search.trim().toLowerCase()
    return chunks.filter((chunk) => {
      if (enabledFilter === 'enabled' && !chunk.enabled) return false
      if (enabledFilter === 'disabled' && chunk.enabled) return false
      if (sectionFilter !== 'all' && chunk.section !== sectionFilter) return false
      if (!query) return true
      return (
        chunk.question?.toLowerCase().includes(query)
        || chunk.answer?.toLowerCase().includes(query)
        || chunk.chunkKey?.toLowerCase().includes(query)
        || chunk.section?.toLowerCase().includes(query)
      )
    })
  }, [chunks, enabledFilter, search, sectionFilter])

  const openCreateDialog = () => {
    setEditingChunk(null)
    setForm(EMPTY_FORM)
    setDialogOpen(true)
  }

  const openEditDialog = (chunk) => {
    setEditingChunk(chunk)
    setForm({
      chunkKey: chunk.chunkKey,
      section: chunk.section,
      audience: chunk.audience?.length ? chunk.audience : ['guest'],
      question: chunk.question,
      answer: chunk.answer,
      enabled: chunk.enabled,
      placeholder: chunk.placeholder,
      sortOrder: chunk.sortOrder ?? 0,
    })
    setDialogOpen(true)
  }

  const closeDialog = () => {
    setDialogOpen(false)
    setEditingChunk(null)
    setForm(EMPTY_FORM)
  }

  const toggleAudience = (audience) => {
    setForm((current) => {
      const exists = current.audience.includes(audience)
      return {
        ...current,
        audience: exists
          ? current.audience.filter((item) => item !== audience)
          : [...current.audience, audience],
      }
    })
  }

  const saveChunk = async () => {
    if (!form.section.trim() || !form.question.trim() || !form.answer.trim()) {
      toast.error('Chuyên mục, câu hỏi và câu trả lời là bắt buộc.')
      return
    }
    if (!form.audience.length) {
      toast.error('Chọn ít nhất một đối tượng xem.')
      return
    }

    setSaving(true)
    try {
      if (editingChunk) {
        await updateAiKnowledgeChunk(editingChunk.id, {
          section: form.section.trim(),
          audience: form.audience,
          question: form.question.trim(),
          answer: form.answer.trim(),
          enabled: form.enabled,
          placeholder: form.placeholder,
          sortOrder: form.sortOrder,
        })
        toast.success('Đã lưu mục tri thức — chỉ mục vector tự động cập nhật')
      } else {
        await createAiKnowledgeChunk({
          chunkKey: form.chunkKey.trim() || undefined,
          section: form.section.trim(),
          audience: form.audience,
          question: form.question.trim(),
          answer: form.answer.trim(),
          enabled: form.enabled,
          placeholder: form.placeholder,
          sortOrder: form.sortOrder,
        })
        toast.success('Đã thêm mục tri thức — chỉ mục vector tự động cập nhật')
      }
      closeDialog()
      await loadChunks()
    } catch (error) {
      toast.error(error.message || 'Không thể lưu mục tri thức')
    } finally {
      setSaving(false)
    }
  }

  const toggleEnabled = async (chunk) => {
    setTogglingId(chunk.id)
    try {
      await updateAiKnowledgeChunk(chunk.id, {
        section: chunk.section,
        audience: chunk.audience?.length ? chunk.audience : ['guest'],
        question: chunk.question,
        answer: chunk.answer,
        enabled: !chunk.enabled,
        placeholder: chunk.placeholder,
        sortOrder: chunk.sortOrder ?? 0,
      })
      toast.success(chunk.enabled ? 'Đã tắt mục tri thức' : 'Đã bật mục tri thức')
      await loadChunks()
    } catch (error) {
      toast.error(error.message || 'Không thể cập nhật trạng thái mục tri thức')
    } finally {
      setTogglingId(null)
    }
  }

  const removeChunk = async (chunk) => {
    if (!window.confirm(`Xóa mục "${truncate(chunk.question, 48)}"?`)) return
    try {
      await deleteAiKnowledgeChunk(chunk.id)
      toast.success('Đã xóa mục tri thức — chỉ mục vector tự động cập nhật')
      await loadChunks()
    } catch (error) {
      toast.error(error.message || 'Không thể xóa mục tri thức')
    }
  }

  const triggerReindex = async () => {
    setReindexing(true)
    try {
      await reindexAiKnowledge()
      toast.success('Đã chạy đồng bộ lại kho tri thức')
    } catch (error) {
      toast.error(error.message || 'Không thể đồng bộ lại')
    } finally {
      setReindexing(false)
    }
  }

  const handleImportMarkdown = async (event) => {
    const file = event.target.files?.[0]
    if (!file) return
    setImporting(true)
    try {
      const imported = await importAiKnowledgeMarkdown(file)
      toast.success(`Đã nhập ${imported} mục. Đang đồng bộ embedding nền…`)
      await loadChunks()
    } catch (error) {
      toast.error(error.message || 'Không thể nhập markdown')
    } finally {
      setImporting(false)
      event.target.value = ''
    }
  }

  if (loading) return <AppLoading />

  return (
    <Box sx={{ display: 'flex', flexDirection: 'column', gap: 3 }}>
      <Stack
        direction={{ xs: 'column', sm: 'row' }}
        spacing={2}
        sx={{ alignItems: { sm: 'center' }, justifyContent: 'space-between' }}
      >
        <Box>
          <Button
            component={RouterLink}
            startIcon={<ArrowBackOutlinedIcon />}
            sx={{ mb: 1, px: 0 }}
            to="/management/ai-assistant"
            variant="text"
          >
            Quản lý Trợ lý AI
          </Button>
          <Typography variant="h4" sx={{ fontWeight: 800 }}>Kho tri thức AI (RAG)</Typography>
          <Typography color="text.secondary">
            Quản lý cặp hỏi–đáp dùng cho tìm kiếm ngữ nghĩa. Lưu/xóa tự động cập nhật chỉ mục; dùng nút Đồng bộ lại khi cần đồng bộ thủ công.
          </Typography>
        </Box>
        <Stack
          direction="row"
          sx={{
            alignItems: 'center',
            flexWrap: 'wrap',
            flexShrink: 0,
            gap: 1,
            '& .MuiButton-root': { whiteSpace: 'nowrap' },
          }}
        >
          <Button size="small" startIcon={<AddOutlinedIcon />} onClick={openCreateDialog} variant="contained">
            Thêm mục tri thức
          </Button>
          <Button
            size="small"
            disabled={reindexing}
            onClick={triggerReindex}
            startIcon={<SyncOutlinedIcon />}
            variant="outlined"
          >
            Đồng bộ lại
          </Button>
          <Button
            size="small"
            component="label"
            disabled={importing}
            startIcon={<UploadFileOutlinedIcon />}
            variant="outlined"
          >
            {importing ? 'Đang nhập…' : 'Nhập markdown'}
            <input hidden accept=".md,text/markdown" onChange={handleImportMarkdown} type="file" />
          </Button>
          <Tooltip title="Tải lại danh sách">
            <IconButton aria-label="Tải lại" onClick={loadChunks} size="small">
              <RefreshOutlinedIcon fontSize="small" />
            </IconButton>
          </Tooltip>
        </Stack>
      </Stack>

      <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 2, p: 2 }}>
        <Stack direction={{ xs: 'column', md: 'row' }} spacing={2} sx={{ mb: 2 }}>
          <TextField
            fullWidth
            label="Tìm kiếm"
            placeholder="Câu hỏi, câu trả lời, chuyên mục, mã mục…"
            size="small"
            value={search}
            onChange={(event) => setSearch(event.target.value)}
          />
          <FormControl size="small" sx={{ minWidth: 160 }}>
            <InputLabel>Trạng thái</InputLabel>
            <Select label="Trạng thái" value={enabledFilter} onChange={(event) => setEnabledFilter(event.target.value)}>
              <MenuItem value="all">Tất cả</MenuItem>
              <MenuItem value="enabled">Đang bật</MenuItem>
              <MenuItem value="disabled">Đang tắt</MenuItem>
            </Select>
          </FormControl>
          <FormControl size="small" sx={{ minWidth: 200 }}>
            <InputLabel>Chuyên mục</InputLabel>
            <Select label="Chuyên mục" value={sectionFilter} onChange={(event) => setSectionFilter(event.target.value)}>
              <MenuItem value="all">Tất cả chuyên mục</MenuItem>
              {sections.map((section) => (
                <MenuItem key={section} value={section}>{section}</MenuItem>
              ))}
            </Select>
          </FormControl>
        </Stack>

        <Typography color="text.secondary" variant="body2" sx={{ mb: 1 }}>
          {filteredChunks.length} / {chunks.length} mục
        </Typography>

        <TableContainer>
          <Table size="small">
            <TableHead>
              <TableRow>
                <TableCell width={56}>#</TableCell>
                <TableCell>Chuyên mục</TableCell>
                <TableCell>Câu hỏi</TableCell>
                <TableCell>Đối tượng xem</TableCell>
                <TableCell width={88} align="center">Bật</TableCell>
                <TableCell width={88}>Nguồn</TableCell>
                <TableCell width={120} align="right">Thao tác</TableCell>
              </TableRow>
            </TableHead>
            <TableBody>
              {filteredChunks.length === 0 ? (
                <TableRow>
                  <TableCell colSpan={7}>
                    <Typography color="text.secondary" sx={{ py: 3, textAlign: 'center' }}>
                      Chưa có mục tri thức nào. Thêm thủ công hoặc nhập markdown.
                    </Typography>
                  </TableCell>
                </TableRow>
              ) : (
                filteredChunks.map((chunk) => (
                  <TableRow key={chunk.id} hover sx={{ opacity: chunk.enabled ? 1 : 0.72 }}>
                    <TableCell>{chunk.sortOrder}</TableCell>
                    <TableCell>
                      <Typography variant="body2" sx={{ fontWeight: 600 }}>{chunk.section}</Typography>
                      <Typography color="text.secondary" variant="caption">{chunk.chunkKey}</Typography>
                    </TableCell>
                    <TableCell>
                      <Typography variant="body2" sx={{ fontWeight: 600 }}>{truncate(chunk.question)}</Typography>
                      <Typography color="text.secondary" variant="caption">{truncate(chunk.answer, 96)}</Typography>
                      {chunk.placeholder ? (
                        <Chip color="warning" label="chỉ giữ chỗ" size="small" sx={{ mt: 0.5 }} />
                      ) : null}
                    </TableCell>
                    <TableCell>
                      <Stack direction="row" sx={{ flexWrap: 'wrap', gap: 0.5 }}>
                        {chunk.audience?.map((audience) => (
                          <Chip key={audience} label={audience} size="small" variant="outlined" />
                        ))}
                      </Stack>
                    </TableCell>
                    <TableCell align="center">
                      <Switch
                        checked={chunk.enabled}
                        disabled={togglingId === chunk.id}
                        inputProps={{ 'aria-label': `Bật/tắt chunk ${chunk.chunkKey}` }}
                        onChange={() => toggleEnabled(chunk)}
                        size="small"
                      />
                    </TableCell>
                    <TableCell>
                      <Stack sx={{ alignItems: 'flex-start', gap: 0.5 }}>
                        <Chip label={chunk.sourceType} size="small" variant="outlined" />
                        {chunk.sourceRef ? (
                          <Tooltip title={chunk.sourceRef}>
                            <Chip
                              label={truncate(chunk.sourceRef, 18)}
                              size="small"
                              color="default"
                              variant="outlined"
                            />
                          </Tooltip>
                        ) : null}
                      </Stack>
                    </TableCell>
                    <TableCell align="right">
                      <Tooltip title="Sửa">
                        <IconButton aria-label="Sửa chunk" onClick={() => openEditDialog(chunk)} size="small">
                          <EditOutlinedIcon fontSize="small" />
                        </IconButton>
                      </Tooltip>
                      <Tooltip title="Xóa">
                        <IconButton aria-label="Xóa chunk" onClick={() => removeChunk(chunk)} size="small">
                          <DeleteOutlineOutlinedIcon fontSize="small" />
                        </IconButton>
                      </Tooltip>
                    </TableCell>
                  </TableRow>
                ))
              )}
            </TableBody>
          </Table>
        </TableContainer>
      </Paper>

      <Dialog fullWidth maxWidth="md" onClose={closeDialog} open={dialogOpen}>
        <DialogTitle>{editingChunk ? 'Sửa mục tri thức' : 'Thêm mục tri thức'}</DialogTitle>
        <DialogContent sx={{ display: 'grid', gap: 2, pt: 1 }}>
          {!editingChunk ? (
            <TextField
              label="Mã mục (tùy chọn)"
              helperText="Để trống để hệ thống tự sinh. Ví dụ: parent-faq-001"
              value={form.chunkKey}
              onChange={(event) => setForm((current) => ({ ...current, chunkKey: event.target.value }))}
            />
          ) : (
            <TextField disabled label="Mã mục" value={form.chunkKey} />
          )}
          <TextField
            label="Chuyên mục"
            required
            value={form.section}
            onChange={(event) => setForm((current) => ({ ...current, section: event.target.value }))}
          />
          <Box>
            <Typography sx={{ mb: 1 }} variant="subtitle2">Đối tượng xem</Typography>
            <Stack direction="row" sx={{ flexWrap: 'wrap', gap: 1 }}>
              {AUDIENCE_OPTIONS.map((audience) => (
                <Chip
                  key={audience}
                  clickable
                  color={form.audience.includes(audience) ? 'primary' : 'default'}
                  label={audience}
                  onClick={() => toggleAudience(audience)}
                  variant={form.audience.includes(audience) ? 'filled' : 'outlined'}
                />
              ))}
            </Stack>
          </Box>
          <TextField
            label="Câu hỏi"
            required
            value={form.question}
            onChange={(event) => setForm((current) => ({ ...current, question: event.target.value }))}
          />
          <TextField
            label="Câu trả lời"
            minRows={4}
            multiline
            required
            value={form.answer}
            onChange={(event) => setForm((current) => ({ ...current, answer: event.target.value }))}
          />
          <Stack direction="row" spacing={2} sx={{ flexWrap: 'wrap', alignItems: 'center' }}>
            <Stack direction="row" spacing={1} sx={{ alignItems: 'center' }}>
              <Switch
                checked={form.enabled}
                onChange={(event) => setForm((current) => ({ ...current, enabled: event.target.checked }))}
              />
              <Typography variant="body2">{form.enabled ? 'Đang bật' : 'Đang tắt'}</Typography>
            </Stack>
            <Stack direction="row" spacing={1} sx={{ alignItems: 'center' }}>
              <Switch
                checked={form.placeholder}
                onChange={(event) => setForm((current) => ({ ...current, placeholder: event.target.checked }))}
              />
              <Typography variant="body2">Chỉ giữ chỗ (không đưa vào chỉ mục RAG)</Typography>
            </Stack>
            <TextField
              label="Thứ tự"
              size="small"
              sx={{ width: 120 }}
              type="number"
              value={form.sortOrder}
              onChange={(event) => setForm((current) => ({
                ...current,
                sortOrder: Number(event.target.value) || 0,
              }))}
            />
          </Stack>
        </DialogContent>
        <DialogActions sx={{ px: 3, pb: 2 }}>
          <Button onClick={closeDialog} variant="outlined">Hủy</Button>
          <Button disabled={saving} onClick={saveChunk} variant="contained">
            {saving ? 'Đang lưu…' : editingChunk ? 'Lưu & re-index' : 'Thêm & re-index'}
          </Button>
        </DialogActions>
      </Dialog>
    </Box>
  )
}

export default AiKnowledgeChunksPage
