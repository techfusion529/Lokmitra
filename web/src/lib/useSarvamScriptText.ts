import { useEffect, useState } from 'react'
import { api } from './api'

const memoryCache = new Map<string, string>()

function toBcp47(langCode: string): string {
  if (langCode === 'or') return 'od-IN'
  return `${langCode}-IN`
}

function cacheKey(langCode: string, text: string): string {
  return `lm_tr_v1_${langCode}_${text}`
}

/**
 * Mirrors Android's `rememberSarvamScriptText`: transliterates dynamic proper nouns
 * (citizen name, father's name, district, state) into the selected Indic script via
 * Sarvam AI (`/api/v1/transliterate/text`) with persistent localStorage + in-memory cache.
 */
export function useSarvamScriptText(text: string | null | undefined, langCode: string): string {
  const clean = (text || '').trim()
  const key = cacheKey(langCode, clean)

  const readCached = () => {
    if (!clean || langCode === 'en') return clean
    const mem = memoryCache.get(key)
    if (mem) return mem
    try {
      const stored = localStorage.getItem(key)
      if (stored) {
        memoryCache.set(key, stored)
        return stored
      }
    } catch {
      /* ignore */
    }
    return clean
  }

  const [resolved, setResolved] = useState<string>(readCached)

  useEffect(() => {
    if (!clean || langCode === 'en') {
      setResolved(clean)
      return
    }
    const existing = memoryCache.get(key) || (() => {
      try {
        return localStorage.getItem(key)
      } catch {
        return null
      }
    })()
    if (existing) {
      memoryCache.set(key, existing)
      setResolved(existing)
      return
    }

    let cancelled = false
    setResolved(clean)
    api
      .transliterateText(clean, toBcp47(langCode))
      .then((res) => {
        const out = (res.transliterated || '').trim() || clean
        memoryCache.set(key, out)
        try {
          localStorage.setItem(key, out)
        } catch {
          /* ignore */
        }
        if (!cancelled) setResolved(out)
      })
      .catch(() => {
        if (!cancelled) setResolved(clean)
      })

    return () => {
      cancelled = true
    }
  }, [clean, langCode, key])

  return resolved
}
