# LokMitra System Architecture

## 1. High-Level Topology

```mermaid
flowchart LR
    subgraph Clients["Citizen Clients"]
        AND["Android App\n(Compose + Hilt)"]
        WEB["Web App\n(React + Vite)\nFirebase Hosting"]
    end

    subgraph GCP["Google Cloud Platform (asia-south1)"]
        API["FastAPI Backend\nCloud Run (lokmitra-api)"]
        DB[("Cloud SQL\nPostgreSQL 16")]
        GCS[("Cloud Storage\nUploads Bucket")]
        SM["Secret Manager\n(keys & DB URL)"]
    end

    subgraph External["External Services"]
        FB["Firebase Auth\n(Google Sign-In)"]
        SAR["Sarvam AI Stack\n(11/11 Products)"]
        DL["Sandbox.co.in\nDigiLocker API"]
        SMTP["SMTP Relay\n(Web Vault OTP)"]
        CW["Sarvam Cowork\n(Custom API + KB)"]
    end

    AND -->|Firebase ID Token| API
    WEB -->|Firebase ID Token| API
    AND --> FB
    WEB --> FB
    API --> DB
    API --> GCS
    API -.->|env secrets| SM
    API --> SAR
    API --> DL
    API --> SMTP
    CW -->|X-Api-Key| API
```

---

## 2. Saarthi Real-Time Voice & A2UI Chat Flow

```mermaid
sequenceDiagram
    actor Citizen
    participant App as Android / Web Client
    participant API as FastAPI (/api/v1/voice)
    participant Prism as Sarvam Prism
    participant STT as Saaras v4 (WS)
    participant LLM as Sarvam 105B (SSE)
    participant TTS as Bulbul v3
    participant DB as Cloud SQL

    alt Live Call Mode
        Citizen->>App: Speaks naturally (any Indic lang)
        App->>API: WS /stt/ws (16kHz PCM16 frames)
        API->>STT: Real-time transcription + lang detect
        STT-->>App: Partial & final captions
    else Chat Mode
        Citizen->>App: Types or taps Dictate Mic (/dictate)
    end

    App->>API: POST /turn/stream
    API->>Prism: Classify intent & confidence
    Prism-->>App: event: prism
    API->>API: Build A2UI surface (KPIs, table, links, chips)
    API-->>App: event: a2ui
    API->>LLM: stream_reply (POST /v2/chat/completions)
    loop Token by token
        LLM-->>App: event: token (delta)
        opt Live Call mode clause break
            API->>TTS: Synthesize clause
            TTS-->>App: event: audio_chunk (word-synced captions)
        end
    end
    API->>DB: Persist ChatSession & ChatMessage
    API-->>App: event: done (session_id, model)
```

---

## 3. Hybrid Document Verification & Deterministic Eligibility

```mermaid
flowchart TD
    A["Citizen selects Scheme (73 available)"] --> B["GET /schemes/{id}/document-checklist"]
    B --> C{"Source?"}
    C -->|DigiLocker| D["Sandbox DigiLocker OAuth + Retrieve\n(Aadhaar XML, PAN, DL)"]
    C -->|Manual Upload| E["POST /documents/upload\n(PDF / JPEG / PNG / WebP)"]
    D --> F["Authenticity Verified\n(auto-extracts DOB, Father's Name, Photo)"]
    E --> G["Sarvam Document AI OCR\n(sarvam-vision)"]
    G --> H{"Validation checks"}
    H -->|Expired / Name mismatch| I["needs_correction\n(exact reason shown)"]
    H -->|Readable & consistent| J["manual_review\n(never auto-marked verified)"]
    F --> K["Deterministic Eligibility Engine\n(eq / lte / gte / exists)"]
    I --> K
    J --> K
    K --> L["Criterion-by-Criterion Report\n(missing != ineligible)"]
```

---

## 4. Credit-Saving Translation & Pre-Translation Strategy

LokMitra minimizes Sarvam API spend with a **4-layer resolution pipeline**:

1. **Layer 0 — Static JSON Bundles (`backend/app/static/scheme_translations/{iso}.json`):**
   - Generated once via `backend/scripts/pretranslate_schemes.py` (deduplicated, `\n|||\n`-batched).
   - **14 complete languages** (`hi`, `bn`, `gu`, `kn`, `ml`, `mr`, `od`, `pa`, `ta`, `te`, `as`, `mai`, `sat`, `sd`) serve **0 ms / 0 API cost**.
2. **Layer 1 — In-Memory L1 Cache:** Hot UI strings, scheme explainers (LRU 40), and canonical brand overrides (e.g., Tamil `சாரதி`).
3. **Layer 2 — Cloud SQL L2 Cache:** `scheme_translations`, `ui_string_translations`, and SHA-256-hashed `transliteration_cache`.
4. **Layer 3 — Live Sarvam API Fallback:** `mayura:v1` (core languages) and `sarvam-translate:v1` (all 22 scheduled languages) invoked only on cache misses.

---

## 5. Content Studio & Cowork Architecture

- **Content Studio Explainers (`GET /api/v1/schemes/{id}/explainer`):**
  - Checks `app/static/explainers/{scheme_id}/{lang}.{mp3|wav,srt}` for pre-dubbed **Content Studio** clips first.
  - Falls back to **LRU-cached live `bulbul:v3`** for all 73 schemes × 23 languages.
  - Companion CLI `backend/scripts/dub_scheme_explainers.py` calls `/dubbing/jobs` (`editor_flow=False`) to batch-dub audio/video into up to 12 languages.
- **Cowork Metrics Reporter (`/api/v1/cowork/*`):**
  - Read-only, strictly anonymized aggregate counts (`metrics/summary`), freshness checks (`schemes/stale`), and Markdown KB export (`export/knowledge-base`) secured by constant-time `X-Api-Key` (`COWORK_API_KEY`).

---

## 6. Database Schema & Alembic Migrations

Sequential migrations in `backend/alembic/versions/`:

| Revision | Tables Added / Modified |
|---|---|
| `0001_sarvam_cache` | `scheme_translations`, `transliteration_cache`, `sarvam_usage_log`, `ui_string_translations` |
| `0002_hybrid_documents` | `digilocker_sessions`, `document_consents`, `user_documents` |
| `0003_citizen_profiles` | `citizen_profiles` |
| `0004_vault_otp_challenges` | `vault_otp_challenges` |
| `0005_chat_sessions_and_photo` | `chat_sessions`, `chat_messages`, `citizen_profiles.photo_data_url` |
| `0006_benefit_applications` | `benefit_applications` (unique `(user_id, scheme_id)`) |

---

## 7. Security Model

- **Authentication:** Firebase ID tokens (`AUTH_MODE=firebase` in prod) verified via Firebase Admin SDK; `AUTH_MODE=dev_header` (`X-User-Id`) strictly for local tests.
- **Cowork Isolation:** Separate `X-Api-Key` checked via `hmac.compare_digest`; fails closed (`503`) if unconfigured.
- **Web Vault Lock:** Short-lived SMTP Email OTP challenge (`vault_otp_challenges`) granting a scoped vault unlock token.
- **Data Minimization:** Aadhaar numbers and bearer tokens are masked prior to logging; Saarthi receives minimal citizen context (first name, state, district, age band, verified doc type names only).
- **Safe Markdown & XSS Protection:** Custom zero-dependency Markdown renderer (`MarkdownText.tsx`) allows only `http://` / `https://` links without `dangerouslySetInnerHTML`.
