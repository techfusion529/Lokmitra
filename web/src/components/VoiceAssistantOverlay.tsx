import { useEffect, useRef, useState } from 'react'
import {
  ArrowLeft,
  Check,
  Copy,
  MessageSquare,
  Mic,
  MicOff,
  Phone,
  PhoneOff,
  RotateCcw,
  Send,
  Volume2,
  VolumeX,
} from 'lucide-react'
import { api, getApiBaseAndHeaders, type A2UISurface, type PrismDecision } from '../lib/api'
import { A2UIRenderer } from './A2UIRenderer'
import { LanguageSelectorPill, StatusBadge } from './UiPrimitives'

type SaarthiMode = 'chat' | 'call'
type CallState = 'idle' | 'listening' | 'thinking' | 'speaking'

interface SaarthiMsg {
  id: string
  role: 'user' | 'assistant'
  text: string
  languageCode?: string
  modelTag?: string
  a2ui?: A2UISurface | null
  prism?: PrismDecision | null
  audioBase64?: string | null
  sourceUtterance?: string
}

const STARTER_PROMPTS = [
  'Check my PM-KISAN eligibility',
  'Compare schemes available for me',
  'Ayushman Bharat (PM-JAY) details',
  'What documents should I upload?',
]

function toBcp47(langCode: string): string {
  return langCode === 'or' ? 'od-IN' : `${langCode}-IN`
}

/** Encode raw Float32 PCM chunks at any sample rate into a clean 16 kHz mono 16-bit WAV Blob. */
function encodeFloat32ToWav16k(chunks: Float32Array[], sourceRate: number): Blob {
  let total = 0
  for (const c of chunks) total += c.length
  const merged = new Float32Array(total)
  let pos = 0
  for (const c of chunks) {
    merged.set(c, pos)
    pos += c.length
  }

  const targetRate = 16000
  const ratio = sourceRate / targetRate
  const outLen = Math.max(1, Math.floor(merged.length / ratio))
  const buffer = new ArrayBuffer(44 + outLen * 2)
  const view = new DataView(buffer)
  const writeStr = (off: number, s: string) => {
    for (let i = 0; i < s.length; i++) view.setUint8(off + i, s.charCodeAt(i))
  }
  writeStr(0, 'RIFF')
  view.setUint32(4, 36 + outLen * 2, true)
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
  view.setUint32(40, outLen * 2, true)

  let offset = 44
  for (let i = 0; i < outLen; i++) {
    const srcIdx = Math.min(merged.length - 1, Math.floor(i * ratio))
    const s = Math.max(-1, Math.min(1, merged[srcIdx]))
    view.setInt16(offset, s < 0 ? s * 0x8000 : s * 0x7fff, true)
    offset += 2
  }
  return new Blob([buffer], { type: 'audio/wav' })
}

async function convertBlobToWav16k(inputBlob: Blob): Promise<Blob> {
  const arrayBuf = await inputBlob.arrayBuffer()
  const AudioCtx =
    window.AudioContext || (window as unknown as { webkitAudioContext: typeof AudioContext }).webkitAudioContext
  const decodeCtx = new AudioCtx()
  let decoded: AudioBuffer
  try {
    decoded = await decodeCtx.decodeAudioData(arrayBuf.slice(0))
  } finally {
    await decodeCtx.close().catch(() => {})
  }
  const offline = new OfflineAudioContext(1, Math.max(1, Math.ceil(decoded.duration * 16000)), 16000)
  const src = offline.createBufferSource()
  src.buffer = decoded
  src.connect(offline.destination)
  src.start(0)
  const rendered = await offline.startRendering()
  return encodeFloat32ToWav16k([rendered.getChannelData(0)], 16000)
}

