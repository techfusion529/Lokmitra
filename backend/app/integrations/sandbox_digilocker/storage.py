"""Pluggable document storage backend (local dev store and private GCS bucket for Cloud Run)."""

from __future__ import annotations

import os
import uuid
from pathlib import Path
from typing import Protocol

from app.core.config import Settings


class DocumentStorageBackend(Protocol):
    def save(self, user_id: str, document_type: str, extension: str, data: bytes) -> str:
        ...

    def delete(self, storage_key: str) -> None:
        ...

    def exists(self, storage_key: str) -> bool:
        ...


def _build_safe_object_key(user_id: str, document_type: str, extension: str) -> str:
    safe_ext = "".join(ch for ch in extension.lower().lstrip(".") if ch.isalnum()) or "bin"
    safe_user = "".join(ch for ch in user_id if ch.isalnum() or ch in ("-", "_"))[:32] or "anon"
    safe_doc = "".join(ch for ch in document_type.lower() if ch.isalnum() or ch == "_")[:40] or "doc"
    return f"{safe_user}/{safe_doc}_{uuid.uuid4().hex}.{safe_ext}"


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
        key = _build_safe_object_key(user_id, document_type, extension)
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


class GcsStorageBackend:
    """Stores uploaded documents in a private Google Cloud Storage bucket (Uniform Access)."""

    def __init__(self, bucket_name: str) -> None:
        from google.cloud import storage

        if not bucket_name.strip():
            raise ValueError("GCS_UPLOAD_BUCKET must be configured when STORAGE_BACKEND=gcs.")
        self._client = storage.Client()
        self._bucket = self._client.bucket(bucket_name.strip())

    def save(self, user_id: str, document_type: str, extension: str, data: bytes) -> str:
        key = _build_safe_object_key(user_id, document_type, extension)
        blob = self._bucket.blob(key)
        blob.upload_from_string(data, content_type="application/octet-stream")
        return key

    def delete(self, storage_key: str) -> None:
        if not storage_key:
            return
        blob = self._bucket.blob(storage_key)
        if blob.exists():
            blob.delete()

    def exists(self, storage_key: str) -> bool:
        if not storage_key:
            return False
        return bool(self._bucket.blob(storage_key).exists())


def build_storage_backend(settings: Settings) -> DocumentStorageBackend:
    if settings.STORAGE_BACKEND == "gcs" and settings.GCS_UPLOAD_BUCKET.strip():
        return GcsStorageBackend(settings.GCS_UPLOAD_BUCKET)
    return LocalSecureStorageBackend(settings.LOCAL_UPLOAD_STORAGE_DIR)
