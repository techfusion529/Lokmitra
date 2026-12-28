import { useEffect, useRef, useState } from 'react'
import { ArrowLeft, Mic, Send, Square } from 'lucide-react'
import { api, getApiBaseAndHeaders, type PrismDecision } from '../lib/api'
import { LanguageSelectorPill, StatusBadge } from './UiPrimitives'

type VoiceMode = 'idle' | 'listening' | 'thinking' | 'speaking'

interface VoiceMsg {
  id: string
  role: 'user' | 'assistant'
  text: string
  modelTag?: string
}

function toBcp47(langCode: string): string {
  return langCode === 'or' ? 'od-IN' : `${langCode}-IN`
}

/**
 * Converts browser MediaRecorder output (e.g. audio/webm;codecs=opus, audio/mp4)
 * into a clean 16 kHz mono 16-bit PCM WAV blob accepted by Sarvam Saaras STT.
 */
async function convertBlobToWav16k(inputBlob: Blob): Promise<Blob> {
  const arrayBuf = await inputBlob.arrayBuffer()
  const AudioCtx = window.AudioContext || (window as unknown as { webkitAudioContext: typeof AudioContext }).webkitAudioContext
  const decodeCtx = new AudioCtx()
  let decoded: AudioBuffer
  try {
    decoded = await decodeCtx.decodeAudioData(arrayBuf.slice(0))
  } finally {
    await decodeCtx.close().catch(() => {})
  }

  const targetRate = 16000
  const frameCount = Math.max(1, Math.ceil(decoded.duration * targetRate))
  const offline = new OfflineAudioContext(1, frameCount, targetRate)
  const src = offline.createBufferSource()
  src.buffer = decoded
  src.connect(offline.destination)
  src.start(0)
  const rendered = await offline.startRendering()
  const samples = rendered.getChannelData(0)

  const buffer = new ArrayBuffer(44 + samples.length * 2)
  const view = new DataView(buffer)
  const writeStr = (offset: number, s: string) => {
    for (let i = 0; i < s.length; i++) view.setUint8(offset + i, s.charCodeAt(i))
  }
  writeStr(0, 'RIFF')
  view.setUint32(4, 36 + samples.length * 2, true)
  writeStr(8, 'WAVE')
  writeStr(12, 'fmt ')
  view.setUint32(16, 16, true)
  view.setUint16(20, 1, true) // PCM
  view.setUint16(22, 1, true) // mono
  view.setUint32(24, targetRate, true)
  view.setUint32(28, targetRate * 2, true)
  view.setUint16(32, 2, true)
  view.setUint16(34, 16, true)
  writeStr(36, 'data')
  view.setUint32(40, samples.length * 2, true)

  let offset = 44
  for (let i = 0; i < samples.length; i++) {
    const s = Math.max(-1, Math.min(1, samples[i]))
    view.setInt16(offset, s < 0 ? s * 0x8000 : s * 0x7fff, true)
    offset += 2
  }
  return new Blob([buffer], { type: 'audio/wav' })
}

