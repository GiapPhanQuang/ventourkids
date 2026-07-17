import { axiosClient } from '../../../core/network/axiosClient'

function unwrap(response, fallback) {
  const body = response.data
  if (!body?.success) {
    throw {
      status: body?.status,
      message: body?.message || 'Yêu cầu không thành công.',
      details: body,
    }
  }
  return body.data ?? fallback
}

export async function listPublishedPosts(params = {}) {
  // BR-69 public browsing: never trigger session refresh/login redirect on 401.
  return unwrap(
    await axiosClient.get('/v1/public/blog-posts', { params, skipAuthRefresh: true }),
    [],
  )
}

export async function getPublishedPost(slug) {
  return unwrap(
    await axiosClient.get(`/v1/public/blog-posts/${encodeURIComponent(slug)}`, {
      skipAuthRefresh: true,
    }),
  )
}

export async function listBlogPosts(params = {}) {
  return unwrap(await axiosClient.get('/v1/blog-posts', { params }), [])
}

export async function getBlogPost(id) {
  return unwrap(await axiosClient.get(`/v1/blog-posts/${id}`))
}

export async function createBlogPost(payload) {
  return unwrap(await axiosClient.post('/v1/blog-posts', payload))
}

export async function updateBlogPost(id, payload) {
  return unwrap(await axiosClient.put(`/v1/blog-posts/${id}`, payload))
}

export async function publishBlogPost(id) {
  return unwrap(await axiosClient.patch(`/v1/blog-posts/${id}/publish`))
}

export async function archiveBlogPost(id) {
  return unwrap(await axiosClient.patch(`/v1/blog-posts/${id}/archive`))
}

export async function uploadBlogMedia(file, usage = 'CONTENT') {
  const formData = new FormData()
  formData.append('file', file)
  formData.append('usage', usage)
  return unwrap(
    await axiosClient.post('/v1/blog-media', formData, {
      headers: { 'Content-Type': 'multipart/form-data' },
    }),
  )
}
