"""CLI script to batch-dub a scheme audio brief or demo video via Sarvam Content Studio Dubbing API.

Usage (requires SARVAM_API_KEY in env):
    python scripts/dub_scheme_explainers.py --input path/to/pm-kisan.wav --name "PM-KISAN Brief" \\
        --targets hi-IN,bn-IN,ta-IN,te-IN,mr-IN,kn-IN --types audio,srt --out app/static/explainers/pm-kisan
"""

from __future__ import annotations

import argparse
import asyncio
import mimetypes
from pathlib import Path
import sys

import httpx

ROOT = Path(__file__).resolve().parents[1]
if str(ROOT) not in sys.path:
    sys.path.insert(0, str(ROOT))

from app.core.config import get_settings  # noqa: E402
from app.integrations.sarvam.client import SarvamClient  # noqa: E402
from app.integrations.sarvam.dubbing import SarvamDubbingService  # noqa: E402


async def run_dub(args: argparse.Namespace) -> None:
    settings = get_settings()
    if not settings.is_sarvam_configured:
        raise SystemExit("SARVAM_API_KEY is not configured.")

    input_path = Path(args.input).resolve()
    if not input_path.exists():
        raise SystemExit(f"Input file not found: {input_path}")

    media_bytes = input_path.read_bytes()
    content_type = mimetypes.guess_type(str(input_path))[0] or "audio/wav"
    targets = [t.strip() for t in args.targets.split(",") if t.strip()]
    export_types = [t.strip() for t in args.types.split(",") if t.strip()]
    out_dir = Path(args.out).resolve()
    out_dir.mkdir(parents=True, exist_ok=True)

    svc = SarvamDubbingService(settings, SarvamClient(settings))
    print(f"Creating dubbing job '{args.name}' for targets={targets} types={export_types}...")
    job = await svc.create_job(
        project_name=args.name,
        source_language=args.source,
        target_languages=targets,
        export_types=export_types,
        editor_flow=False,
    )
    if not job.job_id or not job.upload_url:
        raise SystemExit(f"Unexpected create_job response: {job.raw}")

    print(f"Uploading {len(media_bytes)} bytes to signed URL for job {job.job_id}...")
    await svc.upload_media(job.upload_url, media_bytes, content_type=content_type)
    await svc.start_job(job.job_id)
    print("Job started. Polling status...")

    while True:
        status = await svc.get_live_status(job.job_id)
        print(f"  [{status.progress}%] {status.status} — {status.current_step_label or status.current_step}")
        if status.status in {"completed", "failed", "error"}:
            if status.status != "completed":
                raise SystemExit(f"Dubbing job failed: {status.error_message}")
            break
        await asyncio.sleep(args.poll_seconds)

    exports = await svc.get_export_status(job.job_id)
    async with httpx.AsyncClient(timeout=60.0) as dl:
        for exp in exports:
            if exp.status != "completed" or not exp.download_url:
                continue
            ext = {"audio": "wav", "video": "mp4", "srt": "srt"}.get(exp.export_type, "bin")
            lang_short = exp.target_language.split("-")[0].lower()
            target_file = out_dir / f"{lang_short}.{ext}"
            resp = await dl.get(exp.download_url)
            resp.raise_for_status()
            target_file.write_bytes(resp.content)
            print(f"Saved {target_file}")


def main() -> None:
    parser = argparse.ArgumentParser(description="Batch-dub scheme briefs or demo videos via Sarvam Content Studio.")
    parser.add_argument("--input", required=True, help="Path to source English audio (.wav/.mp3) or video (.mp4).")
    parser.add_argument("--name", required=True, help="Project name for the Content Studio job.")
    parser.add_argument("--source", default="en-IN", help="Source BCP-47 language code (default: en-IN).")
    parser.add_argument("--targets", default="hi-IN,bn-IN,ta-IN,te-IN,mr-IN,kn-IN", help="Comma-separated target languages (max 12).")
    parser.add_argument("--types", default="audio,srt", help="Comma-separated export types: audio,video,srt.")
    parser.add_argument("--out", default="app/static/explainers/output", help="Output directory for dubbed files.")
    parser.add_argument("--poll-seconds", type=int, default=8, help="Polling interval in seconds.")
    asyncio.run(run_dub(parser.parse_args()))


if __name__ == "__main__":
    main()
