import { useMemo, useState } from 'react'
import { CheckCircle2, ChevronDown, Globe, Search, X } from 'lucide-react'
import { INDIC_LANGUAGES, type AppLanguage } from '../lib/languages'
import { INDIA_STATES, districtsForState } from '../lib/locations'

export type BadgeTone = 'primary' | 'saffron' | 'verified' | 'pending' | 'danger' | 'neutral'

export function StatusBadge({ text, tone = 'neutral' }: { text: string; tone?: BadgeTone }) {
  const styles: Record<BadgeTone, { background: string; color: string }> = {
    primary: { background: 'var(--lm-primary-container)', color: 'var(--lm-on-primary-container)' },
    saffron: { background: 'var(--lm-saffron-bg)', color: 'var(--lm-saffron-fg)' },
    verified: { background: 'var(--lm-verified-bg)', color: 'var(--lm-verified-fg)' },
    pending: { background: 'var(--lm-pending-bg)', color: 'var(--lm-pending-fg)' },
    danger: { background: 'var(--lm-danger-bg)', color: 'var(--lm-danger-fg)' },
    neutral: { background: 'var(--lm-neutral-bg)', color: 'var(--lm-neutral-fg)' },
  }
  return (
    <span
      className="inline-flex w-fit self-start shrink-0 items-center rounded-full px-2.5 py-1 text-[11px] font-semibold leading-none whitespace-nowrap"
      style={styles[tone]}
    >
      {text}
    </span>
  )
}

export function FilterChip({
  label,
  selected,
  onClick,
}: {
  label: string
  selected: boolean
  onClick: () => void
}) {
  return (
    <button
      type="button"
      onClick={onClick}
      className={`lm-chip ${selected ? 'lm-chip-selected' : ''}`}
    >
      {label}
    </button>
  )
}

export function LanguageSelectorPill({
  langCode,
  onSelect,
  t,
}: {
  langCode: string
  onSelect: (code: string) => void
  t: (key: string) => string
}) {
  const [open, setOpen] = useState(false)
  const selected = INDIC_LANGUAGES.find((l) => l.code === langCode) || INDIC_LANGUAGES[0]

  return (
    <>
      <button
        type="button"
        onClick={() => setOpen(true)}
        className="inline-flex items-center gap-1.5 rounded-full px-3 py-1.5 text-xs font-semibold transition hover:brightness-105 cursor-pointer"
        style={{
          background: 'var(--lm-pill-bg)',
          border: '1px solid var(--lm-pill-border)',
          color: 'var(--lm-on-surface)',
        }}
        aria-label="Choose language"
      >
        <Globe className="h-4 w-4 shrink-0" style={{ color: 'var(--lm-primary)' }} />
        <span className="max-w-[110px] truncate">{selected.nativeName}</span>
        <ChevronDown className="h-3.5 w-3.5 opacity-70" />
      </button>

      {open && (
        <LanguagePickerModal
          selectedCode={langCode}
          onSelect={(code) => {
            onSelect(code)
            setOpen(false)
          }}
          onClose={() => setOpen(false)}
          t={t}
        />
      )}
    </>
  )
}

export function LanguagePickerModal({
  selectedCode,
  onSelect,
  onClose,
  t,
}: {
  selectedCode: string
  onSelect: (code: string) => void
  onClose: () => void
  t: (key: string) => string
}) {
  const [query, setQuery] = useState('')

  const matches = (l: AppLanguage) => {
    const q = query.trim().toLowerCase()
    if (!q) return true
    return (
      l.englishName.toLowerCase().includes(q) ||
      l.nativeName.toLowerCase().includes(q) ||
      l.code.toLowerCase().includes(q) ||
      l.bcp47.toLowerCase().includes(q)
    )
  }

  const core = useMemo(() => INDIC_LANGUAGES.filter((l) => l.isCore && matches(l)), [query])
  const extended = useMemo(() => INDIC_LANGUAGES.filter((l) => !l.isCore && matches(l)), [query])

  return (
    <div
      className="fixed inset-0 z-50 flex items-end justify-center bg-black/55 p-0 sm:items-center sm:p-4"
      onClick={onClose}
    >
      <div
        className="lm-sheet flex max-h-[85vh] w-full max-w-lg flex-col rounded-t-[28px] p-5 shadow-2xl sm:rounded-[24px]"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="mx-auto mb-3 h-1 w-10 rounded-full opacity-35 sm:hidden" style={{ background: 'var(--lm-on-surface)' }} />
        <div className="flex items-start justify-between gap-3">
          <div>
            <h2 className="text-lg font-bold">{t('choose_language')}</h2>
            <p className="mt-0.5 text-xs" style={{ color: 'var(--lm-on-surface-muted)' }}>
              22 scheduled Indian languages + English · mayura:v1 · sarvam-translate:v1
            </p>
          </div>
          <button
            type="button"
            onClick={onClose}
            className="rounded-full p-1.5 opacity-75 hover:opacity-100 cursor-pointer"
            aria-label={t('close')}
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        <div className="relative mt-3">
          <Search className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 opacity-55" />
          <input
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder={t('search_language')}
            className="lm-input !pl-10"
            autoFocus
          />
        </div>

        <div className="mt-3 flex-1 space-y-4 overflow-y-auto pr-1">
          {core.length > 0 && (
            <div className="space-y-2">
              <div className="text-xs font-semibold" style={{ color: 'var(--lm-primary)' }}>
                {t('core_languages')} ({core.length})
              </div>
              {core.map((lang) => (
                <LanguageOptionRow
                  key={lang.code}
                  lang={lang}
                  selected={lang.code === selectedCode}
                  badgeText={lang.code === 'en' || lang.code === 'hi' ? 'Full App' : 'Voice & Schemes'}
                  onClick={() => onSelect(lang.code)}
                />
              ))}
            </div>
          )}

          {extended.length > 0 && (
            <div className="space-y-2">
              <div className="text-xs font-semibold" style={{ color: 'var(--lm-on-surface-muted)' }}>
                {t('more_languages')} ({extended.length})
              </div>
              {extended.map((lang) => (
                <LanguageOptionRow
                  key={lang.code}
                  lang={lang}
                  selected={lang.code === selectedCode}
                  badgeText="Translate & STT"
                  onClick={() => onSelect(lang.code)}
                />
              ))}
            </div>
          )}

          {core.length === 0 && extended.length === 0 && (
            <div className="py-10 text-center text-sm" style={{ color: 'var(--lm-on-surface-muted)' }}>
              {t('no_language_match')}
            </div>
          )}
        </div>
      </div>
    </div>
  )
}

