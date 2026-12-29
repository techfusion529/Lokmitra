# LokMitra 🇮🇳

> **Speak in your language. Know what you qualify for. Apply with confidence.**

LokMitra is a multilingual **Android (Jetpack Compose) + Web (React/Vite) + FastAPI** citizen-welfare companion powered end-to-end by **all 11 Sarvam AI products**. It helps citizens across **all 28 States and 8 Union Territories of India (36/36)** discover **73 verified government welfare schemes**, verify documents via **Sandbox DigiLocker** or **Document AI OCR**, run **deterministic eligibility checks**, converse naturally with **Saarthi** (live voice & A2UI chat), and listen to localized scheme audio explainers in **23 Indian languages**.

---

## Live Deployments

| Surface | URL |
|---|---|
| **Web App (Firebase Hosting)** | https://lokmitra-app-20261221.web.app |
| **Backend API (GCP Cloud Run)** | https://lokmitra-api-626000916054.asia-south1.run.app |
| **Health Check** | `GET /health` |
| **Scheme Catalog (Live)** | [`GET /api/v1/schemes`](docs/API_CONTRACTS.md#schemes--content-studio-explainers-apiv1schemes) (`73` schemes, `36/36` States & UTs) |

---

## 11 / 11 Sarvam AI Products Used

| # | Sarvam Product | Model / API | Where It Powers LokMitra |
|---|---|---|---|
| 1 | **Sarvam 105B** | `sarvam-105b-conversations` | Discovery-first conversational brain for **Saarthi** chat & live calls (`chat.py`) |
| 2 | **Token Factory** | `POST /v2/chat/completions` (`stream=True`) | Real-time SSE token streaming into Android & Web chat with Markdown + A2UI |
| 3 | **Sarvam Prism** | `sarvam-prism` | Intent classification & confidence badges on every Saarthi turn |
| 4 | **Saaras** | `saaras:v4` (`WS /api/v1/voice/stt/ws` & `/stt`) | Real-time streaming speech-to-text with live captions & auto language detection |
| 5 | **Bulbul** | `bulbul:v3` | Low-latency clause-by-clause streaming voice replies & fallback scheme explainers |
| 6 | **Dictate** | `POST /v2/dictate` (`dictate-v1-2026-11-11`) | Domain-vocabulary smart dictation in Discover Search, Edit Profile & Saarthi chat mic |
| 7 | **Mayura / Sarvam Translate** | `mayura:v1`, `sarvam-translate:v1` | UI i18n, transliteration (names/locations), and one-time static scheme bundles |
| 8 | **Document AI** | `sarvam-vision` (`/document-intelligence/extract`) | OCR extraction for uploaded PDFs/photos (income, caste, marksheet, PAN, DL) |
| 9 | **Voice Agents** | **Saarthi** (`Chat` + `Live Call` modes) | Real-time bidirectional voice calls with interruption, speaker/earpiece routing & session history |
| 10 | **Content Studio** | Dubbing API (`/dubbing/jobs`) + Scheme Explainers | Audio brief player (`1×/1.25×` + synced `.SRT` captions) in Scheme Details & batch demo dubbing CLI |
| 11 | **Cowork (Indus Cowork)** | Custom API + Knowledge Base | Read-only, zero-PII [**Metrics Reporter**](docs/COWORK_METRICS_REPORTER.md) (`/api/v1/cowork/*`) for live ops reports & pitch decks |

---

## Pan-India Coverage

- **73 Verified Schemes** (`27 Central` + `46 State/UT`) across **all 28 States & 8 Union Territories (`36/36`)**
- **6 Categories:** `WOMEN_AND_CHILD` (18) · `EDUCATION` (16) · `SOCIAL_SECURITY` (16) · `HEALTHCARE` (10) · `AGRICULTURE` (8) · `HOUSING` (5)
- **23 Supported Languages:** English + all **22 Scheduled Indian Languages**
- **Credit-Saving Static Bundles:** All **10 core Indian languages** (`hi`, `bn`, `gu`, `kn`, `ml`, `mr`, `od`, `pa`, `ta`, `te`) + **4 extended** (`as`, `mai`, `sat`, `sd`) are **pre-translated as static JSON** under `backend/app/static/scheme_translations/` — served in ~120–200 ms with **zero runtime Sarvam API charges** (see [4-layer caching architecture](docs/ARCHITECTURE.md#4-credit-saving-translation--pre-translation-strategy)). (`brx`, `mni` partial; remaining extended fall back cleanly to cached DB translation.)

---

## Key Features

- **Saarthi Voice & Chat Assistant:** Twin modes — **Chat** (Markdown + A2UI KPI cards/tables/portal chips/suggestions + Copy/Listen/Retry + persisted session history) and **Live Call** (real-time streaming STT captions, clause-by-clause TTS playback, interruption, ambient bottom-to-top glow, speaker/earpiece toggle).
- **Hybrid Document Vault:** Official **Sandbox DigiLocker** retrieval (Aadhaar XML `<Pht>` photo extraction, Father's Name, DOB, domicile auto-sync) + **19-type manual upload** with **Sarvam Document AI OCR**, collapsible cards, and email OTP vault lock on Web.
- **Deterministic Eligibility & Readiness Engine:** Strict separation of `verified` vs `manual_review` vs `needs_correction`; missing documents never falsely mark a citizen ineligible; OCR alone never proves authenticity.
- **Applications Vault:** Persistent `benefit_applications` CRUD with unique `(user_id, scheme_id)` resume-never-duplicate guarantees.
- **Indian Tricolor Liquid-Glass Design System:** Light & Dark themes across Android (Compose Material 3) and Web (React + Tailwind v4), floating frosted navigation, shimmer blur-loading during translation.
- **Profile Photo Upload:** Custom `256×256` JPEG avatar upload/removal persisted to Cloud SQL without being overwritten by Aadhaar sync.

---

## Repository Structure

```text
lokmitra-sarvam/
├── app/                      # Android app (Kotlin, Jetpack Compose, Hilt, Retrofit, Material 3)
├── backend/                  # FastAPI backend (SQLAlchemy, Alembic, Sarvam AI & Sandbox DigiLocker)
│   ├── alembic/versions/     # Sequential migrations (0001 -> 0006)
│   ├── app/api/routes/       # auth, schemes, documents, applications, voice_sarvam, i18n_sarvam, vault_auth, cowork
│   ├── app/integrations/     # sarvam/ (client, chat, stt, tts, dictate, translate, vision, prism, dubbing) & sandbox_digilocker/
│   ├── app/services/         # scheme_catalog (73 schemes), eligibility_service, document_*, sarvam_service, profile_service
│   ├── app/static/           # Pre-translated scheme JSON bundles + Content Studio explainers dir
│   ├── scripts/              # pretranslate_schemes.py & dub_scheme_explainers.py CLIs
│   └── tests/                # 52 pytest unit & integration tests
├── web/                      # React 19 + TypeScript + Vite + Tailwind v4 web app (Firebase Hosting)
├── docs/                     # Architecture, API contracts, setup & Cowork integration guides
└── .github/workflows/        # CI & CD (Cloud Run, Firebase Hosting, Android APK)
```

---

## Quick Start

See the full step-by-step instructions in [docs/SETUP_GUIDE.md](docs/SETUP_GUIDE.md).

```powershell
# 1. Backend
cd backend
copy .env.example .env       # add SARVAM_API_KEY (optional for unit tests)
pip install -r requirements.txt
alembic upgrade head
python -m pytest -q          # 52 passed
uvicorn app.main:app --reload

# 2. Web
cd web
npm install
npm run dev                  # or npm run build

# 3. Android
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
```

---

## Documentation Index

- **[docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)** — System topology, Mermaid data flows, database schema & security design
- **[docs/API_CONTRACTS.md](docs/API_CONTRACTS.md)** — Complete REST & WebSocket API reference (`/api/v1/*`)
- **[docs/SETUP_GUIDE.md](docs/SETUP_GUIDE.md)** — Local dev, Cloud Run, Firebase Hosting, Secret Manager & CI/CD setup
- **[docs/COWORK_METRICS_REPORTER.md](docs/COWORK_METRICS_REPORTER.md)** — Sarvam Cowork Custom API, Knowledge Base & report/deck prompts

---

## Security & Privacy Notes

See [Security Model](docs/ARCHITECTURE.md#7-security-model) for full details.

- **Zero secrets in Git:** API keys, SMTP passwords, and DB credentials live strictly in GCP Secret Manager (prod) or gitignored `.env` (local).
- **PII protection:** Sensitive fields (Aadhaar digits, bearer tokens) are masked before logging; `/api/v1/cowork/*` returns strictly anonymized aggregate counts and fails closed (`503`) if `COWORK_API_KEY` is unset.
- **Safety:** LokMitra never guarantees government approval; eligibility reports clearly explain criteria and missing evidence.
