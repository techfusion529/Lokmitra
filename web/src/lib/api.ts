import { auth } from './firebase'

const API_BASE = (import.meta.env.VITE_API_BASE_URL || 'https://lokmitra-api-626000916054.asia-south1.run.app').replace(/\/+$/, '')

async function getAuthHeaders(): Promise<Record<string, string>> {
  const user = auth.currentUser
  if (!user) return {}
  const token = await user.getIdToken()
  return { Authorization: `Bearer ${token}` }
}

async function apiFetch<T>(path: string, init: RequestInit = {}, withAuth = true): Promise<T> {
  const headers: Record<string, string> = {
    ...(init.headers as Record<string, string> | undefined),
  }
  if (withAuth) {
    Object.assign(headers, await getAuthHeaders())
  }
  const resp = await fetch(`${API_BASE}${path}`, { ...init, headers })
  if (!resp.ok) {
    let msg = `HTTP ${resp.status}`
    try {
      const errBody = await resp.json()
      msg = errBody?.detail?.message || errBody?.detail || msg
    } catch {
      /* ignore */
    }
    throw new Error(msg)
  }
  if (resp.status === 204) return undefined as T
  return resp.json() as Promise<T>
}

export interface SchemeSummary {
  scheme_id: string
  name: string
  department: string
  jurisdiction: string
  state_name?: string | null
  district_scope?: string | null
  category: string
  benefit_summary: string
  eligibility_summary: string
  required_documents: string[]
  application_url?: string | null
  last_verified_date?: string | null
}

export interface UserDocument {
  id: string
  document_type: string
  source: string
  original_filename?: string | null
  issuer_name?: string | null
  status: string
  verification_status: string
  extracted_data?: Record<string, unknown> | null
  validation_errors?: string[] | null
}

export interface DigiLockerSession {
  id: string
  sandbox_session_id: string
  status: string
  sdk_init?: { hosted_url?: string | null }
}

export interface ChecklistItem {
  document_type: string
  display_name: string
  description: string
  mandatory: boolean
  digilocker_supported: boolean
  status: string
  source?: string | null
  validation_errors?: string[]
}

export interface SchemeChecklist {
  scheme_id: string
  scheme_name: string
  items: ChecklistItem[]
}

export interface SchemeReadiness {
  scheme_id: string
  required_documents: number
  verified_documents: number
  manual_review_documents: number
  is_ready_for_application: boolean
  missing_documents: string[]
  items: ChecklistItem[]
}

export interface EligibilityReport {
  scheme_id: string
  scheme_name: string
  outcome: string
  contradictions: string[]
  criteria: Array<{
    criterion_id: string
    requirement: string
    result: string
    explanation: string
  }>
  disclaimer: string
}

export interface CitizenProfile {
  user_id: string
  full_name?: string | null
  date_of_birth?: string | null
  age?: number | null
  gender?: string | null
  father_name?: string | null
  domicile_state?: string | null
  district?: string | null
  employment_status?: string | null
  photo_data_url?: string | null
  onboarding_completed?: boolean
}

export interface ChatSessionSummary {
  id: string
  title: string
  mode: string
  language_code: string
  message_count: number
  updated_at: string
}

export interface PersistedChatMessage {
  id: string
  role: 'user' | 'assistant'
  text: string
  language_code: string
  model_tag?: string | null
  a2ui?: A2UISurface | null
  prism?: PrismDecision | null
  created_at: string
}

export interface PrismDecision {
  intent: string
  confidence: number
  probabilities: Record<string, number>
  urgency_score: number
  model: string
  input_tokens: number
}

export type A2UIComponent =
  | {
      type: 'image'
      title: string
      subtitle: string
      badge: string
      image_key: string
      summary: string
      scheme_id?: string
    }
  | {
      type: 'kpi_row'
      items: Array<{ label: string; value: string; tone: 'primary' | 'verified' | 'saffron' | 'danger' | 'neutral' }>
    }
  | {
      type: 'table'
      title: string
      columns: string[]
      rows: string[][]
    }
  | {
      type: 'links'
      title: string
      items: Array<{ label: string; url: string; meta: string }>
    }
  | {
      type: 'suggestions'
      items: string[]
    }

export interface A2UISurface {
  version: string
  surface_id: string
  agent_name: string
  components: A2UIComponent[]
}

export interface VoiceTurnResponse {
  reply_text: string
  language_code: string
  provider: string
  model: string
  matched_scheme_id?: string | null
  matched_scheme_name?: string | null
  eligibility_hint?: string | null
  prism?: PrismDecision | null
  a2ui?: A2UISurface | null
  audio_base64?: string | null
  audio_mime_type?: string | null
  tts_model?: string | null
  tts_speaker?: string | null
}

