import { useEffect, useState, type ReactNode } from 'react'
import { reauthenticateWithPopup, type User } from 'firebase/auth'
import { Fingerprint, Lock, ShieldAlert } from 'lucide-react'
import { googleProvider } from '../lib/firebase'
import { GoogleLogo } from './BrandIcons'

const credKey = (uid: string) => `lm_vault_webauthn_id_${uid}`

function bytesToBase64(bytes: Uint8Array): string {
  let bin = ''
  bytes.forEach((b) => {
    bin += String.fromCharCode(b)
  })
  return btoa(bin)
}

function base64ToBytes(b64: string): Uint8Array {
  const bin = atob(b64)
  const out = new Uint8Array(bin.length)
  for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i)
  return out
}

function toArrayBuffer(u8: Uint8Array): ArrayBuffer {
  const copy = new Uint8Array(u8.byteLength)
  copy.set(u8)
  return copy.buffer
}

async function isPlatformBiometricAvailable(): Promise<boolean> {
  if (typeof window === 'undefined' || !window.PublicKeyCredential) return false
  try {
    return await PublicKeyCredential.isUserVerifyingPlatformAuthenticatorAvailable()
  } catch {
    return false
  }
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
  onUnlock: () => void
  t: (key: string) => string
  children: ReactNode
}) {
  const [biometricSupported, setBiometricSupported] = useState(false)
  const [hasEnrolledBiometric, setHasEnrolledBiometric] = useState(false)
  const [isBusy, setIsBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    let active = true
    const storedId = localStorage.getItem(credKey(user.uid))
    setHasEnrolledBiometric(Boolean(storedId))

    isPlatformBiometricAvailable().then((avail) => {
      if (!active) return
      setBiometricSupported(avail)
    })
    return () => {
      active = false
    }
  }, [user.uid])

  const unlockWithBiometric = async () => {
    setError(null)
    setIsBusy(true)
    try {
      const storedB64 = localStorage.getItem(credKey(user.uid))
      const challenge = crypto.getRandomValues(new Uint8Array(32))

      if (!storedB64) {
        // First-time platform biometric/screen-lock enrollment for this browser device
        const created = (await navigator.credentials.create({
          publicKey: {
            challenge: toArrayBuffer(challenge),
            rp: { name: 'LokMitra Docs Vault' },
            user: {
              id: toArrayBuffer(new TextEncoder().encode(user.uid)),
              name: user.email || user.uid,
              displayName: user.displayName || 'Citizen',
            },
            pubKeyCredParams: [
              { type: 'public-key', alg: -7 }, // ES256
              { type: 'public-key', alg: -257 }, // RS256
            ],
            authenticatorSelection: {
              authenticatorAttachment: 'platform',
              userVerification: 'required',
              residentKey: 'preferred',
            },
            timeout: 60000,
          },
        })) as PublicKeyCredential | null

        if (created?.rawId) {
          localStorage.setItem(credKey(user.uid), bytesToBase64(new Uint8Array(created.rawId)))
          setHasEnrolledBiometric(true)
          onUnlock()
          return
        }
        setError(t('vault_auth_failed'))
        return
      }

      const rawIdBytes = base64ToBytes(storedB64)
      const assertion = await navigator.credentials.get({
        publicKey: {
          challenge: toArrayBuffer(challenge),
          allowCredentials: [
            {
              type: 'public-key',
              id: toArrayBuffer(rawIdBytes),
              transports: ['internal'],
            },
          ],
          userVerification: 'required',
          timeout: 60000,
        },
      })

      if (assertion) {
        onUnlock()
      } else {
        setError(t('vault_auth_failed'))
      }
    } catch (err) {
      const name = err instanceof Error ? err.name : ''
      if (name === 'NotAllowedError' || name === 'AbortError') {
        setError(t('vault_auth_cancelled'))
      } else if (name === 'InvalidStateError') {
        localStorage.removeItem(credKey(user.uid))
        setHasEnrolledBiometric(false)
        setError(t('vault_auth_failed'))
      } else {
        setError(t('vault_auth_failed'))
      }
    } finally {
      setIsBusy(false)
    }
  }

  const unlockWithGoogleReauth = async () => {
    setError(null)
    setIsBusy(true)
    try {
      await reauthenticateWithPopup(user, googleProvider)
      onUnlock()
    } catch {
      setError(t('vault_auth_failed'))
    } finally {
      setIsBusy(false)
    }
  }

  if (isUnlocked) return <>{children}</>

  return (
    <div className="mx-auto flex w-full max-w-md flex-col items-center justify-center py-8 sm:py-14">
      <div className="lm-card flex w-full flex-col items-center space-y-4 p-7 text-center">
        <div
          className="flex h-16 w-16 items-center justify-center rounded-full"
          style={{ background: 'var(--lm-primary-container)', color: 'var(--lm-primary)' }}
        >
          {biometricSupported ? <Fingerprint className="h-8 w-8" /> : <Lock className="h-8 w-8" />}
        </div>

        <div className="space-y-1.5">
          <h2 className="text-xl font-bold">{t('vault_locked_title')}</h2>
          <p className="text-xs leading-relaxed" style={{ color: 'var(--lm-on-surface-muted)' }}>
            {t('vault_locked_subtitle')}
          </p>
        </div>

        {error && (
          <div
            className="flex w-full items-center gap-2 rounded-[12px] px-3 py-2 text-left text-xs"
            style={{ background: 'var(--lm-danger-bg)', color: 'var(--lm-danger-fg)' }}
          >
            <ShieldAlert className="h-4 w-4 shrink-0" />
            <span>{error}</span>
          </div>
        )}

        <div className="w-full space-y-2.5 pt-1">
          {biometricSupported && (
            <button
              type="button"
              onClick={unlockWithBiometric}
              disabled={isBusy}
              className="lm-btn-primary w-full"
            >
              <Fingerprint className="h-[18px] w-[18px]" />
              <span>
                {hasEnrolledBiometric ? t('vault_unlock_biometric') : t('vault_setup_biometric')}
              </span>
            </button>
          )}

          <button
            type="button"
            onClick={unlockWithGoogleReauth}
            disabled={isBusy}
            className={biometricSupported ? 'lm-btn-outlined w-full' : 'lm-btn-primary w-full'}
            style={biometricSupported ? { color: 'var(--lm-on-surface)' } : undefined}
          >
            <GoogleLogo size={18} />
            <span>{t('vault_verify_google')}</span>
          </button>
        </div>

        <p className="text-[11px]" style={{ color: 'var(--lm-on-surface-muted)' }}>
          {t('vault_security_note')}
        </p>
      </div>
    </div>
  )
}
