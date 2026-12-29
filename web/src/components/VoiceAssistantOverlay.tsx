import { useEffect, useRef, useState } from 'react'
import {
  ArrowLeft,
  AudioLines,
  Check,
  Copy,
  History,
  MessageSquare,
  MessageSquarePlus,
  Mic,
  MicOff,
  Phone,
  PhoneOff,
  RotateCcw,
  Send,
  Sparkles,
  Trash2,
  Volume2,
  VolumeX,
} from 'lucide-react'
import { api, getApiBaseAndHeaders, type A2UISurface, type ChatSessionSummary, type PrismDecision } from '../lib/api'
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

interface CallEndedSummary {
  durationSeconds: number
  turns: number
}

interface QueuedChunk {
  audioBase64: string
  text: string
}

const STARTER_PROMPTS = [
  'Help me find schemes that fit my needs',
  "I'm a student — what support can I get?",
  'Health insurance for my family',
  'What documents should I upload first?',
]

function toBcp47(langCode: string): string {
  return langCode === 'or' ? 'od-IN' : `${langCode}-IN`
}

/** Downsample Float32 PCM from browser sample rate to raw 16 kHz mono Int16 PCM bytes for Sarvam Realtime STT. */
function float32ToPcm16Bytes(input: Float32Array, sourceRate: number): ArrayBuffer {
  const targetRate = 16000
  const ratio = sourceRate / targetRate
  const outLen = Math.max(1, Math.floor(input.length / ratio))
  const buf = new ArrayBuffer(outLen * 2)
  const view = new DataView(buf)
  for (let i = 0; i < outLen; i++) {
    const srcIdx = Math.min(input.length - 1, Math.floor(i * ratio))
    const s = Math.max(-1, Math.min(1, input[srcIdx]))
    view.setInt16(i * 2, s < 0 ? s * 0x8000 : s * 0x7fff, true)
  }
  return buf
}

