"""Manual document upload, reupload, and retrieval service backed by DefaultDocumentProcessor."""

from __future__ import annotations

from datetime import datetime, timezone
from typing import Optional

from sqlalchemy.orm import Session

from app.core.audit import log_audit_event
from app.core.config import Settings
from app.integrations.sandbox_digilocker.capabilities import normalize_document_type
from app.integrations.sandbox_digilocker.exceptions import (
    DocumentNotFoundError,
    OwnershipViolationError,
)
from app.integrations.sandbox_digilocker.schemas import UserDocumentResponse
from app.integrations.sandbox_digilocker.storage import (
    DocumentStorageBackend,
    LocalSecureStorageBackend,
)
from app.models.user_document import UserDocument
from app.repositories.hybrid_document_repository import UserDocumentRepository
from app.services.document_processor import DefaultDocumentProcessor, DocumentProcessor


def _utcnow() -> datetime:
    return datetime.now(timezone.utc)


class ManualDocumentService:
    """Validates, stores, extracts, and manages citizen-uploaded PDF/JPG/PNG documents."""

    def __init__(
        self,
        db: Session,
        settings: Settings,
        processor: Optional[DocumentProcessor] = None,
        storage: Optional[DocumentStorageBackend] = None,
    ) -> None:
        self._db = db
        self._settings = settings
        self._processor = processor or DefaultDocumentProcessor(settings)
        self._storage = storage or LocalSecureStorageBackend(settings.LOCAL_UPLOAD_STORAGE_DIR)
        self._docs = UserDocumentRepository(db)

    async def upload_document(
        self,
        user_id: str,
        document_type: str,
        filename: str,
        content_type: str,
        data: bytes,
        scheme_id: Optional[str] = None,
    ) -> UserDocumentResponse:
        canonical = normalize_document_type(document_type)
        processed = await self._processor.process_bytes(
            data=data,
            filename=filename,
            declared_content_type=content_type,
            expected_document_type=canonical,
            source_reference="manual_upload",
        )
        storage_key = self._storage.save(
            user_id=user_id,
            document_type=canonical,
            extension=processed.detected_format,
            data=data,
        )
        doc = self._docs.create(
            UserDocument(
                user_id=user_id,
                scheme_id=scheme_id.strip() if scheme_id and scheme_id.strip() else None,
                document_type=canonical,
                source="manual_upload",
                original_filename=(filename or f"{canonical}.{processed.detected_format}")[:255],
                storage_key=storage_key,
                mime_type=processed.detected_mime_type,
                file_size_bytes=len(data),
                status="manual_review",
                verification_status="extracted" if processed.extracted_data else "received",
                extracted_data=processed.extracted_data,
                validation_errors=processed.warnings,
                uploaded_at=_utcnow(),
                expires_at=processed.expiry_date,
            )
        )
        log_audit_event(
            "documents.manual_upload",
            user_id,
            "uploaded",
            request_id=doc.id,
            details={"doc_type": canonical, "format": processed.detected_format},
        )
        return UserDocumentResponse.model_validate(doc)

    async def reupload_document(
        self,
        user_id: str,
        document_id: str,
        filename: str,
        content_type: str,
        data: bytes,
    ) -> UserDocumentResponse:
        existing = self._docs.get_by_id(document_id)
        if existing is None:
            raise DocumentNotFoundError()
        if existing.user_id != user_id:
            raise OwnershipViolationError()

        processed = await self._processor.process_bytes(
            data=data,
            filename=filename,
            declared_content_type=content_type,
            expected_document_type=existing.document_type,
            source_reference="manual_reupload",
        )
        new_key = self._storage.save(
            user_id=user_id,
            document_type=existing.document_type,
            extension=processed.detected_format,
            data=data,
        )
        if existing.storage_key:
            self._storage.delete(existing.storage_key)

        existing.source = "manual_upload"
        existing.original_filename = (filename or existing.original_filename or "document")[:255]
        existing.storage_key = new_key
        existing.mime_type = processed.detected_mime_type
        existing.file_size_bytes = len(data)
        existing.status = "manual_review"
        existing.verification_status = "extracted" if processed.extracted_data else "received"
        existing.extracted_data = processed.extracted_data
        existing.validation_errors = processed.warnings
        existing.uploaded_at = _utcnow()
        existing.expires_at = processed.expiry_date

        updated = self._docs.update(existing)
        log_audit_event(
            "documents.reupload",
            user_id,
            "reuploaded",
            request_id=updated.id,
            details={"doc_type": updated.document_type, "format": processed.detected_format},
        )
        return UserDocumentResponse.model_validate(updated)

    def get_document(self, user_id: str, document_id: str) -> UserDocumentResponse:
        doc = self._docs.get_by_id(document_id)
        if doc is None:
            raise DocumentNotFoundError()
        if doc.user_id != user_id:
            raise OwnershipViolationError()
        return UserDocumentResponse.model_validate(doc)

    def delete_document(self, user_id: str, document_id: str) -> None:
        doc = self._docs.get_by_id(document_id)
        if doc is None:
            raise DocumentNotFoundError()
        if doc.user_id != user_id:
            raise OwnershipViolationError()
        if doc.storage_key:
            self._storage.delete(doc.storage_key)
        self._docs.soft_delete(doc)
        log_audit_event("documents.delete", user_id, "deleted", request_id=document_id)
