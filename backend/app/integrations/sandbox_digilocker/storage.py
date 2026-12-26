"""Pluggable document storage backend (local dev store; swap with GCS/S3 in production)."""

from __future__ import annotations

import os
import uuid
from pathlib import Path
from typing import Protocol


class DocumentStorageBackend(Protocol):
    def save(self, user_id: str, document_type: str, extension: str, data: bytes) -> str:
        ...

    def delete(self, storage_key: str) -> None:
        ...

    def exists(self, storage_key: str) -> bool:
        ...


class LocalSecureStorageBackend:
    """Stores uploaded/retrieved documents under a root directory with safe randomized keys."""

    def __init__(self, root_dir: str) -> None:
        self._root = Path(root_dir).resolve()
        self._root.mkdir(parents=True, exist_ok=True)

    def _resolve_safe(self, storage_key: str) -> Path:
        target = (self._root / storage_key).resolve()
        if not str(target).startswith(str(self._root) + os.sep) and target != self._root:
            raise ValueError("Invalid storage key path traversal attempt.")
        return target

    def save(self, user_id: str, document_type: str, extension: str, data: bytes) -> str:
        safe_ext = "".join(ch for ch in extension.lower().lstrip(".") if ch.isalnum()) or "bin"
        safe_user = "".join(ch for ch in user_id if ch.isalnum() or ch in ("-", "_"))[:32] or "anon"
        safe_doc = "".join(ch for ch in document_type.lower() if ch.isalnum() or ch == "_")[:40] or "doc"
        key = f"{safe_user}/{safe_doc}_{uuid.uuid4().hex}.{safe_ext}"
        target = self._resolve_safe(key)
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_bytes(data)
        return key

    def delete(self, storage_key: str) -> None:
        if not storage_key:
            return
        try:
            target = self._resolve_safe(storage_key)
            if target.exists() and target.is_file():
                target.unlink()
        except ValueError:
            return

    def exists(self, storage_key: str) -> bool:
        if not storage_key:
            return False
        try:
            return self._resolve_safe(storage_key).is_file()
        except ValueError:
            return False
