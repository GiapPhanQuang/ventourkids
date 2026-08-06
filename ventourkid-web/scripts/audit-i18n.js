import fs from 'fs'
import path from 'path'
import { fileURLToPath } from 'url'

const __filename = fileURLToPath(import.meta.url)
const __dirname = path.dirname(__filename)

const projectRoot = path.resolve(__dirname, '..')
const i18nDir = path.resolve(projectRoot, 'src/shared/i18n')

const viPath = path.join(i18nDir, 'vi.json')
const enPath = path.join(i18nDir, 'en.json')
const koPath = path.join(i18nDir, 'ko.json')

const viCatalog = JSON.parse(fs.readFileSync(viPath, 'utf8'))
const enCatalog = JSON.parse(fs.readFileSync(enPath, 'utf8'))
const koCatalog = JSON.parse(fs.readFileSync(koPath, 'utf8'))

function decodeHtmlEntities(str) {
  return str
    .replace(/&amp;/g, '&')
    .replace(/&lt;/g, '<')
    .replace(/&gt;/g, '>')
    .replace(/&quot;/g, '"')
    .replace(/&#39;/g, "'")
    .replace(/&nbsp;/g, ' ')
}

export function normalizeI18nKey(source) {
  return decodeHtmlEntities(String(source))
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .replace(/đ/g, 'd')
    .replace(/Đ/g, 'D')
    .replace(/[^\p{L}\p{N}]+/gu, ' ')
    .trim()
    .replace(/\s+/g, ' ')
    .toLowerCase()
}

function walkDir(dir, fileList = []) {
  const files = fs.readdirSync(dir)
  for (const file of files) {
    const fullPath = path.join(dir, file)
    const stat = fs.statSync(fullPath)
    if (stat.isDirectory()) {
      if (file !== 'test' && file !== 'node_modules' && file !== '.git') {
        walkDir(fullPath, fileList)
      }
    } else if (/\.(jsx|tsx|js|ts)$/.test(file) && !file.endsWith('.test.js') && !file.endsWith('.test.jsx')) {
      fileList.push(fullPath)
    }
  }
  return fileList
}

const files = walkDir(path.resolve(projectRoot, 'src'))

const foundPhrases = new Map() // raw -> normalizedKey

function isWorthTranslating(text) {
  if (!text || text.length < 2) return false
  const trimmed = text.trim()
  if (/^[0-9\s.,/:\-+%#@()_[\]{}|*=><!?]*$/.test(trimmed)) return false
  if (/^https?:\/\//.test(trimmed)) return false
  if (/^[a-z0-9_.-]+\/[a-z0-9_.-]+$/i.test(trimmed)) return false // file paths / mime types
  if (/^[A-Z0-9_]+$/.test(trimmed)) return false // CONSTANTS
  if (trimmed.startsWith('data:') || trimmed.startsWith('rgba(') || trimmed.startsWith('#')) return false
  if (/^(px|rem|em|vh|vw|%|ms|s|kg|g|m|km)$/i.test(trimmed)) return false
  return true
}

function addPhrase(phrase) {
  const clean = decodeHtmlEntities(phrase.trim())
  if (!isWorthTranslating(clean)) return
  const key = normalizeI18nKey(clean)
  if (key && !foundPhrases.has(clean)) {
    foundPhrases.set(clean, key)
  }
}

for (const filePath of files) {
  if (filePath.includes(path.normalize('src/shared/i18n'))) continue
  const content = fs.readFileSync(filePath, 'utf8')

  // 1. JSX text nodes >Text<
  const textMatches = content.match(/>([^<>{}\n]+)</g) || []
  for (const m of textMatches) {
    const raw = m.slice(1, -1).trim()
    if (raw && !raw.startsWith('{') && !raw.endsWith('}')) {
      addPhrase(raw)
    }
  }

  // 2. Prop attributes: placeholder="...", title="...", label="...", aria-label="..."
  const propRegex = /\b(?:placeholder|title|label|aria-label|helperText|dialogTitle|headerName|alt)\s*=\s*["']([^"']+)["']/g
  let propMatch
  while ((propMatch = propRegex.exec(content)) !== null) {
    addPhrase(propMatch[1])
  }

  // 3. String literals in JS objects / arrays: e.g. label: '...' or title: '...' or name: '...'
  const objPropRegex = /\b(?:label|title|name|description|headerName|text|message|heading|subheading|caption)\s*:\s*["']([^"']+)["']/g
  let objMatch
  while ((objMatch = objPropRegex.exec(content)) !== null) {
    addPhrase(objMatch[1])
  }
}

console.log(`Found ${foundPhrases.size} potential UI phrases in codebase.`)

const missingKeys = new Map()
for (const [raw, key] of foundPhrases.entries()) {
  if (!(key in viCatalog)) {
    missingKeys.set(key, raw)
  }
}

console.log(`Missing keys in vi.json: ${missingKeys.size}`)
