export function prettyJson(value) {
  if (value === null || value === undefined || value === '') return ''
  try {
    return JSON.stringify(value, null, 2)
  } catch {
    return String(value)
  }
}

export function parseJsonObject(value, fallback = {}) {
  if (!value?.trim()) return fallback
  const parsed = JSON.parse(value)
  if (parsed === null || Array.isArray(parsed) || typeof parsed !== 'object') {
    throw new Error('JSON must be an object')
  }
  return parsed
}

export function parseJsonArray(value, fallback = []) {
  if (!value?.trim()) return fallback
  const parsed = JSON.parse(value)
  if (!Array.isArray(parsed)) {
    throw new Error('JSON must be an array')
  }
  return parsed
}

export function csvToArray(value) {
  return value
    .split(',')
    .map((item) => item.trim())
    .filter(Boolean)
}

export function asOptional(value) {
  return value?.trim() || undefined
}
