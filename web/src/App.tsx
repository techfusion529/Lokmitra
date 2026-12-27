import { useEffect, useMemo, useRef, useState } from 'react'
import { onAuthStateChanged, signInWithPopup, signOut, type User } from 'firebase/auth'
import {
  CheckCircle2,
  Compass,
  ExternalLink,
  FileText,
  FolderOpen,
  Globe,
  Home,
  Lock,
  LogOut,
  RefreshCw,
  ShieldCheck,
  Trash2,
  Upload,
  User as UserIcon,
  AlertCircle,
  Clock,
  Circle,
} from 'lucide-react'
import { auth, googleProvider } from './lib/firebase'
import {
  api,
  maskId,
  type CitizenProfile,
  type DigiLockerSession,
  type EligibilityReport,
  type SchemeChecklist,
  type SchemeReadiness,
  type SchemeSummary,
  type UserDocument,
} from './lib/api'
import { BASE_UI_STRINGS, INDIA_STATES, INDIC_LANGUAGES } from './lib/languages'
import { BlurLoadingBox, ShimmerCard } from './components/BlurLoader'

type Tab = 'home' | 'discover' | 'docs' | 'apps' | 'profile'

const DOC_UPLOAD_TYPES = [
  ['income_certificate', 'Income Certificate'],
  ['caste_certificate', 'Caste Certificate'],
  ['domicile_certificate', 'Domicile Certificate'],
  ['academic_marksheet', 'Academic Marksheet'],
  ['bank_proof', 'Bank Proof'],
  ['land_record', 'Land Record'],
  ['ration_card', 'Ration Card'],
  ['aadhaar', 'Aadhaar Card'],
  ['pan', 'PAN Card'],
  ['driving_licence', 'Driving Licence'],
] as const

const EMPLOYMENT_OPTIONS = [
  ['student', 'Student'],
  ['employed', 'Employed'],
  ['self_employed', 'Self-Employed'],
  ['unemployed', 'Unemployed'],
  ['farmer', 'Farmer'],
  ['homemaker', 'Homemaker'],
  ['retired', 'Retired'],
] as const

function Badge({ text, tone }: { text: string; tone: 'green' | 'amber' | 'red' | 'blue' }) {
  const cls = {
    green: 'bg-emerald-500/15 text-emerald-300 border-emerald-500/30',
    amber: 'bg-amber-500/15 text-amber-300 border-amber-500/30',
    red: 'bg-rose-500/15 text-rose-300 border-rose-500/30',
    blue: 'bg-sky-500/15 text-sky-300 border-sky-500/30',
  }[tone]
  return (
    <span className={`inline-flex shrink-0 items-center rounded-full border px-2.5 py-0.5 text-[11px] font-medium ${cls}`}>
      {text}
    </span>
  )
}

