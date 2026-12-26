"""Privacy-safe structured audit logging for sensitive DigiLocker operations."""

from __future__ import annotations

import json
import logging
from datetime import datetime, timezone
from typing import Any, Optional

from app.core.security import mask_pii

logger = logging.getLogger("lokmitra.audit")


def _mask_citizen(citizen_id: Optional[str]) -> str:
    if not citizen_id:
        return "anonymous"
    if len(citizen_id) <= 6:
        return "***"
    return f"{citizen_id[:3]}***{citizen_id[-3:]}"


def log_audit_event(
    action: str,
    citizen_id: Optional[str],
    outcome: str,
    request_id: Optional[str] = None,
    trace_id: Optional[str] = None,
    details: Optional[dict[str, Any]] = None,
) -> None:
    """Emit a structured JSON audit record with PII masked."""
    safe_details: dict[str, Any] = {}
    if details:
        for key, value in details.items():
            if key.lower() in {"aadhaar", "aadhaar_number", "token", "secret", "file_bytes", "content"}:
                safe_details[key] = "[REDACTED]"
            elif isinstance(value, str):
                safe_details[key] = mask_pii(value)
            else:
                safe_details[key] = value

    record = {
        "timestamp": datetime.now(timezone.utc).isoformat(),
        "action": action,
        "citizen": _mask_citizen(citizen_id),
        "outcome": outcome,
        "request_id": request_id,
        "trace_id": trace_id,
        "details": safe_details,
    }
    logger.info(json.dumps(record, default=str))
