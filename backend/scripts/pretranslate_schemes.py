"""One-time batched pre-translation of all 73 schemes across all 22 Indian languages.

Writes deduplicated `{english_source: localized_text}` JSON bundles into:
    backend/app/static/scheme_translations/{iso_code}.json

Incremental & resumable: re-running only translates newly added/missing strings!
"""

from __future__ import annotations

import argparse
import asyncio
import json
from pathlib import Path
import sys

ROOT = Path(__file__).resolve().parents[1]
if str(ROOT) not in sys.path:
    sys.path.insert(0, str(ROOT))

from app.core.config import get_settings  # noqa: E402
from app.integrations.sarvam.client import SarvamClient  # noqa: E402
from app.integrations.sarvam.exceptions import SarvamCreditExhaustedError  # noqa: E402
from app.integrations.sarvam.languages import SARVAM_LANGUAGES  # noqa: E402
from app.integrations.sarvam.translate import SarvamTranslateService  # noqa: E402
from app.services.scheme_catalog import list_scheme_definitions  # noqa: E402

OUT_DIR = ROOT / "app" / "static" / "scheme_translations"
SEP = "\n|||\n"


def collect_unique_scheme_strings() -> list[str]:
    seen: dict[str, None] = {}
    for s in list_scheme_definitions():
        for val in (s.name, s.department, s.benefit_summary, s.eligibility_summary):
            if val and val.strip():
                seen[val.strip()] = None
        if s.state_name:
            seen[f"All districts in {s.state_name}"] = None
        for d in s.required_documents:
            if d and d.strip():
                seen[d.strip()] = None
        for r in s.rules:
            if r.requirement and r.requirement.strip():
                seen[r.requirement.strip()] = None
    # Also include the static district scope & scheme detail procedure lines
    for line in (
        "All India · Active in your district",
        "Review scheme document requirements and DigiLocker availability.",
        "Connect DigiLocker for supported IDs (Aadhaar, PAN, Driving Licence) or upload remaining certificates manually.",
        "Review unified verification status, readiness, and deterministic eligibility report.",
    ):
        seen[line] = None
    return list(seen.keys())


def chunk_strings(items: list[str], max_chars: int = 1350) -> list[list[str]]:
    chunks: list[list[str]] = []
    cur: list[str] = []
    cur_len = 0
    for txt in items:
        add = len(txt) + len(SEP)
        if cur and cur_len + add > max_chars:
            chunks.append(cur)
            cur = [txt]
            cur_len = len(txt)
        else:
            cur.append(txt)
            cur_len += add
    if cur:
        chunks.append(cur)
    return chunks


async def translate_language(
    iso: str,
    bcp47: str,
    all_strings: list[str],
    translator: SarvamTranslateService,
    sem: asyncio.Semaphore,
) -> tuple[str, int, int, int]:
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    out_file = OUT_DIR / f"{iso}.json"
    existing: dict[str, str] = {}
    if out_file.is_file():
        try:
            loaded = json.loads(out_file.read_text(encoding="utf-8"))
            if isinstance(loaded, dict):
                existing = {str(k): str(v) for k, v in loaded.items() if str(v).strip()}
        except ValueError:
            existing = {}

    missing = [s for s in all_strings if s not in existing]
    if not missing:
        return iso, len(existing), 0, 0

    chunks = chunk_strings(missing)
    translated_count = 0
    failed_count = 0

    async with sem:
        for ch in chunks:
            joined = SEP.join(ch)
            await asyncio.sleep(0.5)
            try:
                res = await translator.translate_official(
                    text=joined,
                    target_language_code=bcp47,
                    source_language_code="en-IN",
                )
                parts = [p.strip() for p in res.translated_text.split("|||")]
                if len(parts) == len(ch) and all(parts):
                    for src_s, tr_s in zip(ch, parts):
                        existing[src_s] = tr_s
                        translated_count += 1
                else:
                    # Safe per-item fallback if separator count drifted
                    for src_s in ch:
                        await asyncio.sleep(0.15)
                        try:
                            one = await translator.translate_official(
                                text=src_s,
                                target_language_code=bcp47,
                                source_language_code="en-IN",
                            )
                            if one.translated_text.strip():
                                existing[src_s] = one.translated_text.strip()
                                translated_count += 1
                            else:
                                failed_count += 1
                        except SarvamCreditExhaustedError:
                            if existing:
                                ordered = {k: existing[k] for k in sorted(existing.keys())}
                                out_file.write_text(json.dumps(ordered, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
                            raise
                        except Exception as exc:
                            print(f"    [{iso}] item err: {type(exc).__name__}", flush=True)
                            failed_count += 1
            except SarvamCreditExhaustedError:
                if existing:
                    ordered = {k: existing[k] for k in sorted(existing.keys())}
                    out_file.write_text(json.dumps(ordered, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
                raise
            except Exception as exc:
                print(f"    [{iso}] chunk err ({len(ch)} items): {type(exc).__name__} {exc}", flush=True)
                failed_count += len(ch)

    # Also save incrementally after each chunk inside translate_language? Already done cleanly after loop.
    if existing:
        # Save sorted JSON for clean deterministic git diffs
        ordered = {k: existing[k] for k in sorted(existing.keys())}
        out_file.write_text(json.dumps(ordered, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    return iso, len(existing), translated_count, failed_count


async def main_async(langs_arg: str | None) -> None:
    settings = get_settings()
    if not settings.is_sarvam_configured:
        raise SystemExit("SARVAM_API_KEY is not configured in backend/.env")

    all_strings = collect_unique_scheme_strings()
    if langs_arg:
        target_isos = [x.strip() for x in langs_arg.split(",") if x.strip() in SARVAM_LANGUAGES and x.strip() != "en"]
    else:
        target_isos = [k for k in SARVAM_LANGUAGES.keys() if k != "en"]

    print(f"Pre-translating {len(all_strings)} unique scheme strings across {len(target_isos)} languages...")
    translator = SarvamTranslateService(settings, SarvamClient(settings))
    sem = asyncio.Semaphore(1)

    for iso in target_isos:
        try:
            iso_out, total, added, failed = await translate_language(
                iso, SARVAM_LANGUAGES[iso].bcp47_code, all_strings, translator, sem
            )
            print(f"  [{iso_out}] total={total}/{len(all_strings)} added={added} failed={failed}", flush=True)
        except SarvamCreditExhaustedError:
            print(f"  [{iso}] STOPPED: Sarvam AI credits exhausted (HTTP 402). Partial progress saved.", flush=True)
            break


def main() -> None:
    parser = argparse.ArgumentParser(description="One-time pre-translation of LokMitra scheme catalog.")
    parser.add_argument("--langs", default=None, help="Optional comma-separated ISO codes (default: all 22 non-EN).")
    args = parser.parse_args()
    asyncio.run(main_async(args.langs))


if __name__ == "__main__":
    main()
