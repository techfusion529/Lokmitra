import { useState } from 'react'
import { ChevronDown, FileText, Trash2 } from 'lucide-react'
import { maskId, type UserDocument } from '../lib/api'
import { StatusBadge, type BadgeTone } from './UiPrimitives'

export function documentTitle(docType: string, t: (k: string) => string): string {
  switch (docType.toLowerCase().trim()) {
    case 'aadhaar':
      return t('doc_aadhaar')
    case 'pan':
      return t('doc_pan')
    case 'driving_licence':
    case 'driving_license':
      return t('doc_dl')
    case 'income_certificate':
      return t('doc_income')
    case 'caste_certificate':
      return t('doc_caste')
    case 'domicile_certificate':
      return t('doc_domicile')
    case 'academic_marksheet':
      return t('doc_marksheet')
    case 'bank_proof':
      return t('doc_bank')
    case 'land_record':
      return t('doc_land')
    case 'ration_card':
      return t('doc_ration')
    case 'voter_id':
      return t('doc_voter_id')
    case 'passport':
      return t('doc_passport')
    case 'birth_certificate':
      return t('doc_birth')
    case 'disability_certificate':
      return t('doc_disability')
    case 'marriage_certificate':
      return t('doc_marriage')
    case 'enrollment_proof':
      return t('doc_enrollment')
    case 'health_card':
      return t('doc_health_card')
    case 'bpl_card':
      return t('doc_bpl')
    case 'other_document':
      return t('doc_other')
    default:
      return docType.replace(/_/g, ' ').replace(/\b\w/g, (c) => c.toUpperCase())
  }
}

function formatExtractedFields(
  raw: Record<string, unknown> | null | undefined,
  t: (k: string) => string,
): Array<[string, string]> {
  if (!raw) return []
  const orderedLabels: Array<[string, string]> = [
    ['holder_name', t('field_holder_name')],
    ['father_name', t('field_father_name')],
    ['annual_family_income', t('field_annual_income')],
    ['academic_percentage', t('field_percentage')],
    ['total_marks', t('field_total_marks')],
    ['max_marks', t('field_max_marks')],
    ['exam_name', t('field_exam')],
    ['board_or_institution', t('field_board_school')],
    ['board_state', t('field_board_state')],
    ['result_status', t('field_result')],
    ['domicile_state', t('field_state_ut')],
    ['district', t('field_district')],
    ['category', t('field_category')],
    ['community', t('field_community')],
    ['certificate_number', t('field_cert_no')],
    ['pan_number', t('field_pan_number')],
    ['dl_number', t('field_dl_number')],
    ['aadhaar_masked', t('field_aadhaar')],
    ['masked_aadhaar', t('field_aadhaar')],
    ['masked_account_number', t('field_account')],
    ['bank_name', t('field_bank')],
    ['ifsc_code', t('field_ifsc')],
    ['date_of_birth', t('field_dob')],
    ['dob', t('field_dob')],
    ['gender', t('field_gender')],
    ['issued_at', t('field_issued_on')],
    ['expiry_date', t('field_valid_upto')],
  ]

  const result: Array<[string, string]> = []
  const handled = new Set<string>()

  for (const [key, label] of orderedLabels) {
    const val = raw[key]
    if (val === null || val === undefined) continue
    const str = String(val).trim()
    if (!str || str === 'null') continue
    handled.add(key)

    let display = str
    if (key === 'annual_family_income') {
      display = str.startsWith('₹') ? str : `₹${str}`
    } else if (key === 'academic_percentage') {
      display = str.endsWith('%') ? str : `${str}%`
    } else if (key === 'aadhaar_masked' || key === 'masked_aadhaar' || key === 'aadhaar' || key === 'uid') {
      display = maskId(str, 4, true)
    } else if (
      key === 'pan_number' ||
      key === 'certificate_number' ||
      key === 'dl_number' ||
      key === 'masked_account_number'
    ) {
      display = maskId(str, 4)
    }
    result.push([label, display])
  }

  for (const [key, val] of Object.entries(raw)) {
    if (handled.has(key) || key === 'photo_data_url' || key === 'photo' || val === null || val === undefined) continue
    const str = String(val).trim()
    if (!str || str === 'null') continue
    const kl = key.toLowerCase()
    const display =
      kl.includes('aadhaar') ||
      kl.includes('pan') ||
      kl.includes('cert') ||
      kl.includes('account') ||
      kl.includes('dl_no') ||
      kl.includes('license') ||
      kl.includes('licence')
        ? maskId(str, 4, kl.includes('aadhaar'))
        : str
    const pretty = key.replace(/_/g, ' ').replace(/^\w/, (c) => c.toUpperCase())
    result.push([pretty, display])
  }

  return result
}

