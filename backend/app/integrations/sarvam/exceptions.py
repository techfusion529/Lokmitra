"""Typed exception hierarchy for Sarvam AI API calls."""

from __future__ import annotations


class SarvamError(Exception):
    """Base error for Sarvam AI integration failures."""

    def __init__(
        self,
        message: str,
        status_code: int = 502,
        error_code: str = "sarvam_error",
    ) -> None:
        super().__init__(message)
        self.message = message
        self.status_code = status_code
        self.error_code = error_code


class SarvamNotConfiguredError(SarvamError):
    def __init__(self, message: str = "Sarvam AI API key is not configured.") -> None:
        super().__init__(message=message, status_code=503, error_code="sarvam_not_configured")


class SarvamCreditExhaustedError(SarvamError):
    def __init__(self, message: str = "Sarvam AI credits are exhausted.") -> None:
        super().__init__(message=message, status_code=402, error_code="sarvam_credits_exhausted")


class SarvamRateLimitError(SarvamError):
    def __init__(self, message: str = "Sarvam AI rate limit reached. Please try again shortly.") -> None:
        super().__init__(message=message, status_code=429, error_code="sarvam_rate_limited")


class SarvamUpstreamError(SarvamError):
    def __init__(
        self,
        message: str = "Unable to reach Sarvam AI service right now.",
        status_code: int = 502,
        error_code: str = "sarvam_upstream_error",
    ) -> None:
        super().__init__(message=message, status_code=status_code, error_code=error_code)
