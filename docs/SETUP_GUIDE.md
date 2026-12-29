# LokMitra Setup & Deployment Guide

## Prerequisites
- **Python** 3.12+ (for `backend/`)
- **Node.js** 20+ (for `web/`)
- **Android Studio** with bundled JBR (for `app/`)
- **Google Cloud CLI (`gcloud`)** & **Firebase CLI** *(only for deployment)*
- **Sarvam AI API key** (`SARVAM_API_KEY`) — optional for running mocked unit tests

---

## 1. Local Backend Setup (`backend/`)

```powershell
cd backend
copy .env.example .env
# Edit .env: add SARVAM_API_KEY (leave AUTH_MODE=dev_header for local dev)

pip install -r requirements.txt
alembic upgrade head
python -m pytest -q          # 52 passed (zero live Sarvam credit spend)
uvicorn app.main:app --reload --port 8000
```

- Health check: `http://localhost:8000/health`
- Interactive OpenAPI docs: `http://localhost:8000/docs`

### Optional One-Time Scripts
- **Pre-translate scheme catalog** (resumable, stops cleanly on HTTP `402`):
  ```powershell
  python scripts/pretranslate_schemes.py --langs hi,bn,ta,te
  ```
- **Batch-dub audio explainers or demo video via Content Studio Dubbing API**:
  ```powershell
  python scripts/dub_scheme_explainers.py --input brief_en.wav --name "PM-KISAN" `
    --targets hi-IN,bn-IN,ta-IN,te-IN --types audio,srt --out app/static/explainers/pm-kisan
  ```

---

## 2. Local Web Setup (`web/`)

```powershell
cd web
npm install
# Optional web/.env.local to override API base URL:
# VITE_API_BASE_URL=http://localhost:8000

npm run dev        # local dev server
npm run build      # TypeScript check + production bundle in web/dist/
```

---

## 3. Android Setup (`app/`)

1. Open the repository root in **Android Studio** (Gradle sync runs automatically).
2. Place your Firebase `app/google-services.json` if configuring your own Firebase project.
3. Build, test, and install from CLI:
   ```powershell
   $env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
   .\gradlew.bat :app:testDebugUnitTest :app:assembleDebug --no-daemon
   .\gradlew.bat :app:installDebug --no-daemon   # with device connected
   ```

---

## 4. Production Deployment (GCP Cloud Run + Firebase Hosting)

### Backend → Cloud Run (`lokmitra-api`)
Store secrets in **GCP Secret Manager** (`DATABASE_URL`, `SARVAM_API_KEY`, `SANDBOX_API_KEY`, `SANDBOX_API_SECRET`, `SANDBOX_WEBHOOK_SECRET`, `SESSION_SIGNING_SECRET`, `SMTP_PASSWORD`, `COWORK_API_KEY`):

```powershell
gcloud run deploy lokmitra-api `
  --source backend `
  --project lokmitra-app-20261221 `
  --region asia-south1 `
  --quiet
```

To rotate `SARVAM_API_KEY`:
```powershell
gcloud secrets versions add SARVAM_API_KEY --data-file=key.txt --project lokmitra-app-20261221
gcloud run services update lokmitra-api --update-secrets="SARVAM_API_KEY=SARVAM_API_KEY:latest" `
  --project lokmitra-app-20261221 --region asia-south1
```

### Web → Firebase Hosting
```powershell
cd web; npm run build; cd ..
npx -y firebase-tools@latest deploy --only hosting --project lokmitra-app-20261221 --non-interactive
```

### GitHub Actions CI/CD
Workflows under `.github/workflows/` automatically validate and deploy on every merge into `dev` using repository secrets (`GCP_SA_KEY`, `FIREBASE_SERVICE_ACCOUNT`, `VITE_FIREBASE_*`).

---

## 5. Sarvam Cowork Metrics Reporter Setup
See [docs/COWORK_METRICS_REPORTER.md](COWORK_METRICS_REPORTER.md) for creating `COWORK_API_KEY`, configuring the Custom API header, downloading the 73-scheme Markdown Knowledge Base, and running weekly report / pitch-deck prompts.
