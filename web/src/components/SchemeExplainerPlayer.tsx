import { useEffect, useRef, useState } from 'react'
import { Headphones, Loader2, Pause, Play } from 'lucide-react'
import { api, type SchemeExplainer } from '../lib/api'

function fmtTime(sec: number): string {
  const s = Math.max(0, Math.floor(sec))
  return `${Math.floor(s / 60)}:${String(s % 60).padStart(2, '0')}`
}

export function SchemeExplainerPlayer({
  schemeId,
  langCode,
  langLabel,
}: {
  schemeId: string
  langCode: string
  langLabel: string
}) {
  const [data, setData] = useState<SchemeExplainer | null>(null)
  const [loading, setLoading] = useState(false)
  const [playing, setPlaying] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [progress, setProgress] = useState(0)
  const [currentSec, setCurrentSec] = useState(0)
  const [durationSec, setDurationSec] = useState(0)
  const [speed, setSpeed] = useState<1 | 1.25>(1)
  const audioRef = useRef<HTMLAudioElement | null>(null)

  const cleanupAudio = () => {
    if (audioRef.current) {
      audioRef.current.pause()
      audioRef.current = null
    }
    setPlaying(false)
  }

  useEffect(() => {
    return () => cleanupAudio()
  }, [schemeId, langCode])

  const loadAndPlay = async () => {
    if (playing && audioRef.current) {
      audioRef.current.pause()
      setPlaying(false)
      return
    }
    if (audioRef.current && data?.audio_base64) {
      audioRef.current.playbackRate = speed
      audioRef.current.play().catch(() => {})
      setPlaying(true)
      return
    }

    setLoading(true)
    setError(null)
    try {
      const res = data || (await api.getSchemeExplainer(schemeId, langCode))
      setData(res)
      if (!res.audio_base64) {
        setError('Audio brief unavailable right now — read the transcript below.')
        return
      }
      const audio = new Audio(`data:${res.mime_type || 'audio/wav'};base64,${res.audio_base64}`)
      audio.playbackRate = speed
      audioRef.current = audio
      audio.onloadedmetadata = () => setDurationSec(audio.duration || res.duration_estimate_seconds)
      audio.ontimeupdate = () => {
        const dur = audio.duration || res.duration_estimate_seconds || 1
        setCurrentSec(audio.currentTime)
        setDurationSec(dur)
        setProgress(Math.min(100, (audio.currentTime / dur) * 100))
      }
      audio.onended = () => {
        setPlaying(false)
        setProgress(100)
      }
      audio.onerror = () => {
        setPlaying(false)
        setError('Could not play audio clip.')
      }
      await audio.play()
      setPlaying(true)
    } catch {
      setError('Could not load audio brief.')
    } finally {
      setLoading(false)
    }
  }

  const toggleSpeed = () => {
    const next: 1 | 1.25 = speed === 1 ? 1.25 : 1
    setSpeed(next)
    if (audioRef.current) audioRef.current.playbackRate = next
  }

  const currentMs = currentSec * 1000
  const activeCue =
    data?.captions?.find((c) => currentMs >= c.start_ms && currentMs <= c.end_ms) ||
    data?.captions?.[0] ||
    null

  return (
    <div
      className="space-y-2.5 rounded-2xl p-3"
      style={{
        background: 'var(--lm-subsurface)',
        border: '1px solid var(--lm-outline-variant)',
      }}
    >
      <div className="flex items-center justify-between gap-2">
        <div className="flex min-w-0 items-center gap-2">
          <Headphones className="h-4 w-4 shrink-0" style={{ color: 'var(--lm-primary)' }} />
          <span className="truncate text-xs font-semibold" style={{ color: 'var(--lm-on-surface)' }}>
            Listen in {langLabel}
          </span>
        </div>
        <span
          className="shrink-0 rounded-full px-2 py-0.5 text-[10px] font-semibold"
          style={{
            background: 'var(--lm-secondary-container)',
            color: 'var(--lm-on-secondary-container)',
          }}
        >
          {data?.provider === 'sarvam_content_studio' ? 'Content Studio' : 'Content Studio · bulbul:v3'}
        </span>
      </div>

      <div className="flex items-center gap-2.5">
        <button
          type="button"
          onClick={loadAndPlay}
          disabled={loading}
          className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full text-white shadow-sm transition hover:opacity-90 disabled:opacity-50 cursor-pointer"
          style={{ background: 'linear-gradient(135deg, #FF9933 0%, #138808 100%)' }}
          aria-label={playing ? 'Pause audio brief' : 'Play audio brief'}
        >
          {loading ? (
            <Loader2 className="h-4 w-4 animate-spin" />
          ) : playing ? (
            <Pause className="h-4 w-4" />
          ) : (
            <Play className="ml-0.5 h-4 w-4" />
          )}
        </button>

        <div className="min-w-0 flex-1 space-y-1">
          <div
            className="h-1.5 w-full overflow-hidden rounded-full"
            style={{ background: 'var(--lm-outline-variant)' }}
          >
            <div
              className="h-full rounded-full transition-all duration-150"
              style={{
                width: `${progress}%`,
                background: 'linear-gradient(90deg, #FF9933 0%, #1D4ED8 50%, #22C55E 100%)',
              }}
            />
          </div>
          <div className="flex items-center justify-between text-[10px]" style={{ color: 'var(--lm-on-surface-muted)' }}>
            <span>{fmtTime(currentSec)}</span>
            <span>{durationSec > 0 ? fmtTime(durationSec) : data ? fmtTime(data.duration_estimate_seconds) : 'Audio brief'}</span>
          </div>
        </div>

        <button
          type="button"
          onClick={toggleSpeed}
          className="shrink-0 rounded-full px-2 py-1 text-[10px] font-bold transition hover:opacity-80 cursor-pointer"
          style={{
            border: '1px solid var(--lm-outline)',
            color: 'var(--lm-on-surface-variant)',
          }}
        >
          {speed}×
        </button>
      </div>

      {error && (
        <p className="text-[11px]" style={{ color: 'var(--lm-danger-fg)' }}>
          {error}
        </p>
      )}

      {data && (activeCue?.text || data.script_text) && (
        <p
          className="rounded-xl px-2.5 py-2 text-[11.5px] leading-relaxed"
          style={{
            background: 'var(--lm-card-bg)',
            color: 'var(--lm-on-surface-variant)',
          }}
        >
          {activeCue?.text || data.script_text}
        </p>
      )}
    </div>
  )
}
