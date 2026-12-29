# LokMitra API Contracts

**Production Base URL:** `https://lokmitra-api-626000916054.asia-south1.run.app`  
**Interactive OpenAPI Docs:** `GET /docs`

## Authentication Modes

| Auth Type | Header | Used By |
|---|---|---|
| **Public** | None | Health, scheme catalog/details, Sarvam status/languages, translation helpers |
| **User (Firebase / Dev)** | `Authorization: Bearer <firebase_id_token>` *(or `X-User-Id` when `AUTH_MODE=dev_header`)* | Profile, Vault, Documents, Applications, Saarthi Voice/Chat, Scheme Explainers |
| **Cowork Custom API** | `X-Api-Key: <COWORK_API_KEY>` | `/api/v1/cowork/*` (fails closed with `503` if unset) |
| **DigiLocker Webhook** | HMAC signature header | `/api/v1/documents/digilocker/webhook` |

## Standard Error Envelope

FastAPI returns JSON errors with `detail` (string or structured object):

```json
{
  "detail": {
    "error_code": "AUDIO_TOO_LARGE",
    "message": "Audio exceeds 10 MB."
  }
}
```

---

## System

| Method | Path | Auth | Description |
|---|---|---|---|
| `GET` | `/health` | Public | Returns `{"status": "ok", "service": "LokMitra API"}` |

## Auth & Profile (`/api/v1/users`)

| Method | Path | Auth | Description |
|---|---|---|---|
| `GET` | `/api/v1/users/me` | User | Verifies active token and returns `user_id`, `profile_name`, `auth_mode` |
| `GET` | `/api/v1/users/profile` | User | Hydrates profile (auto-syncs empty fields from verified Aadhaar XML) |
| `PUT` | `/api/v1/users/profile` | User | Updates `full_name`, `date_of_birth`, `gender`, `father_name`, `domicile_state`, `district`, `employment_status`, `photo_data_url` (JPEG/PNG/WebP ≤ 450 KB; `""` clears), `onboarding_completed` |

## Schemes & Content Studio Explainers (`/api/v1/schemes`)

| Method | Path | Auth | Query / Notes |
|---|---|---|---|
| `GET` | `/api/v1/schemes` | Public | `?state=&district=&language=en` — returns Central + matching State/UT schemes (`73` total, `36/36` States & UTs). Served from static JSON bundles for 14 languages. |
| `GET` | `/api/v1/schemes/{scheme_id}` | Public | `?district=&language=en` — full detail, eligibility rules, docs & `official_source_url` |
| `GET` | `/api/v1/schemes/{scheme_id}/explainer` | User | `?language=en` — pre-dubbed Content Studio audio + SRT cues, or LRU-cached live `bulbul:v3` fallback |
| `GET` | `/api/v1/schemes/{scheme_id}/document-checklist` | User | Required vs optional documents mapped to user's collected docs |
| `GET` | `/api/v1/schemes/{scheme_id}/document-readiness` | User | Readiness count separating `verified` vs `manual_review` vs `missing` |
| `GET` | `/api/v1/schemes/{scheme_id}/eligibility-report` | User | Deterministic criterion-by-criterion evaluation (`eligible`, `ineligible`, `insufficient_evidence`, `manual_review_required`) |

## Hybrid Document Vault (`/api/v1/documents`)

| Method | Path | Auth | Description |
|---|---|---|---|
| `POST` | `/api/v1/documents/digilocker/session` | User | Creates Sandbox DigiLocker SDK session |
| `GET` | `/api/v1/documents/digilocker/session/latest` | User | Returns user's most recent DigiLocker session |
| `GET` | `/api/v1/documents/digilocker/session/{session_id}` | User | Polls DigiLocker session status |
| `POST` | `/api/v1/documents/digilocker/webhook` | Webhook HMAC | Receives idempotent Sandbox DigiLocker callbacks |
| `POST` | `/api/v1/documents/digilocker/session/{session_id}/retrieve` | User | Fetches consented issued docs (Aadhaar, PAN, DL) and syncs profile |
| `POST` | `/api/v1/documents/upload` | User | Multipart upload (`document_type`, `file`) → magic-byte check + Sarvam Vision OCR |
| `POST` | `/api/v1/documents/{document_id}/reupload` | User | Replaces an existing manual upload and re-runs verification |
| `GET` | `/api/v1/documents` | User | Lists user's active collected documents |
| `GET` | `/api/v1/documents/{document_id}` | User | Fetches single document metadata & extracted fields |
| `DELETE` | `/api/v1/documents/{document_id}` | User | Soft-deletes user's document |

