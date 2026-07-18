import { axiosClient } from '../../../core/network/axiosClient'

const BASE_URL = '/v1/admin/ai-chatbot'

const unwrap = (response) => response.data.data

export const getAiChatbotConfig = async () => unwrap(await axiosClient.get(`${BASE_URL}/config`))

export const updateAiChatbotConfig = async (payload) =>
  unwrap(await axiosClient.put(`${BASE_URL}/config`, payload))

export const getAiChatbotFaqs = async () => unwrap(await axiosClient.get(`${BASE_URL}/faqs`))

export const createAiChatbotFaq = async (payload) =>
  unwrap(await axiosClient.post(`${BASE_URL}/faqs`, payload))

export const updateAiChatbotFaq = async (id, payload) =>
  unwrap(await axiosClient.put(`${BASE_URL}/faqs/${id}`, payload))

export const deleteAiChatbotFaq = async (id) =>
  unwrap(await axiosClient.delete(`${BASE_URL}/faqs/${id}`))

export const getAiKnowledgeDocuments = async () => unwrap(await axiosClient.get(`${BASE_URL}/knowledge`))

export const uploadAiKnowledgeDocument = async (file) => {
  const formData = new FormData()
  formData.append('file', file)
  return unwrap(await axiosClient.post(`${BASE_URL}/knowledge`, formData, {
    headers: { 'Content-Type': 'multipart/form-data' },
  }))
}

export const deleteAiKnowledgeDocument = async (id) =>
  unwrap(await axiosClient.delete(`${BASE_URL}/knowledge/${id}`))

export const reindexAiKnowledge = async () => unwrap(await axiosClient.post(`${BASE_URL}/reindex`))

export const getAiKnowledgeChunks = async () => unwrap(await axiosClient.get(`${BASE_URL}/chunks`))

export const createAiKnowledgeChunk = async (payload) =>
  unwrap(await axiosClient.post(`${BASE_URL}/chunks`, payload))

export const updateAiKnowledgeChunk = async (id, payload) =>
  unwrap(await axiosClient.put(`${BASE_URL}/chunks/${id}`, payload))

export const deleteAiKnowledgeChunk = async (id) =>
  unwrap(await axiosClient.delete(`${BASE_URL}/chunks/${id}`))

export const importAiKnowledgeMarkdown = async (file) => {
  const formData = new FormData()
  formData.append('file', file)
  return unwrap(await axiosClient.post(`${BASE_URL}/chunks/import-markdown`, formData, {
    headers: { 'Content-Type': 'multipart/form-data' },
  }))
}