function encodeFloat32ToWav16k(chunks: Float32Array[], sourceRate: number): Blob {
  let total = 0
  for (const c of chunks) total += c.length
  const merged = new Float32Array(total)
  let pos = 0
  for (const c of chunks) {
    merged.set(c, pos)
    pos += c.length
  }
  const pcmBuf = float32ToPcm16Bytes(merged, sourceRate)
  const pcmView = new Uint8Array(pcmBuf)
  const header = new ArrayBuffer(44)
  const view = new DataView(header)
  const writeStr = (off: number, s: string) => {
    for (let i = 0; i < s.length; i++) view.setUint8(off + i, s.charCodeAt(i))
  }
  writeStr(0, 'RIFF')
  view.setUint32(4, 36 + pcmView.byteLength, true)
  writeStr(8, 'WAVE')
  writeStr(12, 'fmt ')
  view.setUint32(16, 16, true)
  view.setUint16(20, 1, true)
  view.setUint16(22, 1, true)
  view.setUint32(24, 16000, true)
  view.setUint32(28, 32000, true)
  view.setUint16(32, 2, true)
  view.setUint16(34, 16, true)
  writeStr(36, 'data')
  view.setUint32(40, pcmView.byteLength, true)
  return new Blob([header, pcmBuf], { type: 'audio/wav' })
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
  initialMode = 'chat',
  initialPrompt = null,
  onClose,
  t,
}: {
  langCode: string
  onLanguageChange: (code: string) => void
  firstName?: string
  stateName?: string
  districtName?: string
  ageBand?: string
  initialMode?: SaarthiMode
  initialPrompt?: string | null
  onClose: () => void
  t: (k: string) => string
}) {
  const [activeMode, setActiveMode] = useState<SaarthiMode>(initialMode)
  const [messages, setMessages] = useState<SaarthiMsg[]>([])
  const [streaming, setStreaming] = useState('')
  const [streamingA2ui, setStreamingA2ui] = useState<A2UISurface | null>(null)
  const [textInput, setTextInput] = useState('')
  const [isSending, setIsSending] = useState(false)
  const [copiedId, setCopiedId] = useState<string | null>(null)
  const [playingMsgId, setPlayingMsgId] = useState<string | null>(null)
  const [chatMicActive, setChatMicActive] = useState(false)
  const [error, setError] = useState<string | null>(null)

  // Live Call state (Realtime Streaming STT WS + Word-synced TTS captions + Bottom-to-Top Glow)
  const [callState, setCallState] = useState<CallState>('idle')
  const [callMuted, setCallMuted] = useState(false)
  const [callSeconds, setCallSeconds] = useState(0)
  const [callTurns, setCallTurns] = useState(0)
  const [callEndedSummary, setCallEndedSummary] = useState<CallEndedSummary | null>(null)
  const [sttConnected, setSttConnected] = useState(false)
  const [liveUserCaption, setLiveUserCaption] = useState('')
  const [liveAssistantCaption, setLiveAssistantCaption] = useState('')
  const [statusHint, setStatusHint] = useState('Speak naturally in any Indian language')
  const [liveEnergy, setLiveEnergy] = useState(0)
  const [lastPrism, setLastPrism] = useState<PrismDecision | null>(null)
  const [activeSessionId, setActiveSessionId] = useState<string | null>(null)
  const [sessions, setSessions] = useState<ChatSessionSummary[]>([])
  const [showHistory, setShowHistory] = useState(false)

  const loadSessions = () => {
    api.listChatSessions().then((r) => setSessions(r.sessions || [])).catch(() => {})
  }

  useEffect(() => {
    loadSessions()
    const prevHtmlOverflow = document.documentElement.style.overflow
    const prevBodyOverflow = document.body.style.overflow
    document.documentElement.style.overflow = 'hidden'
    document.body.style.overflow = 'hidden'
    return () => {
      document.documentElement.style.overflow = prevHtmlOverflow
      document.body.style.overflow = prevBodyOverflow
    }
  }, [])

  const displayFirstName = (firstName || '')
    .trim()
    .split(/\s+/)[0]
    ?.replace(/[._-]+/g, ' ')
    ?.toLowerCase()
    .replace(/\b\w/g, (c) => c.toUpperCase()) || ''

  const openSession = async (sid: string) => {
    try {
      const detail = await api.getChatSession(sid)
      setActiveSessionId(detail.id)
      setMessages(
        detail.messages.map((m) => ({
          id: m.id,
          role: m.role,
          text: m.text,
          languageCode: m.language_code,
          modelTag: m.model_tag || undefined,
          a2ui: m.a2ui,
          prism: m.prism,
        })),
      )
      setStreaming('')
      setStreamingA2ui(null)
      setShowHistory(false)
      setActiveMode('chat')
    } catch {
      setError('Could not load conversation.')
    }
  }

  const startNewSession = () => {
    stopPlayback()
    setActiveSessionId(null)
    setMessages([])
    setStreaming('')
    setStreamingA2ui(null)
    setLastPrism(null)
    setShowHistory(false)
  }

  const deleteSession = async (sid: string) => {
    try {
      await api.deleteChatSession(sid)
      setSessions((prev) => prev.filter((s) => s.id !== sid))
      if (activeSessionId === sid) startNewSession()
    } catch {
      /* ignore */
    }
  }

  const scrollEndRef = useRef<HTMLDivElement | null>(null)
  const audioRef = useRef<HTMLAudioElement | null>(null)
  const captionTimerRef = useRef<number | null>(null)
  const abortRef = useRef<AbortController | null>(null)
  const chatRecorderRef = useRef<MediaRecorder | null>(null)
  const chatChunksRef = useRef<Blob[]>([])
  const didInitRef = useRef(false)

  // Gapless FIFO streaming audio chunk queue with word-by-word captions
  const audioQueueRef = useRef<QueuedChunk[]>([])
  const isPlayingQueueRef = useRef(false)
  const streamDoneRef = useRef(true)

  // Live Call audio / WS refs
  const callActiveRef = useRef(false)
  const callMutedRef = useRef(false)
  const callStateRef = useRef<CallState>('idle')
  const callSecondsRef = useRef(0)
  const callTurnsRef = useRef(0)
  const callStreamRef = useRef<MediaStream | null>(null)
  const callCtxRef = useRef<AudioContext | null>(null)
  const callProcessorRef = useRef<ScriptProcessorNode | null>(null)
  const sttWsRef = useRef<WebSocket | null>(null)
  const langRef = useRef(langCode)
  const activeSttLangRef = useRef<string>('')
  const messagesRef = useRef<SaarthiMsg[]>([])

  useEffect(() => {
    callMutedRef.current = callMuted
  }, [callMuted])
  useEffect(() => {
    callStateRef.current = callState
  }, [callState])
  useEffect(() => {
    callSecondsRef.current = callSeconds
  }, [callSeconds])
  useEffect(() => {
    callTurnsRef.current = callTurns
  }, [callTurns])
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

  const stopCaptionTicker = () => {
    if (captionTimerRef.current !== null) {
      window.clearInterval(captionTimerRef.current)
      captionTimerRef.current = null
    }
  }

  const stopPlayback = () => {
    stopCaptionTicker()
    audioQueueRef.current = []
    isPlayingQueueRef.current = false
    streamDoneRef.current = true
    try {
      audioRef.current?.pause()
      audioRef.current = null
    } catch {
      /* ignore */
    }
    setPlayingMsgId(null)
  }

  const startCaptionTicker = (audio: HTMLAudioElement, chunkText: string) => {
    stopCaptionTicker()
    const words = chunkText.trim().split(/\s+/).filter(Boolean)
    if (!words.length) return
    captionTimerRef.current = window.setInterval(() => {
      if (audioRef.current !== audio || audio.paused) return
      const dur = Math.max(0.1, audio.duration || words.length * 0.35)
      const frac = Math.min(1, Math.max(0, audio.currentTime / dur))
      const visible = Math.min(words.length, Math.max(1, 1 + Math.floor(frac * words.length)))
      const startIdx = Math.max(0, visible - 14)
      setLiveAssistantCaption(words.slice(startIdx, visible).join(' '))
      setStatusHint('')
    }, 65)
  }

  const pumpAudioQueue = () => {
    if (isPlayingQueueRef.current) return
    const next = audioQueueRef.current.shift()
    if (!next) {
      if (streamDoneRef.current && callActiveRef.current && callStateRef.current === 'speaking') {
        stopCaptionTicker()
        setCallState('listening')
        setStatusHint('Listening…')
      }
      return
    }
    isPlayingQueueRef.current = true
    if (callActiveRef.current && callStateRef.current !== 'speaking') {
      setCallState('speaking')
    }
    const audio = new Audio(`data:audio/wav;base64,${next.audioBase64}`)
    audioRef.current = audio
    const onDone = () => {
      stopCaptionTicker()
      isPlayingQueueRef.current = false
      pumpAudioQueue()
    }
    audio.onplaying = () => {
      if (next.text) startCaptionTicker(audio, next.text)
    }
    audio.onended = onDone
    audio.onerror = onDone
    audio.play().catch(onDone)
  }

  const enqueueAudioChunk = (audioBase64: string, text = '') => {
    if (!audioBase64 || !callActiveRef.current) return
    audioQueueRef.current.push({ audioBase64, text })
    pumpAudioQueue()
  }

  const closeSttWs = () => {
    try {
      sttWsRef.current?.close(1000, 'Call ended')
    } catch {
      /* ignore */
    }
    sttWsRef.current = null
    setSttConnected(false)
  }

  const endLiveCall = (showSummary = true) => {
    const hadActive = callActiveRef.current
    const dur = callSecondsRef.current
    const turns = callTurnsRef.current
    callActiveRef.current = false
    abortRef.current?.abort()
    abortRef.current = null
    closeSttWs()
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
    setCallState('idle')
    setCallSeconds(0)
    setLiveEnergy(0)
    setLiveUserCaption('')
    setLiveAssistantCaption('')
    setStatusHint('Speak naturally in any Indian language')
    if (showSummary && hadActive) {
      setCallEndedSummary({ durationSeconds: dur, turns })
    }
  }

  useEffect(() => {
    return () => {
      endLiveCall(false)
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

    stopPlayback()
    streamDoneRef.current = mode !== 'call'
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
      setLiveAssistantCaption('')
      setStatusHint('Thinking…')
      setMessages((prev) => [...prev, { id: `u_${Date.now()}`, role: 'user', text: clean }])
    }

    const hist = messagesRef.current.slice(-8).map((m) => ({ role: m.role, content: m.text }))
    const payload = {
      utterance: clean,
      language_code: targetLang,
      session_id: activeSessionId,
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

    let streamedChunkCount = 0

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
              } else if (currentEvent === 'audio_chunk' && data.audio_base64) {
                if (mode === 'call' && callActiveRef.current) {
                  streamedChunkCount++
                  enqueueAudioChunk(String(data.audio_base64), String(data.text || ''))
                }
              } else if (currentEvent === 'audio' && data.audio_base64) {
                audioB64 = String(data.audio_base64)
                if (mode === 'call' && callActiveRef.current && streamedChunkCount === 0) {
                  streamedChunkCount++
                  enqueueAudioChunk(audioB64, fullText)
                }
              } else if (currentEvent === 'done' && data.session_id) {
                setActiveSessionId(String(data.session_id))
                loadSessions()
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
        streamDoneRef.current = true
        if (streamedChunkCount > 0) {
          pumpAudioQueue()
        } else if (callActiveRef.current) {
          setCallState('listening')
          setStatusHint('Listening…')
        }
      }
    } catch (err) {
      if (err instanceof DOMException && err.name === 'AbortError') return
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
          streamDoneRef.current = true
          enqueueAudioChunk(res.audio_base64, res.reply_text)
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
      const stream = await navigator.mediaDevices.getUserMedia({
        audio: { echoCancellation: true, noiseSuppression: true, autoGainControl: true },
      })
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
          const dictated = await api.dictateVoice(wav, 'chat', 'auto', 'speech.wav')
          const txt = (dictated.text || dictated.transcript || '').trim()
          if (!txt) {
            setError("Didn't catch that clearly — please try speaking again.")
            setIsSending(false)
            return
          }
          const iso = dictated.language_code.split('-')[0].replace('od', 'or')
          if (iso && iso !== langRef.current) onLanguageChange(iso)
          await runTurn(txt, 'chat', dictated.language_code)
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

  // ---- Live Call Mode: Realtime Streaming STT WebSocket (token-by-token captions!) ----
  const startLiveCall = async () => {
    setError(null)
    setCallEndedSummary(null)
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
      setCallTurns(0)
      setLiveUserCaption('')
      setLiveAssistantCaption('')
      setCallState('listening')
      setStatusHint('Connecting…')

      const { base, headers } = await getApiBaseAndHeaders()
      const bearer = (headers.Authorization || '').replace(/^Bearer\s+/i, '').trim()
      const wsBase = base.replace(/^https:\/\//i, 'wss://').replace(/^http:\/\//i, 'ws://')
      const wsUrl = `${wsBase}/api/v1/voice/stt/ws?language_code=auto${bearer ? `&token=${encodeURIComponent(bearer)}` : ''}`

      const ws = new WebSocket(wsUrl)
      ws.binaryType = 'arraybuffer'
      sttWsRef.current = ws

      ws.onopen = () => {
        if (!callActiveRef.current) return
        setSttConnected(true)
        setStatusHint('Listening…')
      }

      ws.onmessage = (evt) => {
        if (!callActiveRef.current || typeof evt.data !== 'string') return
        let msg: Record<string, unknown>
        try {
          msg = JSON.parse(evt.data)
        } catch {
          return
        }
        const ev = String(msg.event || '')
        if (ev === 'transcript.partial') {
          const partial = String(msg.text || '').trim()
          if (!partial) return
          if (callStateRef.current === 'speaking') {
            const words = partial.split(/\s+/).filter(Boolean).length
            if (words >= 2) {
              stopPlayback()
              abortRef.current?.abort()
              setCallState('listening')
              setLiveAssistantCaption('')
              setLiveUserCaption(partial)
              setStatusHint('')
            }
            return
          }
          setLiveUserCaption(partial)
          setStatusHint('')
        } else if (ev === 'transcript.final') {
          const finalTxt = String(msg.text || '').trim()
          const langDetected = String(msg.language_code || activeSttLangRef.current || toBcp47(langRef.current))
          if (finalTxt && callActiveRef.current) {
            activeSttLangRef.current = langDetected
            const iso = langDetected.split('-')[0].replace('od', 'or')
            if (iso && iso !== langRef.current) onLanguageChange(iso)
            setLiveUserCaption(finalTxt)
            setLiveAssistantCaption('')
            setCallTurns((c) => c + 1)
            runTurn(finalTxt, 'call', langDetected)
          }
        } else if (ev === 'error') {
          setError(String(msg.message || 'Voice stream interrupted.'))
        }
      }

      ws.onclose = () => {
        setSttConnected(false)
      }

      processor.onaudioprocess = (e) => {
        if (!callActiveRef.current) return
        if (callMutedRef.current) {
          setLiveEnergy(0)
          return
        }
        const input = e.inputBuffer.getChannelData(0)
        if (ws.readyState === WebSocket.OPEN) {
          ws.send(float32ToPcm16Bytes(input, actx.sampleRate))
        }
        let sum = 0
        for (let i = 0; i < input.length; i++) sum += input[i] * input[i]
        const rms = Math.sqrt(sum / input.length)
        setLiveEnergy((prev) => prev * 0.55 + Math.min(1, rms * 10) * 0.45)
      }

      src.connect(processor)
      processor.connect(actx.destination)
    } catch {
      setError('Microphone permission denied. Please allow mic access for Live Call mode.')
    }
  }

  useEffect(() => {
    if (didInitRef.current) return
    didInitRef.current = true
    if (initialMode === 'call') {
      startLiveCall()
    } else if (initialPrompt && initialPrompt.trim()) {
      runTurn(initialPrompt.trim(), 'chat')
    }
  }, [])

  const switchMode = (next: SaarthiMode) => {
    if (next === activeMode) return
    stopPlayback()
    if (activeMode === 'call' && next === 'chat') endLiveCall(false)
    setCallEndedSummary(null)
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

  const glowHeightPct =
    callState === 'speaking'
      ? 62
      : callState === 'listening'
      ? Math.min(82, 34 + liveEnergy * 48)
      : callState === 'thinking'
      ? 36
      : 16

  const glowGradient =
    callState === 'speaking'
      ? 'linear-gradient(to top, rgba(255,153,51,0.44) 0%, rgba(255,255,255,0.16) 46%, rgba(34,197,94,0.16) 80%, transparent 100%)'
      : callState === 'listening'
      ? 'linear-gradient(to top, rgba(34,197,94,0.44) 0%, rgba(29,78,216,0.22) 46%, rgba(255,153,51,0.14) 80%, transparent 100%)'
      : 'linear-gradient(to top, rgba(29,78,216,0.36) 0%, rgba(255,255,255,0.12) 52%, transparent 100%)'

  return (
    <div
      className="fixed inset-0 z-50 flex flex-col overflow-hidden"
      style={{
        position: 'fixed',
        inset: 0,
        zIndex: 50,
        width: '100vw',
        height: '100dvh',
        overflow: 'hidden',
        background: 'linear-gradient(180deg, var(--lm-bg-0) 0%, var(--lm-bg-1) 50%, var(--lm-bg-2) 100%)',
        color: 'var(--lm-on-surface)',
      }}
    >
      <div className="lm-ambient-orbs" />
      {/* Bottom-to-top ambient glow ONLY in Live Call mode (NO wavy ribbons) */}
      {activeMode === 'call' && !callEndedSummary && (
        <div
          className="pointer-events-none absolute inset-x-0 bottom-0 transition-all duration-300 ease-out"
          style={{
            height: `${glowHeightPct}%`,
            background: glowGradient,
          }}
        >
          <div
            className="absolute inset-x-0 bottom-0 h-[4px]"
            style={{
              background: 'linear-gradient(90deg, #FF9933 0%, #FFFFFF 50%, #22C55E 100%)',
            }}
          />
        </div>
      )}

      <div className="relative z-10 flex h-full min-h-0 w-full flex-col">
        <header
          className="mx-auto flex w-full max-w-[960px] shrink-0 flex-wrap items-center justify-between gap-2 px-4 py-3 sm:px-6 sm:py-4"
        >
          <div className="flex min-w-0 items-center gap-2">
            <button
              type="button"
              onClick={() => {
                endLiveCall(false)
                onClose()
              }}
              className="rounded-full p-2 transition hover:bg-black/10 dark:hover:bg-white/10 cursor-pointer"
              style={{ color: 'var(--lm-on-surface)' }}
              aria-label="Back"
            >
              <ArrowLeft className="h-5 w-5" />
            </button>
            <div className="flex items-center gap-2">
              <img
                src="/assets/saarthi_avatar.png"
                alt="Saarthi"
                className="h-7 w-7 rounded-full object-cover"
              />
              <span className="text-base font-bold tracking-tight" style={{ color: 'var(--lm-on-surface)' }}>
                {activeMode === 'call' ? 'Saarthi Live' : 'Saarthi'}
              </span>
            </div>
          </div>

          <div className="flex items-center gap-2">
            {activeMode === 'chat' && (
              <>
                <button
                  type="button"
                  onClick={() => {
                    loadSessions()
                    setShowHistory((v) => !v)
                  }}
                  title="Chat history"
                  className="rounded-full p-2 transition hover:opacity-80 cursor-pointer"
                  style={{ color: 'var(--lm-on-surface-variant)' }}
                >
                  <History className="h-4.5 w-4.5" />
                </button>
                <button
                  type="button"
                  onClick={startNewSession}
                  title="New chat"
                  className="rounded-full p-2 text-[#16A34A] transition hover:opacity-80 cursor-pointer"
                >
                  <MessageSquarePlus className="h-4.5 w-4.5" />
                </button>
              </>
            )}
            <div
              className="flex rounded-full p-0.5 text-xs font-medium"
              style={{
                background: 'var(--lm-subsurface)',
                border: '1px solid var(--lm-outline-variant)',
              }}
            >
              <button
                type="button"
                onClick={() => switchMode('chat')}
                className="inline-flex items-center gap-1.5 rounded-full px-3 py-1 transition cursor-pointer"
                style={
                  activeMode === 'chat'
                    ? { background: '#FF9933', color: '#FFFFFF', fontWeight: 600 }
                    : { color: 'var(--lm-on-surface-variant)' }
                }
              >
                <MessageSquare className="h-3.5 w-3.5" />
                <span>Chat</span>
              </button>
              <button
                type="button"
                onClick={() => switchMode('call')}
                className="inline-flex items-center gap-1.5 rounded-full px-3 py-1 transition cursor-pointer"
                style={
                  activeMode === 'call'
                    ? { background: '#138808', color: '#FFFFFF', fontWeight: 600 }
                    : { color: 'var(--lm-on-surface-variant)' }
                }
              >
                <Phone className="h-3.5 w-3.5" />
                <span>Live Call</span>
              </button>
            </div>
            <LanguageSelectorPill langCode={langCode} onSelect={onLanguageChange} t={t} />
          </div>
        </header>

        {showHistory && activeMode === 'chat' && (
          <div
            className="mx-auto mb-3 max-h-60 w-[calc(100%-2rem)] max-w-[920px] overflow-y-auto rounded-2xl p-3 shadow-2xl lm-no-scrollbar"
            style={{
              background: 'var(--lm-sheet-bg)',
              border: '1px solid var(--lm-outline)',
            }}
          >
            <div className="mb-2 flex items-center justify-between">
              <span className="text-xs font-bold" style={{ color: 'var(--lm-on-surface)' }}>
                Saved Conversations
              </span>
              <button
                type="button"
                onClick={() => setShowHistory(false)}
                className="text-[11px] hover:opacity-80 cursor-pointer"
                style={{ color: 'var(--lm-on-surface-muted)' }}
              >
                Close
              </button>
            </div>
            {sessions.length === 0 ? (
              <p className="py-3 text-center text-xs" style={{ color: 'var(--lm-on-surface-muted)' }}>
                No saved conversations yet.
              </p>
            ) : (
              <div className="space-y-1.5">
                {sessions.map((s) => (
                  <div
                    key={s.id}
                    className={`flex items-center justify-between gap-2 rounded-xl px-3 py-2 text-xs transition ${
                      s.id === activeSessionId ? 'border border-[#FF9933]/60 bg-[#FF9933]/15' : ''
                    }`}
                    style={s.id === activeSessionId ? undefined : { background: 'var(--lm-subsurface)' }}
                  >
                    <button
                      type="button"
                      onClick={() => openSession(s.id)}
                      className="min-w-0 flex-1 text-left cursor-pointer"
                    >
                      <div className="truncate font-semibold" style={{ color: 'var(--lm-on-surface)' }}>
                        {s.title}
                      </div>
                      <div className="text-[10px]" style={{ color: 'var(--lm-on-surface-muted)' }}>
                        {s.message_count} messages · {s.language_code}
                      </div>
                    </button>
                    <button
                      type="button"
                      onClick={() => deleteSession(s.id)}
                      className="rounded-full p-1 text-red-400 hover:opacity-80 cursor-pointer"
                      aria-label="Delete conversation"
                    >
                      <Trash2 className="h-3.5 w-3.5" />
                    </button>
                  </div>
                ))}
              </div>
            )}
          </div>
        )}

        {lastPrism && activeMode === 'chat' && (
          <div className="mx-auto mb-1 flex w-full max-w-[920px] flex-wrap gap-2 px-4 sm:px-6">
            <StatusBadge
              text={`${lastPrism.intent.replace(/_/g, ' ')} · ${Math.round(lastPrism.confidence * 100)}%`}
              tone="primary"
            />
          </div>
        )}

        {error && (
          <div className="mx-auto mb-2 w-[calc(100%-2rem)] max-w-[920px] rounded-xl bg-[#42181E]/90 px-3.5 py-2 text-xs text-[#F87171]">
            {error}
          </div>
        )}

        {activeMode === 'chat' ? (
          <>
            <div className="lm-no-scrollbar mt-1 min-h-0 w-full flex-1 overflow-y-auto px-4 pb-4 sm:px-6">
              <div className="mx-auto flex min-h-full w-full max-w-[920px] flex-col space-y-6">
              {messages.length === 0 && !streaming && (
                <div className="mx-auto my-auto flex max-w-xl flex-col items-center justify-center space-y-4 py-4 text-center">
                  <div className="space-y-2.5">
                    <img
                      src="/assets/saarthi_avatar.png"
                      alt="Saarthi"
                      className="mx-auto h-20 w-20 rounded-full object-cover shadow-xl"
                    />
                    <h2 className="text-3xl font-bold tracking-tight" style={{ color: 'var(--lm-on-surface)' }}>
                      Hi{displayFirstName ? `, ${displayFirstName}` : ''}
                    </h2>
                    <p
                      className="text-xl font-bold"
                      style={{
                        background: 'linear-gradient(90deg, #FF9933 0%, #3B82F6 50%, #22C55E 100%)',
                        WebkitBackgroundClip: 'text',
                        WebkitTextFillColor: 'transparent',
                      }}
                    >
                      I’m Saarthi
                    </p>
                    <p className="text-sm" style={{ color: 'var(--lm-on-surface-muted)' }}>
                      How can I help with schemes, documents, or eligibility today?
                    </p>
                  </div>
                  <div className="flex flex-wrap justify-center gap-2">
                    {STARTER_PROMPTS.map((prompt) => (
                      <button
                        key={prompt}
                        type="button"
                        onClick={() => runTurn(prompt, 'chat')}
                        className="rounded-full px-4 py-2 text-xs font-medium transition hover:opacity-85 cursor-pointer"
                        style={{
                          background: 'var(--lm-subsurface)',
                          border: '1px solid var(--lm-outline-variant)',
                          color: 'var(--lm-on-surface)',
                        }}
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
                    <div
                      className="max-w-[82%] rounded-[22px] px-4 py-2.5 text-[14.5px] leading-relaxed"
                      style={{
                        background: 'var(--lm-primary-container)',
                        color: 'var(--lm-on-primary-container)',
                      }}
                    >
                      {m.text}
                    </div>
                  ) : (
                    <div className="flex w-full items-start gap-3">
                      <img
                        src="/assets/saarthi_avatar.png"
                        alt="Saarthi"
                        className="mt-0.5 h-8 w-8 shrink-0 rounded-full object-cover"
                      />
                      <div className="min-w-0 flex-1 space-y-1">
                        <p
                          className="whitespace-pre-wrap text-[15px] leading-[1.68]"
                          style={{ color: 'var(--lm-on-surface)' }}
                        >
                          {m.text}
                        </p>
                        {m.a2ui && (
                          <A2UIRenderer surface={m.a2ui} onSuggestionClick={(q) => runTurn(q, 'chat')} />
                        )}
                        <div
                          className="flex flex-wrap items-center gap-1 pt-1.5"
                          style={{ color: 'var(--lm-on-surface-muted)' }}
                        >
                          <button
                            type="button"
                            onClick={() => handleCopy(m)}
                            title="Copy"
                            className="rounded-full p-1.5 transition hover:opacity-80 cursor-pointer"
                          >
                            {copiedId === m.id ? <Check className="h-4 w-4 text-[#34D399]" /> : <Copy className="h-4 w-4" />}
                          </button>
                          <button
                            type="button"
                            onClick={() => handleSpeakMsg(m)}
                            title={playingMsgId === m.id ? 'Stop' : 'Listen'}
                            className="rounded-full p-1.5 transition hover:opacity-80 cursor-pointer"
                          >
                            {playingMsgId === m.id ? (
                              <VolumeX className="h-4 w-4 text-[#FB923C]" />
                            ) : (
                              <Volume2 className="h-4 w-4" />
                            )}
                          </button>
                          {idx === messages.length - 1 && m.sourceUtterance && (
                            <button
                              type="button"
                              onClick={() =>
                                runTurn(m.sourceUtterance!, 'chat', m.languageCode, { replaceLastAssistant: true })
                              }
                              title="Retry"
                              className="rounded-full p-1.5 transition hover:opacity-80 cursor-pointer"
                            >
                              <RotateCcw className="h-4 w-4" />
                            </button>
                          )}
                          {m.modelTag && (
                            <span
                              className="ml-1.5 text-[10px] font-medium opacity-70"
                              style={{ color: 'var(--lm-on-surface-muted)' }}
                            >
                              {m.modelTag}
                            </span>
                          )}
                        </div>
                      </div>
                    </div>
                  )}
                </div>
              ))}

              {(streaming || streamingA2ui) && (
                <div className="flex w-full items-start gap-3">
                  <img
                    src="/assets/saarthi_avatar.png"
                    alt="Saarthi"
                    className="mt-0.5 h-8 w-8 shrink-0 animate-pulse rounded-full object-cover"
                  />
                  <div className="min-w-0 flex-1 space-y-1">
                    {streaming && (
                      <p className="whitespace-pre-wrap text-[15px] leading-[1.68]" style={{ color: 'var(--lm-on-surface)' }}>
                        {streaming}
                      </p>
                    )}
                    {streamingA2ui && (
                      <A2UIRenderer surface={streamingA2ui} onSuggestionClick={(q) => runTurn(q, 'chat')} />
                    )}
                  </div>
                </div>
              )}
              <div ref={scrollEndRef} />
              </div>
            </div>

            <div className="mx-auto w-full max-w-[920px] shrink-0 px-4 pb-3 pt-2 sm:px-6 sm:pb-4">
              <div
                className="flex items-center gap-1.5 rounded-full py-1.5 pl-4 pr-1.5 shadow-xl"
                style={{
                  background: 'var(--lm-input-bg)',
                  border: '1px solid var(--lm-outline-variant)',
                }}
              >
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
                  placeholder="Ask Saarthi…"
                  className="min-w-0 flex-1 bg-transparent py-2 text-[15px] outline-none"
                  style={{ color: 'var(--lm-on-surface)' }}
                />
                <button
                  type="button"
                  onClick={toggleChatMic}
                  title="Dictate with Sarvam Dictate"
                  className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full transition cursor-pointer"
                  style={
                    chatMicActive
                      ? { background: '#22C55E', color: '#FFFFFF' }
                      : { color: '#FF9933' }
                  }
                >
                  <Mic className="h-4.5 w-4.5" />
                </button>
                {textInput.trim() ? (
                  <button
                    type="button"
                    disabled={isSending}
                    onClick={() => {
                      const v = textInput
                      setTextInput('')
                      runTurn(v, 'chat')
                    }}
                    className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-[#FF9933] text-white disabled:opacity-40 cursor-pointer"
                    aria-label="Send"
                  >
                    <Send className="h-4 w-4" />
                  </button>
                ) : (
                  <button
                    type="button"
                    onClick={() => {
                      switchMode('call')
                      startLiveCall()
                    }}
                    title="Start Live Call"
                    className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-[#138808] text-white transition hover:opacity-90 cursor-pointer"
                    aria-label="Live Call"
                  >
                    <AudioLines className="h-4.5 w-4.5" />
                  </button>
                )}
              </div>
            </div>
          </>
        ) : callEndedSummary ? (
          /* Calm post-call screen — never dumps into raw chat */
          <div className="flex flex-1 flex-col items-center justify-center px-6 text-center">
            <img
              src="/assets/saarthi_avatar.png"
              alt="Saarthi"
              className="h-20 w-20 rounded-full object-cover shadow-lg"
            />
            <h2 className="mt-5 text-2xl font-bold" style={{ color: 'var(--lm-on-surface)' }}>Call ended</h2>
            <p className="mt-1.5 text-sm" style={{ color: 'var(--lm-on-surface-muted)' }}>
              {formatCallTime(callEndedSummary.durationSeconds)} · {callEndedSummary.turns}{' '}
              {callEndedSummary.turns === 1 ? 'exchange' : 'exchanges'}
            </p>
            <div className="mt-8 flex items-center gap-3">
              <button
                type="button"
                onClick={() => {
                  setCallEndedSummary(null)
                  onClose()
                }}
                className="h-12 rounded-full px-6 text-sm font-medium transition hover:opacity-85 cursor-pointer"
                style={{
                  border: '1px solid var(--lm-outline-variant)',
                  color: 'var(--lm-on-surface)',
                }}
              >
                Done
              </button>
              <button
                type="button"
                onClick={startLiveCall}
                className="inline-flex h-12 items-center gap-2 rounded-full bg-[#34D399] px-6 text-sm font-bold text-[#060C1A] hover:opacity-92 cursor-pointer"
              >
                <Phone className="h-4 w-4" />
                <span>Call again</span>
              </button>
            </div>
            {messages.length > 0 && (
              <button
                type="button"
                onClick={() => {
                  setCallEndedSummary(null)
                  setActiveMode('chat')
                }}
                className="mt-4 text-xs font-medium text-[#60A5FA] hover:underline cursor-pointer"
              >
                View transcript
              </button>
            )}
          </div>
        ) : (
          /* Live Call Mode: clean centered live captions over bottom-to-top ambient glow */
          <div className="flex flex-1 flex-col items-center justify-between py-6 text-center">
            <div className="text-sm font-semibold" style={{ color: callState === 'speaking' ? '#FB923C' : '#60A5FA' }}>
              {callState === 'idle'
                ? 'Ready to talk'
                : `${formatCallTime(callSeconds)} · ${
                    callState === 'listening' ? (sttConnected ? 'Live' : 'Connecting…') : callState.charAt(0).toUpperCase() + callState.slice(1)
                  }`}
            </div>

            <div className="mx-auto max-w-xl space-y-5 px-4">
              {liveUserCaption && (
                <p
                  className="text-lg font-normal leading-relaxed"
                  style={{ color: 'var(--lm-on-surface-variant)' }}
                >
                  “{liveUserCaption}”
                </p>
              )}
              <p
                className={`text-2xl leading-snug transition-opacity duration-200 ${
                  liveAssistantCaption ? 'font-semibold' : 'font-normal'
                }`}
                style={{ color: liveAssistantCaption ? 'var(--lm-on-surface)' : 'var(--lm-on-surface-muted)' }}
              >
                {liveAssistantCaption || statusHint}
              </p>
            </div>

            <div className="flex flex-col items-center gap-3 pb-4">
              {callState === 'speaking' && (
                <button
                  type="button"
                  onClick={() => {
                    stopPlayback()
                    abortRef.current?.abort()
                    setCallState('listening')
                    setLiveAssistantCaption('')
                    setStatusHint('Listening…')
                  }}
                  className="rounded-full border border-[#FB923C]/65 bg-black/35 px-5 py-2 text-xs font-semibold text-[#FB923C] cursor-pointer"
                >
                  Tap to interrupt
                </button>
              )}
              <div className="flex items-center gap-5">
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
                      className="flex h-14 w-14 items-center justify-center rounded-full bg-black/40 text-white hover:bg-black/55 cursor-pointer"
                      aria-label={callMuted ? 'Unmute' : 'Mute'}
                    >
                      {callMuted ? <MicOff className="h-5 w-5 text-[#F87171]" /> : <Mic className="h-5 w-5" />}
                    </button>
                    <button
                      type="button"
                      onClick={() => endLiveCall(true)}
                      className="flex h-15 w-15 items-center justify-center rounded-full bg-[#DC2626] text-white shadow-lg transition hover:scale-105 cursor-pointer"
                      aria-label="End Call"
                    >
                      <PhoneOff className="h-6 w-6" />
                    </button>
                  </>
                )}
              </div>
            </div>
          </div>
        )}
      </div>
    </div>
  )
}
