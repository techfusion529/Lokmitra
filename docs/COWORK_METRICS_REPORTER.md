# Sarvam Cowork (Indus Cowork) — LokMitra Metrics Reporter

LokMitra connects directly to **Sarvam Cowork** as a read-only, zero-PII **Custom API** + **Knowledge Base**, allowing teams and judges to auto-generate weekly metrics reports, scheme freshness checks, and hackathon pitch decks grounded in live Cloud Run data.

---

## 1. Security & Privacy
- All endpoints under `/api/v1/cowork/*` require `X-Api-Key: <COWORK_API_KEY>` (constant-time `hmac.compare_digest` check).
- When `COWORK_API_KEY` is unset, endpoints **fail closed** with HTTP `503`.
- Responses contain **strictly anonymized aggregate counts** — never user IDs, names, emails, Aadhaar numbers, photos, or raw documents.

---

## 2. Custom API Setup in Sarvam Cowork
1. In **Sarvam Cowork** → **Settings / Tools** → **Add Custom API**:
   - **Name:** `LokMitra Metrics API`
   - **Host:** `lokmitra-api-626000916054.asia-south1.run.app`
   - **Auth Type:** `headers`
   - **Header:** `X-Api-Key` = *(value stored in GCP Secret Manager `COWORK_API_KEY`)*
2. Available read-only endpoints:
   - `GET /api/v1/cowork/metrics/summary` — Catalog coverage (`73` schemes, `36/36` States & UTs, static translation bundle coverage), citizen/application/document/conversation counts, and per-product Sarvam AI call count + average latency.
   - `GET /api/v1/cowork/schemes/stale?days=30` — Lists schemes whose `last_verified_date` needs review against official `.gov.in` portals.
   - `GET /api/v1/cowork/export/knowledge-base` — Exports a clean Markdown snapshot of all 73 verified schemes for uploading into **Cowork's Knowledge Base**.

---

## 3. Knowledge Base Setup
1. Download the live snapshot:
   ```powershell
   curl -H "X-Api-Key: <COWORK_API_KEY>" https://lokmitra-api-626000916054.asia-south1.run.app/api/v1/cowork/export/knowledge-base -o lokmitra_schemes_kb.md
   ```
2. Upload `lokmitra_schemes_kb.md` (and `README.md`) to a **Cowork Knowledge Base** named `LokMitra Catalog`.

---

## 4. Ready-to-Use Prompts inside Cowork

### Weekly Metrics & Telemetry Report
> Using the **LokMitra Metrics API** (`GET /api/v1/cowork/metrics/summary`), produce a concise weekly executive report covering:
> 1. Catalog coverage (Central vs State/UT, States/UTs covered, pre-translated static languages vs remaining).
> 2. Citizen adoption & application funnel (`draft`, `submitted`, top schemes).
> 3. Document verification mix (`digilocker` vs `manual_upload`, status breakdown).
> 4. Sarvam AI product health (call volume, error rate, and average latency per product).
> 5. Flag any schemes returned by `GET /api/v1/cowork/schemes/stale?days=60`.

### Hackathon Pitch Deck Generator
> Combine live numbers from **LokMitra Metrics API** (`GET /api/v1/cowork/metrics/summary`) with cited scheme examples from the **LokMitra Catalog** Knowledge Base to generate an 8-slide hackathon pitch deck showcasing how LokMitra uses **all 11 Sarvam AI products** to help Indian citizens discover schemes, verify documents, and apply in 23 languages.