export async function getApiBaseAndHeaders(): Promise<{ base: string; headers: Record<string, string> }> {
  return { base: API_BASE, headers: await getAuthHeaders() }
}

export interface BenefitApplication {
  id: string
  scheme_id: string
  scheme_name: string
  status: 'draft' | 'in_progress' | 'submitted' | 'under_review' | 'approved' | 'rejected' | 'withdrawn' | string
  reference_number?: string | null
  notes?: string | null
  submitted_at?: string | null
  created_at: string
  updated_at: string
  resumed?: boolean
  readiness: {
    required_documents: number
    verified_documents: number
    is_ready_for_application: boolean
    missing_documents: string[]
  }
}

export interface ExplainerCue {
  start_ms: number
  end_ms: number
  text: string
}

export interface SchemeExplainer {
  scheme_id: string
  language_code: string
  bcp47_code: string
  script_text: string
  audio_base64?: string | null
  mime_type: string
  duration_estimate_seconds: number
  captions: ExplainerCue[]
  provider: string
  model: string
}

export const api = {
  getSchemes: (state: string, district: string, language: string) =>
    apiFetch<SchemeSummary[]>(
      `/api/v1/schemes?state=${encodeURIComponent(state)}&district=${encodeURIComponent(district)}&language=${encodeURIComponent(language)}`,
      {},
      false
    ),
  getSchemeExplainer: (schemeId: string, language: string) =>
    apiFetch<SchemeExplainer>(
      `/api/v1/schemes/${encodeURIComponent(schemeId)}/explainer?language=${encodeURIComponent(language)}`,
      {},
      true
    ),
  translateUiStrings: (languageCode: string, strings: Record<string, string>) =>
    apiFetch<{ strings: Record<string, string> }>(
      '/api/v1/i18n/ui',
      {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ language_code: languageCode, strings }),
      },
      false
    ),
  transliterateText: (text: string, targetLanguageCode: string) =>
    apiFetch<{ original: string; transliterated: string; target_language_code: string }>(
      '/api/v1/transliterate/text',
      {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ text, target_language_code: targetLanguageCode }),
      },
      false
    ),
  getProfile: () => apiFetch<CitizenProfile>('/api/v1/users/profile'),
  updateProfile: (payload: Partial<CitizenProfile>) =>
    apiFetch<CitizenProfile>('/api/v1/users/profile', {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
    }),
  listDocuments: () => apiFetch<UserDocument[]>('/api/v1/documents'),
  uploadDocument: (documentType: string, file: File) => {
    const fd = new FormData()
    fd.append('document_type', documentType)
    fd.append('file', file)
    return apiFetch<UserDocument>('/api/v1/documents/upload', { method: 'POST', body: fd })
  },
  reuploadDocument: (docId: string, file: File) => {
    const fd = new FormData()
    fd.append('file', file)
    return apiFetch<UserDocument>(`/api/v1/documents/${encodeURIComponent(docId)}/reupload`, { method: 'POST', body: fd })
  },
  deleteDocument: (docId: string) =>
    apiFetch<{ deleted: boolean }>(`/api/v1/documents/${encodeURIComponent(docId)}`, { method: 'DELETE' }),
  getLatestDigiLockerSession: () => apiFetch<DigiLockerSession | null>('/api/v1/documents/digilocker/session/latest'),
  createDigiLockerSession: (redirectUrl: string) =>
    apiFetch<DigiLockerSession>('/api/v1/documents/digilocker/session', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        doc_types: ['aadhaar', 'pan', 'driving_licence'],
        flow: 'signin',
        consent_given: true,
        redirect_url: redirectUrl,
      }),
    }),
  getDigiLockerSessionStatus: (id: string) =>
    apiFetch<DigiLockerSession>(`/api/v1/documents/digilocker/session/${encodeURIComponent(id)}`),
  retrieveDigiLockerDocs: (id: string) =>
    apiFetch(`/api/v1/documents/digilocker/session/${encodeURIComponent(id)}/retrieve`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({}),
    }),
  getChecklist: (schemeId: string, language: string) =>
    apiFetch<SchemeChecklist>(`/api/v1/schemes/${encodeURIComponent(schemeId)}/document-checklist?language=${encodeURIComponent(language)}`),
  getReadiness: (schemeId: string, language: string) =>
    apiFetch<SchemeReadiness>(`/api/v1/schemes/${encodeURIComponent(schemeId)}/document-readiness?language=${encodeURIComponent(language)}`),
  getEligibility: (schemeId: string, language: string) =>
    apiFetch<EligibilityReport>(`/api/v1/schemes/${encodeURIComponent(schemeId)}/eligibility-report?language=${encodeURIComponent(language)}`),
  getVaultStatus: () =>
    apiFetch<{ otp_configured: boolean; email_masked: string; otp_ttl_seconds: number; session_ttl_seconds: number }>(
      '/api/v1/vault/status',
    ),
  sendVaultOtp: () =>
    apiFetch<{ sent: boolean; email_masked: string; expires_in_seconds: number; resend_after_seconds: number }>(
      '/api/v1/vault/otp/send',
      { method: 'POST' },
    ),
  verifyVaultOtp: (code: string) =>
    apiFetch<{ unlocked: boolean; vault_token: string; expires_at: number; expires_in_seconds: number }>(
      '/api/v1/vault/otp/verify',
      {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ code }),
      },
    ),
  transcribeVoice: (blob: Blob, filename = 'speech.webm', languageCode = 'auto') => {
    const fd = new FormData()
    fd.append('file', blob, filename)
    if (languageCode && languageCode !== 'auto') fd.append('language_code', languageCode)
    fd.append('mode', 'transcribe')
    return apiFetch<{ transcript: string; language_code: string; model: string }>('/api/v1/voice/stt', {
      method: 'POST',
      body: fd,
    })
  },
  dictateVoice: (
    blob: Blob,
    contextType: 'search' | 'profile_name' | 'chat' | 'notes' = 'search',
    languageCode = 'auto',
    filename = 'dictation.wav',
  ) => {
    const fd = new FormData()
    fd.append('file', blob, filename)
    fd.append('context_type', contextType)
    fd.append('language_code', languageCode || 'auto')
    return apiFetch<{
      text: string
      transcript: string
      corrections_count: number
      language_code: string
      model: string
      provider: string
    }>('/api/v1/voice/dictate', {
      method: 'POST',
      body: fd,
    })
  },
  sendVoiceTurn: (payload: {
    utterance: string
    language_code: string
    session_id?: string | null
    interaction_mode?: 'chat' | 'call'
    history: Array<{ role: 'user' | 'assistant'; content: string }>
    context: { first_name?: string; state?: string; district?: string; age_band?: string }
    include_tts_audio?: boolean
  }) =>
    apiFetch<VoiceTurnResponse & { session_id?: string | null }>('/api/v1/voice/turn', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
    }),
  listChatSessions: () =>
    apiFetch<{ sessions: ChatSessionSummary[] }>('/api/v1/voice/sessions'),
  getChatSession: (sessionId: string) =>
    apiFetch<{ id: string; title: string; mode: string; language_code: string; messages: PersistedChatMessage[] }>(
      `/api/v1/voice/sessions/${encodeURIComponent(sessionId)}`,
    ),
  deleteChatSession: (sessionId: string) =>
    apiFetch<{ deleted: boolean; id: string }>(
      `/api/v1/voice/sessions/${encodeURIComponent(sessionId)}`,
      { method: 'DELETE' },
    ),
  synthesizeTts: (text: string, languageCode: string) =>
    apiFetch<{ audio_base64: string; mime_type: string; model: string; speaker: string }>('/api/v1/voice/tts', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ text, language_code: languageCode }),
    }),
  listApplications: (language = 'en') =>
    apiFetch<BenefitApplication[]>(`/api/v1/applications?language=${encodeURIComponent(language)}`),
  startOrResumeApplication: (schemeId: string, notes?: string) =>
    apiFetch<BenefitApplication>('/api/v1/applications', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ scheme_id: schemeId, notes }),
    }),
  updateApplication: (id: string, payload: { status?: string; notes?: string }) =>
    apiFetch<BenefitApplication>(`/api/v1/applications/${encodeURIComponent(id)}`, {
      method: 'PATCH',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
    }),
  deleteApplication: (id: string) =>
    apiFetch<void>(`/api/v1/applications/${encodeURIComponent(id)}`, { method: 'DELETE' }),
}

export function maskId(val: string, keepLast = 4, groupAadhaar = false): string {
  const clean = val.replace(/\s+/g, '')
  if (clean.length <= keepLast) return clean
  const tail = clean.slice(-keepLast)
  return groupAadhaar ? `XXXX-XXXX-${tail}` : `XXXX-${tail}`
}