export function DocCard({
  doc,
  t,
  onReplace,
  onDelete,
}: {
  doc: UserDocument
  t: (k: string) => string
  onReplace?: () => void
  onDelete: (id: string) => void
}) {
  const isDl = doc.source === 'digilocker'
  const statusLower = (doc.status || '').toLowerCase()
  const isCorrection = statusLower === 'needs_correction'
  const isRejected = statusLower === 'rejected'
  const needsAction = isCorrection || isRejected
  const [expanded, setExpanded] = useState(needsAction)

  let badgeText = t('docs_status_in_review')
  let badgeTone: BadgeTone = 'primary'
  if (isDl && statusLower === 'verified') {
    badgeText = t('docs_verified_dl')
    badgeTone = 'verified'
  } else if (statusLower === 'verified') {
    badgeText = t('docs_status_verified')
    badgeTone = 'verified'
  } else if (isCorrection) {
    badgeText = t('docs_status_correction')
    badgeTone = 'saffron'
  } else if (isRejected) {
    badgeText = t('docs_status_rejected')
    badgeTone = 'danger'
  } else if (!isDl && statusLower === 'manual_review') {
    badgeText = t('docs_verified_user')
    badgeTone = 'primary'
  }

  const actionableErrors = (doc.validation_errors || []).filter(
    (m) => m && !m.toLowerCase().startsWith('extracted via '),
  )
  const fields = formatExtractedFields(doc.extracted_data, t)

  return (
    <div className="lm-card flex flex-col p-4">
      <button
        type="button"
        onClick={() => setExpanded((v) => !v)}
        className="flex w-full items-center justify-between gap-2 text-left cursor-pointer"
        aria-expanded={expanded}
      >
        <div className="flex min-w-0 items-center gap-2.5">
          <FileText className="h-5 w-5 shrink-0" style={{ color: 'var(--lm-primary)' }} />
          <div className="min-w-0">
            <h4 className="truncate text-[15px] font-semibold">{documentTitle(doc.document_type, t)}</h4>
            <p className="truncate text-[11px]" style={{ color: 'var(--lm-on-surface-muted)' }}>
              {doc.original_filename || doc.issuer_name || t('docs_issuer_dl')}
            </p>
          </div>
        </div>
        <div className="flex shrink-0 items-center gap-1.5">
          <StatusBadge text={badgeText} tone={badgeTone} />
          <ChevronDown
            className={`h-4 w-4 transition-transform duration-200 ${expanded ? 'rotate-180' : ''}`}
            style={{ color: 'var(--lm-on-surface-muted)' }}
          />
        </div>
      </button>

      {expanded && (
        <div className="mt-2.5 flex flex-col">
          {(needsAction || actionableErrors.length > 0) && (
            <div
              className="space-y-1 rounded-[10px] px-3 py-2 text-[11px]"
              style={{
                background: 'var(--lm-danger-bg)',
                color: 'var(--lm-danger-fg)',
              }}
            >
              <div className="font-bold">{t('docs_correction_title')}</div>
              {actionableErrors.map((err, i) => (
                <div key={i}>{err}</div>
              ))}
              <div className="opacity-85">{t('docs_correction_hint')}</div>
            </div>
          )}

          {fields.length > 0 && (
            <div className="lm-subsurface mt-2.5 space-y-1.5 px-3 py-2.5 text-[12px]">
              {fields.map(([label, value], i) => (
                <div key={`${label}-${i}`} className="flex items-start justify-between gap-4">
                  <span className="w-[44%] shrink-0" style={{ color: 'var(--lm-on-surface-muted)' }}>
                    {label}
                  </span>
                  <span className="w-[56%] break-words text-right font-semibold" style={{ color: 'var(--lm-on-surface)' }}>
                    {value}
                  </span>
                </div>
              ))}
              {!isDl && (
                <p className="pt-1.5 text-[11px] font-medium" style={{ color: 'var(--lm-primary)' }}>
                  {t('docs_upload_subtitle')}
                </p>
              )}
            </div>
          )}

          <div className="mt-2 flex items-center justify-end gap-2">
            {onReplace && (
              <button
                type="button"
                onClick={onReplace}
                className="rounded-lg px-3 py-1.5 text-xs font-semibold transition hover:opacity-80 cursor-pointer"
                style={{ color: 'var(--lm-primary)' }}
              >
                {t('docs_replace')}
              </button>
            )}
            <button
              type="button"
              onClick={() => onDelete(doc.id)}
              className="rounded-lg p-1.5 transition hover:opacity-80 cursor-pointer"
              style={{ color: 'var(--lm-danger-fg)' }}
              aria-label="Remove document"
            >
              <Trash2 className="h-[18px] w-[18px]" />
            </button>
          </div>
        </div>
      )}
    </div>
  )
}
