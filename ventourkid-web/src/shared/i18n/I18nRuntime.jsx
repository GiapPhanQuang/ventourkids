import { useEffect } from 'react'

import { useAppLanguage } from './useTranslation'
import { translatePhrase } from './translations'

const ATTRIBUTES = ['aria-label', 'title', 'alt', 'placeholder']
const SKIP_TEXT_TAGS = new Set(['SCRIPT', 'STYLE', 'TEXTAREA', 'INPUT', 'CODE', 'PRE'])
const textOriginals = new WeakMap()
const attrOriginals = new WeakMap()

let applying = false

function shouldSkipTextNode(node) {
  const element = node.nodeType === Node.ELEMENT_NODE ? node : node.parentElement
  if (!element) return true
  if (SKIP_TEXT_TAGS.has(element.tagName)) return true
  return Boolean(element.closest('[data-i18n-ignore="true"]'))
}

function shouldSkipElementAttributes(element) {
  if (!element) return true
  if (element.tagName === 'SCRIPT' || element.tagName === 'STYLE') return true
  return Boolean(element.closest('[data-i18n-ignore="true"]'))
}

function preserveWhitespace(original, translated) {
  const match = original.match(/^(\s*)([\s\S]*?)(\s*)$/)
  if (!match) return translated
  return `${match[1]}${translated}${match[3]}`
}

/** Pure counters / placeholders — React updates these; do not lock as i18n source. */
function isDynamicScalarText(value) {
  return /^[\d.,\s/%+:~—–−-]+$/.test(value.trim())
}

const I18N_LANGS = ['vi', 'en', 'ko']

/** True when `current` is the source phrase or any catalog translation of it. */
function isKnownTranslationOf(original, current) {
  const source = original.trim()
  const cur = current.trim()
  if (!source || !cur) return false
  if (source === cur) return true
  return I18N_LANGS.some((lang) => translatePhrase(source, lang).trim() === cur)
}

function translateTextNode(node, language) {
  if (shouldSkipTextNode(node)) return

  const current = node.nodeValue ?? ''
  if (!current.trim()) return

  // Stats like "7" / "—" change after first paint. Caching the loading dash
  // would overwrite the real number on the next MutationObserver pass.
  if (isDynamicScalarText(current)) {
    textOriginals.delete(node)
    return
  }

  const cached = textOriginals.get(node)
  if (cached != null && !isKnownTranslationOf(cached, current)) {
    // React replaced this node with a different UI label (Select value, button
    // state, etc.). Adopt the new text instead of forcing the first cached phrase
    // back onto the DOM — that bug made MUI Select keep showing
    // "Không có booking..." after the user picked a tour.
    textOriginals.set(node, current)
  }

  const original = textOriginals.get(node) ?? current
  textOriginals.set(node, original)

  const source = original.trim()
  const translated = translatePhrase(source, language)
  const next = preserveWhitespace(original, translated)
  if (node.nodeValue !== next) node.nodeValue = next
}

function getAttrOriginals(element) {
  let originals = attrOriginals.get(element)
  if (!originals) {
    originals = new Map()
    attrOriginals.set(element, originals)
  }
  return originals
}

function translateAttributes(element, language) {
  if (shouldSkipElementAttributes(element)) return
  const originals = getAttrOriginals(element)

  ATTRIBUTES.forEach((attribute) => {
    const current = element.getAttribute(attribute)
    if (!current?.trim()) return
    const original = originals.get(attribute) ?? current
    originals.set(attribute, original)
    const translated = translatePhrase(original.trim(), language)
    if (translated !== current) element.setAttribute(attribute, translated)
  })
}

function translateTree(root, language) {
  if (typeof document === 'undefined' || !root) return
  applying = true
  try {
    if (root.nodeType === Node.TEXT_NODE) {
      translateTextNode(root, language)
      return
    }

    if (root.nodeType === Node.ELEMENT_NODE) {
      translateAttributes(root, language)
    }

    const walker = document.createTreeWalker(root, NodeFilter.SHOW_TEXT)
    while (walker.nextNode()) {
      translateTextNode(walker.currentNode, language)
    }

    if (root.querySelectorAll) {
      root.querySelectorAll(ATTRIBUTES.map((attribute) => `[${attribute}]`).join(',')).forEach((element) => {
        translateAttributes(element, language)
      })
    }
  } finally {
    applying = false
  }
}

function I18nRuntime() {
  const language = useAppLanguage()

  useEffect(() => {
    if (typeof document === 'undefined' || !document.body) return undefined

    let frame = null
    const run = (root = document.body) => {
      translateTree(root, language)
    }

    run(document.body)

    const observer = new MutationObserver((mutations) => {
      if (applying) return
      for (const mutation of mutations) {
        if (mutation.type === 'characterData') {
          // Translate the text node's parent so siblings in the same update
          // batch are not skipped by an early return on the first change.
          run(mutation.target.parentNode || mutation.target)
          continue
        }
        if (mutation.type === 'attributes') {
          run(mutation.target)
          continue
        }
        for (const node of mutation.addedNodes) {
          run(node)
        }
      }
    })

    observer.observe(document.body, {
      attributeFilter: ATTRIBUTES,
      attributes: true,
      characterData: true,
      childList: true,
      subtree: true,
    })

    return () => {
      if (frame != null) window.cancelAnimationFrame(frame)
      observer.disconnect()
    }
  }, [language])

  return null
}

export default I18nRuntime