export function VoiceAssistantOverlay({
  langCode,
  onLanguageChange,
  firstName,
  stateName,
  districtName,
  ageBand,
  onClose,
  t,
}: {
  langCode: string
  onLanguageChange: (code: string) => void
  firstName?: string
  stateName?: string
  districtName?: string
  ageBand?: string
  onClose: () => void
  t: (k: string) => string
}) {
  const [mode, setMode] = useState<VoiceMode>('idle')
  const [messages, setMessages] = useState<VoiceMsg[]>([])
  const [streaming, setStreaming] = useState('')
  const [prism, setPrism] = useState<PrismDecision | null>(null)
  const [matchedScheme, setMatchedScheme] = useState<string | null>(null)
  const [statusHint, setStatusHint] = useState('Tap mic to speak in any Indian language')
  const [error, setError] = useState<string | null>(null)
  const [textInput, setTextInput] = useState('')

  const mediaRecorderRef = useRef<MediaRecorder | null>(null)
  const chunksRef = useRef<Blob[]>([])
  const audioRef = useRef<HTMLAudioElement | null>(null)
  const streamRef = useRef<MediaStream | null>(null)
  const canvasRef = useRef<HTMLCanvasElement | null>(null)
  const analyserRef = useRef<AnalyserNode | null>(null)
  const audioCtxRef = useRef<AudioContext | null>(null)
  const ampRef = useRef<number>(0)
  const modeRef = useRef<VoiceMode>('idle')
  const scrollEndRef = useRef<HTMLDivElement | null>(null)

  useEffect(() => {
    modeRef.current = mode
  }, [mode])

  useEffect(() => {
    scrollEndRef.current?.scrollIntoView({ behavior: 'smooth' })
  }, [messages.length, streaming])

  // Real-time Gemini Live-style wavy frequency ribbon canvas (NO center sphere)
  useEffect(() => {
    const canvas = canvasRef.current
    if (!canvas) return
    const ctx = canvas.getContext('2d')
    if (!ctx) return

    let raf = 0
    let phase = 0
    const freqData = new Uint8Array(64)

    const draw = () => {
      const m = modeRef.current
      if (m === 'listening' && analyserRef.current) {
        analyserRef.current.getByteTimeDomainData(freqData)
        let sum = 0
        for (let i = 0; i < freqData.length; i++) {
          const v = (freqData[i] - 128) / 128
          sum += v * v
        }
        const rms = Math.sqrt(sum / freqData.length)
        ampRef.current = ampRef.current * 0.7 + Math.min(1, rms * 3.8) * 0.3
      } else if (m === 'speaking') {
        ampRef.current = 0.52 + 0.22 * Math.sin(phase * 2.1)
      } else if (m === 'thinking') {
        ampRef.current = 0.32
      } else {
        ampRef.current = 0.14
      }

      const speed = m === 'speaking' ? 0.085 : m === 'listening' ? 0.065 : m === 'thinking' ? 0.05 : 0.025
      phase += speed

      const dpr = window.devicePixelRatio || 1
      const w = canvas.clientWidth
      const h = canvas.clientHeight
      if (canvas.width !== Math.round(w * dpr) || canvas.height !== Math.round(h * dpr)) {
        canvas.width = Math.round(w * dpr)
        canvas.height = Math.round(h * dpr)
      }
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0)
      ctx.clearRect(0, 0, w, h)

      const midY = h / 2
      const maxAmp = h * 0.38 * ampRef.current
      const waves = [
        { colors: ['#3B82F6', '#8B5CF6', '#FB923C'], freq: 1.6, dir: 1.0, width: 3.5, alpha: 0.95, scale: 1.0 },
        { colors: ['#60A5FA', '#A78BFA', '#34D399'], freq: 2.2, dir: -1.3, width: 2.6, alpha: 0.7, scale: 0.76 },
        { colors: ['#8B5CF6', '#3B82F6', '#60A5FA'], freq: 2.9, dir: 1.7, width: 2.0, alpha: 0.5, scale: 0.56 },
        { colors: ['#34D399', '#60A5FA', '#FB923C'], freq: 1.2, dir: -0.8, width: 1.6, alpha: 0.38, scale: 0.65 },
      ]

      for (const wv of waves) {
        const grad = ctx.createLinearGradient(0, 0, w, 0)
        grad.addColorStop(0, wv.colors[0])
        grad.addColorStop(0.5, wv.colors[1])
        grad.addColorStop(1, wv.colors[2])

        ctx.beginPath()
        for (let i = 0; i <= 80; i++) {
          const tVal = i / 80
          const x = tVal * w
          const env = Math.sin(tVal * Math.PI)
          const y =
            midY +
            Math.sin(tVal * wv.freq * Math.PI * 2 + phase * wv.dir) * maxAmp * wv.scale * env * env
          if (i === 0) ctx.moveTo(x, y)
          else ctx.lineTo(x, y)
        }
        ctx.strokeStyle = grad
        ctx.globalAlpha = wv.alpha * 0.25
        ctx.lineWidth = wv.width * 3.4
        ctx.lineCap = 'round'
        ctx.stroke()

        ctx.globalAlpha = wv.alpha
        ctx.lineWidth = wv.width
        ctx.stroke()
      }
      ctx.globalAlpha = 1
      raf = requestAnimationFrame(draw)
    }

    raf = requestAnimationFrame(draw)
    return () => cancelAnimationFrame(raf)
  }, [])

  const stopAudioAndMic = () => {
    try {
      audioRef.current?.pause()
      audioRef.current = null
    } catch {
      /* ignore */
    }
    try {
      if (mediaRecorderRef.current && mediaRecorderRef.current.state !== 'inactive') {
        mediaRecorderRef.current.stop()
      }
    } catch {
      /* ignore */
    }
    streamRef.current?.getTracks().forEach((tr) => tr.stop())
    streamRef.current = null
    audioCtxRef.current?.close().catch(() => {})
    audioCtxRef.current = null
    analyserRef.current = null
  }

  useEffect(() => () => stopAudioAndMic(), [])

  const playWavBase64 = (b64: string) => {
    try {
      audioRef.current?.pause()
      const audio = new Audio(`data:audio/wav;base64,${b64}`)
      audioRef.current = audio
      setMode('speaking')
      setStatusHint('Speaking · bulbul:v3')
      audio.onended = () => {
        setMode('idle')
        setStatusHint('Tap mic to reply')
      }
      audio.onerror = () => {
        setMode('idle')
        setStatusHint('Tap mic to reply')
      }
      audio.play().catch(() => setMode('idle'))
    } catch {
      setMode('idle')
    }
  }

  const sendUtterance = async (utterance: string, bcp47Lang?: string) => {
    const clean = utterance.trim()
    if (!clean) return
    const targetLang = bcp47Lang || toBcp47(langCode)

    const userMsg: VoiceMsg = { id: `u_${Date.now()}`, role: 'user', text: clean }
    setMessages((prev) => [...prev, userMsg])
    setStreaming('')
    setError(null)
    setMode('thinking')
    setStatusHint('Routing with Sarvam Prism & Token Factory…')

    const payload = {
      utterance: clean,
      language_code: targetLang,
      include_tts_audio: true,
      history: messages.slice(-8).map((m) => ({ role: m.role, content: m.text })),
      context: {
        first_name: firstName,
        state: stateName,
        district: districtName,
        age_band: ageBand,
      },
    }

    try {
      const { base, headers } = await getApiBaseAndHeaders()
      const resp = await fetch(`${base}/api/v1/voice/turn/stream`, {
        method: 'POST',
        headers: { ...headers, 'Content-Type': 'application/json', Accept: 'text/event-stream' },
        body: JSON.stringify(payload),
      })
      if (!resp.ok || !resp.body) throw new Error('Stream unavailable')

      const reader = resp.body.getReader()
      const decoder = new TextDecoder()
      let buffer = ''
      let fullText = ''
      let currentEvent = ''
      let audioB64: string | null = null

      while (true) {
        const { value, done } = await reader.read()
        if (done) break
        buffer += decoder.decode(value, { stream: true })
        const lines = buffer.split('\n')
        buffer = lines.pop() || ''

        for (const rawLine of lines) {
          const line = rawLine.trim()
          if (line.startsWith('event:')) {
            currentEvent = line.slice(6).trim()
          } else if (line.startsWith('data:')) {
            const rawData = line.slice(5).trim()
            if (!rawData) continue
            try {
              const data = JSON.parse(rawData)
              if (currentEvent === 'prism') {
                setPrism(data as PrismDecision)
              } else if (currentEvent === 'meta' && data.matched_scheme_name) {
                setMatchedScheme(String(data.matched_scheme_name))
              } else if (currentEvent === 'token' && data.delta) {
                fullText += String(data.delta)
                setStreaming(fullText)
                setStatusHint('Streaming · sarvam-105b-conversations')
              } else if (currentEvent === 'audio' && data.audio_base64) {
                audioB64 = String(data.audio_base64)
              }
            } catch {
              /* ignore partial line */
            }
          }
        }
      }

      if (fullText.trim()) {
        setMessages((prev) => [
          ...prev,
          { id: `a_${Date.now()}`, role: 'assistant', text: fullText.trim(), modelTag: 'sarvam-105b-conversations' },
        ])
        setStreaming('')
        if (audioB64) playWavBase64(audioB64)
        else {
          setMode('idle')
          setStatusHint('Tap mic to reply')
        }
        return
      }
      throw new Error('Empty stream reply')
    } catch {
      try {
        const res = await api.sendVoiceTurn(payload)
        if (res.prism) setPrism(res.prism)
        if (res.matched_scheme_name) setMatchedScheme(res.matched_scheme_name)
        setMessages((prev) => [
          ...prev,
          { id: `a_${Date.now()}`, role: 'assistant', text: res.reply_text, modelTag: res.model },
        ])
        setStreaming('')
        if (res.audio_base64) playWavBase64(res.audio_base64)
        else {
          setMode('idle')
          setStatusHint('Tap mic to reply')
        }
      } catch (err) {
        setError(err instanceof Error ? err.message : 'Voice assistant unavailable right now.')
        setMode('idle')
        setStreaming('')
        setStatusHint('Tap mic to try again')
      }
    }
  }

  const toggleMic = async () => {
    setError(null)
    if (mode === 'speaking') {
      stopAudioAndMic()
      setMode('idle')
      setStatusHint('Paused — tap mic to speak')
      return
    }
    if (mode === 'listening') {
      setMode('thinking')
      setStatusHint('Understanding with Saaras v4…')
      mediaRecorderRef.current?.stop()
      return
    }

    try {
      const stream = await navigator.mediaDevices.getUserMedia({ audio: true })
      streamRef.current = stream
      const AudioCtx = window.AudioContext || (window as unknown as { webkitAudioContext: typeof AudioContext }).webkitAudioContext
      const actx = new AudioCtx()
      audioCtxRef.current = actx
      const analyser = actx.createAnalyser()
      analyser.fftSize = 128
      actx.createMediaStreamSource(stream).connect(analyser)
      analyserRef.current = analyser

      chunksRef.current = []
      const recorder = new MediaRecorder(stream)
      mediaRecorderRef.current = recorder
      recorder.ondataavailable = (e) => {
        if (e.data.size > 0) chunksRef.current.push(e.data)
      }
      recorder.onstop = async () => {
        const blob = new Blob(chunksRef.current, { type: recorder.mimeType || 'audio/webm' })
        stream.getTracks().forEach((tr) => tr.stop())
        actx.close().catch(() => {})
        analyserRef.current = null
        if (blob.size < 400) {
          setMode('idle')
          setStatusHint('Tap mic to speak in any Indian language')
          return
        }
        try {
          const wavBlob = await convertBlobToWav16k(blob)
          const stt = await api.transcribeVoice(wavBlob, 'speech.wav', 'auto')
          if (!stt.transcript.trim()) {
            setError("Didn't catch that clearly — please try speaking again.")
            setMode('idle')
            return
          }
          const iso = stt.language_code.split('-')[0].replace('od', 'or')
          if (iso && iso !== langCode) onLanguageChange(iso)
          await sendUtterance(stt.transcript, stt.language_code)
        } catch (err) {
          setError(err instanceof Error ? err.message : 'Speech recognition failed.')
          setMode('idle')
        }
      }
      recorder.start()
      setMode('listening')
      setStatusHint('Listening… Tap again when done')
    } catch {
      setError('Microphone permission denied. Please allow mic access or type below.')
      setMode('idle')
    }
  }

  return (
    <div
      className="fixed inset-0 z-50 flex flex-col"
      style={{
        background: 'linear-gradient(180deg, #060C1A 0%, #0B1429 52%, #060C1A 100%)',
        color: '#F1F5F9',
      }}
    >
      <div
        className="pointer-events-none absolute inset-0"
        style={{
          background:
            'radial-gradient(circle at 20% 22%, rgba(59,130,246,0.22), transparent 45%), radial-gradient(circle at 85% 72%, rgba(139,92,246,0.20), transparent 48%)',
        }}
      />

      <div className="relative z-10 mx-auto flex h-full w-full max-w-3xl flex-col px-4 py-4">
        {/* Header */}
        <header className="flex items-center justify-between gap-2">
          <div className="flex min-w-0 items-center gap-2">
            <button
              type="button"
              onClick={() => {
                stopAudioAndMic()
                onClose()
              }}
              className="rounded-full p-2 text-white hover:bg-white/10 cursor-pointer"
              aria-label="Back"
            >
              <ArrowLeft className="h-5 w-5" />
            </button>
            <div className="min-w-0">
              <div className="text-base font-bold">LokMitra Live</div>
              <div className="truncate text-[11px] text-[#60A5FA]">
                saaras:v4 · sarvam-prism · 105B · bulbul:v3
              </div>
            </div>
          </div>
          <LanguageSelectorPill langCode={langCode} onSelect={onLanguageChange} t={t} />
        </header>

        {/* Prism decision pill */}
        {prism && (
          <div className="mt-2.5 flex flex-wrap gap-2">
            <StatusBadge
              text={`Prism: ${prism.intent.replace(/_/g, ' ')} · ${Math.round(prism.confidence * 100)}%`}
              tone="primary"
            />
            {matchedScheme && <StatusBadge text={matchedScheme} tone="verified" />}
          </div>
        )}

        {/* Messages */}
        <div className="mt-3 flex-1 space-y-3 overflow-y-auto pr-1">
          {messages.length === 0 && !streaming && (
            <div className="flex h-full flex-col items-center justify-center text-center">
              <h2 className="text-lg font-semibold">Ask me anything about government schemes</h2>
              <p className="mt-1 max-w-md text-xs text-slate-300">
                Speak naturally in Hindi, Tamil, Bengali, English, or any of 23 Indian languages.
              </p>
            </div>
          )}

          {messages.map((m) => (
            <div key={m.id} className={`flex ${m.role === 'user' ? 'justify-end' : 'justify-start'}`}>
              <div
                className="max-w-[85%] rounded-2xl px-4 py-2.5 text-sm leading-relaxed"
                style={{
                  background: m.role === 'user' ? 'rgba(96,165,250,0.22)' : 'rgba(22,39,75,0.85)',
                }}
              >
                <div>{m.text}</div>
                {m.modelTag && (
                  <div className="mt-1 text-[10px] text-[#60A5FA]">Token Factory · {m.modelTag}</div>
                )}
              </div>
            </div>
          ))}

          {streaming && (
            <div className="flex justify-start">
              <div className="max-w-[85%] rounded-2xl bg-[#16274B]/85 px-4 py-2.5 text-sm leading-relaxed">
                <div>{streaming}</div>
                <div className="mt-1 text-[10px] text-[#FB923C]">Streaming · sarvam-105b-conversations</div>
              </div>
            </div>
          )}
          <div ref={scrollEndRef} />
        </div>

        {error && (
          <div className="mb-2 rounded-xl bg-[#42181E] px-3 py-2 text-xs text-[#F87171]">{error}</div>
        )}

        {/* Wavy voice-frequency animation */}
        <canvas ref={canvasRef} className="h-[110px] w-full shrink-0" />
        <p className="mb-3 text-center text-xs text-slate-300">{statusHint}</p>

        {/* Bottom text + Mic control */}
        <div className="flex items-center gap-2.5">
          <input
            value={textInput}
            onChange={(e) => setTextInput(e.target.value)}
            onKeyDown={(e) => {
              if (e.key === 'Enter' && textInput.trim()) {
                const v = textInput
                setTextInput('')
                sendUtterance(v)
              }
            }}
            placeholder="Type a question…"
            className="lm-input !rounded-full !border-white/25 !bg-white/5 !text-white"
          />
          {textInput.trim() && (
            <button
              type="button"
              onClick={() => {
                const v = textInput
                setTextInput('')
                sendUtterance(v)
              }}
              className="flex h-11 w-11 shrink-0 items-center justify-center rounded-full bg-white/10 text-[#60A5FA] hover:bg-white/20 cursor-pointer"
              aria-label="Send"
            >
              <Send className="h-5 w-5" />
            </button>
          )}
          <button
            type="button"
            onClick={toggleMic}
            className="flex h-14 w-14 shrink-0 items-center justify-center rounded-full text-[#060C1A] shadow-lg transition hover:scale-105 cursor-pointer"
            style={{
              background: mode === 'listening' || mode === 'speaking' ? '#FB923C' : '#60A5FA',
            }}
            aria-label={mode === 'listening' || mode === 'speaking' ? 'Stop' : 'Speak'}
          >
            {mode === 'listening' || mode === 'speaking' ? (
              <Square className="h-5 w-5 fill-current" />
            ) : (
              <Mic className="h-6 w-6" />
            )}
          </button>
        </div>
      </div>
    </div>
  )
}