export default function App() {
  const [user, setUser] = useState<User | null>(null)
  const [authReady, setAuthReady] = useState(false)
  const [authError, setAuthError] = useState<string | null>(null)

  const [tab, setTab] = useState<Tab>('home')
  const [langCode, setLangCode] = useState<string>(() => localStorage.getItem('lm_lang') || 'en')
  const [uiStrings, setUiStrings] = useState<Record<string, string>>(BASE_UI_STRINGS)
  const [isTranslating, setIsTranslating] = useState(false)

  const [selectedState, setSelectedState] = useState<string>(() => localStorage.getItem('lm_state') || 'Puducherry')
  const [selectedDistrict, setSelectedDistrict] = useState<string>(() => localStorage.getItem('lm_district') || 'Puducherry')
  const [search, setSearch] = useState('')
  const [schemes, setSchemes] = useState<SchemeSummary[]>([])
  const [schemesLoading, setSchemesLoading] = useState(false)

  const [profile, setProfile] = useState<CitizenProfile | null>(null)
  const [profileEditing, setProfileEditing] = useState(false)
  const [profileDraft, setProfileDraft] = useState<Partial<CitizenProfile>>({})

  const [dlSession, setDlSession] = useState<DigiLockerSession | null>(null)
  const [consentGiven, setConsentGiven] = useState(false)
  const [docs, setDocs] = useState<UserDocument[]>([])
  const [docsLoading, setDocsLoading] = useState(false)
  const [uploadDocType, setUploadDocType] = useState<string>('income_certificate')
  const [uploading, setUploading] = useState(false)
  const [docsStatus, setDocsStatus] = useState<string | null>(null)
  const [docsError, setDocsError] = useState<string | null>(null)
  const fileRef = useRef<HTMLInputElement | null>(null)
  const [replaceDocId, setReplaceDocId] = useState<string | null>(null)

  const [selectedSchemeId, setSelectedSchemeId] = useState<string>('')
  const [checklist, setChecklist] = useState<SchemeChecklist | null>(null)
  const [readiness, setReadiness] = useState<SchemeReadiness | null>(null)
  const [report, setReport] = useState<EligibilityReport | null>(null)
  const [assessLoading, setAssessLoading] = useState(false)

  const t = (key: string) => uiStrings[key] || BASE_UI_STRINGS[key] || key

  useEffect(() => {
    return onAuthStateChanged(auth, (u) => {
      setUser(u)
      setAuthReady(true)
    })
  }, [])

  // Sarvam Translate UI strings (23 Indic languages) with persistent localStorage cache
  useEffect(() => {
    localStorage.setItem('lm_lang', langCode)
    const langObj = INDIC_LANGUAGES.find((l) => l.code === langCode) || INDIC_LANGUAGES[0]
    if (langCode === 'en') {
      setUiStrings(BASE_UI_STRINGS)
      setIsTranslating(false)
      return
    }
    const cacheKey = `lm_ui_v1_${langCode}`
    const cached = localStorage.getItem(cacheKey)
    if (cached) {
      try {
        setUiStrings({ ...BASE_UI_STRINGS, ...JSON.parse(cached) })
        return
      } catch {
        /* ignore */
      }
    }
    setIsTranslating(true)
    api
      .translateUiStrings(langObj.bcp47, BASE_UI_STRINGS)
      .then((res) => {
        const merged = { ...BASE_UI_STRINGS, ...(res.strings || {}) }
        setUiStrings(merged)
        localStorage.setItem(cacheKey, JSON.stringify(res.strings || {}))
      })
      .catch(() => setUiStrings(BASE_UI_STRINGS))
      .finally(() => setIsTranslating(false))
  }, [langCode])

  const loadSchemes = () => {
    setSchemesLoading(true)
    api
      .getSchemes(selectedState, selectedDistrict, langCode)
      .then((data) => {
        setSchemes(data)
        if (data.length > 0 && !data.some((s) => s.scheme_id === selectedSchemeId)) {
          setSelectedSchemeId(data[0].scheme_id)
        }
      })
      .catch(() => {})
      .finally(() => setSchemesLoading(false))
  }

  useEffect(() => {
    loadSchemes()
    localStorage.setItem('lm_state', selectedState)
    localStorage.setItem('lm_district', selectedDistrict)
  }, [selectedState, selectedDistrict, langCode])

  const loadUserWorkspace = async () => {
    if (!user) return
    setDocsLoading(true)
    try {
      const [p, d, s] = await Promise.all([
        api.getProfile().catch(() => null),
        api.listDocuments().catch(() => []),
        api.getLatestDigiLockerSession().catch(() => null),
      ])
      if (p) {
        setProfile(p)
        setProfileDraft(p)
        if (p.domicile_state) setSelectedState(p.domicile_state)
        if (p.district) setSelectedDistrict(p.district)
      }
      setDocs(d)
      if (s) {
        setDlSession(s)
        if (s.status === 'succeeded') setConsentGiven(true)
      }
    } finally {
      setDocsLoading(false)
    }
  }

  useEffect(() => {
    if (user) {
      loadUserWorkspace()
      // Handle DigiLocker web redirect callback (?session_id=... or stored pending session)
      const params = new URLSearchParams(window.location.search)
      if (window.location.pathname.includes('digilocker/callback') || params.has('session_id')) {
        setTab('docs')
        const pendingId = localStorage.getItem('lm_pending_dl_session')
        if (pendingId) {
          api.getDigiLockerSessionStatus(pendingId).then(async (st) => {
            setDlSession(st)
            if (st.status === 'succeeded') {
              await api.retrieveDigiLockerDocs(pendingId)
              localStorage.removeItem('lm_pending_dl_session')
              await loadUserWorkspace()
            }
          }).catch(() => {})
        }
      }
    } else {
      setProfile(null)
      setDocs([])
      setDlSession(null)
    }
  }, [user])

  const loadAssessment = async (sid: string) => {
    if (!user || !sid) return
    setAssessLoading(true)
    try {
      const [c, r, rep] = await Promise.all([
        api.getChecklist(sid, langCode),
        api.getReadiness(sid, langCode),
        api.getEligibility(sid, langCode),
      ])
      setChecklist(c)
      setReadiness(r)
      setReport(rep)
    } catch {
      /* ignore */
    } finally {
      setAssessLoading(false)
    }
  }

  useEffect(() => {
    if (user && selectedSchemeId) {
      loadAssessment(selectedSchemeId)
    }
  }, [user, selectedSchemeId, langCode])

  const filteredSchemes = useMemo(() => {
    const q = search.trim().toLowerCase()
    if (!q) return schemes
    return schemes.filter(
      (s) =>
        s.name.toLowerCase().includes(q) ||
        s.department.toLowerCase().includes(q) ||
        s.benefit_summary.toLowerCase().includes(q)
    )
  }, [schemes, search])

  const handleGoogleSignIn = async () => {
    setAuthError(null)
    try {
      await signInWithPopup(auth, googleProvider)
    } catch (err) {
      setAuthError(err instanceof Error ? err.message : 'Google Sign-In failed')
    }
  }

  const handleConnectDigiLocker = async () => {
    if (!consentGiven) {
      setDocsError('Please accept consent before connecting DigiLocker.')
      return
    }
    setDocsError(null)
    setDocsStatus(null)
    try {
      const callbackUrl = `${window.location.origin}/digilocker/callback`
      const sess = await api.createDigiLockerSession(callbackUrl)
      setDlSession(sess)
      localStorage.setItem('lm_pending_dl_session', sess.id)
      const url = sess.sdk_init?.hosted_url
      if (url) {
        window.open(url, '_blank', 'noopener,noreferrer')
        setDocsStatus('Complete consent in DigiLocker tab, then click Refresh Docs.')
      }
    } catch (err) {
      setDocsError(err instanceof Error ? err.message : 'Unable to start DigiLocker session.')
    }
  }

  const handleRefreshDigiLocker = async () => {
    if (!dlSession) return
    setDocsLoading(true)
    setDocsError(null)
    try {
      const st = await api.getDigiLockerSessionStatus(dlSession.id)
      setDlSession(st)
      if (st.status === 'succeeded') {
        await api.retrieveDigiLockerDocs(dlSession.id)
        localStorage.removeItem('lm_pending_dl_session')
        setDocsStatus('DigiLocker documents synced.')
      }
      await loadUserWorkspace()
      if (selectedSchemeId) await loadAssessment(selectedSchemeId)
    } catch (err) {
      setDocsError(err instanceof Error ? err.message : 'Refresh failed.')
    } finally {
      setDocsLoading(false)
    }
  }

  const handleFileChange = async (file: File | undefined) => {
    if (!file) return
    setUploading(true)
    setDocsError(null)
    setDocsStatus(null)
    try {
      if (replaceDocId) {
        await api.reuploadDocument(replaceDocId, file)
        setReplaceDocId(null)
        setDocsStatus('Document replaced successfully.')
      } else {
        await api.uploadDocument(uploadDocType, file)
        setDocsStatus('Document uploaded & extracted with Sarvam Document AI.')
      }
      await loadUserWorkspace()
      if (selectedSchemeId) await loadAssessment(selectedSchemeId)
    } catch (err) {
      setDocsError(err instanceof Error ? err.message : 'Upload failed.')
    } finally {
      setUploading(false)
      if (fileRef.current) fileRef.current.value = ''
    }
  }

  const handleDeleteDoc = async (id: string) => {
    try {
      await api.deleteDocument(id)
      await loadUserWorkspace()
      if (selectedSchemeId) await loadAssessment(selectedSchemeId)
    } catch (err) {
      setDocsError(err instanceof Error ? err.message : 'Could not delete document.')
    }
  }

  const handleSaveProfile = async () => {
    try {
      const updated = await api.updateProfile({
        full_name: profileDraft.full_name,
        domicile_state: profileDraft.domicile_state,
        district: profileDraft.district,
        date_of_birth: profileDraft.date_of_birth,
        gender: profileDraft.gender,
        father_name: profileDraft.father_name,
        employment_status: profileDraft.employment_status,
      })
      setProfile(updated)
      if (updated.domicile_state) setSelectedState(updated.domicile_state)
      if (updated.district) setSelectedDistrict(updated.district)
      setProfileEditing(false)
    } catch (err) {
      setDocsError(err instanceof Error ? err.message : 'Could not save profile.')
    }
  }

  const dlDocs = docs.filter((d) => d.source === 'digilocker')
  const manualDocs = docs.filter((d) => d.source !== 'digilocker')
  const isDlConnected = dlSession?.status === 'succeeded'

  if (!authReady) {
    return (
      <div className="mx-auto max-w-4xl p-6 space-y-4">
        <ShimmerCard lines={2} />
        <ShimmerCard lines={4} />
      </div>
    )
  }

  if (!user) {
    return (
      <div className="flex min-h-screen items-center justify-center p-4">
        <div className="glass-card w-full max-w-md space-y-6 p-8 text-center">
          <div className="mx-auto flex h-16 w-16 items-center justify-center rounded-2xl bg-gradient-to-br from-orange-500/25 via-sky-500/25 to-emerald-500/25 border border-slate-600/40">
            <ShieldCheck className="h-8 w-8 text-sky-300" />
          </div>
          <div>
            <h1 className="text-3xl font-bold tracking-tight">LokMitra</h1>
            <p className="mt-2 text-sm text-slate-300">{t('tagline')}</p>
          </div>
          <div className="flex items-center justify-center gap-2">
            <Globe className="h-4 w-4 text-sky-400" />
            <select
              value={langCode}
              onChange={(e) => setLangCode(e.target.value)}
              className="rounded-lg border border-slate-700 bg-slate-900 px-3 py-1.5 text-sm text-slate-100"
            >
              {INDIC_LANGUAGES.map((l) => (
                <option key={l.code} value={l.code}>
                  {l.nativeName} ({l.englishName})
                </option>
              ))}
            </select>
          </div>
          {authError && (
            <div className="rounded-xl border border-rose-500/30 bg-rose-500/10 p-3 text-xs text-rose-200">{authError}</div>
          )}
          <button
            onClick={handleGoogleSignIn}
            className="flex w-full items-center justify-center gap-3 rounded-xl bg-white px-4 py-3 text-sm font-semibold text-slate-900 shadow hover:bg-slate-100 transition"
          >
            <svg className="h-5 w-5" viewBox="0 0 24 24">
              <path fill="#4285F4" d="M23.49 12.27c0-.79-.07-1.54-.19-2.27H12v4.51h6.47c-.29 1.48-1.14 2.73-2.4 3.58v3h3.86c2.26-2.09 3.56-5.17 3.56-8.82z" />
              <path fill="#34A853" d="M12 24c3.24 0 5.95-1.08 7.93-2.91l-3.86-3c-1.08.72-2.45 1.16-4.07 1.16-3.13 0-5.78-2.11-6.73-4.96H1.29v3.09C3.26 21.3 7.31 24 12 24z" />
              <path fill="#FBBC05" d="M5.27 14.29c-.25-.72-.38-1.49-.38-2.29s.14-1.57.38-2.29V6.62H1.29C.47 8.24 0 10.06 0 12s.47 3.76 1.29 5.38l3.98-3.09z" />
              <path fill="#EA4335" d="M12 4.75c1.77 0 3.35.61 4.6 1.8l3.42-3.42C17.95 1.19 15.24 0 12 0 7.31 0 3.26 2.7 1.29 6.62l3.98 3.09c.95-2.85 3.6-4.96 6.73-4.96z" />
            </svg>
            {t('sign_in_google')}
          </button>
          <p className="text-[11px] text-slate-400">
            Powered by Sarvam AI (mayura:v1 · sarvam-translate:v1 · sarvam-vision) & DigiLocker
          </p>
        </div>
      </div>
    )
  }

  const navItems: Array<{ id: Tab; label: string; icon: typeof Home }> = [
    { id: 'home', label: t('nav_home'), icon: Home },
    { id: 'discover', label: t('nav_discover'), icon: Compass },
    { id: 'docs', label: t('nav_docs'), icon: FileText },
    { id: 'apps', label: t('nav_apps'), icon: FolderOpen },
    { id: 'profile', label: t('nav_profile'), icon: UserIcon },
  ]

  return (
    <BlurLoadingBox loading={isTranslating} label={t('translating')}>
      <div className="min-h-screen pb-24 md:flex md:pb-0">
        {/* Desktop Sidebar */}
        <aside className="hidden md:flex md:w-64 md:flex-col md:border-r md:border-slate-800 md:bg-slate-950/60 md:p-4">
          <div className="mb-8 flex items-center gap-2.5 px-2">
            <ShieldCheck className="h-7 w-7 text-sky-400" />
            <span className="text-xl font-bold">LokMitra</span>
          </div>
          <nav className="flex-1 space-y-1">
            {navItems.map((n) => {
              const Icon = n.icon
              const active = tab === n.id
              return (
                <button
                  key={n.id}
                  onClick={() => setTab(n.id)}
                  className={`flex w-full items-center gap-3 rounded-xl px-3 py-2.5 text-sm font-medium transition ${
                    active ? 'bg-orange-500/20 text-orange-300' : 'text-slate-300 hover:bg-slate-800/60'
                  }`}
                >
                  <Icon className="h-4 w-4" />
                  {n.label}
                </button>
              )
            })}
          </nav>
          <div className="mt-4 space-y-2 border-t border-slate-800 pt-4">
            <select
              value={langCode}
              onChange={(e) => setLangCode(e.target.value)}
              className="w-full rounded-lg border border-slate-700 bg-slate-900 px-2.5 py-2 text-xs text-slate-100"
            >
              {INDIC_LANGUAGES.map((l) => (
                <option key={l.code} value={l.code}>
                  {l.nativeName} · {l.englishName}
                </option>
              ))}
            </select>
            <button
              onClick={() => signOut(auth)}
              className="flex w-full items-center justify-center gap-2 rounded-lg border border-rose-500/30 py-2 text-xs text-rose-300 hover:bg-rose-500/10"
            >
              <LogOut className="h-3.5 w-3.5" />
              {t('sign_out')}
            </button>
          </div>
        </aside>

        {/* Main content */}
        <main className="mx-auto w-full max-w-4xl flex-1 p-4 md:p-8 space-y-5">
          {/* Mobile top header */}
          <header className="flex items-center justify-between md:hidden">
            <div className="flex items-center gap-2">
              <ShieldCheck className="h-6 w-6 text-sky-400" />
              <span className="text-lg font-bold">LokMitra</span>
            </div>
            <select
              value={langCode}
              onChange={(e) => setLangCode(e.target.value)}
              className="rounded-lg border border-slate-700 bg-slate-900 px-2 py-1 text-xs text-slate-100"
            >
              {INDIC_LANGUAGES.map((l) => (
                <option key={l.code} value={l.code}>
                  {l.nativeName}
                </option>
              ))}
            </select>
          </header>

          {tab === 'home' && (
            <div className="space-y-5">
              <div className="glass-card p-6">
                <p className="text-xs uppercase tracking-wider text-sky-300">{selectedDistrict}, {selectedState}</p>
                <h2 className="mt-1 text-2xl font-bold">
                  {t('home_greeting')}, {profile?.full_name || user.displayName || 'Citizen'}
                </h2>
                <p className="mt-1 text-sm text-slate-300">{t('tagline')}</p>
                <div className="mt-4 flex flex-wrap gap-2">
                  <Badge text={isDlConnected ? `DigiLocker ${t('docs_connected')}` : 'DigiLocker Ready'} tone={isDlConnected ? 'green' : 'blue'} />
                  <Badge text={`${docs.length} Docs`} tone="blue" />
                  <Badge text={`${schemes.length} Schemes`} tone="amber" />
                </div>
              </div>
              <div className="flex items-center justify-between">
                <h3 className="text-lg font-semibold">{t('discover_title')}</h3>
                <button onClick={() => setTab('discover')} className="text-xs text-sky-400 hover:underline">
                  See all →
                </button>
              </div>
              <div className="grid gap-4 sm:grid-cols-2">
                {schemesLoading ? (
                  <>
                    <ShimmerCard lines={2} />
                    <ShimmerCard lines={2} />
                  </>
                ) : (
                  schemes.slice(0, 4).map((s) => (
                    <div key={s.scheme_id} className="glass-card p-4 space-y-2">
                      <Badge text={s.jurisdiction === 'STATE' ? s.state_name || 'State' : 'Central Govt'} tone="blue" />
                      <h4 className="font-semibold">{s.name}</h4>
                      <p className="text-xs text-sky-300">{s.department}</p>
                      <p className="text-xs text-slate-300">{s.benefit_summary}</p>
                    </div>
                  ))
                )}
              </div>
            </div>
          )}

          {tab === 'discover' && (
            <div className="space-y-4">
              <div>
                <h2 className="text-2xl font-bold">{t('discover_title')}</h2>
                <p className="text-sm text-slate-400">{t('discover_subtitle')}</p>
              </div>
              <div className="glass-card grid gap-3 p-4 sm:grid-cols-3">
                <select
                  value={selectedState}
                  onChange={(e) => {
                    setSelectedState(e.target.value)
                    setSelectedDistrict(e.target.value)
                  }}
                  className="rounded-lg border border-slate-700 bg-slate-900 px-3 py-2 text-sm"
                >
                  {INDIA_STATES.map((st) => (
                    <option key={st} value={st}>{st}</option>
                  ))}
                </select>
                <input
                  value={search}
                  onChange={(e) => setSearch(e.target.value)}
                  placeholder={t('discover_search')}
                  className="rounded-lg border border-slate-700 bg-slate-900 px-3 py-2 text-sm sm:col-span-2"
                />
              </div>
              {schemesLoading ? (
                <div className="space-y-3"><ShimmerCard /><ShimmerCard /></div>
              ) : (
                <div className="space-y-3">
                  {filteredSchemes.map((s) => (
                    <div key={s.scheme_id} className="glass-card p-5 space-y-2">
                      <div className="flex flex-wrap items-center justify-between gap-2">
                        <Badge text={s.jurisdiction === 'STATE' ? s.state_name || 'State' : 'Central Govt'} tone="blue" />
                        <span className="text-[11px] text-slate-400">{s.district_scope}</span>
                      </div>
                      <h3 className="text-lg font-semibold">{s.name}</h3>
                      <p className="text-xs text-sky-300">{s.department}</p>
                      <p className="text-sm text-slate-200">{s.benefit_summary}</p>
                      <p className="text-xs text-slate-400">{s.eligibility_summary}</p>
                      <div className="flex flex-wrap gap-2 pt-2">
                        <button
                          onClick={() => {
                            setSelectedSchemeId(s.scheme_id)
                            setTab('apps')
                          }}
                          className="rounded-lg bg-sky-500/20 px-3 py-1.5 text-xs font-medium text-sky-300 hover:bg-sky-500/30"
                        >
                          {t('apps_check_title')}
                        </button>
                        {s.application_url && (
                          <a
                            href={s.application_url}
                            target="_blank"
                            rel="noreferrer"
                            className="inline-flex items-center gap-1 rounded-lg border border-slate-700 px-3 py-1.5 text-xs text-slate-200 hover:bg-slate-800"
                          >
                            {t('discover_official')} <ExternalLink className="h-3 w-3" />
                          </a>
                        )}
                      </div>
                    </div>
                  ))}
                </div>
              )}
            </div>
          )}

          {tab === 'docs' && (
            <div className="space-y-4">
              <div className="flex items-start justify-between">
                <div>
                  <h2 className="flex items-center gap-2 text-2xl font-bold">
                    <Lock className="h-5 w-5 text-sky-400" /> {t('docs_title')}
                  </h2>
                  <p className="text-sm text-slate-400">{t('docs_subtitle')}</p>
                </div>
              </div>

              {/* DigiLocker Card */}
              <div className="glass-card p-5 space-y-3">
                <div className="flex items-center justify-between">
                  <div className="flex items-center gap-2.5">
                    <ShieldCheck className="h-6 w-6 text-sky-400" />
                    <span className="font-semibold">DigiLocker / Aadhaar e-KYC</span>
                    {isDlConnected && <Badge text={t('docs_connected')} tone="green" />}
                  </div>
                  {dlSession && (
                    <button onClick={handleRefreshDigiLocker} className="rounded-lg p-2 text-sky-400 hover:bg-slate-800" title={t('docs_refresh')}>
                      <RefreshCw className={`h-4 w-4 ${docsLoading ? 'animate-spin' : ''}`} />
                    </button>
                  )}
                </div>
                {!isDlConnected && (
                  <>
                    <label className="flex items-start gap-2 text-xs text-slate-300">
                      <input type="checkbox" checked={consentGiven} onChange={(e) => setConsentGiven(e.target.checked)} className="mt-0.5" />
                      <span>{t('docs_consent')}</span>
                    </label>
                    <button onClick={handleConnectDigiLocker} className="rounded-xl bg-sky-500 px-4 py-2.5 text-sm font-semibold text-slate-950 hover:bg-sky-400">
                      {t('docs_connect_dl')}
                    </button>
                  </>
                )}
                {isDlConnected && (
                  <button onClick={handleConnectDigiLocker} className="text-xs text-sky-400 hover:underline">
                    {t('docs_reconnect')}
                  </button>
                )}
              </div>

              {/* Manual Upload Card */}
              <div className="glass-card p-5 space-y-3">
                <h3 className="font-semibold">{t('docs_upload_title')}</h3>
                <div className="flex flex-wrap gap-2">
                  {DOC_UPLOAD_TYPES.map(([key, label]) => (
                    <button
                      key={key}
                      onClick={() => setUploadDocType(key)}
                      className={`rounded-full border px-3 py-1 text-xs transition ${
                        uploadDocType === key ? 'border-orange-400 bg-orange-500/20 text-orange-200' : 'border-slate-700 text-slate-300'
                      }`}
                    >
                      {label}
                    </button>
                  ))}
                </div>
                <input
                  ref={fileRef}
                  type="file"
                  accept="application/pdf,image/jpeg,image/png"
                  className="hidden"
                  onChange={(e) => handleFileChange(e.target.files?.[0])}
                />
                <button
                  onClick={() => {
                    setReplaceDocId(null)
                    fileRef.current?.click()
                  }}
                  disabled={uploading}
                  className="inline-flex items-center gap-2 rounded-xl bg-sky-500 px-4 py-2.5 text-sm font-semibold text-slate-950 hover:bg-sky-400 disabled:opacity-50"
                >
                  <Upload className="h-4 w-4" />
                  {uploading ? 'Uploading & Extracting…' : t('docs_upload_btn')}
                </button>
              </div>

              {docsStatus && <div className="rounded-xl border border-emerald-500/30 bg-emerald-500/10 p-3 text-xs text-emerald-300">{docsStatus}</div>}
              {docsError && <div className="rounded-xl border border-rose-500/30 bg-rose-500/10 p-3 text-xs text-rose-300">{docsError}</div>}

              {docsLoading && docs.length === 0 ? (
                <div className="space-y-3"><ShimmerCard /><ShimmerCard /></div>
              ) : (
                <BlurLoadingBox loading={uploading}>
                  <div className="space-y-4">
                    {dlDocs.length > 0 && (
                      <div className="space-y-3">
                        <h3 className="font-semibold">{t('docs_issued_title')} ({dlDocs.length})</h3>
                        {dlDocs.map((d) => <DocCard key={d.id} doc={d} t={t} onDelete={handleDeleteDoc} />)}
                      </div>
                    )}
                    {manualDocs.length > 0 && (
                      <div className="space-y-3">
                        <h3 className="font-semibold">{t('docs_uploaded_title')} ({manualDocs.length})</h3>
                        {manualDocs.map((d) => (
                          <DocCard
                            key={d.id}
                            doc={d}
                            t={t}
                            onReplace={() => {
                              setReplaceDocId(d.id)
                              fileRef.current?.click()
                            }}
                            onDelete={handleDeleteDoc}
                          />
                        ))}
                      </div>
                    )}
                  </div>
                </BlurLoadingBox>
              )}
            </div>
          )}

          {tab === 'apps' && (
            <div className="space-y-4">
              <div className="flex items-center justify-between">
                <div>
                  <h2 className="text-2xl font-bold">{t('apps_title')}</h2>
                  <p className="text-sm text-slate-400">{t('apps_subtitle')}</p>
                </div>
                <button
                  onClick={() => {
                    loadSchemes()
                    if (selectedSchemeId) loadAssessment(selectedSchemeId)
                  }}
                  className="rounded-lg p-2 text-sky-400 hover:bg-slate-800"
                >
                  <RefreshCw className={`h-4 w-4 ${assessLoading ? 'animate-spin' : ''}`} />
                </button>
              </div>
              <div className="glass-card p-4 space-y-2">
                <h3 className="text-sm font-semibold">{t('apps_check_title')}</h3>
                <div className="flex flex-wrap gap-2">
                  {schemes.map((s) => (
                    <button
                      key={s.scheme_id}
                      onClick={() => setSelectedSchemeId(s.scheme_id)}
                      className={`rounded-full border px-3 py-1.5 text-xs transition ${
                        selectedSchemeId === s.scheme_id ? 'border-orange-400 bg-orange-500/20 text-orange-200' : 'border-slate-700 text-slate-300'
                      }`}
                    >
                      {s.name}
                    </button>
                  ))}
                </div>
              </div>

              {!readiness && assessLoading ? (
                <div className="space-y-3"><ShimmerCard lines={2} /><ShimmerCard lines={4} /></div>
              ) : (
                <BlurLoadingBox loading={assessLoading} label={t('translating')}>
                  <div className="space-y-4">
                    {readiness && (
                      <div className="glass-card p-5 space-y-3">
                        <div className="flex items-center justify-between">
                          <h3 className="font-semibold">{t('apps_readiness_title')}</h3>
                          <Badge text={readiness.is_ready_for_application ? t('apps_ready') : t('apps_pending')} tone={readiness.is_ready_for_application ? 'green' : 'amber'} />
                        </div>
                        <div className="h-2 w-full overflow-hidden rounded-full bg-slate-800">
                          <div
                            className="h-full bg-sky-400 transition-all"
                            style={{ width: `${Math.min(100, (readiness.verified_documents / Math.max(1, readiness.required_documents)) * 100)}%` }}
                          />
                        </div>
                        <p className="text-xs text-slate-300">
                          {readiness.verified_documents} / {readiness.required_documents} verified
                        </p>
                      </div>
                    )}

                    {checklist && (
                      <div className="glass-card p-5 space-y-3">
                        <h3 className="font-semibold">{t('apps_checklist_title')}</h3>
                        <div className="space-y-2">
                          {checklist.items.map((item) => {
                            const isVerified = item.status === 'verified'
                            const isUserVer = item.status === 'manual_review' && item.source === 'manual_upload'
                            const isErr = item.status === 'needs_correction' || item.status === 'rejected'
                            return (
                              <button
                                key={item.document_type}
                                onClick={() => {
                                  setUploadDocType(item.document_type)
                                  setTab('docs')
                                }}
                                className="flex w-full items-start gap-3 rounded-xl border border-slate-700/60 bg-slate-900/50 p-3 text-left hover:bg-slate-800/60"
                              >
                                {isVerified ? (
                                  <CheckCircle2 className="mt-0.5 h-5 w-5 shrink-0 text-emerald-400" />
                                ) : isUserVer ? (
                                  <CheckCircle2 className="mt-0.5 h-5 w-5 shrink-0 text-sky-400" />
                                ) : isErr ? (
                                  <AlertCircle className="mt-0.5 h-5 w-5 shrink-0 text-rose-400" />
                                ) : item.status === 'manual_review' ? (
                                  <Clock className="mt-0.5 h-5 w-5 shrink-0 text-amber-400" />
                                ) : (
                                  <Circle className="mt-0.5 h-5 w-5 shrink-0 text-slate-500" />
                                )}
                                <div className="flex-1 space-y-0.5">
                                  <div className="flex items-center justify-between gap-2">
                                    <span className="text-sm font-medium">{item.display_name}</span>
                                    <Badge
                                      text={
                                        isVerified && item.source === 'digilocker'
                                          ? t('docs_verified_dl')
                                          : isUserVer
                                          ? t('docs_verified_user')
                                          : isErr
                                          ? 'Needs Correction'
                                          : 'Upload'
                                      }
                                      tone={isVerified ? 'green' : isUserVer ? 'blue' : isErr ? 'red' : 'amber'}
                                    />
                                  </div>
                                  <p className="text-[11px] text-slate-400">
                                    {item.mandatory ? t('apps_mandatory') : t('apps_optional')} · {item.digilocker_supported ? 'DigiLocker / Upload' : 'Manual Upload'}
                                  </p>
                                  {isErr && item.validation_errors && item.validation_errors.length > 0 && (
                                    <p className="text-[11px] text-rose-300">{item.validation_errors.join(' ')}</p>
                                  )}
                                  {!isVerified && !isUserVer && !isErr && (
                                    <p className="text-[11px] text-sky-400">{t('apps_upload_missing')}</p>
                                  )}
                                </div>
                              </button>
                            )
                          })}
                        </div>
                      </div>
                    )}

                    {report && (
                      <div className="glass-card p-5 space-y-3">
                        <div className="flex items-center justify-between">
                          <div>
                            <h3 className="font-semibold">{t('apps_report_title')}</h3>
                            <p className="text-xs text-slate-400">{report.scheme_name}</p>
                          </div>
                          <Badge
                            text={report.outcome.replace(/_/g, ' ')}
                            tone={report.outcome === 'eligible' ? 'green' : report.outcome === 'ineligible' ? 'red' : 'amber'}
                          />
                        </div>
                        <div className="space-y-2">
                          {report.criteria.map((c) => (
                            <div key={c.criterion_id} className="rounded-xl border border-slate-700/60 bg-slate-900/50 p-3 space-y-1">
                              <div className="flex items-center justify-between gap-2">
                                <span className="text-xs font-semibold">{c.requirement}</span>
                                <Badge
                                  text={c.result.replace(/_/g, ' ')}
                                  tone={c.result === 'satisfied' ? 'green' : c.result === 'not_satisfied' ? 'red' : 'amber'}
                                />
                              </div>
                              <p className="text-[11px] text-slate-400">{c.explanation}</p>
                            </div>
                          ))}
                        </div>
                        <p className="text-[11px] text-slate-400">{t('apps_disclaimer')}</p>
                      </div>
                    )}
                  </div>
                </BlurLoadingBox>
              )}
            </div>
          )}

          {tab === 'profile' && (
            <div className="space-y-4">
              <h2 className="text-2xl font-bold">{t('profile_title')}</h2>
              <div className="glass-card p-5 space-y-4">
                <div className="flex items-center gap-3">
                  <div className="flex h-12 w-12 items-center justify-center rounded-full bg-sky-500/20 text-lg font-bold text-sky-300">
                    {(profile?.full_name || user.displayName || 'LM').slice(0, 2).toUpperCase()}
                  </div>
                  <div>
                    <h3 className="font-semibold">{profile?.full_name || user.displayName}</h3>
                    <p className="text-xs text-slate-400">{user.email}</p>
                  </div>
                </div>
                <div className="space-y-2 border-t border-slate-800 pt-3 text-sm">
                  <h4 className="text-xs font-semibold uppercase tracking-wide text-slate-400">{t('profile_details')}</h4>
                  <ProfileRow label={t('profile_age_dob')} value={profile?.date_of_birth ? `${profile.age ?? ''} yrs · ${profile.date_of_birth}` : t('profile_not_set')} />
                  <ProfileRow label={t('profile_gender')} value={profile?.gender || t('profile_not_set')} />
                  <ProfileRow label={t('profile_father')} value={profile?.father_name || t('profile_not_set')} />
                  <ProfileRow label={t('profile_state')} value={profile?.domicile_state || selectedState} />
                  <ProfileRow label={t('profile_employment')} value={EMPLOYMENT_OPTIONS.find(([k]) => k === profile?.employment_status)?.[1] || t('profile_not_set')} />
                </div>
                <button
                  onClick={() => {
                    setProfileDraft(profile || { domicile_state: selectedState, district: selectedDistrict })
                    setProfileEditing(!profileEditing)
                  }}
                  className="rounded-xl border border-slate-700 px-4 py-2 text-xs font-medium hover:bg-slate-800"
                >
                  {t('profile_edit')}
                </button>
                {profileEditing && (
                  <div className="grid gap-3 border-t border-slate-800 pt-4 sm:grid-cols-2">
                    <input value={profileDraft.full_name || ''} onChange={(e) => setProfileDraft({ ...profileDraft, full_name: e.target.value })} placeholder="Full Name" className="rounded-lg border border-slate-700 bg-slate-900 px-3 py-2 text-sm" />
                    <input value={profileDraft.date_of_birth || ''} onChange={(e) => setProfileDraft({ ...profileDraft, date_of_birth: e.target.value })} placeholder="DOB (DD-MM-YYYY)" className="rounded-lg border border-slate-700 bg-slate-900 px-3 py-2 text-sm" />
                    <input value={profileDraft.father_name || ''} onChange={(e) => setProfileDraft({ ...profileDraft, father_name: e.target.value })} placeholder="Father's Name" className="rounded-lg border border-slate-700 bg-slate-900 px-3 py-2 text-sm" />
                    <select value={profileDraft.gender || ''} onChange={(e) => setProfileDraft({ ...profileDraft, gender: e.target.value })} className="rounded-lg border border-slate-700 bg-slate-900 px-3 py-2 text-sm">
                      <option value="">Select Gender</option>
                      <option value="Male">Male</option>
                      <option value="Female">Female</option>
                      <option value="Other">Other</option>
                    </select>
                    <select value={profileDraft.domicile_state || selectedState} onChange={(e) => setProfileDraft({ ...profileDraft, domicile_state: e.target.value })} className="rounded-lg border border-slate-700 bg-slate-900 px-3 py-2 text-sm">
                      {INDIA_STATES.map((st) => <option key={st} value={st}>{st}</option>)}
                    </select>
                    <select value={profileDraft.employment_status || ''} onChange={(e) => setProfileDraft({ ...profileDraft, employment_status: e.target.value })} className="rounded-lg border border-slate-700 bg-slate-900 px-3 py-2 text-sm">
                      <option value="">Select Employment Status</option>
                      {EMPLOYMENT_OPTIONS.map(([k, l]) => <option key={k} value={k}>{l}</option>)}
                    </select>
                    <button onClick={handleSaveProfile} className="rounded-xl bg-sky-500 px-4 py-2 text-sm font-semibold text-slate-950 sm:col-span-2">
                      {t('profile_save')}
                    </button>
                  </div>
                )}
              </div>

              <div className="glass-card p-5 space-y-2">
                <div className="flex items-center justify-between">
                  <span className="font-semibold">DigiLocker / Aadhaar e-KYC</span>
                  {isDlConnected && <Badge text={t('docs_connected')} tone="green" />}
                </div>
                <button onClick={() => setTab('docs')} className="rounded-xl bg-sky-500/20 px-4 py-2 text-xs font-medium text-sky-300 hover:bg-sky-500/30">
                  {isDlConnected ? 'Open Docs Vault' : t('docs_connect_dl')}
                </button>
              </div>

              <div className="glass-card p-5 space-y-2">
                <h3 className="font-semibold">{t('profile_language')}</h3>
                <p className="text-xs text-sky-400">{t('profile_sarvam_note')}</p>
                <div className="grid grid-cols-2 gap-2 pt-2 sm:grid-cols-3">
                  {INDIC_LANGUAGES.map((l) => (
                    <button
                      key={l.code}
                      onClick={() => setLangCode(l.code)}
                      className={`rounded-lg border px-2.5 py-2 text-left text-xs transition ${
                        langCode === l.code ? 'border-orange-400 bg-orange-500/20 text-orange-200' : 'border-slate-700 text-slate-300 hover:bg-slate-800'
                      }`}
                    >
                      <div className="font-medium">{l.nativeName}</div>
                      <div className="text-[10px] opacity-75">{l.englishName}</div>
                    </button>
                  ))}
                </div>
              </div>

              <button
                onClick={() => signOut(auth)}
                className="flex w-full items-center justify-center gap-2 rounded-xl border border-rose-500/40 py-3 text-sm text-rose-300 md:hidden"
              >
                <LogOut className="h-4 w-4" /> {t('sign_out')}
              </button>
            </div>
          )}
        </main>

        {/* Mobile bottom 5-tab bar */}
        <nav className="fixed inset-x-0 bottom-0 z-20 flex justify-around border-t border-slate-800 bg-slate-950/90 px-2 py-2 backdrop-blur md:hidden">
          {navItems.map((n) => {
            const Icon = n.icon
            const active = tab === n.id
            return (
              <button
                key={n.id}
                onClick={() => setTab(n.id)}
                className={`flex flex-col items-center gap-0.5 rounded-xl px-3 py-1 text-[11px] ${
                  active ? 'text-orange-300' : 'text-slate-400'
                }`}
              >
                <Icon className="h-5 w-5" />
                <span className="max-w-[64px] truncate">{n.label}</span>
              </button>
            )
          })}
        </nav>
      </div>
    </BlurLoadingBox>
  )
}

