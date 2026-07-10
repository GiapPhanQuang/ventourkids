import { useEffect, useState } from 'react'
import {
  Box,
  Button,
  Chip,
  Divider,
  IconButton,
  Paper,
  Stack,
  Tab,
  Tabs,
  TextField,
  Typography,
} from '@mui/material'
import DeleteOutlineOutlinedIcon from '@mui/icons-material/DeleteOutlineOutlined'
import UploadFileOutlinedIcon from '@mui/icons-material/UploadFileOutlined'
import { toast } from 'sonner'

import AppLoading from '../../../shared/components/AppLoading'
import {
  createAiChatbotFaq,
  deleteAiChatbotFaq,
  deleteAiKnowledgeDocument,
  getAiChatbotConfig,
  getAiChatbotFaqs,
  getAiKnowledgeDocuments,
  reindexAiKnowledge,
  updateAiChatbotConfig,
  updateAiChatbotFaq,
  uploadAiKnowledgeDocument,
} from '../api/aiChatbotAdminApi'

function AiChatbotManagementPage() {
  const [tab, setTab] = useState(0)
  const [loading, setLoading] = useState(true)
  const [savingConfig, setSavingConfig] = useState(false)
  const [configForm, setConfigForm] = useState({
    welcomeMessage: '',
    disclaimer: '',
    fallbackMessage: '',
    systemPrompt: '',
    suggestedQuestions: '',
  })
  const [faqs, setFaqs] = useState([])
  const [faqForm, setFaqForm] = useState({ question: '', answer: '', enabled: true, sortOrder: 0 })
  const [editingFaqId, setEditingFaqId] = useState(null)
  const [documents, setDocuments] = useState([])
  const [uploading, setUploading] = useState(false)

  const loadAll = async () => {
    setLoading(true)
    try {
      const [config, faqItems, knowledgeDocs] = await Promise.all([
        getAiChatbotConfig(),
        getAiChatbotFaqs(),
        getAiKnowledgeDocuments(),
      ])
      setConfigForm({
        welcomeMessage: config.welcomeMessage,
        disclaimer: config.disclaimer,
        fallbackMessage: config.fallbackMessage,
        systemPrompt: config.systemPrompt || '',
        suggestedQuestions: (config.suggestedQuestions || []).join('\n'),
      })
      setFaqs(faqItems)
      setDocuments(knowledgeDocs)
    } catch (error) {
      toast.error(error.message || 'Không thể tải cấu hình chatbot')
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
    loadAll()
  }, [])

  const saveConfig = async () => {
    setSavingConfig(true)
    try {
      await updateAiChatbotConfig(configForm)
      toast.success('Đã lưu cấu hình chatbot')
      await loadAll()
    } catch (error) {
      toast.error(error.message || 'Không thể lưu cấu hình chatbot')
    } finally {
      setSavingConfig(false)
    }
  }

  const saveFaq = async () => {
    try {
      if (editingFaqId) {
        await updateAiChatbotFaq(editingFaqId, faqForm)
        toast.success('Đã cập nhật FAQ')
      } else {
        await createAiChatbotFaq(faqForm)
        toast.success('Đã thêm FAQ')
      }
      setFaqForm({ question: '', answer: '', enabled: true, sortOrder: 0 })
      setEditingFaqId(null)
      setFaqs(await getAiChatbotFaqs())
    } catch (error) {
      toast.error(error.message || 'Không thể lưu FAQ')
    }
  }

  const removeFaq = async (id) => {
    try {
      await deleteAiChatbotFaq(id)
      toast.success('Đã xóa FAQ')
      setFaqs(await getAiChatbotFaqs())
    } catch (error) {
      toast.error(error.message || 'Không thể xóa FAQ')
    }
  }

  const handleUpload = async (event) => {
    const file = event.target.files?.[0]
    if (!file) return
    setUploading(true)
    try {
      await uploadAiKnowledgeDocument(file)
      toast.success('Đã upload tài liệu knowledge')
      setDocuments(await getAiKnowledgeDocuments())
    } catch (error) {
      toast.error(error.message || 'Không thể upload tài liệu')
    } finally {
      setUploading(false)
      event.target.value = ''
    }
  }

  const removeDocument = async (id) => {
    try {
      await deleteAiKnowledgeDocument(id)
      toast.success('Đã xóa tài liệu knowledge')
      setDocuments(await getAiKnowledgeDocuments())
    } catch (error) {
      toast.error(error.message || 'Không thể xóa tài liệu')
    }
  }

  const triggerReindex = async () => {
    try {
      await reindexAiKnowledge()
      toast.success('Đã chạy reindex knowledge base')
    } catch (error) {
      toast.error(error.message || 'Không thể reindex knowledge base')
    }
  }

  if (loading) return <AppLoading />

  return (
    <Box sx={{ display: 'flex', flexDirection: 'column', gap: 3 }}>
      <Box>
        <Typography variant="h4" fontWeight={800}>Quản lý Trợ lý AI</Typography>
        <Typography color="text.secondary">
          Cấu hình nội dung chatbot, FAQ trả lời tức thì và tài liệu markdown làm kiến thức cho RAG.
        </Typography>
      </Box>

      <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 2 }}>
        <Tabs value={tab} onChange={(_, value) => setTab(value)} sx={{ px: 2 }}>
          <Tab label="Cấu hình chat" />
          <Tab label="FAQ chatbot" />
          <Tab label="Knowledge markdown" />
        </Tabs>
        <Divider />

        {tab === 0 ? (
          <Box sx={{ p: 3, display: 'grid', gap: 2 }}>
            <TextField
              label="Tin nhắn chào mừng"
              multiline
              minRows={2}
              value={configForm.welcomeMessage}
              onChange={(event) => setConfigForm((current) => ({ ...current, welcomeMessage: event.target.value }))}
            />
            <TextField
              label="Disclaimer (hiển thị dưới khung chat)"
              multiline
              minRows={2}
              value={configForm.disclaimer}
              onChange={(event) => setConfigForm((current) => ({ ...current, disclaimer: event.target.value }))}
            />
            <TextField
              label="Tin nhắn fallback"
              multiline
              minRows={2}
              value={configForm.fallbackMessage}
              onChange={(event) => setConfigForm((current) => ({ ...current, fallbackMessage: event.target.value }))}
            />
            <TextField
              label="System prompt (hướng dẫn hành vi AI)"
              multiline
              minRows={5}
              helperText="Hướng dẫn vai trò và giọng điệu cho AI. Hệ thống vẫn tự thêm ràng buộc bảo mật và chỉ trả lời từ knowledge base."
              value={configForm.systemPrompt}
              onChange={(event) => setConfigForm((current) => ({ ...current, systemPrompt: event.target.value }))}
            />
            <TextField
              label="Câu hỏi gợi ý (mỗi dòng một câu)"
              multiline
              minRows={4}
              value={configForm.suggestedQuestions}
              onChange={(event) => setConfigForm((current) => ({ ...current, suggestedQuestions: event.target.value }))}
            />
            <Box>
              <Button disabled={savingConfig} onClick={saveConfig} variant="contained">Lưu cấu hình</Button>
            </Box>
          </Box>
        ) : null}

        {tab === 1 ? (
          <Box sx={{ p: 3, display: 'grid', gap: 2 }}>
            <Typography color="text.secondary" variant="body2">
              FAQ khớp chính xác hoặc gần đúng (semantic) sẽ được trả lời ngay, không qua RAG.
            </Typography>
            <TextField
              label="Câu hỏi FAQ"
              value={faqForm.question}
              onChange={(event) => setFaqForm((current) => ({ ...current, question: event.target.value }))}
            />
            <TextField
              label="Câu trả lời"
              multiline
              minRows={3}
              value={faqForm.answer}
              onChange={(event) => setFaqForm((current) => ({ ...current, answer: event.target.value }))}
            />
            <Stack direction="row" spacing={1}>
              <Button onClick={saveFaq} variant="contained">
                {editingFaqId ? 'Cập nhật FAQ' : 'Thêm FAQ'}
              </Button>
              {editingFaqId ? (
                <Button
                  onClick={() => {
                    setEditingFaqId(null)
                    setFaqForm({ question: '', answer: '', enabled: true, sortOrder: 0 })
                  }}
                  variant="outlined"
                >
                  Hủy
                </Button>
              ) : null}
            </Stack>

            <Divider />

            {faqs.map((faq) => (
              <Paper key={faq.id} variant="outlined" sx={{ p: 2 }}>
                <Stack direction="row" justifyContent="space-between" spacing={2}>
                  <Box>
                    <Typography fontWeight={700}>{faq.question}</Typography>
                    <Typography sx={{ mt: 1, whiteSpace: 'pre-wrap' }} variant="body2">{faq.answer}</Typography>
                  </Box>
                  <Stack direction="row" spacing={1}>
                    <Button
                      size="small"
                      onClick={() => {
                        setEditingFaqId(faq.id)
                        setFaqForm({
                          question: faq.question,
                          answer: faq.answer,
                          enabled: faq.enabled,
                          sortOrder: faq.sortOrder,
                        })
                      }}
                    >
                      Sửa
                    </Button>
                    <IconButton aria-label="Xóa FAQ" onClick={() => removeFaq(faq.id)} size="small">
                      <DeleteOutlineOutlinedIcon fontSize="small" />
                    </IconButton>
                  </Stack>
                </Stack>
              </Paper>
            ))}
          </Box>
        ) : null}

        {tab === 2 ? (
          <Box sx={{ p: 3, display: 'grid', gap: 2 }}>
            <Typography color="text.secondary" variant="body2">
              Upload file markdown theo format `## Q:` và `**A:**`. File sẽ được index vào knowledge base của chatbot.
            </Typography>
            <Stack direction="row" spacing={1}>
              <Button component="label" disabled={uploading} startIcon={<UploadFileOutlinedIcon />} variant="contained">
                Upload markdown
                <input hidden accept=".md,text/markdown" onChange={handleUpload} type="file" />
              </Button>
              <Button onClick={triggerReindex} variant="outlined">Reindex knowledge</Button>
            </Stack>

            {documents.length ? documents.map((document) => (
              <Paper key={document.id} variant="outlined" sx={{ p: 2 }}>
                <Stack direction="row" alignItems="center" justifyContent="space-between">
                  <Box>
                    <Typography fontWeight={700}>{document.originalFileName}</Typography>
                    <Typography color="text.secondary" variant="caption">
                      {new Date(document.createdAt).toLocaleString('vi-VN')}
                    </Typography>
                  </Box>
                  <IconButton aria-label="Xóa tài liệu" onClick={() => removeDocument(document.id)} size="small">
                    <DeleteOutlineOutlinedIcon fontSize="small" />
                  </IconButton>
                </Stack>
              </Paper>
            )) : (
              <Chip label="Chưa có tài liệu markdown nào được upload" variant="outlined" />
            )}
          </Box>
        ) : null}
      </Paper>
    </Box>
  )
}

export default AiChatbotManagementPage