## Web Vault Email OTP (`/api/v1/vault`)

| Method | Path | Auth | Description |
|---|---|---|---|
| `GET` | `/api/v1/vault/status` | User | Checks whether Email OTP is configured and vault session state |
| `POST` | `/api/v1/vault/otp/send` | User | Sends time-limited OTP via SMTP with resend cooldown |
| `POST` | `/api/v1/vault/otp/verify` | User | Verifies OTP (max attempts enforced) and unlocks Web Docs Vault |

## Benefit Applications (`/api/v1/applications`)

| Method | Path | Auth | Description |
|---|---|---|---|
| `GET` | `/api/v1/applications` | User | Lists user's applications enriched with live readiness counts |
| `POST` | `/api/v1/applications` | User | Starts or **resumes** existing `(user_id, scheme_id)` application (never duplicates) |
| `GET` | `/api/v1/applications/{application_id}` | User | Fetches single application (`403`/`404` ownership enforced) |
| `PATCH` | `/api/v1/applications/{application_id}` | User | Updates status (`draft`, `in_progress`, `submitted`, `withdrawn`), reference number, or notes |
| `DELETE` | `/api/v1/applications/{application_id}` | User | Deletes a draft/owned application (`204 No Content`) |

## Sarvam i18n & Transliteration

| Method | Path | Auth | Description |
|---|---|---|---|
| `GET` | `/api/v1/sarvam/status` | Public | Lists configured Sarvam products & models |
| `GET` | `/api/v1/sarvam/languages` | Public | Returns canonical registry of all 23 supported languages |
| `POST` | `/api/v1/translate` | Public | Cached translation via `mayura:v1` / `sarvam-translate:v1` |
| `POST` | `/api/v1/i18n/ui` | Public | Batched L1+L2 cached UI label translation with placeholder safety |
| `POST` | `/api/v1/transliterate/text` | Public | Proper-noun transliteration with Unicode script validation |

## Saarthi Voice, Dictate & Chat (`/api/v1/voice`)

| Method | Path | Auth | Description |
|---|---|---|---|
| `GET` | `/api/v1/voice/sessions` | User | Lists user's saved chat sessions (latest 50) |
| `POST` | `/api/v1/voice/sessions` | User | Creates a new chat session |
| `GET` | `/api/v1/voice/sessions/{session_id}` | User | Fetches session messages, A2UI & Prism metadata |
| `DELETE` | `/api/v1/voice/sessions/{session_id}` | User | Deletes user's chat session |
| `WS` | `/api/v1/voice/stt/ws` | Token query | Realtime streaming `saaras:v4` speech-to-text (16 kHz PCM16) |
| `POST` | `/api/v1/voice/stt` | User | Single-turn multipart STT (`saaras:v4`) |
| `POST` | `/api/v1/voice/dictate` | User | Smart dictation (`dictate-v1-2026-11-11`) with context presets (`search`, `chat`, `profile_name`, `notes`) |
| `POST` | `/api/v1/voice/tts` | User | Speech synthesis via `bulbul:v3` |
| `POST` | `/api/v1/voice/prism` | User | Intent classification via `sarvam-prism` |
| `POST` | `/api/v1/voice/turn` | User | Non-streaming fallback conversational turn |
| `POST` | `/api/v1/voice/turn/stream` | User | SSE stream: `prism` → `a2ui` → `meta` → `token` deltas → `audio_chunk` (call mode) → `done` |

## Sarvam Cowork Metrics Reporter (`/api/v1/cowork`)

| Method | Path | Auth | Description |
|---|---|---|---|
| `GET` | `/api/v1/cowork/metrics/summary` | `X-Api-Key` | Strictly anonymized catalog, adoption, doc-mix, chat & Sarvam latency aggregates |
| `GET` | `/api/v1/cowork/schemes/stale` | `X-Api-Key` | `?days=30` — lists schemes needing `.gov.in` freshness verification |
| `GET` | `/api/v1/cowork/export/knowledge-base` | `X-Api-Key` | Clean `text/markdown` export of all 73 verified schemes for Cowork Knowledge Base |