function ProfileRow({ label, value }: { label: string; value: string }) {
  return (
    <div className="flex items-center justify-between gap-4 py-0.5">
      <span className="text-slate-400">{label}</span>
      <span className="font-medium text-slate-100 text-right">{value}</span>
    </div>
  )
}

function DocCard({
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
  const isErr = doc.status === 'needs_correction' || doc.status === 'rejected'
  const actionableErrors = (doc.validation_errors || []).filter((m) => m && !m.startsWith('Extracted via '))
  const entries = Object.entries(doc.extracted_data || {}).filter(([, v]) => v !== null && v !== undefined && String(v).trim() !== '')

  return (
    <div className="glass-card p-4 space-y-3">
      <div className="flex items-start justify-between gap-2">
        <div>
          <h4 className="font-semibold capitalize">{doc.document_type.replace(/_/g, ' ')}</h4>
          <p className="text-xs text-slate-400">{doc.original_filename || doc.issuer_name || 'DigiLocker Issuer'}</p>
        </div>
        <Badge
          text={isDl ? t('docs_verified_dl') : isErr ? 'Needs Correction' : t('docs_verified_user')}
          tone={isDl ? 'green' : isErr ? 'red' : 'blue'}
        />
      </div>
      {(isErr || actionableErrors.length > 0) && (
        <div className="rounded-xl border border-rose-500/30 bg-rose-500/10 p-3 text-xs text-rose-200 space-y-1">
          <div className="font-semibold">{t('docs_correction')}</div>
          {actionableErrors.map((e, i) => <div key={i}>{e}</div>)}
          <div className="opacity-80">{t('docs_correction_hint')}</div>
        </div>
      )}
      {entries.length > 0 && (
        <div className="rounded-xl bg-slate-900/60 p-3 space-y-1 text-xs">
          {entries.map(([k, v]) => {
            const s = String(v)
            const kl = k.toLowerCase()
            const display = kl.includes('aadhaar')
              ? maskId(s, 4, true)
              : kl.includes('pan') || kl.includes('cert') || kl.includes('dl_number') || kl.includes('account')
              ? maskId(s, 4)
              : kl.includes('income')
              ? `₹${s}`
              : s
            return (
              <div key={k} className="flex items-center justify-between gap-4">
                <span className="capitalize text-slate-400">{k.replace(/_/g, ' ')}</span>
                <span className="font-medium text-right">{display}</span>
              </div>
            )
          })}
          {!isDl && <p className="pt-1 text-[11px] text-sky-400">Extracted with Sarvam Document AI (sarvam-vision)</p>}
        </div>
      )}
      <div className="flex items-center justify-end gap-2">
        {onReplace && (
          <button onClick={onReplace} className="rounded-lg px-3 py-1 text-xs font-medium text-sky-400 hover:bg-slate-800">
            {t('docs_replace')}
          </button>
        )}
        <button onClick={() => onDelete(doc.id)} className="rounded-lg p-1.5 text-rose-400 hover:bg-slate-800">
          <Trash2 className="h-4 w-4" />
        </button>
      </div>
    </div>
  )
}
