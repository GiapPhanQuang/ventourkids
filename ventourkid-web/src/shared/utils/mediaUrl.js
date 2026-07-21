export function isViewableMediaUrl(url) {
  if (!url || typeof url !== 'string') return false
  return /^(https?:|blob:|data:)/i.test(url.trim())
}

export function viewableMediaUrl(...urls) {
  return urls.find(isViewableMediaUrl) || ''
}
