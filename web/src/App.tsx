import { useEffect, useMemo, useRef, useState } from 'react'
import { onAuthStateChanged, signInWithPopup, signOut, type User } from 'firebase/auth'
import {
  AlertCircle,
  Bookmark,
  Camera,
  CheckCircle2,
  ChevronDown,
  ChevronRight,
  Circle,
  Cloud,
  Compass,
  Edit3,
  Globe,
  Monitor,
  Moon,
  Sun,
  ExternalLink,
  FileText,
  FolderOpen,
  Home,
  Hourglass,
  Lock,
  LogOut,
  Mic,
  RefreshCw,
  Search,
  ShieldCheck,
  Sparkles,
  AudioLines,
  Upload,
  User as UserIcon,
} from 'lucide-react'
import { auth, googleProvider } from './lib/firebase'
import {
  api,
  type BenefitApplication,
  type CitizenProfile,
  type DigiLockerSession,
  type EligibilityReport,
  type SchemeChecklist,
  type SchemeReadiness,
  type SchemeSummary,
  type UserDocument,
} from './lib/api'
import { BASE_UI_STRINGS, INDIC_LANGUAGES } from './lib/languages'
import { useSarvamScriptText } from './lib/useSarvamScriptText'
import { BlurLoadingBox, ShimmerScreenSkeleton } from './components/BlurLoader'
import { DigiLockerLogo, GoogleLogo, LokMitraBannerLogo } from './components/BrandIcons'
import {
  FilterChip,
  LanguagePickerModal,
  LanguageSelectorPill,
  ModalSheet,
  StateDistrictDropdownPair,
  StatusBadge,
  type BadgeTone,
} from './components/UiPrimitives'
import { DocCard } from './components/DocCard'
import { DictateMicButton } from './components/DictateMicButton'
import { VaultAuthGate } from './components/VaultAuthGate'
import { SchemeExplainerPlayer } from './components/SchemeExplainerPlayer'
import { VoiceAssistantOverlay } from './components/VoiceAssistantOverlay'

type Tab = 'home' | 'discover' | 'docs' | 'apps' | 'profile'
type ThemePreference = 'system' | 'light' | 'dark'

const DOC_UPLOAD_OPTIONS: Array<[string, string, string]> = [
  // Identity & KYC
  ['aadhaar', 'doc_aadhaar', 'doc_cat_identity'],
  ['pan', 'doc_pan', 'doc_cat_identity'],
  ['driving_licence', 'doc_dl', 'doc_cat_identity'],
  ['voter_id', 'doc_voter_id', 'doc_cat_identity'],
  ['passport', 'doc_passport', 'doc_cat_identity'],
  // Government Certificates
  ['income_certificate', 'doc_income', 'doc_cat_certificates'],
  ['caste_certificate', 'doc_caste', 'doc_cat_certificates'],
  ['domicile_certificate', 'doc_domicile', 'doc_cat_certificates'],
  ['birth_certificate', 'doc_birth', 'doc_cat_certificates'],
  ['disability_certificate', 'doc_disability', 'doc_cat_certificates'],
  ['marriage_certificate', 'doc_marriage', 'doc_cat_certificates'],
  // Education
  ['academic_marksheet', 'doc_marksheet', 'doc_cat_education'],
  ['enrollment_proof', 'doc_enrollment', 'doc_cat_education'],
  // Financial & Land
  ['bank_proof', 'doc_bank', 'doc_cat_financial'],
  ['land_record', 'doc_land', 'doc_cat_financial'],
  ['ration_card', 'doc_ration', 'doc_cat_financial'],
  // Health & Welfare
  ['health_card', 'doc_health_card', 'doc_cat_welfare'],
  ['bpl_card', 'doc_bpl', 'doc_cat_welfare'],
  ['other_document', 'doc_other', 'doc_cat_welfare'],
]

const EMPLOYMENT_OPTIONS: Array<[string, string]> = [
  ['student', 'emp_student'],
  ['employed', 'emp_employed'],
  ['self_employed', 'emp_self_employed'],
  ['unemployed', 'emp_unemployed'],
  ['farmer', 'emp_farmer'],
  ['homemaker', 'emp_homemaker'],
  ['retired', 'emp_retired'],
]

const GENDER_OPTIONS: Array<[string, string]> = [
  ['Male', 'gender_male'],
  ['Female', 'gender_female'],
  ['Other', 'gender_other'],
]

function normalizeCategory(raw: string): string {
  const c = (raw || '').toLowerCase()
  if (c.includes('agri') || c.includes('farm')) return 'agriculture'
  if (c.includes('health') || c.includes('med')) return 'healthcare'
  if (c.includes('edu') || c.includes('scholar')) return 'education'
  if (c.includes('hous')) return 'housing'
  if (c.includes('women') || c.includes('child') || c.includes('matern')) return 'women'
  if (c.includes('social') || c.includes('pension') || c.includes('secur') || c.includes('welfare')) return 'social'
  return c
}

function useResolvedTheme(pref: ThemePreference): boolean {
  const [sysDark, setSysDark] = useState(() =>
    typeof window !== 'undefined' && window.matchMedia
      ? window.matchMedia('(prefers-color-scheme: dark)').matches
      : true,
  )

  useEffect(() => {
    if (typeof window === 'undefined' || !window.matchMedia) return
    const mq = window.matchMedia('(prefers-color-scheme: dark)')
    const onChange = (e: MediaQueryListEvent) => setSysDark(e.matches)
    mq.addEventListener('change', onChange)
    return () => mq.removeEventListener('change', onChange)
  }, [])

  const isDark = pref === 'dark' || (pref === 'system' && sysDark)

  useEffect(() => {
    document.documentElement.setAttribute('data-theme', isDark ? 'dark' : 'light')
    const meta = document.querySelector('meta[name="theme-color"]')
    if (meta) meta.setAttribute('content', isDark ? '#060C1A' : '#EEF4FF')
  }, [isDark])

  return isDark
}

function formatCitizenGreetingName(raw: string): string {
  const clean = (raw || '').trim()
  if (!clean) return 'Citizen'
  const beforeAt = clean.split('@')[0]
  if (clean.includes(' ') && beforeAt === clean) return clean
  const stripped = beforeAt.replace(/[._-]+/g, ' ').replace(/\d+$/g, '').trim()
  if (!stripped) return beforeAt
  return stripped
    .split(/\s+/)
    .map((p) => p.charAt(0).toUpperCase() + p.slice(1).toLowerCase())
    .join(' ')
}

function greetingKey(): string {
  const h = new Date().getHours()
  if (h >= 4 && h <= 11) return 'greeting_morning'
  if (h >= 12 && h <= 16) return 'greeting_afternoon'
  return 'greeting_evening'
}

