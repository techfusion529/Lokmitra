"""Scheme-level document checklist & readiness service."""

from __future__ import annotations

from app.core.config import Settings
from app.integrations.sandbox_digilocker.capabilities import (
    get_sandbox_doc_type,
    normalize_document_type,
)
from app.integrations.sandbox_digilocker.schemas import (
    ChecklistDocumentItem,
    SchemeDocumentChecklistResponse,
    SchemeDocumentReadinessResponse,
)
from app.models.user_document import UserDocument
from app.services.scheme_catalog import SchemeDefinition, get_scheme_definition

_STATUS_PRIORITY = {
    "verified": 6,
    "manual_review": 5,
    "processing": 4,
    "uploaded": 3,
    "upload_in_progress": 2,
    "retrieval_in_progress": 2,
    "needs_correction": 1,
    "rejected": 1,
    "pending": 0,
}


class SchemeReadinessService:
    """Computes checklist & application readiness purely from scheme rules and UserDocument state.

    Guarantees:
    - Missing mandatory document blocks readiness.
    - `manual_review` is NOT treated as `verified` and blocks readiness.
    - Optional documents never block readiness.
    - Rejected / needs_correction documents block readiness and surface validation errors.
    """

    def __init__(self, settings: Settings) -> None:
        self._settings = settings

    def build_checklist(
        self,
        scheme_id: str,
        user_documents: list[UserDocument],
    ) -> SchemeDocumentChecklistResponse:
        scheme = get_scheme_definition(scheme_id)
        if scheme is None:
            raise KeyError(f"Unknown scheme_id: {scheme_id}")
        items = self._build_items(scheme, user_documents)
        dl_types = [item.document_type for item in items if item.digilocker_supported]
        return SchemeDocumentChecklistResponse(
            scheme_id=scheme.scheme_id,
            scheme_name=scheme.name,
            digilocker_available_doc_types=dl_types,
            items=items,
        )

    def evaluate_readiness(
        self,
        scheme_id: str,
        user_documents: list[UserDocument],
    ) -> SchemeDocumentReadinessResponse:
        scheme = get_scheme_definition(scheme_id)
        if scheme is None:
            raise KeyError(f"Unknown scheme_id: {scheme_id}")

        items = self._build_items(scheme, user_documents)

        required_count = 0
        verified_count = 0
        pending_count = 0
        manual_review_count = 0
        rejected_count = 0
        missing_mandatory: list[str] = []
        optional_missing: list[str] = []

        for item in items:
            if not item.mandatory:
                if item.status in {"pending", "rejected", "needs_correction"}:
                    optional_missing.append(item.document_type)
                continue

            required_count += 1
            if item.status == "verified":
                verified_count += 1
            elif item.status == "manual_review":
                manual_review_count += 1
            elif item.status in {"rejected", "needs_correction"}:
                rejected_count += 1
                missing_mandatory.append(item.document_type)
            else:
                pending_count += 1
                missing_mandatory.append(item.document_type)

        is_ready = (
            required_count > 0
            and verified_count == required_count
            and not missing_mandatory
            and manual_review_count == 0
            and rejected_count == 0
        )

        return SchemeDocumentReadinessResponse(
            scheme_id=scheme.scheme_id,
            required_documents=required_count,
            verified_documents=verified_count,
            pending_documents=pending_count,
            manual_review_documents=manual_review_count,
            rejected_documents=rejected_count,
            optional_missing_documents=optional_missing,
            is_ready_for_application=is_ready,
            missing_documents=missing_mandatory,
            items=items,
        )

    def _build_items(
        self,
        scheme: SchemeDefinition,
        user_documents: list[UserDocument],
    ) -> list[ChecklistDocumentItem]:
        best_by_type: dict[str, UserDocument] = {}
        for doc in user_documents:
            if doc.deleted_at is not None:
                continue
            key = normalize_document_type(doc.document_type)
            existing = best_by_type.get(key)
            if existing is None or _is_better_doc(doc, existing):
                best_by_type[key] = doc

        items: list[ChecklistDocumentItem] = []
        for req in scheme.document_requirements:
            canonical = normalize_document_type(req.document_type)
            sandbox_dt = get_sandbox_doc_type(canonical, self._settings)
            doc = best_by_type.get(canonical)
            items.append(
                ChecklistDocumentItem(
                    document_type=canonical,
                    display_name=req.display_name,
                    description=req.description,
                    mandatory=req.mandatory,
                    accepted_formats=list(req.accepted_formats),
                    digilocker_supported=sandbox_dt is not None,
                    digilocker_doc_type=sandbox_dt,
                    recommended_source="digilocker_or_upload" if sandbox_dt else "manual_upload",
                    status=doc.status if doc else "pending",
                    verification_status=doc.verification_status if doc else "not_started",
                    source=doc.source if doc else None,
                    document_id=doc.id if doc else None,
                    validation_errors=list(doc.validation_errors or []) if doc else [],
                )
            )
        return items


def _is_better_doc(candidate: UserDocument, existing: UserDocument) -> bool:
    cand_score = _STATUS_PRIORITY.get(candidate.status, 0)
    exist_score = _STATUS_PRIORITY.get(existing.status, 0)
    if cand_score != exist_score:
        return cand_score > exist_score
    return candidate.updated_at >= existing.updated_at
