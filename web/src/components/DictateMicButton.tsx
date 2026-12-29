import { useEffect, useRef, useState } from 'react'
import { Loader2, Mic, Square } from 'lucide-react'
import { api } from '../lib/api'

async function encodeBlobToWav16k(blob: Blob): Promise<Blob> {
  const AudioCtx = window.AudioContext || (window as unknown as { webkitAudioContext: typeof AudioContext }).webkitAudioContext
  const ctx = new AudioCtx()
  try {
    const arr = await blob.arrayBuffer()
    const decoded = await ctx.decodeAudioData(arr.slice(0))
    const targetRate = 16000
    const len = Math.max(1, Math.ceil(decoded.duration * targetRate))
    const offline = new OfflineAudioContext(1, len, targetRate)
    const src = offline.createBufferSource()
    src.buffer = decoded
    src.connect(offline.destination)
    src.start(0)
    const rendered = await offline.startRendering()
    const samples = rendered.getChannelData(0)

    const buf = new ArrayBuffer(44 + samples.length * 2)
    const view = new DataView(buf)
    const writeStr = (off: number, s: string) => {
      for (let i = 0; i < s.length; i++) view.setUint8(off + i, s.charCodeAt(i))
    }
    writeStr(0, 'RIFF')
    view.setUint32(4, 36 + samples.length * 2, true)
    writeStr(8, 'WAVE')
    writeStr(12, 'fmt ')
    view.setUint32(16, 16, true)
    view.setUint16(20, 1, true)
    view.setUint16(22, 1, true)
    view.setUint32(24, targetRate, true)
    view.setUint32(28, targetRate * 2, true)
    view.setUint16(32, 2, true)
    view.setUint16(34, 16, true)
    writeStr(36, 'data')
    view.setUint32(40, samples.length * 2, true)
    let off = 44
    for (let i = 0; i < samples.length; i++, off += 2) {
      const s = Math.max(-1, Math.min(1, samples[i]))
      view.setInt16(off, s < 0 ? s * 0x8000 : s * 0x7fff, true)
    }
    return new Blob([buf], { type: 'audio/wav' })
  } finally {
    await ctx.close().catch(() => {})
  }
}

export function DictateMicButton({
  contextType = 'search',
  languageCode = 'auto',
  onResult,
  className = '',
}: {
  contextType?: 'search' | 'profile_name' | 'chat' | 'notes'
  languageCode?: string
  onResult: (text: string) => void
  className?: string
}) {
  const [listening, setListening] = useState(false)
  const [busy, setBusy] = useState(false)
  const recRef = useRef<MediaRecorder | null>(null)
  const streamRef = useRef<MediaStream | null>(null)
  const chunksRef = useRef<Blob[]>([])

  useEffect(() => {
    return () => {
      try {
        recRef.current?.stop()
      } catch {
        /* ignore */
      }
      streamRef.current?.getTracks().forEach((t) => t.stop())
    }
  }, [])

  const toggle = async () => {
    if (busy) return
    if (listening && recRef.current) {
      recRef.current.stop()
      return
    }
    try {
      const stream = await navigator.mediaDevices.getUserMedia({ audio: true })
      streamRef.current = stream
      chunksRef.current = []
      const rec = new MediaRecorder(stream)
      recRef.current = rec
      rec.ondataavailable = (e) => {
        if (e.data.size > 0) chunksRef.current.push(e.data)
      }
      rec.onstop = async () => {
        stream.getTracks().forEach((t) => t.stop())
        setListening(false)
        const raw = new Blob(chunksRef.current, { type: rec.mimeType || 'audio/webm' })
        if (raw.size < 400) return
        setBusy(true)
        try {
          const wav = await encodeBlobToWav16k(raw)
          const res = await api.dictateVoice(wav, contextType, languageCode, 'dictation.wav')
          const cleaned = (res.text || res.transcript || '').trim()
          if (cleaned) onResult(cleaned)
        } catch {
          /* ignore */
        } finally {
          setBusy(false)
        }
      }
      rec.start()
      setListening(true)
    } catch {
      setListening(false)
    }
  }

  return (
    <button
      type="button"
      onClick={toggle}
      disabled={busy}
      title="Dictate with Sarvam Dictate"
      aria-label={listening ? 'Stop dictation' : 'Start dictation'}
      className={`inline-flex h-8 w-8 shrink-0 items-center justify-center rounded-full transition cursor-pointer ${
        listening ? 'animate-pulse bg-emerald-500/25 text-emerald-400' : 'hover:bg-white/10 text-[#FF9933]'
      } ${className}`}
    >
      {busy ? (
        <Loader2 className="h-4 w-4 animate-spin" />
      ) : listening ? (
        <Square className="h-3.5 w-3.5 fill-current" />
      ) : (
        <Mic className="h-4 w-4" />
      )}
    </button>
  )
}
