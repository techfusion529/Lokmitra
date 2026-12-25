# LokMitra

> **Speak in your language. Know what you qualify for. Apply with confidence.**

![Status](https://img.shields.io/badge/Status-Planning%20%26%20Architecture-blue)
![Hackathon](https://img.shields.io/badge/Sarvam%20AI-Year--End%20Hackathon-orange)

**LokMitra** is a planned multilingual, voice-first Android government benefits assistant for Indian citizens—designed to run on **Sarvam AI** for the **[Sarvam AI Year-End Hackathon](https://www.sarvam.ai/year-end-hackathon#leaderboard)** (`#SarvamYearEndHackathon`).

> **Project Status:** Planning & Architecture phase. No implementation code is committed yet—this README outlines the vision, product design, Sarvam AI stack, and system architecture.

---

## The Problem

Millions of eligible Indian citizens miss out on Central and State welfare schemes because:
- Official scheme guidelines are scattered across portals, written in dense bureaucratic language, and often available only in English.
- Eligibility rules and required documents vary by state, district, and category.
- Citizens rarely get a clear, honest answer to *"Am I eligible—and if not, exactly why?"*

## The Vision

LokMitra will let citizens simply **speak naturally in their own language**, discover schemes relevant to them, understand transparent criterion-by-criterion eligibility, verify documents via **DigiLocker** or **manual upload**, and prepare applications with confidence.

The core design principle: **Sarvam AI handles perception, language, and conversation—while deterministic rules handle eligibility and verification**, so welfare decisions are never hallucinated.

---

## Powered by Sarvam AI

All Sarvam AI models will be orchestrated securely through a backend service so API credentials never ship inside the mobile app:

| Sarvam Product | Planned Role in LokMitra |
|---|---|
| **Saaras** (`saaras:v3` / `v4`) | Multilingual & code-mixed Speech-to-Text across 22 Indian languages + English (including Hinglish, Tanglish, etc.) |
| **Bulbul** (`bulbul:v3` / `v4-flash`) | Natural, expressive Indic Text-to-Speech with low-latency playback and real-time interruption (barge-in) |
| **Sarvam-105B Conversations** | Grounded multi-turn voice assistant that explains scheme rules, missing documents, and next steps |
| **Mayura** (`mayura:v1`) | Conversational code-mix translation and Indic-to-Latin name transliteration (e.g., matching regional-script DigiLocker names with Latin profile names) |
| **Sarvam Translate** (`sarvam-translate:v1`) | Cached official translation of scheme titles, benefits, eligibility rules, and application steps across all 22 scheduled Indian languages + English |
| **Sarvam Vision / Doc AI** | Layout-aware OCR and field extraction across 23 languages for scanned PDFs, images, and government certificates |

---

## Planned Language Support (22 Scheduled Languages + English)

### Core Languages (Mayura + Full Voice & Document Stack)

| Language | Native Script | Sarvam Code |
|---|---|---|
| English | English | `en-IN` |
| Hindi | हिन्दी | `hi-IN` |
| Bengali | বাংলা | `bn-IN` |
| Gujarati | ગુજરાતી | `gu-IN` |
| Kannada | ಕನ್ನಡ | `kn-IN` |
| Malayalam | മലയാളം | `ml-IN` |
| Marathi | मराठी | `mr-IN` |
| Odia | ଓଡ଼ିଆ | `od-IN` / `or-IN` |
| Punjabi | ਪੰਜਾਬੀ | `pa-IN` |
| Tamil | தமிழ் | `ta-IN` |
| Telugu | తెలుగు | `te-IN` |

### Extended Scheduled Languages (Sarvam Translate, Saaras & Sarvam Vision)

| Language | Native Script | Sarvam Code |
|---|---|---|
| Assamese | অসমীয়া | `as-IN` |
| Bodo | बड़ो | `brx-IN` |
| Dogri | डोगरी | `doi-IN` |
| Konkani | कोंकणी | `kok-IN` |
| Kashmiri | कॉशुर / کٲشُر | `ks-IN` |
| Maithili | मैथिली | `mai-IN` |
| Manipuri (Meiteilon) | ꯃꯩꯇꯩꯂꯣꯟ | `mni-IN` |
| Nepali | नेपाली | `ne-IN` |
| Sanskrit | संस्कृतम् | `sa-IN` |
| Santali | ᱥᱟᱱᱛᱟᱲᱤ | `sat-IN` |
| Sindhi | سنڌي / सिन्धी | `sd-IN` |
| Urdu | اردو | `ur-IN` |

---

## Planned Features

- **Voice-First Assistant** — Natural spoken interface with an animated central orb (Listening, Thinking, Speaking), live transcript, language switcher, text fallback, and hands-free interruption (barge-in).
- **Streamlined Onboarding** — Sign in with Google, optional one-time DigiLocker verification, automatic name and location prefill from verified KYC, and instant access for returning users.
- **Scheme Discovery & Details** — Browse Central and State welfare schemes filtered by state, district, category, and keyword, clearly separating official scheme facts from AI explanations.
- **Transparent Eligibility Assessment** — Criterion-by-criterion results (`SATISFIED`, `NOT_SATISFIED`, `NEEDS_VERIFICATION`, `NOT_APPLICABLE`). Missing information will never be treated as automatic rejection.
- **Hybrid Document Verification**
  - **DigiLocker** for supported government-issued identity documents (`Aadhaar`, `PAN`, `Driving Licence`).
  - **Manual Upload** (`PDF`, `JPG`, `JPEG`, `PNG`) for certificates unavailable via DigiLocker (Income, Caste, Domicile, Marksheet, Bank Proof, Land Record, etc.).
  - **Unified Verification Pipeline** separating extraction from authenticity (`verified`, `manual_review`, `needs_correction`).
- **Application Readiness & Tracking** — Scheme-level document readiness checks kept distinct from eligibility, plus resume-anytime journey tracking.
- **Accessible Design** — Native Material 3 experience with Light and Dark themes.

---

## Planned Architecture

```mermaid
flowchart LR
    subgraph Android["Android App (Kotlin · Compose)"]
        UI["Onboarding · Home · Voice Orb\nDiscover · Documents · Applications · Profile"]
    end

    subgraph Backend["FastAPI Backend (Python)"]
        API["REST API"]
        Sarvam["Sarvam AI Layer\nSaaras · Bulbul · 105B · Mayura\nTranslate · Vision"]
        DigiLocker["DigiLocker Integration"]
        Engine["Deterministic Eligibility &\nDocument Verification Engine"]
        DB["Database & Translation Cache"]
    end

    subgraph External["External Services"]
        SarvamCloud["Sarvam AI Cloud"]
        DLCloud["DigiLocker Ecosystem"]
        Auth["Firebase Auth & Cloud Sync"]
    end

    UI <--> Auth
    UI <--> API
    API --> Sarvam --> SarvamCloud
    API --> DigiLocker --> DLCloud
    API --> Engine --> DB
```

---

## Planned Tech Stack

- **Mobile:** Kotlin, Jetpack Compose, Material 3, Navigation Compose, MVVM, Coroutines & `StateFlow`, Hilt, Retrofit, DataStore, Firebase Auth & Firestore
- **Backend:** Python, FastAPI, Pydantic, SQLAlchemy, PostgreSQL / SQLite
- **AI Stack:** Sarvam AI (`Saaras`, `Bulbul`, `Sarvam-105B Conversations`, `Mayura`, `Sarvam Translate`, `Sarvam Vision`)
- **Identity & Documents:** DigiLocker Hosted OAuth + Manual Document Upload

---

## Security & Privacy Principles

- **Server-side secrets only** — No API keys or credentials inside the Android application.
- **Data minimization** — Voice context will include only non-sensitive details (first name, state/district, optional age band, verified document types). Full Aadhaar numbers, OTPs, and portal passwords will never be requested or stored.
- **Honest verification** — OCR extraction alone will never be treated as proof of authenticity; unverified uploads route to manual review.
- **Consent first** — Explicit citizen consent before microphone access, DigiLocker linking, or document processing.

> **Disclaimer:** LokMitra is designed to provide transparent eligibility assessments based on official scheme rules and user-provided evidence. It is **not** an official government portal, and assessments do not constitute government approval.
