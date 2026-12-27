import { useEffect, useRef, useState, type ClipboardEvent, type KeyboardEvent, type ReactNode } from 'react'
import type { User } from 'firebase/auth'
import { Loader2, Mail, ShieldAlert, ShieldCheck } from 'lucide-react'
import { api } from '../lib/api'

function maskEmailFallback(email: string | null): string {
  const clean = (email || '').trim()
  if (!clean.includes('@')) return '***'
  const [local, domain] = clean.split('@', 2)
  const prefix = local.length <= 2 ? local.slice(0, 1) : local.slice(0, 2)
  return `${prefix}***@${domain}`
}

export function VaultAuthGate({
  user,
  isUnlocked,
  onUnlock,
  t,
  children,
}: {
  user: User
  isUnlocked: boolean
  onUnlock: (vaultToken: string, expiresAtSec: number) => void
  t: (key: string) => string
  children: ReactNode
}) {
  const [emailMasked, setEmailMasked] = useState(() => maskEmailFallback(user.email))
  const [otpConfigured, setOtpConfigured] = useState<boolean | null>(null)
  const [step, setStep] = useState<'request' | 'verify'>('request')
  const [digits, setDigits] = useState<string[]>(['', '', '', '', '', ''])
  const [cooldown, setCooldown] = useState(0)
  const [isBusy, setIsBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const inputRefs = useRef<Array<HTMLInputElement | null>>([])

  useEffect(() => {
    if (isUnlocked) return
    let active = true
    api
      .getVaultStatus()
      .then((st) => {
        if (!active) return
        setOtpConfigured(st.otp_configured)
        if (st.email_masked) setEmailMasked(st.email_masked)
      })
      .catch(() => {
        if (!active) return
        setOtpConfigured(null)
      })
    return () => {
      active = false
    }
  }, [isUnlocked, user.uid])

  useEffect(() => {
    if (cooldown <= 0) return
    const timer = window.setTimeout(() => setCooldown((c) => Math.max(0, c - 1)), 1000)
    return () => window.clearTimeout(timer)
  }, [cooldown])

  const sendOtp = async () => {
    setError(null)
    setIsBusy(true)
    try {
      const res = await api.sendVaultOtp()
      if (res.email_masked) setEmailMasked(res.email_masked)
      setStep('verify')
      setDigits(['', '', '', '', '', ''])
      setCooldown(res.resend_after_seconds || 60)
      window.setTimeout(() => inputRefs.current[0]?.focus(), 80)
    } catch (err) {
      setError(err instanceof Error ? err.message : t('vault_auth_failed'))
    } finally {
      setIsBusy(false)
    }
  }

  const verifyCode = async (overrideCode?: string) => {
    const code = (overrideCode ?? digits.join('')).trim()
    if (code.length !== 6) return
    setError(null)
    setIsBusy(true)
    try {
      const res = await api.verifyVaultOtp(code)
      if (res.unlocked) {
        onUnlock(res.vault_token, res.expires_at)
      } else {
        setError(t('vault_auth_failed'))
      }
    } catch (err) {
      setError(err instanceof Error ? err.message : t('vault_auth_failed'))
      setDigits(['', '', '', '', '', ''])
      window.setTimeout(() => inputRefs.current[0]?.focus(), 60)
    } finally {
      setIsBusy(false)
    }
  }

  const handleDigitChange = (idx: number, raw: string) => {
    const val = raw.replace(/\D/g, '').slice(-1)
    const next = [...digits]
    next[idx] = val
    setDigits(next)
    if (val && idx < 5) {
      inputRefs.current[idx + 1]?.focus()
    }
    const joined = next.join('')
    if (joined.length === 6 && next.every(Boolean)) {
      verifyCode(joined)
    }
  }

  const handleKeyDown = (idx: number, e: KeyboardEvent<HTMLInputElement>) => {
    if (e.key === 'Backspace' && !digits[idx] && idx > 0) {
      inputRefs.current[idx - 1]?.focus()
    } else if (e.key === 'Enter') {
      verifyCode()
    }
  }

  const handlePaste = (e: ClipboardEvent<HTMLInputElement>) => {
    const pasted = e.clipboardData.getData('text').replace(/\D/g, '').slice(0, 6)
    if (!pasted) return
    e.preventDefault()
    const next = ['', '', '', '', '', '']
    for (let i = 0; i < pasted.length; i++) next[i] = pasted[i]
    setDigits(next)
    if (pasted.length === 6) {
      verifyCode(pasted)
    } else {
      inputRefs.current[pasted.length]?.focus()
    }
  }

  if (isUnlocked) return <>{children}</>

  const codeComplete = digits.every((d) => d.length === 1)

  return (
    <div className="mx-auto flex w-full max-w-md flex-col items-center justify-center py-6 sm:py-12">
      <div className="lm-card flex w-full flex-col items-center space-y-4 p-6 text-center sm:p-7">
        <div
          className="flex h-16 w-16 items-center justify-center rounded-full"
          style={{ background: 'var(--lm-primary-container)', color: 'var(--lm-primary)' }}
        >
          {step === 'request' ? <Mail className="h-8 w-8" /> : <ShieldCheck className="h-8 w-8" />}
        </div>

        <div className="space-y-1.5">
          <h2 className="text-xl font-bold">{t('vault_locked_title')}</h2>
          <p className="text-xs leading-relaxed" style={{ color: 'var(--lm-on-surface-muted)' }}>
            {step === 'request'
              ? t('vault_locked_subtitle')
              : `${t('vault_otp_sent_to')} ${emailMasked}`}
          </p>
        </div>

        {step === 'request' && (
          <div
            className="lm-subsurface flex w-full items-center justify-center gap-2 px-3 py-2.5 text-sm font-semibold"
            style={{ color: 'var(--lm-on-surface)' }}
          >
            <Mail className="h-4 w-4 shrink-0" style={{ color: 'var(--lm-primary)' }} />
            <span className="truncate">{emailMasked}</span>
          </div>
        )}

        {otpConfigured === false && (
          <div
            className="flex w-full items-start gap-2 rounded-[12px] px-3 py-2.5 text-left text-xs"
            style={{ background: 'var(--lm-pending-bg)', color: 'var(--lm-pending-fg)' }}
          >
            <ShieldAlert className="mt-0.5 h-4 w-4 shrink-0" />
            <span>{t('vault_otp_not_configured')}</span>
          </div>
        )}

        {error && (
          <div
            className="flex w-full items-start gap-2 rounded-[12px] px-3 py-2 text-left text-xs"
            style={{ background: 'var(--lm-danger-bg)', color: 'var(--lm-danger-fg)' }}
          >
            <ShieldAlert className="mt-0.5 h-4 w-4 shrink-0" />
            <span>{error}</span>
          </div>
        )}

        {step === 'request' ? (
          <button
            type="button"
            onClick={sendOtp}
            disabled={isBusy || otpConfigured === false}
            className="lm-btn-primary w-full"
          >
            {isBusy ? (
              <>
                <Loader2 className="h-4 w-4 animate-spin" />
                <span>{t('vault_sending_otp')}</span>
              </>
            ) : (
              <>
                <Mail className="h-4 w-4" />
                <span>{t('vault_send_otp')}</span>
              </>
            )}
          </button>
        ) : (
          <div className="w-full space-y-4">
            <div className="flex justify-center gap-2">
              {digits.map((d, idx) => (
                <input
                  key={idx}
                  ref={(el) => {
                    inputRefs.current[idx] = el
                  }}
                  type="text"
                  inputMode="numeric"
                  autoComplete={idx === 0 ? 'one-time-code' : 'off'}
                  maxLength={1}
                  value={d}
                  onChange={(e) => handleDigitChange(idx, e.target.value)}
                  onKeyDown={(e) => handleKeyDown(idx, e)}
                  onPaste={handlePaste}
                  aria-label={`Digit ${idx + 1}`}
                  className="lm-input !h-12 !w-11 !px-0 text-center text-lg font-bold sm:!w-12"
                />
              ))}
            </div>

            <button
              type="button"
              onClick={() => verifyCode()}
              disabled={isBusy || !codeComplete}
              className="lm-btn-primary w-full"
            >
              {isBusy ? (
                <>
                  <Loader2 className="h-4 w-4 animate-spin" />
                  <span>{t('vault_verifying_otp')}</span>
                </>
              ) : (
                <span>{t('vault_verify_otp')}</span>
              )}
            </button>

            <div className="text-xs">
              {cooldown > 0 ? (
                <span style={{ color: 'var(--lm-on-surface-muted)' }}>
                  {t('vault_resend_in')} {cooldown}s
                </span>
              ) : (
                <button
                  type="button"
                  onClick={sendOtp}
                  disabled={isBusy}
                  className="font-semibold hover:underline cursor-pointer"
                  style={{ color: 'var(--lm-primary)' }}
                >
                  {t('vault_resend_otp')}
                </button>
              )}
            </div>
          </div>
        )}

        <p className="text-[11px]" style={{ color: 'var(--lm-on-surface-muted)' }}>
          {t('vault_security_note')}
        </p>
      </div>
    </div>
  )
}