export default function App() {
  const [user, setUser] = useState<User | null>(null)
  const [authReady, setAuthReady] = useState(false)
  const [authError, setAuthError] = useState<string | null>(null)
  const [isSigningIn, setIsSigningIn] = useState(false)

  const [themePref, setThemePref] = useState<ThemePreference>(() => {
    const saved = localStorage.getItem('lm_theme')
    return saved === 'light' || saved === 'dark' || saved === 'system' ? saved : 'dark'
  })
  const isDark = useResolvedTheme(themePref)

  const [tab, setTab] = useState<Tab>('home')
  const [langCode, setLangCode] = useState<string>(() => localStorage.getItem('lm_lang') || 'en')
  const [uiStrings, setUiStrings] = useState<Record<string, string>>(BASE_UI_STRINGS)
  const [isTranslating, setIsTranslating] = useState(false)

  const [selectedState, setSelectedState] = useState<string>(() => localStorage.getItem('lm_state') || 'Puducherry')
  const [selectedDistrict, setSelectedDistrict] = useState<string>(() => localStorage.getItem('lm_district') || 'Puducherry')
  const [showLangSheet, setShowLangSheet] = useState(false)
  const [showLocationSheet, setShowLocationSheet] = useState(false)
  const [locDraftState, setLocDraftState] = useState(selectedState)
  const [locDraftDistrict, setLocDraftDistrict] = useState(selectedDistrict)

  const [search, setSearch] = useState('')
  const [homeCategory, setHomeCategory] = useState<string | null>(null)
  const [discoverJurisdiction, setDiscoverJurisdiction] = useState<'ALL' | 'CENTRAL' | 'STATE'>('ALL')
  const [discoverCategory, setDiscoverCategory] = useState<string | null>(null)
  const [schemes, setSchemes] = useState<SchemeSummary[]>([])
  const [schemesLoading, setSchemesLoading] = useState(false)
  const [activeSchemeDetail, setActiveSchemeDetail] = useState<SchemeSummary | null>(null)
  const [bookmarkedIds, setBookmarkedIds] = useState<string[]>(() => {
    try {
      return JSON.parse(localStorage.getItem('lm_bookmarks') || '[]')
    } catch {
      return []
    }
  })

  const [profile, setProfile] = useState<CitizenProfile | null>(null)
  const [showEditProfile, setShowEditProfile] = useState(false)
  const [profileDraft, setProfileDraft] = useState<Partial<CitizenProfile>>({})
  const [savingProfile, setSavingProfile] = useState(false)
  const [uploadingPhoto, setUploadingPhoto] = useState(false)
  const [photoNotice, setPhotoNotice] = useState<string | null>(null)
  const photoInputRef = useRef<HTMLInputElement | null>(null)

  const [dlSession, setDlSession] = useState<DigiLockerSession | null>(null)
  const [consentGiven, setConsentGiven] = useState(false)
  const [vaultUnlocked, setVaultUnlocked] = useState(false)
  const [voiceLaunch, setVoiceLaunch] = useState<{
    open: boolean
    mode: 'chat' | 'call'
    prompt: string | null
  }>({ open: false, mode: 'chat', prompt: null })
  const openSaarthi = (mode: 'chat' | 'call' = 'chat', prompt: string | null = null) =>
    setVoiceLaunch({ open: true, mode, prompt })
  const [docs, setDocs] = useState<UserDocument[]>([])
  const [docsLoading, setDocsLoading] = useState(false)
  const [uploadDocType, setUploadDocType] = useState<string>('income_certificate')
  const [showDocTypeModal, setShowDocTypeModal] = useState(false)
  const [docTypeSearch, setDocTypeSearch] = useState('')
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
  const [savedApps, setSavedApps] = useState<BenefitApplication[]>([])
  const [appBusy, setAppBusy] = useState(false)
  const [appMsg, setAppMsg] = useState<string | null>(null)

  const t = (key: string) => uiStrings[key] || BASE_UI_STRINGS[key] || key

  useEffect(() => {
    localStorage.setItem('lm_theme', themePref)
  }, [themePref])

  useEffect(() => {
    localStorage.setItem('lm_bookmarks', JSON.stringify(bookmarkedIds))
  }, [bookmarkedIds])

  // Persist Docs Vault OTP unlock for the active browser session (survives tab switches
  // and reloads; clears automatically on browser close, explicit Lock, or Log Out).
  useEffect(() => {
    if (!user) {
      setVaultUnlocked(false)
      return
    }
    try {
      setVaultUnlocked(sessionStorage.getItem('lm_vault_unlocked_uid') === user.uid)
    } catch {
      /* ignore storage errors */
    }
  }, [user?.uid])

  const handleLockVault = () => {
    setVaultUnlocked(false)
    try {
      sessionStorage.removeItem('lm_vault_unlocked_uid')
    } catch {
      /* ignore */
    }
  }

  const handleSignOut = () => {
    try {
      sessionStorage.removeItem('lm_vault_unlocked_uid')
    } catch {
      /* ignore */
    }
    setVaultUnlocked(false)
    signOut(auth)
  }

  useEffect(() => {
    return onAuthStateChanged(auth, (u) => {
      setUser(u)
      setAuthReady(true)
    })
  }, [])

  // Sarvam Translate UI strings (23 Indic languages) with persistent localStorage cache
  useEffect(() => {
    localStorage.setItem('lm_lang', langCode)
    if (langCode === 'en') {
      setUiStrings(BASE_UI_STRINGS)
      setIsTranslating(false)
      return
    }
    const permKey = `lm_ui_perm_${langCode}`
    const srcKey = `lm_ui_src_${langCode}`
    let cachedMap: Record<string, string> = {}
    let cachedSrc: Record<string, string> = {}
    try {
      cachedMap = JSON.parse(localStorage.getItem(permKey) || '{}')
      cachedSrc = JSON.parse(localStorage.getItem(srcKey) || '{}')
    } catch {
      cachedMap = {}
      cachedSrc = {}
    }

    // Seed immediately from cache (0ms flicker-free load)
    if (Object.keys(cachedMap).length > 0) {
      setUiStrings({ ...BASE_UI_STRINGS, ...cachedMap })
    }

    // Delta-only caching: send ONLY missing or changed English strings to minimize Sarvam API cost!
    const deltaStrings: Record<string, string> = {}
    const saarthiPinKey = `lm_saarthi_pin_v1_${langCode}`
    const needSaarthiPin = !localStorage.getItem(saarthiPinKey)
    for (const [k, v] of Object.entries(BASE_UI_STRINGS)) {
      const forceSaarthi = needSaarthiPin && k.startsWith('saarthi_')
      if (forceSaarthi || !cachedMap[k] || cachedSrc[k] !== v) {
        deltaStrings[k] = v
      }
    }
    if (Object.keys(deltaStrings).length === 0) {
      setIsTranslating(false)
      return
    }

    setIsTranslating(Object.keys(cachedMap).length === 0)
    const bcp47Map: Record<string, string> = { or: 'od-IN' }
    const targetBcp47 = bcp47Map[langCode] || `${langCode}-IN`
    api
      .translateUiStrings(targetBcp47, deltaStrings)
      .then((res) => {
        const mergedMap = { ...cachedMap, ...(res.strings || {}) }
        const mergedSrc = { ...cachedSrc, ...deltaStrings }
        setUiStrings({ ...BASE_UI_STRINGS, ...mergedMap })
        try {
          localStorage.setItem(permKey, JSON.stringify(mergedMap))
          localStorage.setItem(srcKey, JSON.stringify(mergedSrc))
          localStorage.setItem(saarthiPinKey, '1')
        } catch {
          /* ignore */
        }
      })
      .catch(() => {
        if (Object.keys(cachedMap).length === 0) setUiStrings(BASE_UI_STRINGS)
      })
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
      const params = new URLSearchParams(window.location.search)
      if (window.location.pathname.includes('digilocker/callback') || params.has('session_id')) {
        setTab('docs')
        const pendingId = localStorage.getItem('lm_pending_dl_session')
        if (pendingId) {
          api
            .getDigiLockerSessionStatus(pendingId)
            .then(async (st) => {
              setDlSession(st)
              if (st.status === 'succeeded') {
                await api.retrieveDigiLockerDocs(pendingId)
                localStorage.removeItem('lm_pending_dl_session')
                await loadUserWorkspace()
              }
            })
            .catch(() => {})
        }
      }
    } else {
      setProfile(null)
      setDocs([])
      setDlSession(null)
    }
  }, [user])

  const loadApplications = async () => {
    if (!user) return
    try {
      const list = await api.listApplications(langCode)
      setSavedApps(list)
    } catch {
      /* ignore */
    }
  }

  useEffect(() => {
    if (user && tab === 'apps') {
      loadApplications()
    }
  }, [user, tab, langCode])

  const handleStartOrResumeApp = async (schemeId: string) => {
    setAppBusy(true)
    setAppMsg(null)
    try {
      const app = await api.startOrResumeApplication(schemeId)
      setSavedApps((prev) => [app, ...prev.filter((a) => a.id !== app.id)])
      setAppMsg(app.resumed ? t('apps_resumed_msg') : t('apps_started_msg'))
    } finally {
      setAppBusy(false)
    }
  }

  const handleUpdateAppStatus = async (id: string, nextStatus: string) => {
    setAppBusy(true)
    setAppMsg(null)
    try {
      const updated = await api.updateApplication(id, { status: nextStatus })
      setSavedApps((prev) => prev.map((a) => (a.id === updated.id ? updated : a)))
      setAppMsg(nextStatus === 'submitted' ? t('apps_submitted_msg') : t('apps_withdrawn_msg'))
    } finally {
      setAppBusy(false)
    }
  }

  const handleDeleteApp = async (id: string) => {
    setAppBusy(true)
    try {
      await api.deleteApplication(id)
      setSavedApps((prev) => prev.filter((a) => a.id !== id))
    } finally {
      setAppBusy(false)
    }
  }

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

  const toggleBookmark = (id: string) => {
    setBookmarkedIds((prev) => (prev.includes(id) ? prev.filter((x) => x !== id) : [...prev, id]))
  }

  const homeSchemes = useMemo(() => {
    if (!homeCategory) return schemes.slice(0, 6)
    return schemes.filter((s) => normalizeCategory(s.category) === homeCategory).slice(0, 6)
  }, [schemes, homeCategory])

  const discoverByCategoryAndSearch = useMemo(() => {
    const q = search.trim().toLowerCase()
    return schemes.filter((s) => {
      if (discoverCategory && normalizeCategory(s.category) !== discoverCategory) return false
      if (!q) return true
      return (
        s.name.toLowerCase().includes(q) ||
        s.department.toLowerCase().includes(q) ||
        s.benefit_summary.toLowerCase().includes(q) ||
        s.eligibility_summary.toLowerCase().includes(q)
      )
    })
  }, [schemes, search, discoverCategory])

  const centralCount = useMemo(
    () => discoverByCategoryAndSearch.filter((s) => (s.jurisdiction || '').toUpperCase() !== 'STATE').length,
    [discoverByCategoryAndSearch],
  )
  const stateCount = useMemo(
    () => discoverByCategoryAndSearch.filter((s) => (s.jurisdiction || '').toUpperCase() === 'STATE').length,
    [discoverByCategoryAndSearch],
  )

  const discoverSchemes = useMemo(() => {
    return discoverByCategoryAndSearch.filter((s) => {
      const isState = (s.jurisdiction || '').toUpperCase() === 'STATE'
      if (discoverJurisdiction === 'CENTRAL' && isState) return false
      if (discoverJurisdiction === 'STATE' && !isState) return false
      return true
    })
  }, [discoverByCategoryAndSearch, discoverJurisdiction])

  const handleGoogleSignIn = async () => {
    setAuthError(null)
    setIsSigningIn(true)
    try {
      await signInWithPopup(auth, googleProvider)
    } catch (err) {
      setAuthError(err instanceof Error ? err.message : 'Google Sign-In failed')
    } finally {
      setIsSigningIn(false)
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
        setDocsStatus('Complete verification inside DigiLocker, then click Refresh Docs.')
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

  const resizeAvatarToDataUrl = (file: File): Promise<string> =>
    new Promise((resolve, reject) => {
      const reader = new FileReader()
      reader.onerror = () => reject(new Error('Could not read image file.'))
      reader.onload = () => {
        const img = new Image()
        img.onerror = () => reject(new Error('Unsupported image format.'))
        img.onload = () => {
          const size = 256
          const canvas = document.createElement('canvas')
          canvas.width = size
          canvas.height = size
          const ctx = canvas.getContext('2d')
          if (!ctx) return reject(new Error('Canvas unavailable.'))
          const minSide = Math.min(img.width, img.height)
          const sx = (img.width - minSide) / 2
          const sy = (img.height - minSide) / 2
          ctx.drawImage(img, sx, sy, minSide, minSide, 0, 0, size, size)
          resolve(canvas.toDataURL('image/jpeg', 0.84))
        }
        img.src = String(reader.result || '')
      }
      reader.readAsDataURL(file)
    })

  const handleProfilePhotoSelected = async (file: File | undefined | null) => {
    if (!file) return
    if (!['image/jpeg', 'image/png', 'image/webp'].includes(file.type)) {
      setPhotoNotice('Please choose a JPEG, PNG, or WebP photo.')
      return
    }
    setUploadingPhoto(true)
    setPhotoNotice(null)
    try {
      const dataUrl = await resizeAvatarToDataUrl(file)
      const updated = await api.updateProfile({ photo_data_url: dataUrl })
      setProfile(updated)
      setPhotoNotice('Profile photo updated!')
      window.setTimeout(() => setPhotoNotice(null), 2600)
    } catch (err) {
      setPhotoNotice(err instanceof Error ? err.message : 'Could not update photo.')
    } finally {
      setUploadingPhoto(false)
      if (photoInputRef.current) photoInputRef.current.value = ''
    }
  }

  const handleRemoveProfilePhoto = async () => {
    setUploadingPhoto(true)
    setPhotoNotice(null)
    try {
      const updated = await api.updateProfile({ photo_data_url: '' })
      setProfile(updated)
      setPhotoNotice('Profile photo removed.')
      window.setTimeout(() => setPhotoNotice(null), 2400)
    } catch (err) {
      setPhotoNotice(err instanceof Error ? err.message : 'Could not remove photo.')
    } finally {
      setUploadingPhoto(false)
    }
  }

  const handleSaveProfile = async () => {
    setSavingProfile(true)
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
      setShowEditProfile(false)
    } catch (err) {
      setDocsError(err instanceof Error ? err.message : 'Could not save profile.')
    } finally {
      setSavingProfile(false)
    }
  }

  const dlDocs = docs.filter((d) => d.source === 'digilocker')
  const manualDocs = docs.filter((d) => d.source !== 'digilocker')
  const isDlConnected = dlSession?.status === 'succeeded'
  const displayName = formatCitizenGreetingName(profile?.full_name || user?.displayName || 'Citizen')

  // Mirror Android's rememberSarvamScriptText for dynamic proper nouns (name, location, father's name)
  const localizedName = useSarvamScriptText(displayName, langCode)
  const localizedLocation = useSarvamScriptText(`${selectedDistrict}, ${selectedState}`, langCode)
  const localizedFather = useSarvamScriptText(profile?.father_name, langCode)
  const localizedDomicileState = useSarvamScriptText(profile?.domicile_state || selectedState, langCode)

  if (!authReady) {
    return (
      <div className="lm-ambient-canvas">
        <div className="lm-ambient-orbs" />
        <div className="relative z-10 mx-auto max-w-5xl px-4 py-10">
          <ShimmerScreenSkeleton cardCount={4} />
        </div>
      </div>
    )
  }

  if (!user) {
    return (
      <div className="lm-ambient-canvas flex flex-col justify-between px-5 py-8 md:items-center md:justify-center">
        <div className="lm-ambient-orbs" />
        <div className="relative z-10 mx-auto flex w-full max-w-md flex-1 flex-col justify-between gap-8 md:flex-none">
          <div className="space-y-4 pt-6">
            <LokMitraBannerLogo isDark={isDark} height={52} />
            <h1
              className="text-3xl font-extrabold leading-tight tracking-tight"
              style={{
                background: isDark
                  ? 'linear-gradient(90deg, #FF9933, #FFFFFF, #22C55E)'
                  : 'linear-gradient(90deg, #EA580C, #0F172A, #138808)',
                WebkitBackgroundClip: 'text',
                WebkitTextFillColor: 'transparent',
              }}
            >
              Every Government Scheme, Simplified.
            </h1>
            <p className="text-sm leading-relaxed" style={{ color: 'var(--lm-on-surface-variant)' }}>
              Speak naturally in 23 Indian languages, verify documents securely with DigiLocker, and discover benefits built for you.
            </p>
          </div>

          <div className="lm-card space-y-4 rounded-[30px] p-6">
            <div className="relative z-10 space-y-4">
              <div className="flex items-center gap-3">
                <img
                  src="/assets/saarthi_avatar.png"
                  alt="Saarthi"
                  className="h-11 w-11 shrink-0 rounded-full object-cover"
                />
                <div>
                  <h2 className="text-lg font-bold">Log In / Sign Up</h2>
                  <p className="text-xs" style={{ color: 'var(--lm-on-surface-muted)' }}>
                    Continue securely with your Google account
                  </p>
                </div>
              </div>
              {authError && (
                <div
                  className="rounded-[12px] px-3 py-2 text-xs"
                  style={{ background: 'var(--lm-danger-bg)', color: 'var(--lm-danger-fg)' }}
                >
                  {authError}
                </div>
              )}
              <button
                type="button"
                onClick={handleGoogleSignIn}
                disabled={isSigningIn}
                className="flex h-[54px] w-full items-center justify-center gap-3 rounded-full text-sm font-bold text-white shadow-lg transition hover:opacity-95 cursor-pointer"
                style={{
                  background: 'linear-gradient(90deg, #EA580C 0%, #1D4ED8 50%, #138808 100%)',
                  boxShadow: '0 10px 26px rgba(255,153,51,0.28), 0 4px 18px rgba(19,136,8,0.28)',
                }}
              >
                <span className="flex h-[30px] w-[30px] items-center justify-center rounded-full bg-white">
                  <GoogleLogo size={18} />
                </span>
                <span>{isSigningIn ? 'Signing you in…' : t('sign_in_google')}</span>
              </button>
              <p className="text-center text-[11px]" style={{ color: 'var(--lm-on-surface-muted)' }}>
                By continuing, you agree to LokMitra’s Terms &amp; Privacy Policy.
              </p>
            </div>
          </div>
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

  const genderDisplay = (g?: string | null) => {
    if (!g) return t('profile_not_set')
    const gl = g.toLowerCase()
    if (gl === 'm' || gl === 'male') return t('gender_male')
    if (gl === 'f' || gl === 'female') return t('gender_female')
    return g
  }

  const employmentDisplay = (emp?: string | null) => {
    if (!emp) return t('profile_not_set')
    const pair = EMPLOYMENT_OPTIONS.find(([k]) => k === emp)
    return pair ? t(pair[1]) : emp
  }

  const outcomeMeta = (outcome: string): { label: string; tone: BadgeTone } => {
    switch (outcome) {
      case 'eligible':
        return { label: t('apps_outcome_eligible'), tone: 'verified' }
      case 'ineligible':
        return { label: t('apps_outcome_ineligible'), tone: 'danger' }
      case 'manual_review_required':
        return { label: t('apps_outcome_review'), tone: 'saffron' }
      default:
        return { label: t('apps_outcome_insufficient'), tone: 'primary' }
    }
  }

  const criterionMeta = (res: string): { label: string; tone: BadgeTone } => {
    switch (res) {
      case 'satisfied':
        return { label: t('apps_result_satisfied'), tone: 'verified' }
      case 'not_satisfied':
        return { label: t('apps_result_not_satisfied'), tone: 'danger' }
      case 'verification_pending':
        return { label: t('apps_result_pending'), tone: 'saffron' }
      default:
        return { label: t('apps_result_missing'), tone: 'primary' }
    }
  }

  const openLocationModal = () => {
    setLocDraftState(selectedState)
    setLocDraftDistrict(selectedDistrict)
    setShowLocationSheet(true)
  }

  return (
    <div className="lm-ambient-canvas flex min-h-[100dvh] w-full max-w-full">
      <div className="lm-ambient-orbs" />

      {/* Tablet/Laptop NavigationRail — exact Material 3 expanded Android shell */}
      <aside className="lm-nav-surface sticky top-0 z-20 hidden h-screen w-[96px] shrink-0 flex-col items-center justify-between border-r py-5 md:flex">
        <button
          type="button"
          onClick={() => setTab('home')}
          className="cursor-pointer transition hover:scale-105"
          title="LokMitra"
        >
          <img
            src="/assets/lokmitra_app_icon.png"
            alt="LokMitra"
            className="h-11 w-11 rounded-[12px] object-cover shadow-sm"
          />
        </button>

        <nav className="flex w-full flex-col items-center gap-3">
          {navItems.map((item) => {
            const Icon = item.icon
            const active = tab === item.id
            return (
              <button
                key={item.id}
                type="button"
                onClick={() => setTab(item.id)}
                className="group flex w-full flex-col items-center gap-1 py-0.5 cursor-pointer"
              >
                <span
                  className={`lm-nav-pill ${active ? 'lm-nav-pill-active' : ''}`}
                  style={active ? undefined : { color: 'var(--lm-on-surface-variant)' }}
                >
                  <Icon className="h-[21px] w-[21px]" />
                </span>
                <span
                  className={`max-w-[84px] truncate text-[11px] ${active ? 'font-semibold' : 'font-medium'}`}
                  style={{ color: active ? 'var(--lm-secondary)' : 'var(--lm-on-surface-variant)' }}
                >
                  {item.label}
                </span>
              </button>
            )
          })}
        </nav>

        <button
          type="button"
          onClick={handleSignOut}
          className="flex flex-col items-center gap-1 rounded-xl p-2 opacity-75 transition hover:opacity-100 cursor-pointer"
          style={{ color: 'var(--lm-danger-fg)' }}
          title={t('sign_out')}
        >
          <LogOut className="h-5 w-5" />
        </button>
      </aside>

      {/* Main Content Area — centered Android flow expanded naturally to laptop */}
      <main className="relative z-10 min-w-0 flex-1 pb-[calc(108px+env(safe-area-inset-bottom))] md:pb-10">
        <BlurLoadingBox loading={isTranslating} label={t('translating')}>
          <div className="mx-auto w-full min-w-0 max-w-[1120px] px-4 py-3.5 md:px-8 md:py-6 space-y-4">
            {/* ==================== HOME ==================== */}
            {tab === 'home' && (
              <>
                <header className="space-y-2.5">
                  <div className="flex min-w-0 items-center justify-between gap-2">
                    <LokMitraBannerLogo isDark={isDark} height={46} />
                    <div className="shrink-0">
                      <LanguageSelectorPill langCode={langCode} onSelect={setLangCode} t={t} />
                    </div>
                  </div>
                  <div className="pt-1">
                    <h1 className="text-[22px] font-bold leading-7 md:text-[26px] md:leading-8">
                      {t(greetingKey())}, {localizedName}
                    </h1>
                    <div className="mt-1 flex flex-wrap items-center gap-2">
                      <span className="text-xs" style={{ color: 'var(--lm-on-surface-muted)' }}>
                        {localizedLocation}
                      </span>
                      <StatusBadge text={t('live_catalog')} tone="verified" />
                    </div>
                  </div>
                </header>

                {/* Modern Liquid Glassdrop Saarthi Hero Card (Indian Tricolor) */}
                <div className="lm-card rounded-[28px] p-5">
                  <div className="relative z-10 flex flex-col gap-4">
                    <div className="flex items-center gap-3.5">
                      <img
                        src="/assets/saarthi_avatar.png"
                        alt="Saarthi"
                        className="h-14 w-14 shrink-0 rounded-full object-cover shadow-md"
                      />
                      <div className="min-w-0">
                        <div className="flex items-center gap-2">
                          <span className="text-[20px] font-bold tracking-tight">{t('saarthi_name')}</span>
                          <span className="rounded-full bg-emerald-400/15 px-2.5 py-0.5 text-[10px] font-bold tracking-wide text-emerald-400">
                            {t('saarthi_live_langs_badge')}
                          </span>
                        </div>
                        <p className="text-xs" style={{ color: 'var(--lm-on-surface-muted)' }}>
                          {t('saarthi_hero_subtitle')}
                        </p>
                      </div>
                    </div>

                    <div className="flex flex-row gap-2.5">
                      <button
                        type="button"
                        onClick={() => openSaarthi('chat', null)}
                        className="inline-flex h-12 min-w-0 flex-1 items-center justify-center gap-1.5 rounded-full px-3.5 text-[13.5px] font-bold text-white shadow-lg transition hover:opacity-95 cursor-pointer"
                        style={{
                          background: 'linear-gradient(90deg, #EA580C 0%, #FF9933 100%)',
                          boxShadow: '0 8px 24px rgba(255,153,51,0.34)',
                        }}
                      >
                        <Sparkles className="h-4 w-4 shrink-0" />
                        <span className="truncate">{t('saarthi_ask_cta')}</span>
                      </button>
                      <button
                        type="button"
                        onClick={() => openSaarthi('call', null)}
                        className="inline-flex h-12 min-w-0 flex-1 items-center justify-center gap-1.5 rounded-full px-3.5 text-[13.5px] font-bold text-white shadow-lg transition hover:opacity-95 cursor-pointer"
                        style={{
                          background: 'linear-gradient(90deg, #138808 0%, #22C55E 100%)',
                          boxShadow: '0 8px 24px rgba(19,136,8,0.34)',
                        }}
                      >
                        <AudioLines className="h-4 w-4 shrink-0" />
                        <span className="truncate">{t('saarthi_live_call_cta')}</span>
                      </button>
                    </div>

                    <div className="lm-no-scrollbar flex gap-2 overflow-x-auto">
                      {[
                        [t('saarthi_chip_find_schemes'), 'Help me discover government schemes based on my profile and needs'],
                        [t('saarthi_chip_student_grants'), 'I am a student looking for education scholarships or support'],
                        [t('saarthi_chip_health_cover'), 'Tell me about health insurance schemes for my family'],
                      ].map(([label, prompt]) => (
                        <button
                          key={label}
                          type="button"
                          onClick={() => openSaarthi('chat', prompt)}
                          className="shrink-0 rounded-full border border-white/12 bg-white/[0.06] px-3.5 py-1.5 text-xs font-medium transition hover:bg-white/[0.12] cursor-pointer"
                          style={{ color: 'var(--lm-on-surface)' }}
                        >
                          {label}
                        </button>
                      ))}
                    </div>
                  </div>
                </div>

                {/* 3 Interactive Quick-Shortcut Tiles */}
                <div className="grid grid-cols-3 gap-2.5 sm:gap-3">
                  {[
                    {
                      tab: 'discover' as Tab,
                      icon: Compass,
                      accent: '#60A5FA',
                      bg: 'rgba(96,165,250,0.16)',
                      title: t('nav_discover'),
                      subtitle: `${schemes.length} ${t('home_shortcut_schemes')}`,
                    },
                    {
                      tab: 'docs' as Tab,
                      icon: FileText,
                      accent: '#34D399',
                      bg: 'rgba(52,211,153,0.16)',
                      title: t('home_shortcut_docs_vault'),
                      subtitle: t('home_shortcut_protected'),
                    },
                    {
                      tab: 'apps' as Tab,
                      icon: FolderOpen,
                      accent: '#FB923C',
                      bg: 'rgba(251,146,60,0.16)',
                      title: t('nav_apps'),
                      subtitle: t('home_shortcut_eligibility'),
                    },
                  ].map((item) => {
                    const Icon = item.icon
                    return (
                      <button
                        key={item.tab}
                        type="button"
                        onClick={() => setTab(item.tab)}
                        className="lm-card lm-card-interactive flex flex-col items-start gap-2 p-3.5 text-left cursor-pointer"
                      >
                        <span
                          className="flex h-8.5 w-8.5 items-center justify-center rounded-[10px]"
                          style={{ background: item.bg, color: item.accent }}
                        >
                          <Icon className="h-[18px] w-[18px]" />
                        </span>
                        <div className="min-w-0">
                          <div className="truncate text-[13px] font-semibold">{item.title}</div>
                          <div className="truncate text-[11px]" style={{ color: 'var(--lm-on-surface-muted)' }}>
                            {item.subtitle}
                          </div>
                        </div>
                      </button>
                    )
                  })}
                </div>

                <section className="space-y-2.5 pt-1">
                  <div className="flex items-center justify-between">
                    <h2 className="text-[16px] font-bold md:text-[18px]">{t('discover_title')}</h2>
                    <button
                      type="button"
                      onClick={() => setTab('discover')}
                      className="text-sm font-semibold hover:underline cursor-pointer"
                      style={{ color: 'var(--lm-primary)' }}
                    >
                      {t('see_all')} →
                    </button>
                  </div>

                  <div className="lm-no-scrollbar flex gap-2 overflow-x-auto pb-1">
                    <FilterChip
                      label={t('filter_all')}
                      selected={homeCategory === null}
                      onClick={() => setHomeCategory(null)}
                    />
                    {[
                      ['agriculture', 'filter_agriculture'],
                      ['healthcare', 'filter_healthcare'],
                      ['education', 'filter_education'],
                      ['housing', 'filter_housing'],
                      ['women', 'filter_women'],
                      ['social', 'filter_social'],
                    ].map(([cat, labelKey]) => (
                      <FilterChip
                        key={cat}
                        label={t(labelKey)}
                        selected={homeCategory === cat}
                        onClick={() => setHomeCategory(cat)}
                      />
                    ))}
                  </div>
                </section>

                {schemesLoading ? (
                  <ShimmerScreenSkeleton cardCount={4} />
                ) : homeSchemes.length === 0 ? (
                  <div className="lm-card flex flex-col items-center gap-3 px-5 py-7 text-center">
                    <span
                      className="flex h-12 w-12 items-center justify-center rounded-full"
                      style={{ background: 'rgba(255,153,51,0.16)', color: '#FF9933' }}
                    >
                      <Compass className="h-6 w-6" />
                    </span>
                    <div className="space-y-1">
                      <h3 className="text-[15px] font-bold">{t('home_empty_category_title')}</h3>
                      <p className="mx-auto max-w-sm text-xs" style={{ color: 'var(--lm-on-surface-muted)' }}>
                        {t('home_empty_category_desc')}
                      </p>
                    </div>
                    <div className="flex flex-wrap items-center justify-center gap-2.5 pt-1">
                      <button
                        type="button"
                        onClick={() => setHomeCategory(null)}
                        className="rounded-full px-4 py-2 text-xs font-bold text-white cursor-pointer transition hover:opacity-95"
                        style={{ background: '#FF9933' }}
                      >
                        {t('home_empty_show_all')}
                      </button>
                      <button
                        type="button"
                        onClick={() => openSaarthi('chat', null)}
                        className="rounded-full px-4 py-2 text-xs font-bold cursor-pointer transition hover:opacity-95"
                        style={{
                          background: 'rgba(19,136,8,0.22)',
                          border: '1px solid rgba(34,197,94,0.55)',
                          color: '#34D399',
                        }}
                      >
                        {t('saarthi_ask_cta')}
                      </button>
                    </div>
                  </div>
                ) : (
                  <div className="lm-no-scrollbar flex snap-x snap-mandatory gap-3 overflow-x-auto pb-1 sm:grid sm:grid-cols-2 sm:overflow-visible lg:grid-cols-3">
                    {homeSchemes.map((s) => {
                      const isState = (s.jurisdiction || '').toUpperCase() === 'STATE'
                      const saved = bookmarkedIds.includes(s.scheme_id)
                      return (
                        <div
                          key={s.scheme_id}
                          onClick={() => {
                            setActiveSchemeDetail(s)
                            setTab('discover')
                          }}
                          className="lm-card lm-card-interactive flex w-[268px] shrink-0 snap-start flex-col p-4 sm:w-auto"
                        >
                          <div className="flex items-center justify-between gap-2">
                            <StatusBadge
                              text={isState ? s.state_name || t('jurisdiction_state') : t('jurisdiction_central')}
                              tone={isState ? 'saffron' : 'primary'}
                            />
                            <button
                              type="button"
                              onClick={(e) => {
                                e.stopPropagation()
                                toggleBookmark(s.scheme_id)
                              }}
                              className="rounded-full p-1.5 opacity-80 hover:opacity-100 cursor-pointer"
                              aria-label="Bookmark"
                            >
                              <Bookmark
                                className="h-[18px] w-[18px]"
                                fill={saved ? 'currentColor' : 'none'}
                                style={{ color: saved ? 'var(--lm-secondary)' : 'var(--lm-on-surface-variant)' }}
                              />
                            </button>
                          </div>
                          <h3 className="mt-2 line-clamp-2 text-[16px] font-semibold leading-snug">{s.name}</h3>
                          <p className="mt-1 truncate text-[11px] font-medium" style={{ color: 'var(--lm-primary)' }}>
                            {s.department}
                          </p>
                          <p
                            className="mt-1.5 line-clamp-3 text-[12px] leading-relaxed"
                            style={{ color: 'var(--lm-on-surface-variant)' }}
                          >
                            {s.benefit_summary}
                          </p>
                        </div>
                      )
                    })}
                  </div>
                )}
              </>
            )}

            {/* ==================== DISCOVER ==================== */}
            {tab === 'discover' && (
              <>
                <header className="flex items-center justify-between gap-3">
                  <div className="min-w-0">
                    <h1 className="text-[22px] font-bold md:text-[26px]">{t('discover_title')}</h1>
                    <p className="text-xs md:text-sm" style={{ color: 'var(--lm-on-surface-muted)' }}>
                      {t('discover_subtitle')} {localizedLocation}
                    </p>
                  </div>
                  <div className="flex items-center gap-2">
                    <div className="hidden sm:block">
                      <LanguageSelectorPill langCode={langCode} onSelect={setLangCode} t={t} />
                    </div>
                    <button
                      type="button"
                      onClick={loadSchemes}
                      className="rounded-full p-2 transition hover:opacity-80 cursor-pointer"
                      style={{ color: 'var(--lm-on-surface)' }}
                      aria-label="Refresh"
                    >
                      <RefreshCw className={`h-5 w-5 ${schemesLoading ? 'animate-spin' : ''}`} />
                    </button>
                  </div>
                </header>

                {/* Location Banner Card */}
                <div className="lm-card flex items-center justify-between gap-3 p-4">
                  <div className="space-y-1">
                    <div className="text-[15px] font-semibold">
                      {localizedLocation}
                    </div>
                    <StatusBadge text={t('discover_source_verified')} tone="verified" />
                  </div>
                  <button
                    type="button"
                    onClick={openLocationModal}
                    className="rounded-lg px-3 py-1.5 text-sm font-semibold transition hover:opacity-80 cursor-pointer"
                    style={{ color: 'var(--lm-primary)' }}
                  >
                    {t('change')}
                  </button>
                </div>

                {/* Search Field */}
                <div className="relative">
                  <Search className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 opacity-60" />
                  <input
                    value={search}
                    onChange={(e) => setSearch(e.target.value)}
                    placeholder={t('discover_search')}
                    className="lm-input !pl-10 !pr-11"
                  />
                  <div className="pointer-events-auto absolute right-2 top-1/2 -translate-y-1/2">
                    <DictateMicButton
                      contextType="search"
                      languageCode={langCode === 'en' ? 'en-IN' : langCode === 'or' ? 'or-IN' : `${langCode}-IN`}
                      onResult={(txt) => setSearch(txt)}
                    />
                  </div>
                </div>

                {/* Jurisdiction Chips */}
                <div className="flex flex-wrap items-center gap-2">
                  <FilterChip
                    label={`${t('discover_filter_all')} (${centralCount + stateCount})`}
                    selected={discoverJurisdiction === 'ALL'}
                    onClick={() => setDiscoverJurisdiction('ALL')}
                  />
                  <FilterChip
                    label={`${t('discover_filter_central')} (${centralCount})`}
                    selected={discoverJurisdiction === 'CENTRAL'}
                    onClick={() => setDiscoverJurisdiction('CENTRAL')}
                  />
                  <FilterChip
                    label={`${t('discover_filter_state')} (${stateCount})`}
                    selected={discoverJurisdiction === 'STATE'}
                    onClick={() => setDiscoverJurisdiction('STATE')}
                  />
                </div>

                {/* Category Chips */}
                <div className="lm-no-scrollbar flex gap-2 overflow-x-auto pb-1">
                  <FilterChip
                    label={t('filter_all')}
                    selected={discoverCategory === null}
                    onClick={() => setDiscoverCategory(null)}
                  />
                  {[
                    ['agriculture', 'filter_agriculture'],
                    ['healthcare', 'filter_healthcare'],
                    ['housing', 'filter_housing'],
                    ['education', 'filter_education'],
                    ['women', 'filter_women'],
                    ['social', 'filter_social'],
                  ].map(([cat, labelKey]) => (
                    <FilterChip
                      key={cat}
                      label={t(labelKey)}
                      selected={discoverCategory === cat}
                      onClick={() => setDiscoverCategory(cat)}
                    />
                  ))}
                </div>

                {schemesLoading ? (
                  <ShimmerScreenSkeleton cardCount={4} />
                ) : discoverSchemes.length === 0 ? (
                  <div className="lm-card p-8 text-center space-y-1.5">
                    <h3 className="font-semibold">{t('discover_empty_title')}</h3>
                    <p className="text-xs" style={{ color: 'var(--lm-on-surface-muted)' }}>
                      {t('discover_empty_desc')}
                    </p>
                  </div>
                ) : (
                  <div className="grid gap-3 md:grid-cols-2">
                    {discoverSchemes.map((s) => {
                      const isState = (s.jurisdiction || '').toUpperCase() === 'STATE'
                      return (
                        <div
                          key={s.scheme_id}
                          onClick={() => setActiveSchemeDetail(s)}
                          className="lm-card lm-card-interactive flex h-full flex-col p-4"
                        >
                          <StatusBadge
                            text={isState ? s.state_name || t('jurisdiction_state') : t('jurisdiction_central')}
                            tone={isState ? 'saffron' : 'primary'}
                          />
                          <h3 className="mt-2 text-[16px] font-bold leading-snug">{s.name}</h3>
                          <p className="mt-0.5 text-[11px] font-medium" style={{ color: 'var(--lm-primary)' }}>
                            {s.department}
                          </p>
                          <p className="mt-2 text-[13px] leading-relaxed" style={{ color: 'var(--lm-on-surface)' }}>
                            {s.benefit_summary}
                          </p>
                          <p className="mt-1.5 text-[11px]" style={{ color: 'var(--lm-on-surface-muted)' }}>
                            {s.eligibility_summary}
                          </p>
                        </div>
                      )
                    })}
                  </div>
                )}
              </>
            )}

            {/* ==================== DOCS VAULT ==================== */}
            {tab === 'docs' && (
              <>
                <header className="flex items-center justify-between gap-3">
                  <div>
                    <h1 className="text-[20px] font-bold md:text-[24px]">{t('docs_title')}</h1>
                    <p className="text-xs" style={{ color: 'var(--lm-on-surface-muted)' }}>
                      {t('docs_subtitle')}
                    </p>
                  </div>
                  {vaultUnlocked && (
                    <div className="flex shrink-0 items-center gap-2">
                      <button
                        type="button"
                        onClick={handleLockVault}
                        className="lm-btn-outlined !min-h-[36px] whitespace-nowrap !px-3 !py-1.5 text-xs"
                      >
                        <Lock className="h-3.5 w-3.5" />
                        <span>{t('vault_lock_btn')}</span>
                      </button>
                    </div>
                  )}
                </header>

                <VaultAuthGate
                  user={user}
                  isUnlocked={vaultUnlocked}
                  onUnlock={() => {
                    setVaultUnlocked(true)
                    try {
                      sessionStorage.setItem('lm_vault_unlocked_uid', user.uid)
                    } catch {
                      /* ignore */
                    }
                  }}
                  t={t}
                >
                  <>
                    <div className="grid gap-3 lg:grid-cols-2">
                      {/* DigiLocker Card with real ic_digilocker_logo SVG */}
                      <div className="lm-card flex flex-col space-y-2.5 p-4">
                        <div className="flex items-center justify-between gap-2">
                          <div className="flex min-w-0 items-center gap-2.5">
                            <DigiLockerLogo size={36} />
                            <div className="min-w-0 space-y-1">
                              <div className="truncate text-[15px] font-semibold">
                                {isDlConnected ? t('docs_digilocker_title') : t('docs_supported_title')}
                              </div>
                              {isDlConnected && <StatusBadge text={t('docs_connected')} tone="verified" />}
                            </div>
                          </div>
                          {dlSession && (
                            <button
                              type="button"
                              onClick={handleRefreshDigiLocker}
                              disabled={docsLoading}
                              className="rounded-full p-2 transition hover:opacity-80 cursor-pointer"
                              style={{ color: 'var(--lm-primary)' }}
                              title={t('docs_refresh')}
                            >
                              <RefreshCw className={`h-5 w-5 ${docsLoading ? 'animate-spin' : ''}`} />
                            </button>
                          )}
                        </div>
                        <p className="text-xs leading-relaxed" style={{ color: 'var(--lm-on-surface-muted)' }}>
                          {isDlConnected ? t('docs_already_connected') : t('docs_supported_body')}
                        </p>
                        {!isDlConnected ? (
                          <div className="space-y-2.5 pt-1">
                            <label className="flex items-start gap-2.5 text-xs" style={{ color: 'var(--lm-on-surface-variant)' }}>
                              <input
                                type="checkbox"
                                checked={consentGiven}
                                onChange={(e) => setConsentGiven(e.target.checked)}
                                className="mt-0.5 h-4 w-4 accent-[var(--lm-primary)]"
                              />
                              <span>{t('docs_consent')}</span>
                            </label>
                            <button type="button" onClick={handleConnectDigiLocker} className="lm-btn-primary w-full">
                              {t('docs_connect_dl')}
                            </button>
                          </div>
                        ) : (
                          <div className="mt-auto flex justify-end pt-1">
                            <button
                              type="button"
                              onClick={handleConnectDigiLocker}
                              className="text-xs font-semibold hover:underline cursor-pointer"
                              style={{ color: 'var(--lm-primary)' }}
                            >
                              {t('docs_reconnect')}
                            </button>
                          </div>
                        )}
                      </div>

                      {/* Manual Upload Card (Sarvam Document AI) */}
                      <div className="lm-card flex flex-col space-y-2.5 p-4">
                        <div className="flex items-center gap-2.5">
                          <Upload className="h-5 w-5 shrink-0" style={{ color: 'var(--lm-primary)' }} />
                          <div className="min-w-0">
                            <div className="text-[15px] font-semibold">{t('docs_upload_title')}</div>
                            <div className="text-[11px]" style={{ color: 'var(--lm-on-surface-muted)' }}>
                              {t('docs_upload_subtitle')}
                            </div>
                          </div>
                        </div>

                        <button
                          type="button"
                          onClick={() => {
                            setDocTypeSearch('')
                            setShowDocTypeModal(true)
                          }}
                          className="flex w-full items-center justify-between gap-3 rounded-[14px] px-3 py-2.5 text-left transition hover:bg-white/[0.08] cursor-pointer"
                          style={{
                            background: 'var(--lm-subsurface)',
                            border: '1px solid var(--lm-outline-variant)',
                          }}
                        >
                          <div className="min-w-0">
                            <div className="truncate text-sm font-semibold">
                              {t((DOC_UPLOAD_OPTIONS.find(([c]) => c === uploadDocType) || DOC_UPLOAD_OPTIONS[0])[1])}
                            </div>
                            <div className="text-[11px]" style={{ color: 'var(--lm-on-surface-muted)' }}>
                              {t((DOC_UPLOAD_OPTIONS.find(([c]) => c === uploadDocType) || DOC_UPLOAD_OPTIONS[0])[2])} ·{' '}
                              {t('doc_picker_tap_change')}
                            </div>
                          </div>
                          <ChevronDown className="h-4 w-4 shrink-0 opacity-75" />
                        </button>

                        {showDocTypeModal && (
                          <ModalSheet title={t('doc_picker_title')} onClose={() => setShowDocTypeModal(false)}>
                            <div className="space-y-3">
                              <input
                                type="text"
                                value={docTypeSearch}
                                onChange={(e) => setDocTypeSearch(e.target.value)}
                                placeholder="Search Aadhaar, income, voter ID, passport…"
                                className="w-full rounded-[12px] px-3.5 py-2.5 text-sm outline-none"
                                style={{
                                  background: 'var(--lm-input-bg)',
                                  border: '1px solid var(--lm-outline-variant)',
                                  color: 'var(--lm-on-surface)',
                                }}
                              />
                              <div className="max-h-[55vh] space-y-3 overflow-y-auto pr-1">
                                {Array.from(new Set(DOC_UPLOAD_OPTIONS.map((o) => o[2]))).map((catKey) => {
                                  const q = docTypeSearch.trim().toLowerCase()
                                  const items = DOC_UPLOAD_OPTIONS.filter(
                                    ([code, labelKey, cKey]) =>
                                      cKey === catKey &&
                                      (!q ||
                                        t(labelKey).toLowerCase().includes(q) ||
                                        code.toLowerCase().includes(q)),
                                  )
                                  if (items.length === 0) return null
                                  return (
                                    <div key={catKey} className="space-y-1.5">
                                      <div className="text-[11px] font-bold uppercase tracking-wide" style={{ color: '#FF9933' }}>
                                        {t(catKey)}
                                      </div>
                                      <div className="grid grid-cols-1 gap-1.5 sm:grid-cols-2">
                                        {items.map(([code, labelKey]) => {
                                          const dlVerifiedSet = new Set(
                                            docs
                                              .filter((d) => (d.source || '').toLowerCase() === 'digilocker')
                                              .map((d) => {
                                                const raw = (d.document_type || '').toLowerCase().trim()
                                                return raw === 'driving_license' ? 'driving_licence' : raw
                                              }),
                                          )
                                          const isVerifiedDl = dlVerifiedSet.has(code)
                                          const active = !isVerifiedDl && uploadDocType === code
                                          return (
                                            <button
                                              key={code}
                                              type="button"
                                              disabled={isVerifiedDl}
                                              onClick={() => {
                                                if (isVerifiedDl) return
                                                setUploadDocType(code)
                                                setShowDocTypeModal(false)
                                              }}
                                              className={`flex items-center justify-between gap-2 rounded-[12px] px-3 py-2.5 text-left text-xs font-semibold transition ${
                                                isVerifiedDl ? 'cursor-not-allowed opacity-80' : 'cursor-pointer'
                                              }`}
                                              style={{
                                                background: isVerifiedDl
                                                  ? 'rgba(19,136,8,0.14)'
                                                  : active
                                                    ? 'rgba(255,153,51,0.18)'
                                                    : 'rgba(255,255,255,0.05)',
                                                border: isVerifiedDl
                                                  ? '1px solid rgba(34,197,94,0.45)'
                                                  : active
                                                    ? '1px solid #FF9933'
                                                    : '1px solid rgba(255,255,255,0.08)',
                                              }}
                                            >
                                              <span className="truncate">{t(labelKey)}</span>
                                              {isVerifiedDl ? (
                                                <StatusBadge text={t('docs_verified_dl')} tone="verified" />
                                              ) : active ? (
                                                <CheckCircle2 className="h-4 w-4 shrink-0" style={{ color: '#FF9933' }} />
                                              ) : null}
                                            </button>
                                          )
                                        })}
                                      </div>
                                    </div>
                                  )
                                })}
                              </div>
                            </div>
                          </ModalSheet>
                        )}

                        <input
                          ref={fileRef}
                          type="file"
                          accept="application/pdf,image/jpeg,image/png"
                          className="hidden"
                          onChange={(e) => handleFileChange(e.target.files?.[0])}
                        />

                        <button
                          type="button"
                          onClick={() => {
                            setReplaceDocId(null)
                            fileRef.current?.click()
                          }}
                          disabled={uploading}
                          className="lm-btn-primary w-full"
                        >
                          <Upload className="h-[18px] w-[18px]" />
                          <span>{uploading ? 'Extracting…' : t('docs_upload_btn')}</span>
                        </button>
                        <p className="text-[11px]" style={{ color: 'var(--lm-on-surface-muted)' }}>
                          {t('docs_formats_hint')}
                        </p>
                      </div>
                    </div>

                    {docsStatus && (
                      <div
                        className="rounded-[12px] px-3.5 py-2.5 text-xs font-medium"
                        style={{ background: 'var(--lm-verified-bg)', color: 'var(--lm-verified-fg)' }}
                      >
                        {docsStatus}
                      </div>
                    )}
                    {docsError && (
                      <div
                        className="rounded-[12px] px-3.5 py-2.5 text-xs font-medium"
                        style={{ background: 'var(--lm-danger-bg)', color: 'var(--lm-danger-fg)' }}
                      >
                        {docsError}
                      </div>
                    )}

                    {docsLoading && docs.length === 0 ? (
                      <ShimmerScreenSkeleton cardCount={2} />
                    ) : (
                      <BlurLoadingBox loading={uploading || docsLoading}>
                        <div className="space-y-4">
                          {dlDocs.length > 0 && (
                            <section className="space-y-2.5">
                              <h2 className="text-[16px] font-bold">
                                {t('docs_issued_title')} ({dlDocs.length})
                              </h2>
                              <div className="grid gap-3 md:grid-cols-2">
                                {dlDocs.map((d) => (
                                  <DocCard key={d.id} doc={d} t={t} onDelete={handleDeleteDoc} />
                                ))}
                              </div>
                            </section>
                          )}

                          {manualDocs.length > 0 && (
                            <section className="space-y-2.5">
                              <h2 className="text-[16px] font-bold">
                                {t('docs_uploaded_title')} ({manualDocs.length})
                              </h2>
                              <div className="grid gap-3 md:grid-cols-2">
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
                            </section>
                          )}
                        </div>
                      </BlurLoadingBox>
                    )}
                  </>
                </VaultAuthGate>
              </>
            )}

            {/* ==================== APPLICATIONS HUB ==================== */}
            {tab === 'apps' && (
              <>
                <header className="flex items-center justify-between gap-3">
                  <div>
                    <h1 className="text-[20px] font-bold md:text-[24px]">{t('apps_title')}</h1>
                    <p className="text-xs md:text-sm" style={{ color: 'var(--lm-on-surface-muted)' }}>
                      {t('apps_subtitle')}
                    </p>
                  </div>
                  <button
                    type="button"
                    onClick={() => {
                      loadSchemes()
                      loadApplications()
                      if (selectedSchemeId) loadAssessment(selectedSchemeId)
                    }}
                    className="rounded-full p-2 transition hover:opacity-80 cursor-pointer"
                    style={{ color: 'var(--lm-primary)' }}
                    aria-label="Refresh"
                  >
                    <RefreshCw className={`h-5 w-5 ${assessLoading ? 'animate-spin' : ''}`} />
                  </button>
                </header>

                {appMsg && (
                  <div
                    className="rounded-[12px] px-3.5 py-2.5 text-xs font-semibold"
                    style={{ background: 'rgba(19,136,8,0.18)', color: '#34D399' }}
                  >
                    {appMsg}
                  </div>
                )}

                {/* Saved / Tracked Applications */}
                {savedApps.length > 0 && (
                  <section className="space-y-2.5">
                    <h2 className="text-[15px] font-bold">
                      {t('apps_tracked_title')} ({savedApps.length})
                    </h2>
                    <div className="grid gap-3 md:grid-cols-2">
                      {savedApps.map((app) => {
                        const st = (app.status || 'draft').toLowerCase()
                        const badgeTone: BadgeTone =
                          st === 'submitted'
                            ? 'verified'
                            : st === 'in_progress'
                              ? 'saffron'
                              : st === 'withdrawn'
                                ? 'danger'
                                : 'primary'
                        const badgeLabel = t(`apps_status_${st}`) || st
                        return (
                          <div key={app.id} className="lm-card space-y-2.5 p-4">
                            <div className="flex items-start justify-between gap-2">
                              <button
                                type="button"
                                onClick={() => setSelectedSchemeId(app.scheme_id)}
                                className="min-w-0 text-left cursor-pointer"
                              >
                                <div className="truncate text-[15px] font-bold">{app.scheme_name}</div>
                                <div className="text-[11px]" style={{ color: 'var(--lm-on-surface-muted)' }}>
                                  {app.readiness.verified_documents} / {app.readiness.required_documents}{' '}
                                  {t('apps_mandatory_progress')}
                                </div>
                                {app.reference_number && (
                                  <div className="text-[11px] font-semibold" style={{ color: '#34D399' }}>
                                    Ref: {app.reference_number}
                                  </div>
                                )}
                              </button>
                              <StatusBadge text={badgeLabel} tone={badgeTone} />
                            </div>
                            <div className="flex flex-wrap items-center gap-2">
                              {(st === 'draft' || st === 'in_progress') && (
                                <button
                                  type="button"
                                  disabled={appBusy}
                                  onClick={() => handleUpdateAppStatus(app.id, 'submitted')}
                                  className="rounded-[10px] border border-white/20 px-3 py-1.5 text-xs font-semibold hover:bg-white/10 cursor-pointer"
                                >
                                  {t('apps_submit_cta')}
                                </button>
                              )}
                              {st === 'submitted' && (
                                <button
                                  type="button"
                                  disabled={appBusy}
                                  onClick={() => handleUpdateAppStatus(app.id, 'withdrawn')}
                                  className="rounded-[10px] px-3 py-1.5 text-xs font-semibold cursor-pointer"
                                  style={{ color: '#FBBF24' }}
                                >
                                  {t('apps_withdraw_cta')}
                                </button>
                              )}
                              {(st === 'draft' || st === 'withdrawn') && (
                                <button
                                  type="button"
                                  disabled={appBusy}
                                  onClick={() => handleDeleteApp(app.id)}
                                  className="ml-auto rounded-[10px] px-2.5 py-1.5 text-xs font-semibold cursor-pointer"
                                  style={{ color: '#F87171' }}
                                >
                                  {t('apps_delete_cta')}
                                </button>
                              )}
                            </div>
                          </div>
                        )
                      })}
                    </div>
                  </section>
                )}

                {/* Scheme Selector Card */}
                {schemes.length > 0 && (
                  <div className="lm-card space-y-2.5 p-4">
                    <h2 className="text-[15px] font-semibold">{t('apps_check_title')}</h2>
                    <div className="lm-no-scrollbar flex gap-2 overflow-x-auto pb-1">
                      {schemes.map((s) => (
                        <FilterChip
                          key={s.scheme_id}
                          label={s.name}
                          selected={selectedSchemeId === s.scheme_id}
                          onClick={() => setSelectedSchemeId(s.scheme_id)}
                        />
                      ))}
                    </div>
                    {selectedSchemeId && (
                      <button
                        type="button"
                        disabled={appBusy}
                        onClick={() => handleStartOrResumeApp(selectedSchemeId)}
                        className="mt-1 flex h-11 w-full items-center justify-center gap-2 rounded-[12px] text-sm font-bold text-white cursor-pointer transition hover:opacity-95"
                        style={{
                          background: savedApps.some((a) => a.scheme_id === selectedSchemeId)
                            ? '#138808'
                            : '#FF9933',
                        }}
                      >
                        <span>
                          {savedApps.some((a) => a.scheme_id === selectedSchemeId)
                            ? t('apps_resume_cta')
                            : t('apps_start_cta')}
                        </span>
                      </button>
                    )}
                  </div>
                )}

                {!readiness && !checklist && !report && assessLoading ? (
                  <ShimmerScreenSkeleton cardCount={3} />
                ) : (
                  <BlurLoadingBox loading={assessLoading} label={t('translating')}>
                    <div className="space-y-3.5">
                      {/* Document Readiness Bar */}
                      {readiness && (
                        <div className="lm-card space-y-2.5 p-4">
                          <div className="flex items-center justify-between gap-2">
                            <h2 className="text-[15px] font-semibold">{t('apps_readiness_title')}</h2>
                            <StatusBadge
                              text={readiness.is_ready_for_application ? t('apps_ready') : t('apps_pending')}
                              tone={readiness.is_ready_for_application ? 'verified' : 'saffron'}
                            />
                          </div>
                          <div
                            className="h-2 w-full overflow-hidden rounded-full"
                            style={{ background: 'var(--lm-secondary-container)' }}
                          >
                            <div
                              className="h-full rounded-full transition-all duration-300"
                              style={{
                                width: `${Math.min(100, (readiness.verified_documents / Math.max(1, readiness.required_documents)) * 100)}%`,
                                background: 'var(--lm-primary)',
                              }}
                            />
                          </div>
                          <div className="space-y-1 text-[11px]">
                            <p style={{ color: 'var(--lm-on-surface-muted)' }}>
                              {readiness.verified_documents} / {readiness.required_documents} {t('apps_mandatory_progress')}
                            </p>
                            {readiness.missing_documents.length > 0 && (
                              <p style={{ color: 'var(--lm-danger-fg)' }}>
                                {t('apps_missing_label')}:{' '}
                                {readiness.missing_documents
                                  .map(
                                    (mt) =>
                                      readiness.items.find((i) => i.document_type === mt)?.display_name ||
                                      mt.replace(/_/g, ' '),
                                  )
                                  .join(', ')}
                              </p>
                            )}
                          </div>
                        </div>
                      )}

                      {/* Side-by-side on laptop: Checklist | Eligibility Report */}
                      <div className="grid gap-3.5 lg:grid-cols-2">
                        {checklist && (
                          <div className="lm-card space-y-2.5 p-4">
                            <h2 className="text-[15px] font-semibold">{t('apps_checklist_title')}</h2>
                            <div className="space-y-2">
                              {checklist.items.map((item) => {
                                const st = (item.status || '').toLowerCase()
                                const isDlVer = st === 'verified' && item.source === 'digilocker'
                                const isVer = st === 'verified'
                                const isMismatch = st === 'needs_correction' || st === 'rejected'
                                const isUserVer = st === 'manual_review' && item.source === 'manual_upload'
                                const isRev = st === 'manual_review' && !isUserVer

                                let badgeLabel = t('apps_action_upload')
                                let badgeTone: BadgeTone = 'saffron'
                                if (isDlVer) {
                                  badgeLabel = t('docs_verified_dl')
                                  badgeTone = 'verified'
                                } else if (isVer) {
                                  badgeLabel = t('docs_status_verified')
                                  badgeTone = 'verified'
                                } else if (isUserVer) {
                                  badgeLabel = t('docs_verified_user')
                                  badgeTone = 'primary'
                                } else if (st === 'rejected') {
                                  badgeLabel = t('apps_action_reupload')
                                  badgeTone = 'danger'
                                } else if (st === 'needs_correction') {
                                  badgeLabel = t('docs_status_correction')
                                  badgeTone = 'saffron'
                                } else if (isRev) {
                                  badgeLabel = t('docs_status_in_review')
                                  badgeTone = 'primary'
                                }

                                return (
                                  <button
                                    key={item.document_type}
                                    type="button"
                                    onClick={() => {
                                      setUploadDocType(item.document_type)
                                      setTab('docs')
                                    }}
                                    className="lm-subsurface flex w-full items-start gap-2.5 px-3 py-2.5 text-left transition hover:brightness-110 cursor-pointer"
                                  >
                                    {isVer ? (
                                      <CheckCircle2 className="mt-0.5 h-5 w-5 shrink-0 text-[#16A34A]" />
                                    ) : isUserVer ? (
                                      <CheckCircle2 className="mt-0.5 h-5 w-5 shrink-0" style={{ color: 'var(--lm-primary)' }} />
                                    ) : isMismatch ? (
                                      <AlertCircle className="mt-0.5 h-5 w-5 shrink-0" style={{ color: 'var(--lm-danger-fg)' }} />
                                    ) : isRev ? (
                                      <Hourglass className="mt-0.5 h-5 w-5 shrink-0" style={{ color: 'var(--lm-primary)' }} />
                                    ) : (
                                      <Circle className="mt-0.5 h-5 w-5 shrink-0" style={{ color: 'var(--lm-on-surface-muted)' }} />
                                    )}
                                    <div className="min-w-0 flex-1 space-y-0.5">
                                      <div className="flex items-center justify-between gap-2">
                                        <span className="truncate text-[13px] font-semibold">{item.display_name}</span>
                                        <StatusBadge text={badgeLabel} tone={badgeTone} />
                                      </div>
                                      <p className="text-[11px]" style={{ color: 'var(--lm-on-surface-muted)' }}>
                                        {item.mandatory ? t('apps_mandatory') : t('apps_optional')} ·{' '}
                                        {item.digilocker_supported ? t('apps_dl_or_upload') : t('apps_upload_only')}
                                      </p>
                                      {isMismatch ? (
                                        <p className="text-[11px]" style={{ color: 'var(--lm-danger-fg)' }}>
                                          {item.validation_errors?.length
                                            ? item.validation_errors.join(' ')
                                            : t('apps_hint_mismatch')}
                                        </p>
                                      ) : isUserVer || isRev ? (
                                        <p className="text-[11px]" style={{ color: 'var(--lm-on-surface-muted)' }}>
                                          {t('apps_hint_user_verified')}
                                        </p>
                                      ) : !isVer ? (
                                        <p className="text-[11px]" style={{ color: 'var(--lm-primary)' }}>
                                          {item.digilocker_supported ? t('apps_hint_connect_or_upload') : t('apps_hint_missing')}
                                        </p>
                                      ) : null}
                                    </div>
                                  </button>
                                )
                              })}
                            </div>
                          </div>
                        )}

                        {report && (
                          <div className="lm-card space-y-2.5 p-4">
                            <div className="flex items-start justify-between gap-2">
                              <div className="min-w-0">
                                <h2 className="text-[15px] font-semibold">{t('apps_report_title')}</h2>
                                <p className="truncate text-[11px]" style={{ color: 'var(--lm-on-surface-muted)' }}>
                                  {report.scheme_name}
                                </p>
                              </div>
                              <StatusBadge
                                text={outcomeMeta(report.outcome).label}
                                tone={outcomeMeta(report.outcome).tone}
                              />
                            </div>

                            {report.contradictions?.length > 0 && (
                              <div
                                className="rounded-[10px] p-2.5 text-[11px]"
                                style={{ background: 'var(--lm-danger-bg)', color: 'var(--lm-danger-fg)' }}
                              >
                                <div className="font-bold">{t('apps_contradiction_label')}</div>
                                {report.contradictions.map((msg, i) => (
                                  <div key={i}>{msg}</div>
                                ))}
                              </div>
                            )}

                            <div className="space-y-2">
                              {report.criteria.map((c) => {
                                const cm = criterionMeta(c.result)
                                return (
                                  <div key={c.criterion_id} className="lm-subsurface space-y-1 p-2.5">
                                    <div className="flex items-start justify-between gap-2">
                                      <span className="text-[12px] font-semibold">{c.requirement}</span>
                                      <StatusBadge text={cm.label} tone={cm.tone} />
                                    </div>
                                    {c.explanation && (
                                      <p className="text-[11px]" style={{ color: 'var(--lm-on-surface-muted)' }}>
                                        {c.explanation}
                                      </p>
                                    )}
                                  </div>
                                )
                              })}
                            </div>

                            <div className="space-y-0.5 pt-1 text-[11px]" style={{ color: 'var(--lm-on-surface-muted)' }}>
                              <p>{t('apps_ocr_disclaimer')}</p>
                              <p>{t('apps_disclaimer')}</p>
                            </div>
                          </div>
                        )}
                      </div>
                    </div>
                  </BlurLoadingBox>
                )}

                {/* No Active Applications Card */}
                <div className="lm-card space-y-3 p-4">
                  <div className="flex items-start gap-3">
                    <FolderOpen className="mt-0.5 h-7 w-7 shrink-0" style={{ color: 'var(--lm-primary)' }} />
                    <div>
                      <h3 className="text-[14px] font-semibold">{t('apps_empty_title')}</h3>
                      <p className="mt-0.5 text-xs" style={{ color: 'var(--lm-on-surface-muted)' }}>
                        {t('apps_empty_subtitle')}
                      </p>
                    </div>
                  </div>
                  <div className="grid gap-2 sm:grid-cols-2">
                    <button type="button" onClick={() => setTab('discover')} className="lm-btn-primary">
                      <Compass className="h-4 w-4" />
                      <span>{t('nav_discover')}</span>
                    </button>
                    <button type="button" onClick={() => setTab('docs')} className="lm-btn-outlined">
                      <FileText className="h-4 w-4" />
                      <span>{t('nav_docs')}</span>
                    </button>
                  </div>
                </div>
              </>
            )}

            {/* ==================== PROFILE ==================== */}
            {tab === 'profile' && (
              <>
                <h1 className="text-[22px] font-bold md:text-[26px]">{t('profile_title')}</h1>

                <div className="grid gap-3.5 lg:grid-cols-2">
                  {/* Profile & Eligibility Details Card */}
                  <div className="lm-card space-y-3 p-4">
                    <div className="flex items-center gap-3">
                      <input
                        ref={photoInputRef}
                        type="file"
                        accept="image/jpeg,image/png,image/webp"
                        className="hidden"
                        onChange={(e) => handleProfilePhotoSelected(e.target.files?.[0])}
                      />
                      <button
                        type="button"
                        onClick={() => photoInputRef.current?.click()}
                        disabled={uploadingPhoto}
                        title="Upload profile photo"
                        aria-label="Upload profile photo"
                        className="group relative h-[64px] w-[64px] shrink-0 rounded-full cursor-pointer focus:outline-none disabled:opacity-60"
                      >
                        {profile?.photo_data_url ? (
                          <img
                            src={profile.photo_data_url}
                            alt={displayName}
                            className="h-full w-full rounded-full object-cover shadow-md transition group-hover:brightness-90"
                          />
                        ) : (
                          <div
                            className="flex h-full w-full items-center justify-center rounded-full text-base font-bold text-white shadow-md transition group-hover:brightness-95"
                            style={{
                              background: 'linear-gradient(135deg, #FF9933 0%, #1D4ED8 52%, #138808 100%)',
                            }}
                          >
                            {displayName.slice(0, 2).toUpperCase()}
                          </div>
                        )}
                        <span
                          className="absolute -bottom-0.5 -right-0.5 flex h-6 w-6 items-center justify-center rounded-full bg-[#FF9933] text-white shadow-md ring-2 ring-white/90 transition group-hover:scale-105"
                        >
                          <Camera className="h-3.5 w-3.5" />
                        </span>
                      </button>
                      <div className="min-w-0 flex-1">
                        <div className="truncate text-[16px] font-bold">{localizedName}</div>
                        <div className="truncate text-xs" style={{ color: 'var(--lm-on-surface-muted)' }}>
                          {localizedLocation}
                        </div>
                        {user.email && (
                          <div className="truncate text-[11px]" style={{ color: 'var(--lm-primary)' }}>
                            {user.email}
                          </div>
                        )}
                        {photoNotice && (
                          <div className="mt-0.5 text-[11px] font-medium" style={{ color: 'var(--lm-verified-fg)' }}>
                            {photoNotice}
                          </div>
                        )}
                      </div>
                    </div>

                    <div className="flex flex-wrap items-center gap-2">
                      <StatusBadge text={t('profile_verified_account')} tone="verified" />
                      <span className="inline-flex items-center gap-1 text-[11px]" style={{ color: 'var(--lm-on-surface-muted)' }}>
                        <Cloud className="h-4 w-4" style={{ color: 'var(--lm-primary)' }} />
                        {t('profile_synced_cloud')}
                      </span>
                    </div>

                    <hr style={{ borderColor: 'var(--lm-outline-variant)' }} />

                    <div className="space-y-1.5 text-[13px]">
                      <h2 className="text-[13px] font-semibold">{t('profile_details')}</h2>
                      <ProfileDetailRow
                        label={t('profile_age_dob')}
                        value={
                          profile?.date_of_birth
                            ? `${profile.age ? `${profile.age} ${t('profile_yrs')} · ` : ''}${profile.date_of_birth}`
                            : t('profile_not_set')
                        }
                      />
                      <ProfileDetailRow label={t('profile_gender')} value={genderDisplay(profile?.gender)} />
                      <ProfileDetailRow
                        label={t('profile_father')}
                        value={localizedFather || t('profile_not_set')}
                      />
                      <ProfileDetailRow
                        label={t('profile_state')}
                        value={localizedDomicileState || t('profile_not_set')}
                      />
                      <ProfileDetailRow
                        label={t('profile_employment')}
                        value={employmentDisplay(profile?.employment_status)}
                      />
                    </div>

                    <button
                      type="button"
                      onClick={() => {
                        setProfileDraft(profile || { full_name: displayName, domicile_state: selectedState, district: selectedDistrict })
                        setShowEditProfile(true)
                      }}
                      className="lm-btn-outlined w-full"
                    >
                      <Edit3 className="h-4 w-4" />
                      <span>{t('profile_edit')}</span>
                    </button>
                  </div>

                  {/* Right Column Cards on Laptop */}
                  <div className="space-y-3.5">
                    {/* DigiLocker Card */}
                    <div className="lm-card space-y-2.5 p-4">
                      <div className="flex items-center justify-between gap-2">
                        <div className="flex items-center gap-2.5">
                          <DigiLockerLogo size={34} />
                          <span className="text-[15px] font-semibold">{t('docs_digilocker_title')}</span>
                        </div>
                        {isDlConnected && <StatusBadge text={t('docs_connected')} tone="verified" />}
                      </div>
                      <p className="text-xs" style={{ color: 'var(--lm-on-surface-muted)' }}>
                        {isDlConnected ? t('docs_already_connected') : t('profile_digilocker_desc')}
                      </p>
                      <button type="button" onClick={() => setTab('docs')} className="lm-btn-primary w-full">
                        {isDlConnected ? t('apps_open_vault') : t('docs_connect_dl')}
                      </button>
                    </div>

                    {/* Appearance & Theme — Modern Icon Cards with Tricolor Accent */}
                    <div className="lm-card space-y-3 p-4">
                      <div className="flex items-center gap-2.5">
                        <span
                          className="flex h-[34px] w-[34px] items-center justify-center rounded-[10px] text-white"
                          style={{
                            background: 'linear-gradient(135deg, #FF9933 0%, #3B82F6 50%, #22C55E 100%)',
                          }}
                        >
                          <Monitor className="h-[18px] w-[18px]" />
                        </span>
                        <h2 className="text-[15px] font-semibold">{t('profile_appearance')}</h2>
                      </div>
                      <div className="grid grid-cols-3 gap-2">
                        {(
                          [
                            ['system', Monitor],
                            ['light', Sun],
                            ['dark', Moon],
                          ] as Array<[ThemePreference, typeof Monitor]>
                        ).map(([mode, ModeIcon]) => {
                          const selected = themePref === mode
                          return (
                            <button
                              key={mode}
                              type="button"
                              onClick={() => setThemePref(mode)}
                              className="flex flex-col items-center gap-1.5 rounded-[14px] px-2 py-3 text-xs font-medium transition cursor-pointer"
                              style={{
                                background: selected ? 'rgba(255,153,51,0.14)' : 'rgba(255,255,255,0.05)',
                                border: selected
                                  ? '1.6px solid #FF9933'
                                  : '1px solid var(--lm-outline-variant)',
                                color: selected ? 'var(--lm-on-surface)' : 'var(--lm-on-surface-muted)',
                              }}
                            >
                              <ModeIcon
                                className="h-5 w-5"
                                style={{ color: selected ? '#FF9933' : 'var(--lm-on-surface-muted)' }}
                              />
                              <span>{t(`profile_theme_${mode}`)}</span>
                            </button>
                          )
                        })}
                      </div>
                    </div>

                    {/* Preferred Language (23 Indic Languages) — Modern Interactive Row */}
                    <button
                      type="button"
                      onClick={() => setShowLangSheet(true)}
                      className="lm-card lm-card-interactive flex w-full items-center gap-3 p-4 text-left cursor-pointer"
                    >
                      <span
                        className="flex h-10 w-10 shrink-0 items-center justify-center rounded-[12px] text-white"
                        style={{
                          background: 'linear-gradient(135deg, #FF9933 0%, #3B82F6 50%, #22C55E 100%)',
                        }}
                      >
                        <Globe className="h-5 w-5" />
                      </span>
                      <div className="min-w-0 flex-1">
                        <div className="truncate text-[14px] font-semibold">{t('profile_language')}</div>
                        <div className="text-xs font-medium" style={{ color: '#FF9933' }}>
                          {INDIC_LANGUAGES.find((l) => l.code === langCode)?.nativeName || 'English'} ·{' '}
                          {INDIC_LANGUAGES.find((l) => l.code === langCode)?.englishName || 'English'}
                        </div>
                        <div className="truncate text-[10.5px]" style={{ color: 'var(--lm-on-surface-muted)' }}>
                          {t('profile_sarvam_note')}
                        </div>
                      </div>
                      <ChevronRight className="h-5 w-5 shrink-0 opacity-60" />
                    </button>
                    {showLangSheet && (
                      <LanguagePickerModal
                        selectedCode={langCode}
                        onSelect={(code) => {
                          setLangCode(code)
                          setShowLangSheet(false)
                        }}
                        onClose={() => setShowLangSheet(false)}
                        t={t}
                      />
                    )}

                    {/* Log Out */}
                    <button
                      type="button"
                      onClick={handleSignOut}
                      className="lm-btn-outlined w-full !h-12 !rounded-[14px]"
                      style={{ color: 'var(--lm-danger-fg)' }}
                    >
                      <LogOut className="h-[18px] w-[18px]" />
                      <span>{t('sign_out')}</span>
                    </button>
                  </div>
                </div>
              </>
            )}
          </div>
        </BlurLoadingBox>
      </main>

      {/* Floating Glassmorphic Mobile Bottom Navigation Capsule */}
      <nav
        className="lm-bottom-nav-floating fixed inset-x-3.5 z-30 flex items-center justify-around rounded-[30px] px-2 py-2 md:hidden"
        style={{ bottom: 'max(12px, env(safe-area-inset-bottom))' }}
      >
        {navItems.map((item) => {
          const Icon = item.icon
          const active = tab === item.id
          return (
            <button
              key={item.id}
              type="button"
              onClick={() => setTab(item.id)}
              className="flex min-w-0 flex-1 flex-col items-center justify-center gap-0.5 cursor-pointer"
            >
              <span
                className={`lm-nav-pill ${active ? 'lm-nav-pill-active' : ''}`}
                style={active ? undefined : { color: 'var(--lm-on-surface-variant)' }}
              >
                <Icon className="h-[20px] w-[20px]" />
              </span>
              <span
                className={`max-w-[68px] truncate text-[10.5px] ${active ? 'font-semibold' : 'font-medium'}`}
                style={{ color: active ? 'var(--lm-secondary)' : 'var(--lm-on-surface-variant)' }}
              >
                {item.label}
              </span>
            </button>
          )
        })}
      </nav>

      {/* Location Picker Modal Sheet */}
      {showLocationSheet && (
        <ModalSheet title={t('select_state_district')} onClose={() => setShowLocationSheet(false)}>
          <div className="space-y-4">
            <StateDistrictDropdownPair
              selectedState={locDraftState}
              selectedDistrict={locDraftDistrict}
              onStateChange={setLocDraftState}
              onDistrictChange={setLocDraftDistrict}
              t={t}
            />
            <button
              type="button"
              onClick={() => {
                setSelectedState(locDraftState)
                setSelectedDistrict(locDraftDistrict)
                setShowLocationSheet(false)
              }}
              className="lm-btn-primary w-full"
            >
              {t('apply_location')}
            </button>
          </div>
        </ModalSheet>
      )}

      {/* Scheme Detail Modal Sheet */}
      {activeSchemeDetail && (
        <ModalSheet title={activeSchemeDetail.name} onClose={() => setActiveSchemeDetail(null)}>
          <div className="space-y-3">
            <div className="flex flex-wrap items-center gap-2">
              <StatusBadge
                text={
                  (activeSchemeDetail.jurisdiction || '').toUpperCase() === 'STATE'
                    ? activeSchemeDetail.state_name || t('jurisdiction_state')
                    : t('jurisdiction_central')
                }
                tone={
                  (activeSchemeDetail.jurisdiction || '').toUpperCase() === 'STATE' ? 'saffron' : 'primary'
                }
              />
              <StatusBadge text={t('discover_source_verified')} tone="verified" />
            </div>
            <p className="text-xs font-medium" style={{ color: 'var(--lm-primary)' }}>
              {activeSchemeDetail.department}
            </p>
            <p className="text-sm leading-relaxed">{activeSchemeDetail.benefit_summary}</p>
            <SchemeExplainerPlayer
              schemeId={activeSchemeDetail.scheme_id}
              langCode={langCode}
              langLabel={INDIC_LANGUAGES.find((l) => l.code === langCode)?.nativeName || langCode.toUpperCase()}
            />
            <div className="space-y-1">
              <h4 className="text-sm font-semibold">{t('discover_conditions')}</h4>
              <p className="text-xs" style={{ color: 'var(--lm-on-surface-variant)' }}>
                {activeSchemeDetail.eligibility_summary}
              </p>
            </div>
            {activeSchemeDetail.required_documents?.length > 0 && (
              <div className="space-y-1">
                <h4 className="text-sm font-semibold">{t('discover_required_docs')}</h4>
                <ul className="space-y-1 text-xs" style={{ color: 'var(--lm-on-surface-variant)' }}>
                  {activeSchemeDetail.required_documents.map((docName, idx) => (
                    <li key={idx}>• {docName.replace(/_/g, ' ')}</li>
                  ))}
                </ul>
              </div>
            )}
            {activeSchemeDetail.last_verified_date && (
              <p className="text-[11px]" style={{ color: 'var(--lm-on-surface-muted)' }}>
                {t('discover_last_verified')}: {activeSchemeDetail.last_verified_date}
              </p>
            )}
            <div className="space-y-2 pt-2">
              <button
                type="button"
                onClick={() => {
                  setSelectedSchemeId(activeSchemeDetail.scheme_id)
                  setActiveSchemeDetail(null)
                  setTab('apps')
                }}
                className="lm-btn-primary w-full"
              >
                <ShieldCheck className="h-4 w-4" />
                <span>{t('apps_check_title')}</span>
              </button>
              <button
                type="button"
                onClick={() => {
                  setActiveSchemeDetail(null)
                  setTab('docs')
                }}
                className="lm-btn-outlined w-full"
              >
                <span>{t('discover_verify_digilocker')}</span>
              </button>
              {activeSchemeDetail.application_url && (
                <a
                  href={activeSchemeDetail.application_url}
                  target="_blank"
                  rel="noreferrer"
                  className="lm-btn-outlined w-full no-underline"
                >
                  <span>{t('discover_open_portal')}</span>
                  <ExternalLink className="h-4 w-4" />
                </a>
              )}
            </div>
          </div>
        </ModalSheet>
      )}

      {/* Edit Profile Modal Sheet */}
      {showEditProfile && (
        <ModalSheet title={t('profile_edit')} onClose={() => setShowEditProfile(false)}>
          <div className="space-y-3">
            <p className="text-[11px]" style={{ color: 'var(--lm-on-surface-muted)' }}>
              {t('profile_aadhaar_sync_note')}
            </p>
            <div className="flex items-center gap-3 rounded-xl p-2.5" style={{ background: 'var(--lm-subsurface)' }}>
              {profile?.photo_data_url ? (
                <img
                  src={profile.photo_data_url}
                  alt={displayName}
                  className="h-12 w-12 shrink-0 rounded-full object-cover"
                />
              ) : (
                <div
                  className="flex h-12 w-12 shrink-0 items-center justify-center rounded-full text-sm font-bold text-white"
                  style={{ background: 'linear-gradient(135deg, #FF9933 0%, #1D4ED8 52%, #138808 100%)' }}
                >
                  {displayName.slice(0, 2).toUpperCase()}
                </div>
              )}
              <div className="flex flex-wrap gap-2">
                <button
                  type="button"
                  disabled={uploadingPhoto}
                  onClick={() => photoInputRef.current?.click()}
                  className="lm-btn-outlined !min-h-[34px] !px-3 !py-1 !text-xs"
                >
                  <Camera className="h-3.5 w-3.5" />
                  <span>{uploadingPhoto ? 'Uploading…' : 'Upload Photo'}</span>
                </button>
                {profile?.photo_data_url && (
                  <button
                    type="button"
                    disabled={uploadingPhoto}
                    onClick={handleRemoveProfilePhoto}
                    className="rounded-lg px-2.5 py-1 text-xs font-medium hover:opacity-80 cursor-pointer"
                    style={{ color: 'var(--lm-danger-fg)' }}
                  >
                    Remove
                  </button>
                )}
              </div>
            </div>
            <label className="block space-y-1">
              <span className="text-xs font-medium" style={{ color: 'var(--lm-on-surface-muted)' }}>
                Full Name
              </span>
              <div className="relative">
                <input
                  value={profileDraft.full_name || ''}
                  onChange={(e) => setProfileDraft({ ...profileDraft, full_name: e.target.value })}
                  className="lm-input !pr-11"
                />
                <div className="absolute right-2 top-1/2 -translate-y-1/2">
                  <DictateMicButton
                    contextType="profile_name"
                    languageCode="en-IN"
                    onResult={(txt) => setProfileDraft((p) => ({ ...p, full_name: txt }))}
                  />
                </div>
              </div>
            </label>
            <StateDistrictDropdownPair
              selectedState={profileDraft.domicile_state || selectedState}
              selectedDistrict={profileDraft.district || selectedDistrict}
              onStateChange={(st) => setProfileDraft({ ...profileDraft, domicile_state: st })}
              onDistrictChange={(dt) => setProfileDraft({ ...profileDraft, district: dt })}
              t={t}
            />
            <div className="grid gap-3 sm:grid-cols-2">
              <label className="block space-y-1">
                <span className="text-xs font-medium" style={{ color: 'var(--lm-on-surface-muted)' }}>
                  {t('field_dob')} (DD-MM-YYYY)
                </span>
                <input
                  value={profileDraft.date_of_birth || ''}
                  onChange={(e) => setProfileDraft({ ...profileDraft, date_of_birth: e.target.value })}
                  placeholder="29-01-2004"
                  className="lm-input"
                />
              </label>
              <label className="block space-y-1">
                <span className="text-xs font-medium" style={{ color: 'var(--lm-on-surface-muted)' }}>
                  {t('profile_father')}
                </span>
                <div className="relative">
                  <input
                    value={profileDraft.father_name || ''}
                    onChange={(e) => setProfileDraft({ ...profileDraft, father_name: e.target.value })}
                    className="lm-input !pr-11"
                  />
                  <div className="absolute right-2 top-1/2 -translate-y-1/2">
                    <DictateMicButton
                      contextType="profile_name"
                      languageCode="en-IN"
                      onResult={(txt) => setProfileDraft((p) => ({ ...p, father_name: txt }))}
                    />
                  </div>
                </div>
              </label>
            </div>
            <div className="space-y-1.5">
              <span className="text-xs font-medium" style={{ color: 'var(--lm-on-surface-muted)' }}>
                {t('profile_gender')}
              </span>
              <div className="flex flex-wrap gap-2">
                {GENDER_OPTIONS.map(([val, labelKey]) => (
                  <FilterChip
                    key={val}
                    label={t(labelKey)}
                    selected={(profileDraft.gender || '').toLowerCase() === val.toLowerCase()}
                    onClick={() => setProfileDraft({ ...profileDraft, gender: val })}
                  />
                ))}
              </div>
            </div>
            <div className="space-y-1.5">
              <span className="text-xs font-medium" style={{ color: 'var(--lm-on-surface-muted)' }}>
                {t('profile_employment')}
              </span>
              <div className="flex flex-wrap gap-2">
                {EMPLOYMENT_OPTIONS.map(([val, labelKey]) => (
                  <FilterChip
                    key={val}
                    label={t(labelKey)}
                    selected={profileDraft.employment_status === val}
                    onClick={() => setProfileDraft({ ...profileDraft, employment_status: val })}
                  />
                ))}
              </div>
            </div>
            <div className="flex gap-2 pt-2">
              <button type="button" onClick={() => setShowEditProfile(false)} className="lm-btn-outlined flex-1">
                {t('cancel')}
              </button>
              <button
                type="button"
                disabled={savingProfile}
                onClick={handleSaveProfile}
                className="lm-btn-primary flex-1"
              >
                {savingProfile ? 'Saving…' : t('save')}
              </button>
            </div>
          </div>
        </ModalSheet>
      )}
      {voiceLaunch.open && (
        <VoiceAssistantOverlay
          langCode={langCode}
          onLanguageChange={setLangCode}
          firstName={displayName.split(' ')[0]}
          stateName={selectedState}
          districtName={selectedDistrict}
          ageBand={profile?.age ? `${profile.age} yrs` : undefined}
          initialMode={voiceLaunch.mode}
          initialPrompt={voiceLaunch.prompt}
          onClose={() => setVoiceLaunch({ open: false, mode: 'chat', prompt: null })}
          t={t}
        />
      )}
    </div>
  )
}

function ProfileDetailRow({ label, value }: { label: string; value: string }) {
  return (
    <div className="flex items-center justify-between gap-4 py-0.5">
      <span style={{ color: 'var(--lm-on-surface-muted)' }}>{label}</span>
      <span className="min-w-0 break-words text-right font-semibold" style={{ color: 'var(--lm-on-surface)' }}>
        {value}
      </span>
    </div>
  )
}