function formatCallTime(secs: number): string {
  const m = Math.floor(secs / 60)
  const s = secs % 60
  return `${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}`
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
  const [activeMode, setActiveMode] = useState<SaarthiMode>('chat')
  const [messages, setMessages] = useState<SaarthiMsg[]>([])
  const [streaming, setStreaming] = useState('')
  const [streamingA2ui, setStreamingA2ui] = useState<A2UISurface | null>(null)
  const [textInput, setTextInput] = useState('')
  const [isSending, setIsSending] = useState(false)
  const [copiedId, setCopiedId] = useState<string | null>(null)
  const [playingMsgId, setPlayingMsgId] = useState<string | null>(null)
  const [chatMicActive, setChatMicActive] = useState(false)
  const [error, setError] = useState<string | null>(null)

  // Live Call state (continuous phone call with VAD & true barge-in)
  const [callState, setCallState] = useState<CallState>('idle')
  const [callMuted, setCallMuted] = useState(false)
  const [callSeconds, setCallSeconds] = useState(0)
  const [callCaption, setCallCaption] = useState('Tap Start Call to talk naturally with Saarthi')
  const [lastPrism, setLastPrism] = useState<PrismDecision | null>(null)

  const scrollEndRef = useRef<HTMLDivElement | null>(null)
  const audioRef = useRef<HTMLAudioElement | null>(null)
  const abortRef = useRef<AbortController | null>(null)
  const chatRecorderRef = useRef<MediaRecorder | null>(null)
  const chatChunksRef = useRef<Blob[]>([])

  // Live Call audio/VAD refs
  const callActiveRef = useRef(false)
  const callMutedRef = useRef(false)
  const callStateRef = useRef<CallState>('idle')
  const callStreamRef = useRef<MediaStream | null>(null)
  const callCtxRef = useRef<AudioContext | null>(null)
  const callProcessorRef = useRef<ScriptProcessorNode | null>(null)
  const pcmChunksRef = useRef<Float32Array[]>([])
  const speakingDetectedRef = useRef(false)
  const silenceStartRef = useRef<number>(0)
  const bargeStartRef = useRef<number>(0)
  const ampRef = useRef(0)
  const canvasRef = useRef<HTMLCanvasElement | null>(null)
  const langRef = useRef(langCode)
  const messagesRef = useRef<SaarthiMsg[]>([])

  useEffect(() => {
    callMutedRef.current = callMuted
  }, [callMuted])
  useEffect(() => {
    callStateRef.current = callState
  }, [callState])
  useEffect(() => {
    langRef.current = langCode
  }, [langCode])
  useEffect(() => {
    messagesRef.current = messages
  }, [messages])

  useEffect(() => {
    if (activeMode === 'chat') {
      scrollEndRef.current?.scrollIntoView({ behavior: 'smooth' })
    }
  }, [messages.length, streaming, activeMode])

  useEffect(() => {
    if (!callActiveRef.current || callState === 'idle') return
    const id = window.setInterval(() => setCallSeconds((s) => s + 1), 1000)
    return () => window.clearInterval(id)
  }, [callState])

  // Wavy frequency-reactive ribbon visualizer for Live Call mode (NO center sphere)
  useEffect(() => {
    if (activeMode !== 'call') return
    const canvas = canvasRef.current
    if (!canvas) return
    const ctx = canvas.getContext('2d')
    if (!ctx) return

    let raf = 0
    let phase = 0
    const draw = () => {
      const m = callStateRef.current
      const speed = m === 'speaking' ? 0.088 : m === 'listening' ? 0.068 : m === 'thinking' ? 0.05 : 0.022
      phase += speed
      const energy =
        m === 'listening'
          ? Math.max(0.24, ampRef.current)
          : m === 'speaking'
          ? 0.52 + 0.22 * Math.sin(phase * 2.2)
          : m === 'thinking'
          ? 0.34
          : 0.14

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
      const maxAmp = h * 0.38 * energy
      const waves = [
        { colors: ['#3B82F6', '#8B5CF6', '#FB923C'], freq: 1.6, dir: 1.0, width: 3.6, alpha: 0.95, scale: 1.0 },
        { colors: ['#60A5FA', '#A78BFA', '#34D399'], freq: 2.2, dir: -1.3, width: 2.6, alpha: 0.72, scale: 0.76 },
        { colors: ['#8B5CF6', '#3B82F6', '#60A5FA'], freq: 2.9, dir: 1.7, width: 2.0, alpha: 0.52, scale: 0.56 },
        { colors: ['#34D399', '#60A5FA', '#FB923C'], freq: 1.2, dir: -0.8, width: 1.6, alpha: 0.38, scale: 0.65 },
      ]

      for (const wv of waves) {
        const grad = ctx.createLinearGradient(0, 0, w, 0)
        grad.addColorStop(0, wv.colors[0])
        grad.addColorStop(0.5, wv.colors[1])
        grad.addColorStop(1, wv.colors[2])
        ctx.beginPath()
        for (let i = 0; i <= 80; i++) {
          const tv = i / 80
          const x = tv * w
          const env = Math.sin(tv * Math.PI)
          const y = midY + Math.sin(tv * wv.freq * Math.PI * 2 + phase * wv.dir) * maxAmp * wv.scale * env * env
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
  }, [activeMode])

  const stopPlayback = () => {
    try {
      audioRef.current?.pause()
      audioRef.current = null
    } catch {
      /* ignore */
    }
    setPlayingMsgId(null)
  }

  const endLiveCall = () => {
    callActiveRef.current = false
    abortRef.current?.abort()
    abortRef.current = null
    stopPlayback()
    try {
      callProcessorRef.current?.disconnect()
    } catch {
      /* ignore */
    }
    callProcessorRef.current = null
    callStreamRef.current?.getTracks().forEach((tr) => tr.stop())
    callStreamRef.current = null
    callCtxRef.current?.close().catch(() => {})
    callCtxRef.current = null
    pcmChunksRef.current = []
    speakingDetectedRef.current = false
    setCallState('idle')
    setCallSeconds(0)
    setCallCaption('Call ended — tap Start Call anytime')
  }

  useEffect(() => {
    return () => {
      endLiveCall()
      try {
        chatRecorderRef.current?.stop()
      } catch {
        /* ignore */
      }
    }
  }, [])

  const playAudio = (b64: string, msgId?: string, onEnded?: () => void) => {
    stopPlayback()
    const audio = new Audio(`data:audio/wav;base64,${b64}`)
    audioRef.current = audio
    if (msgId) setPlayingMsgId(msgId)
    audio.onended = () => {
      setPlayingMsgId(null)
      onEnded?.()
    }
    audio.onerror = () => {
      setPlayingMsgId(null)
      onEnded?.()
    }
    audio.play().catch(() => {
      setPlayingMsgId(null)
      onEnded?.()
    })
  }

  const runTurn = async (
    utterance: string,
    mode: SaarthiMode,
    bcp47Lang?: string,
    options?: { replaceLastAssistant?: boolean; skipUserBubble?: boolean },
  ) => {
    const clean = utterance.trim()
    if (!clean) return
    const targetLang = bcp47Lang || toBcp47(langRef.current)

    abortRef.current?.abort()
    const controller = new AbortController()
    abortRef.current = controller

    setError(null)
    if (mode === 'chat') {
      setIsSending(true)
      setStreaming('')
      setStreamingA2ui(null)
      if (options?.replaceLastAssistant) {
        setMessages((prev) => {
          const copy = [...prev]
          if (copy.length && copy[copy.length - 1].role === 'assistant') copy.pop()
          return copy
        })
      } else if (!options?.skipUserBubble) {
        setMessages((prev) => [...prev, { id: `u_${Date.now()}`, role: 'user', text: clean }])
      }
    } else {
      setCallState('thinking')
      setCallCaption(`You: “${clean}”`)
      setMessages((prev) => [...prev, { id: `u_${Date.now()}`, role: 'user', text: clean }])
    }

    const hist = messagesRef.current.slice(-8).map((m) => ({ role: m.role, content: m.text }))
    const payload = {
      utterance: clean,
      language_code: targetLang,
      interaction_mode: mode,
      include_tts_audio: mode === 'call',
      history: hist,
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
        signal: controller.signal,
      })
      if (!resp.ok || !resp.body) throw new Error('Stream unavailable')

      const reader = resp.body.getReader()
      const decoder = new TextDecoder()
      let buffer = ''
      let fullText = ''
      let currentEvent = ''
      let prismData: PrismDecision | null = null
      let a2uiData: A2UISurface | null = null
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
                prismData = data as PrismDecision
                setLastPrism(prismData)
              } else if (currentEvent === 'a2ui') {
                a2uiData = data as A2UISurface
                if (mode === 'chat') setStreamingA2ui(a2uiData)
              } else if (currentEvent === 'token' && data.delta) {
                fullText += String(data.delta)
                if (mode === 'chat') setStreaming(fullText)
                else setCallCaption(fullText)
              } else if (currentEvent === 'audio' && data.audio_base64) {
                audioB64 = String(data.audio_base64)
              }
            } catch {
              /* ignore partial */
            }
          }
        }
      }

      if (controller.signal.aborted) return
      const finalReply = fullText.trim()
      if (!finalReply) throw new Error('Empty response')

      const newMsg: SaarthiMsg = {
        id: `a_${Date.now()}`,
        role: 'assistant',
        text: finalReply,
        languageCode: targetLang,
        modelTag: 'sarvam-105b-conversations',
        a2ui: a2uiData,
        prism: prismData,
        audioBase64: audioB64,
        sourceUtterance: clean,
      }
      setMessages((prev) => [...prev, newMsg])
      setStreaming('')
      setStreamingA2ui(null)

      if (mode === 'call') {
        if (audioB64 && callActiveRef.current) {
          setCallState('speaking')
          setCallCaption(finalReply)
          playAudio(audioB64, newMsg.id, () => {
            if (callActiveRef.current) {
              setCallState('listening')
              setCallCaption('Listening… speak anytime to interrupt')
            }
          })
        } else if (callActiveRef.current) {
          setCallState('listening')
          setCallCaption('Listening…')
        }
      }
    } catch (err) {
      if (err instanceof DOMException && err.name === 'AbortError') return
      // Fallback to non-streaming /voice/turn
      try {
        const res = await api.sendVoiceTurn(payload)
        if (res.prism) setLastPrism(res.prism)
        const newMsg: SaarthiMsg = {
          id: `a_${Date.now()}`,
          role: 'assistant',
          text: res.reply_text,
          languageCode: targetLang,
          modelTag: res.model,
          a2ui: res.a2ui,
          prism: res.prism,
          audioBase64: res.audio_base64,
          sourceUtterance: clean,
        }
        setMessages((prev) => [...prev, newMsg])
        setStreaming('')
        setStreamingA2ui(null)
        if (mode === 'call' && res.audio_base64 && callActiveRef.current) {
          setCallState('speaking')
          setCallCaption(res.reply_text)
          playAudio(res.audio_base64, newMsg.id, () => {
            if (callActiveRef.current) {
              setCallState('listening')
              setCallCaption('Listening… speak anytime to interrupt')
            }
          })
        } else if (mode === 'call' && callActiveRef.current) {
          setCallState('listening')
        }
      } catch (e2) {
        setError(e2 instanceof Error ? e2.message : 'Saarthi is temporarily unavailable.')
        if (mode === 'call' && callActiveRef.current) setCallState('listening')
      }
    } finally {
      setIsSending(false)
    }
  }

  // ---- Chat Mode: single-turn Mic STT ----
  const toggleChatMic = async () => {
    if (chatMicActive) {
      chatRecorderRef.current?.stop()
      setChatMicActive(false)
      return
    }
    try {
      const stream = await navigator.mediaDevices.getUserMedia({ audio: true })
      chatChunksRef.current = []
      const recorder = new MediaRecorder(stream)
      chatRecorderRef.current = recorder
      recorder.ondataavailable = (e) => {
        if (e.data.size > 0) chatChunksRef.current.push(e.data)
      }
      recorder.onstop = async () => {
        stream.getTracks().forEach((tr) => tr.stop())
        const blob = new Blob(chatChunksRef.current, { type: recorder.mimeType || 'audio/webm' })
        if (blob.size < 400) return
        try {
          setIsSending(true)
          const wav = await convertBlobToWav16k(blob)
          const stt = await api.transcribeVoice(wav, 'speech.wav', 'auto')
          if (!stt.transcript.trim()) {
            setError("Didn't catch that clearly — please try speaking again.")
            setIsSending(false)
            return
          }
          const iso = stt.language_code.split('-')[0].replace('od', 'or')
          if (iso && iso !== langRef.current) onLanguageChange(iso)
          await runTurn(stt.transcript, 'chat', stt.language_code)
        } catch (err) {
          setError(err instanceof Error ? err.message : 'Speech recognition failed.')
          setIsSending(false)
        }
      }
      recorder.start()
      setChatMicActive(true)
    } catch {
      setError('Microphone permission denied. Please allow mic access or type below.')
    }
  }

  // ---- Live Call Mode: continuous hands-free VAD + true barge-in interruption ----
  const startLiveCall = async () => {
    setError(null)
    try {
      const stream = await navigator.mediaDevices.getUserMedia({
        audio: { echoCancellation: true, noiseSuppression: true, autoGainControl: true },
      })
      callStreamRef.current = stream
      const AudioCtx =
        window.AudioContext || (window as unknown as { webkitAudioContext: typeof AudioContext }).webkitAudioContext
      const actx = new AudioCtx()
      callCtxRef.current = actx
      const src = actx.createMediaStreamSource(stream)
      const processor = actx.createScriptProcessor(2048, 1, 1)
      callProcessorRef.current = processor

      callActiveRef.current = true
      setCallSeconds(0)
      setCallState('listening')
      setCallCaption('Listening… speak naturally in any Indian language')
      pcmChunksRef.current = []
      speakingDetectedRef.current = false

      const speechThreshold = 0.032
      const bargeThreshold = 0.068
      const silenceMsToSend = 1150
      const bargeHoldMs = 220

      processor.onaudioprocess = (e) => {
        if (!callActiveRef.current) return
        const input = e.inputBuffer.getChannelData(0)
        if (callMutedRef.current) {
          ampRef.current = 0.05
          return
        }

        let sum = 0
        for (let i = 0; i < input.length; i++) sum += input[i] * input[i]
        const rms = Math.sqrt(sum / input.length)
        ampRef.current = ampRef.current * 0.65 + Math.min(1, rms * 8) * 0.35

        const now = performance.now()
        const st = callStateRef.current

        // TRUE BARGE-IN: if user talks over Saarthi speaking, interrupt immediately!
        if (st === 'speaking') {
          if (rms > bargeThreshold) {
            if (!bargeStartRef.current) bargeStartRef.current = now
            if (now - bargeStartRef.current > bargeHoldMs) {
              bargeStartRef.current = 0
              stopPlayback()
              abortRef.current?.abort()
              pcmChunksRef.current = [new Float32Array(input)]
              speakingDetectedRef.current = true
              silenceStartRef.current = now
              setCallState('listening')
              setCallCaption('Go ahead, I’m listening…')
            }
          } else {
            bargeStartRef.current = 0
          }
          return
        }

        if (st !== 'listening') return

        if (rms > speechThreshold) {
          speakingDetectedRef.current = true
          silenceStartRef.current = now
          pcmChunksRef.current.push(new Float32Array(input))
        } else if (speakingDetectedRef.current) {
          pcmChunksRef.current.push(new Float32Array(input))
          if (now - silenceStartRef.current > silenceMsToSend) {
            // End of user utterance — send automatically to Saaras v4!
            const captured = pcmChunksRef.current
            pcmChunksRef.current = []
            speakingDetectedRef.current = false
            const wav = encodeFloat32ToWav16k(captured, actx.sampleRate)
            if (wav.size < 4000) return
            setCallState('thinking')
            setCallCaption('Understanding with Saaras v4…')
            api
              .transcribeVoice(wav, 'call_turn.wav', 'auto')
              .then(async (stt) => {
                if (!callActiveRef.current) return
                const txt = stt.transcript.trim()
                if (!txt) {
                  setCallState('listening')
                  setCallCaption('Didn’t catch that — go ahead')
                  return
                }
                const iso = stt.language_code.split('-')[0].replace('od', 'or')
                if (iso && iso !== langRef.current) onLanguageChange(iso)
                await runTurn(txt, 'call', stt.language_code)
              })
              .catch(() => {
                if (callActiveRef.current) {
                  setCallState('listening')
                  setCallCaption('Listening… try speaking again')
                }
              })
          }
        }
      }

      src.connect(processor)
      processor.connect(actx.destination)
    } catch {
      setError('Microphone permission denied. Please allow mic access for Live Call mode.')
    }
  }

  const switchMode = (next: SaarthiMode) => {
    if (next === activeMode) return
    stopPlayback()
    if (activeMode === 'call' && next === 'chat') endLiveCall()
    setActiveMode(next)
  }

  const handleCopy = (msg: SaarthiMsg) => {
    navigator.clipboard?.writeText(msg.text).catch(() => {})
    setCopiedId(msg.id)
    window.setTimeout(() => setCopiedId((id) => (id === msg.id ? null : id)), 1800)
  }

  const handleSpeakMsg = async (msg: SaarthiMsg) => {
    if (playingMsgId === msg.id) {
      stopPlayback()
      return
    }
    if (msg.audioBase64) {
      playAudio(msg.audioBase64, msg.id)
      return
    }
    try {
      const tts = await api.synthesizeTts(msg.text, msg.languageCode || toBcp47(langCode))
      if (tts.audio_base64) {
        setMessages((prev) =>
          prev.map((m) => (m.id === msg.id ? { ...m, audioBase64: tts.audio_base64 } : m)),
        )
        playAudio(tts.audio_base64, msg.id)
      }
    } catch {
      setError('Voice playback unavailable for this message.')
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
            'radial-gradient(circle at 18% 18%, rgba(59,130,246,0.22), transparent 44%), radial-gradient(circle at 86% 74%, rgba(139,92,246,0.20), transparent 46%)',
        }}
      />

      <div className="relative z-10 mx-auto flex h-full w-full max-w-4xl flex-col px-3.5 py-3 sm:px-5 sm:py-4">
        {/* Top Bar: Back + Saarthi + Mode Toggle + Language */}
        <header className="flex flex-wrap items-center justify-between gap-2">
          <div className="flex min-w-0 items-center gap-2">
            <button
              type="button"
              onClick={() => {
                endLiveCall()
                onClose()
              }}
              className="rounded-full p-2 text-white hover:bg-white/10 cursor-pointer"
              aria-label="Back"
            >
              <ArrowLeft className="h-5 w-5" />
            </button>
            <div className="min-w-0">
              <div className="flex items-center gap-2">
                <span className="text-base font-bold">Saarthi</span>
                <span className="rounded-full bg-white/10 px-2 py-0.5 text-[10px] font-semibold text-[#60A5FA]">
                  A2UI
                </span>
              </div>
              <div className="truncate text-[10px] text-[#93C5FD]">
                saaras:v4 · sarvam-prism · 105B · bulbul:v3
              </div>
            </div>
          </div>

          <div className="flex items-center gap-2">
            {/* Mode Switcher: Chat | Live Call */}
            <div className="flex rounded-full border border-white/15 bg-white/5 p-0.5 text-xs font-semibold">
              <button
                type="button"
                onClick={() => switchMode('chat')}
                className={`inline-flex items-center gap-1.5 rounded-full px-3 py-1 transition cursor-pointer ${
                  activeMode === 'chat' ? 'bg-[#60A5FA] text-[#060C1A]' : 'text-slate-300 hover:text-white'
                }`}
              >
                <MessageSquare className="h-3.5 w-3.5" />
                <span>Chat</span>
              </button>
              <button
                type="button"
                onClick={() => switchMode('call')}
                className={`inline-flex items-center gap-1.5 rounded-full px-3 py-1 transition cursor-pointer ${
                  activeMode === 'call' ? 'bg-[#FB923C] text-[#060C1A]' : 'text-slate-300 hover:text-white'
                }`}
              >
                <Phone className="h-3.5 w-3.5" />
                <span>Live Call</span>
              </button>
            </div>
            <LanguageSelectorPill langCode={langCode} onSelect={onLanguageChange} t={t} />
          </div>
        </header>

        {/* Prism readout pill */}
        {lastPrism && (
          <div className="mt-2 flex flex-wrap gap-2">
            <StatusBadge
              text={`Prism: ${lastPrism.intent.replace(/_/g, ' ')} · ${Math.round(lastPrism.confidence * 100)}%`}
              tone="primary"
            />
          </div>
        )}

        {error && (
          <div className="mt-2 rounded-xl bg-[#42181E] px-3 py-2 text-xs text-[#F87171]">{error}</div>
        )}

        {/* ==================== CHAT MODE (A2UI Rich Chatbot) ==================== */}
        {activeMode === 'chat' ? (
          <>
            <div className="mt-3 flex-1 space-y-4 overflow-y-auto pr-1">
              {messages.length === 0 && !streaming && (
                <div className="mx-auto flex h-full max-w-xl flex-col items-center justify-center space-y-4 text-center">
                  <div>
                    <h2 className="text-xl font-bold">Namaste — I’m Saarthi</h2>
                    <p className="mt-1 text-xs text-slate-300">
                      Ask about schemes, compare benefits, check document readiness, and open official portals directly.
                    </p>
                  </div>
                  <div className="grid w-full gap-2 sm:grid-cols-2">
                    {STARTER_PROMPTS.map((prompt) => (
                      <button
                        key={prompt}
                        type="button"
                        onClick={() => runTurn(prompt, 'chat')}
                        className="rounded-[14px] border border-white/15 bg-white/5 px-3.5 py-2.5 text-left text-xs font-medium text-slate-100 transition hover:bg-white/10 cursor-pointer"
                      >
                        {prompt}
                      </button>
                    ))}
                  </div>
                </div>
              )}

              {messages.map((m, idx) => (
                <div key={m.id} className={`flex ${m.role === 'user' ? 'justify-end' : 'justify-start'}`}>
                  {m.role === 'user' ? (
                    <div className="max-w-[82%] rounded-2xl bg-[#60A5FA]/20 px-4 py-2.5 text-sm text-white">
                      {m.text}
                    </div>
                  ) : (
                    <div className="w-full max-w-[96%] rounded-[18px] border border-white/12 bg-[#101D38]/88 p-4">
                      <div className="mb-1.5 flex items-center justify-between gap-2">
                        <span className="text-xs font-bold text-[#60A5FA]">Saarthi</span>
                        {m.modelTag && (
                          <span className="text-[10px] text-slate-400">Token Factory · {m.modelTag}</span>
                        )}
                      </div>
                      <p className="whitespace-pre-wrap text-sm leading-relaxed text-slate-100">{m.text}</p>

                      {m.a2ui && (
                        <A2UIRenderer
                          surface={m.a2ui}
                          onSuggestionClick={(q) => runTurn(q, 'chat')}
                        />
                      )}

                      {/* Chatbot Actions: Copy · Listen · Retry */}
                      <div className="mt-3 flex flex-wrap items-center gap-2 border-t border-white/10 pt-2.5">
                        <button
                          type="button"
                          onClick={() => handleCopy(m)}
                          className="inline-flex items-center gap-1 rounded-lg px-2.5 py-1 text-[11px] font-medium text-slate-300 transition hover:bg-white/10 cursor-pointer"
                        >
                          {copiedId === m.id ? (
                            <Check className="h-3.5 w-3.5 text-[#34D399]" />
                          ) : (
                            <Copy className="h-3.5 w-3.5" />
                          )}
                          <span>{copiedId === m.id ? 'Copied' : 'Copy'}</span>
                        </button>
                        <button
                          type="button"
                          onClick={() => handleSpeakMsg(m)}
                          className="inline-flex items-center gap-1 rounded-lg px-2.5 py-1 text-[11px] font-medium text-slate-300 transition hover:bg-white/10 cursor-pointer"
                        >
                          {playingMsgId === m.id ? (
                            <VolumeX className="h-3.5 w-3.5 text-[#FB923C]" />
                          ) : (
                            <Volume2 className="h-3.5 w-3.5" />
                          )}
                          <span>{playingMsgId === m.id ? 'Stop' : 'Listen (bulbul:v3)'}</span>
                        </button>
                        {idx === messages.length - 1 && m.sourceUtterance && (
                          <button
                            type="button"
                            onClick={() =>
                              runTurn(m.sourceUtterance!, 'chat', m.languageCode, { replaceLastAssistant: true })
                            }
                            className="inline-flex items-center gap-1 rounded-lg px-2.5 py-1 text-[11px] font-medium text-slate-300 transition hover:bg-white/10 cursor-pointer"
                          >
                            <RotateCcw className="h-3.5 w-3.5" />
                            <span>Retry</span>
                          </button>
                        )}
                      </div>
                    </div>
                  )}
                </div>
              ))}

              {(streaming || streamingA2ui) && (
                <div className="w-full max-w-[96%] rounded-[18px] border border-white/12 bg-[#101D38]/88 p-4">
                  <div className="mb-1.5 flex items-center justify-between">
                    <span className="text-xs font-bold text-[#60A5FA]">Saarthi</span>
                    <span className="text-[10px] text-[#FB923C]">Streaming · sarvam-105b-conversations</span>
                  </div>
                  {streaming && <p className="whitespace-pre-wrap text-sm leading-relaxed text-slate-100">{streaming}</p>}
                  {streamingA2ui && (
                    <A2UIRenderer surface={streamingA2ui} onSuggestionClick={(q) => runTurn(q, 'chat')} />
                  )}
                </div>
              )}
              <div ref={scrollEndRef} />
            </div>

            {/* Chat Composer with Mic STT + Text + Send */}
            <div className="mt-3 flex items-center gap-2">
              <button
                type="button"
                onClick={toggleChatMic}
                className="flex h-11 w-11 shrink-0 items-center justify-center rounded-full transition cursor-pointer"
                style={{
                  background: chatMicActive ? '#FB923C' : 'rgba(255,255,255,0.1)',
                  color: chatMicActive ? '#060C1A' : '#F1F5F9',
                }}
                aria-label="Speak to type"
                title="Voice input (Saaras v4)"
              >
                <Mic className="h-5 w-5" />
              </button>
              <input
                value={textInput}
                onChange={(e) => setTextInput(e.target.value)}
                onKeyDown={(e) => {
                  if (e.key === 'Enter' && textInput.trim() && !isSending) {
                    const v = textInput
                    setTextInput('')
                    runTurn(v, 'chat')
                  }
                }}
                placeholder="Ask Saarthi about any scheme, document, or eligibility…"
                className="lm-input !rounded-full !border-white/20 !bg-white/5 !text-white"
              />
              <button
                type="button"
                disabled={!textInput.trim() || isSending}
                onClick={() => {
                  const v = textInput
                  setTextInput('')
                  runTurn(v, 'chat')
                }}
                className="flex h-11 w-11 shrink-0 items-center justify-center rounded-full bg-[#60A5FA] text-[#060C1A] disabled:opacity-40 cursor-pointer"
                aria-label="Send"
              >
                <Send className="h-5 w-5" />
              </button>
            </div>
          </>
        ) : (
          /* ==================== LIVE CALL MODE (Real-Time Phone Call + Barge-In) ==================== */
          <div className="flex flex-1 flex-col items-center justify-between py-6 text-center">
            <div className="space-y-1.5">
              <div className="text-2xl font-bold tracking-tight">Saarthi Live Call</div>
              <div className="text-xs text-[#93C5FD]">
                {callState === 'idle'
                  ? 'Hands-free conversation with automatic interruption (barge-in)'
                  : `${formatCallTime(callSeconds)} · ${callState.toUpperCase()}`}
              </div>
            </div>

            <div className="w-full max-w-2xl space-y-5">
              <canvas ref={canvasRef} className="h-[160px] w-full" />
              <div className="mx-auto min-h-[56px] max-w-xl rounded-2xl border border-white/10 bg-white/5 px-4 py-3 text-sm leading-relaxed text-slate-100">
                {callCaption}
              </div>
            </div>

            <div className="flex items-center gap-4">
              {callState === 'idle' ? (
                <button
                  type="button"
                  onClick={startLiveCall}
                  className="inline-flex h-14 items-center gap-2.5 rounded-full bg-[#34D399] px-7 text-sm font-bold text-[#060C1A] shadow-lg transition hover:scale-105 cursor-pointer"
                >
                  <Phone className="h-5 w-5" />
                  <span>Start Live Call</span>
                </button>
              ) : (
                <>
                  <button
                    type="button"
                    onClick={() => setCallMuted((m) => !m)}
                    className="flex h-13 w-13 items-center justify-center rounded-full border border-white/20 bg-white/10 text-white hover:bg-white/20 cursor-pointer"
                    aria-label={callMuted ? 'Unmute' : 'Mute'}
                  >
                    {callMuted ? <MicOff className="h-5 w-5 text-[#F87171]" /> : <Mic className="h-5 w-5" />}
                  </button>
                  {callState === 'speaking' && (
                    <button
                      type="button"
                      onClick={() => {
                        stopPlayback()
                        abortRef.current?.abort()
                        setCallState('listening')
                        setCallCaption('Go ahead, I’m listening…')
                      }}
                      className="rounded-full bg-[#FB923C] px-5 py-3 text-xs font-bold text-[#060C1A] cursor-pointer"
                    >
                      Interrupt
                    </button>
                  )}
                  <button
                    type="button"
                    onClick={endLiveCall}
                    className="flex h-14 w-14 items-center justify-center rounded-full bg-[#DC2626] text-white shadow-lg transition hover:scale-105 cursor-pointer"
                    aria-label="End Call"
                  >
                    <PhoneOff className="h-6 w-6" />
                  </button>
                </>
              )}
            </div>
          </div>
        )}
      </div>
    </div>
  )
}
