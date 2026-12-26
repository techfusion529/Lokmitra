"""Pydantic schemas for Sandbox.co.in DigiLocker SDK, Hybrid Documents, Readiness, and Eligibility."""

from __future__ import annotations

from datetime import datetime
from typing import Any, Literal, Optional

from pydantic import BaseModel, ConfigDict, Field


# --- DigiLocker SDK session schemas ---


class CreateDigiLockerSessionRequest(BaseModel):
    scheme_id: Optional[str] = None
    doc_types: list[str] = Field(
        default_factory=list,
        description="Requested canonical document types (filtered against Sandbox SDK capability registry).",
    )
    flow: Literal["signin", "signup"] = "signin"
    redirect_url: Optional[str] = None
    consent_given: bool = False
    purpose: str = "Retrieve user-consented identity documents for scheme eligibility verification."


class SdkInitPayload(BaseModel):
    """Client-safe initialization parameters for Sandbox DigiLocker Android SDK.

    NEVER includes `api_secret` or `webhook_secret`.
    """

    session_id: str
    api_key: str = ""
    environment: Literal["sandbox", "production"] = "sandbox"
    flow: str = "signin"
    doc_types: list[str] = Field(default_factory=list)
    redirect_url: Optional[str] = None
    hosted_url: Optional[str] = None


class DigiLockerSessionResponse(BaseModel):
    id: str
    sandbox_session_id: str
    scheme_id: Optional[str] = None
    status: str  # created | pending | succeeded | failed | expired
    requested_doc_types: list[str] = Field(default_factory=list)
    unsupported_doc_types: list[str] = Field(default_factory=list)
    consented_doc_types: list[str] = Field(default_factory=list)
    retrieved_doc_types: list[str] = Field(default_factory=list)
    sdk_init: SdkInitPayload
    error_code: Optional[str] = None
    error_message: Optional[str] = None
    created_at: datetime
    completed_at: Optional[datetime] = None
    expires_at: Optional[datetime] = None


class RetrieveDigiLockerDocumentsRequest(BaseModel):
    doc_types: Optional[list[str]] = Field(
        default=None,
        description="Optional subset of consented & supported doc types to retrieve.",
    )


class RetrieveDigiLockerDocumentsResponse(BaseModel):
    session_id: str
    sandbox_session_id: str
    retrieved: list[UserDocumentResponse] = Field(default_factory=list)
    skipped_already_retrieved: list[str] = Field(default_factory=list)
    skipped_unconsented_or_unsupported: list[str] = Field(default_factory=list)


# --- Unified UserDocument schemas ---


class UserDocumentResponse(BaseModel):
    model_config = ConfigDict(from_attributes=True)

    id: str
    user_id: str
    scheme_id: Optional[str] = None
    document_type: str
    source: str  # digilocker | manual_upload
    original_filename: Optional[str] = None
    mime_type: Optional[str] = None
    file_size_bytes: Optional[int] = None
    digilocker_session_id: Optional[str] = None
    digilocker_document_reference: Optional[str] = None
    issuer_name: Optional[str] = None
    status: str
    verification_status: str
    extracted_data: Optional[dict[str, Any]] = None
    validation_errors: Optional[list[str]] = None
    verification_details: Optional[dict[str, Any]] = None
    uploaded_at: Optional[datetime] = None
    retrieved_at: Optional[datetime] = None
    verified_at: Optional[datetime] = None
    expires_at: Optional[datetime] = None
    created_at: datetime
    updated_at: datetime


# Rebuild forward ref
RetrieveDigiLockerDocumentsResponse.model_rebuild()


# --- Scheme document checklist & readiness schemas ---


class ChecklistDocumentItem(BaseModel):
    document_type: str
    display_name: str
    description: str
    mandatory: bool
    accepted_formats: list[str] = Field(default_factory=list)
    digilocker_supported: bool
    digilocker_doc_type: Optional[str] = None
    recommended_source: Literal["digilocker_or_upload", "manual_upload"]
    status: str = "pending"
    verification_status: str = "not_started"
    source: Optional[str] = None
    document_id: Optional[str] = None
    validation_errors: list[str] = Field(default_factory=list)


class SchemeDocumentChecklistResponse(BaseModel):
    scheme_id: str
    scheme_name: str
    digilocker_available_doc_types: list[str] = Field(default_factory=list)
    items: list[ChecklistDocumentItem] = Field(default_factory=list)


class SchemeDocumentReadinessResponse(BaseModel):
    scheme_id: str
    required_documents: int
    verified_documents: int
    pending_documents: int
    manual_review_documents: int
    rejected_documents: int = 0
    optional_missing_documents: list[str] = Field(default_factory=list)
    is_ready_for_application: bool
    missing_documents: list[str] = Field(default_factory=list)
    items: list[ChecklistDocumentItem] = Field(default_factory=list)


# --- Eligibility evaluation schemas (separate from document readiness) ---


class CriterionEvaluation(BaseModel):
    criterion_id: str
    requirement: str
    extracted_value: Any = None
    evidence_source: Optional[str] = None
    verification_status: str
    result: str  # satisfied | not_satisfied | evidence_missing | verification_pending
    explanation: str


class EligibilityReportResponse(BaseModel):
    scheme_id: str
    scheme_name: str
    outcome: str  # eligible | ineligible | insufficient_evidence | manual_review_required
    required_documents: list[str] = Field(default_factory=list)
    available_documents: list[str] = Field(default_factory=list)
    missing_documents: list[str] = Field(default_factory=list)
    contradictions: list[str] = Field(default_factory=list)
    criteria: list[CriterionEvaluation] = Field(default_factory=list)
    disclaimer: str = (
        "This is a deterministic preliminary assessment based on available evidence, "
        "not official government approval."
    )
    evaluated_at: datetime