function LanguageOptionRow({
  lang,
  selected,
  badgeText,
  onClick,
}: {
  lang: AppLanguage
  selected: boolean
  badgeText: string
  onClick: () => void
}) {
  return (
    <button
      type="button"
      onClick={onClick}
      className="flex w-full items-center gap-3 rounded-[14px] px-3.5 py-2.5 text-left transition cursor-pointer"
      style={{
        background: selected ? 'var(--lm-primary-container)' : 'var(--lm-subsurface)',
        border: selected ? '1.5px solid var(--lm-primary)' : '1px solid transparent',
      }}
    >
      <div
        className="flex h-9 w-9 shrink-0 items-center justify-center rounded-[10px] text-xs font-bold"
        style={{
          background: selected ? 'var(--lm-primary)' : 'var(--lm-surface-high)',
          color: selected ? 'var(--lm-on-primary)' : 'var(--lm-on-surface)',
        }}
      >
        {lang.shortLabel}
      </div>
      <div className="min-w-0 flex-1">
        <div className={`truncate text-sm ${selected ? 'font-bold' : 'font-medium'}`}>{lang.nativeName}</div>
        <div className="truncate text-[11px]" style={{ color: 'var(--lm-on-surface-muted)' }}>
          {lang.englishName} · {badgeText}
        </div>
      </div>
      {selected && <CheckCircle2 className="h-5 w-5 shrink-0" style={{ color: 'var(--lm-primary)' }} />}
    </button>
  )
}

export function StateDistrictDropdownPair({
  selectedState,
  selectedDistrict,
  onStateChange,
  onDistrictChange,
  t,
}: {
  selectedState: string
  selectedDistrict: string
  onStateChange: (state: string) => void
  onDistrictChange: (district: string) => void
  t: (key: string) => string
}) {
  const districts = districtsForState(selectedState)
  const effectiveDistrict = districts.includes(selectedDistrict) ? selectedDistrict : districts[0]

  return (
    <div className="grid gap-3 sm:grid-cols-2">
      <label className="space-y-1">
        <span className="text-xs font-medium" style={{ color: 'var(--lm-on-surface-muted)' }}>
          {t('state_label')}
        </span>
        <select
          value={selectedState}
          onChange={(e) => {
            const nextState = e.target.value
            onStateChange(nextState)
            const nextDistricts = districtsForState(nextState)
            if (!nextDistricts.includes(selectedDistrict)) {
              onDistrictChange(nextDistricts[0])
            }
          }}
          className="lm-input"
        >
          {INDIA_STATES.map((st) => (
            <option key={st} value={st}>
              {st}
            </option>
          ))}
        </select>
      </label>

      <label className="space-y-1">
        <span className="text-xs font-medium" style={{ color: 'var(--lm-on-surface-muted)' }}>
          {t('district_label')}
        </span>
        <select
          value={effectiveDistrict}
          onChange={(e) => onDistrictChange(e.target.value)}
          className="lm-input"
        >
          {districts.map((dt) => (
            <option key={dt} value={dt}>
              {dt}
            </option>
          ))}
        </select>
      </label>
    </div>
  )
}

export function ModalSheet({
  title,
  onClose,
  children,
}: {
  title: string
  onClose: () => void
  children: ReactNodeLike
}) {
  return (
    <div
      className="fixed inset-0 z-50 flex items-end justify-center bg-black/55 p-0 sm:items-center sm:p-4"
      onClick={onClose}
    >
      <div
        className="lm-sheet flex max-h-[88vh] w-full max-w-xl flex-col rounded-t-[28px] p-5 shadow-2xl sm:rounded-[24px]"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="mx-auto mb-3 h-1 w-10 rounded-full opacity-35 sm:hidden" style={{ background: 'var(--lm-on-surface)' }} />
        <div className="mb-3 flex items-center justify-between gap-2">
          <h2 className="text-lg font-bold">{title}</h2>
          <button
            type="button"
            onClick={onClose}
            className="rounded-full p-1.5 opacity-75 hover:opacity-100 cursor-pointer"
            aria-label="Close"
          >
            <X className="h-5 w-5" />
          </button>
        </div>
        <div className="flex-1 overflow-y-auto pr-1">{children}</div>
      </div>
    </div>
  )
}

type ReactNodeLike = import('react').ReactNode
