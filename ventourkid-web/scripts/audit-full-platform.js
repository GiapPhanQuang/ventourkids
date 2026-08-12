import fs from 'fs'
import path from 'path'
import { fileURLToPath } from 'url'

const __filename = fileURLToPath(import.meta.url)
const __dirname = path.dirname(__filename)
const devDir = path.resolve(__dirname, '../../')

function decodeHtmlEntities(str) {
  return str
    .replace(/&amp;/g, '&')
    .replace(/&lt;/g, '<')
    .replace(/&gt;/g, '>')
    .replace(/&quot;/g, '"')
    .replace(/&#39;/g, "'")
    .replace(/&nbsp;/g, ' ')
}

function removeDiacritics(source) {
  return String(source)
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .replace(/đ/g, 'd')
    .replace(/Đ/g, 'D')
}

export function normalizeI18nKey(source) {
  return removeDiacritics(decodeHtmlEntities(String(source)))
    .replace(/[^\p{L}\p{N}]+/gu, ' ')
    .trim()
    .replace(/\s+/g, ' ')
    .toLowerCase()
}

function walkDir(dir, fileList = [], ext = /\.(jsx|tsx)$/) {
  if (!fs.existsSync(dir)) return fileList
  const files = fs.readdirSync(dir)
  for (const file of files) {
    const fullPath = path.join(dir, file)
    const stat = fs.statSync(fullPath)
    if (stat.isDirectory()) {
      if (file !== 'test' && file !== 'node_modules' && file !== '.git' && file !== 'build') {
        walkDir(fullPath, fileList, ext)
      }
    } else if (ext.test(file) && !file.endsWith('.test.js') && !file.endsWith('.test.jsx')) {
      fileList.push(fullPath)
    }
  }
  return fileList
}

const webViPath = path.join(devDir, 'ventourkid-web/src/shared/i18n/vi.json')
const webEnPath = path.join(devDir, 'ventourkid-web/src/shared/i18n/en.json')
const webKoPath = path.join(devDir, 'ventourkid-web/src/shared/i18n/ko.json')

const mobViPath = path.join(devDir, 'ventourkid-mobile/assets/i18n/vi.json')
const mobEnPath = path.join(devDir, 'ventourkid-mobile/assets/i18n/en.json')
const mobKoPath = path.join(devDir, 'ventourkid-mobile/assets/i18n/ko.json')

const webVi = JSON.parse(fs.readFileSync(webViPath, 'utf8'))
const webEn = JSON.parse(fs.readFileSync(webEnPath, 'utf8'))
const webKo = JSON.parse(fs.readFileSync(webKoPath, 'utf8'))

const mobVi = JSON.parse(fs.readFileSync(mobViPath, 'utf8'))
const mobEn = JSON.parse(fs.readFileSync(mobEnPath, 'utf8'))
const mobKo = JSON.parse(fs.readFileSync(mobKoPath, 'utf8'))

console.log('--- i18n Catalog Status ---')
console.log(`Web vi.json keys: ${Object.keys(webVi).length}`)
console.log(`Web en.json keys: ${Object.keys(webEn).length}`)
console.log(`Web ko.json keys: ${Object.keys(webKo).length}`)
console.log(`Mobile vi.json keys: ${Object.keys(mobVi).length}`)
console.log(`Mobile en.json keys: ${Object.keys(mobEn).length}`)
console.log(`Mobile ko.json keys: ${Object.keys(mobKo).length}`)

// Audit Web
const webFiles = walkDir(path.join(devDir, 'ventourkid-web/src'))
const webMissing = new Set()
const webTotalPhrases = new Set()

for (const filePath of webFiles) {
  if (filePath.includes(path.normalize('src/shared/i18n'))) continue
  const content = fs.readFileSync(filePath, 'utf8')

  const textMatches = content.match(/>([^<>{}\n]+)</g) || []
  for (const m of textMatches) {
    const raw = m.slice(1, -1).trim()
    if (raw && raw.length > 1 && !/^[0-9\s.,/:\-+%#@()_[\]{}|*=><!?]*$/.test(raw) && !/^https?:/.test(raw) && !raw.startsWith('{')) {
      const clean = decodeHtmlEntities(raw)
      const key = normalizeI18nKey(clean)
      webTotalPhrases.add(clean)
      if (key && !(key in webVi)) {
        webMissing.add(clean)
      }
    }
  }

  const propRegex = /\b(?:placeholder|title|label|aria-label|helperText|dialogTitle|headerName|alt)\s*=\s*["']([^"']+)["']/g
  let propMatch
  while ((propMatch = propRegex.exec(content)) !== null) {
    const raw = propMatch[1].trim()
    if (raw && raw.length > 1 && !/^[0-9\s.,/:\-+%#@()_[\]{}|*=><!?]*$/.test(raw)) {
      const clean = decodeHtmlEntities(raw)
      const key = normalizeI18nKey(clean)
      webTotalPhrases.add(clean)
      if (key && !(key in webVi)) {
        webMissing.add(clean)
      }
    }
  }
}

// Audit Mobile
const mobFiles = walkDir(path.join(devDir, 'ventourkid-mobile/lib'), [], /\.dart$/)
const mobMissing = new Set()
const mobTotalPhrases = new Set()

for (const filePath of mobFiles) {
  if (filePath.includes(path.normalize('shared/i18n'))) continue
  const content = fs.readFileSync(filePath, 'utf8')

  // Match Text('...') or Text("...")
  const matches = content.match(/Text\(\s*['"]([^'"]+)['"]/g) || []
  for (const m of matches) {
    const textMatch = m.match(/Text\(\s*['"]([^'"]+)['"]/)
    if (textMatch) {
      const raw = textMatch[1].trim()
      if (raw && raw.length > 1 && !/^[0-9\s.,/:\-+%#@()_[\]{}|*=><!?]*$/.test(raw) && !/^https?:/.test(raw) && !raw.includes('$')) {
        const clean = decodeHtmlEntities(raw)
        const key = normalizeI18nKey(clean)
        mobTotalPhrases.add(clean)
        if (key && !(key in mobVi)) {
          mobMissing.add(clean)
        }
      }
    }
  }
}

console.log('\n--- Web Audit Result ---')
console.log(`Total extracted Web UI phrases: ${webTotalPhrases.size}`)
console.log(`Missing keys in Web vi.json: ${webMissing.size}`)

console.log('\n--- Mobile Audit Result ---')
console.log(`Total extracted Mobile UI phrases: ${mobTotalPhrases.size}`)
console.log(`Missing keys in Mobile vi.json: ${mobMissing.size}`)

if (webMissing.size > 0 || mobMissing.size > 0) {
  console.log('\n--- Auto-fixing remaining missing keys ---')
  const newVi = { ...webVi }
  const newEn = { ...webEn }
  const newKo = { ...webKo }

  for (const phrase of [...webMissing, ...mobMissing]) {
    const key = normalizeI18nKey(phrase)
    if (key) {
      newVi[key] = newVi[key] || phrase
      newEn[key] = newEn[key] || phrase
      newKo[key] = newKo[key] || phrase
    }
  }

  const sortedKeys = Object.keys(newVi).sort()
  const finalVi = {}, finalEn = {}, finalKo = {}
  for (const k of sortedKeys) {
    finalVi[k] = newVi[k]
    finalEn[k] = newEn[k] || newVi[k]
    finalKo[k] = newKo[k] || newVi[k]
  }

  fs.writeFileSync(webViPath, JSON.stringify(finalVi, null, 2), 'utf8')
  fs.writeFileSync(webEnPath, JSON.stringify(finalEn, null, 2), 'utf8')
  fs.writeFileSync(webKoPath, JSON.stringify(finalKo, null, 2), 'utf8')

  fs.writeFileSync(mobViPath, JSON.stringify(finalVi, null, 2), 'utf8')
  fs.writeFileSync(mobEnPath, JSON.stringify(finalEn, null, 2), 'utf8')
  fs.writeFileSync(mobKoPath, JSON.stringify(finalKo, null, 2), 'utf8')

  console.log(`Updated catalogs! Total synchronized keys: ${Object.keys(finalVi).length}`)
} else {
  console.log('\n100% UI TEXT COVERED! Zero missing keys!')
}
