"""Typed exception hierarchy for Hybrid Document & Sandbox.co.in DigiLocker operations."""

from __future__ import annotations

from typing import Optional


class HybridDocumentError(Exception):
    """Base error with safe user-facing message and HTTP status mapping."""

    def __init__(
        self,
        message: str,
        status_code: int = 500,
        error_code: str = "document_error",
        detail: Optional[str] = None,
    ) -> None:
        super().__init__(message)
        self.message = message
        self.status_code = status_code
        self.error_code = error_code
        self.detail = detail


class SandboxNotConfiguredError(HybridDocumentError):
    def __init__(self) -> None:
        super().__init__(
            message="Sandbox DigiLocker integration is not configured on this server.",
            status_code=503,
            error_code="sandbox_not_configured",
        )


class SandboxAuthError(HybridDocumentError):
    def __init__(self, message: str = "Unable to authenticate with Sandbox DigiLocker.") -> None:
        super().__init__(message=message, status_code=502, error_code="sandbox_auth_error")


class SandboxUpstreamError(HybridDocumentError):
    def __init__(
        self,
        message: str = "Sandbox DigiLocker service is temporarily unavailable.",
        status_code: int = 502,
        error_code: str = "sandbox_upstream_error",
    ) -> None:
        super().__init__(message=message, status_code=status_code, error_code=error_code)


class InvalidWebhookSignatureError(HybridDocumentError):
    def __init__(self) -> None:
        super().__init__(
            message="Invalid Sandbox webhook signature.",
            status_code=401,
            error_code="invalid_webhook_signature",
        )


class DocumentNotFoundError(HybridDocumentError):
    def __init__(self, message: str = "Document not found.") -> None:
        super().__init__(message=message, status_code=404, error_code="document_not_found")


class SessionNotFoundError(HybridDocumentError):
    def __init__(self, message: str = "DigiLocker session not found.") -> None:
        super().__init__(message=message, status_code=404, error_code="session_not_found")


class OwnershipViolationError(HybridDocumentError):
    def __init__(self, message: str = "You do not have permission to access this resource.") -> None:
        super().__init__(message=message, status_code=403, error_code="ownership_violation")


class UnsupportedDocumentTypeError(HybridDocumentError):
    def __init__(self, document_type: str) -> None:
        super().__init__(
            message=(
                f"Document type '{document_type}' is not supported by Sandbox DigiLocker SDK. "
                "Please use manual document upload."
            ),
            status_code=400,
            error_code="unsupported_digilocker_document",
        )


class ConsentRequiredError(HybridDocumentError):
    def __init__(self, message: str = "Explicit user consent is required to continue.") -> None:
        super().__init__(message=message, status_code=400, error_code="consent_required")


class InvalidDocumentFileError(HybridDocumentError):
    def __init__(self, message: str) -> None:
        super().__init__(message=message, status_code=400, error_code="invalid_document_file")


class DocumentOperationConflictError(HybridDocumentError):
    def __init__(self, message: str) -> None:
        super().__init__(message=message, status_code=409, error_code="document_conflict")
